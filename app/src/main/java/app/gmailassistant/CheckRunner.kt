package app.gmailassistant

import android.content.Context
import android.net.TrafficStats
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Một lần kiểm: hỏi mọi tài khoản theo dõi trong cùng một lần thức dậy, báo thư mới, ghi một dòng nhật ký. */
object CheckRunner {
    private val mutex = Mutex()

    // Một client dùng chung: các request của một lần kiểm đi chung kết nối HTTP/2, đỡ tốn dữ liệu và pin
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    /** Thư mới nhiều hơn mức này trong một lần (vd sau khi mất mạng lâu) thì chỉ lấy metadata chừng ấy thư. */
    private const val MAX_META_PER_ACCOUNT = 20

    /** Báo thức chỉ giữ máy thức một lúc; quá ngân sách này thì bỏ các tài khoản còn lại tới lần sau. */
    private const val TIME_BUDGET_MS = 40_000L

    private data class AccountResult(val code: String, val newCount: Int = 0, val notified: Int = 0, val maxLatencySec: Long = -1)

    suspend fun run(context: Context, trigger: String, scheduledAt: Long = 0) {
        // Báo thức dự phòng và vòng lặp service có thể trùng lúc: lần đang chạy dở thì bỏ lần này
        if (!mutex.tryLock()) {
            RunLog.event(context, "busy", trigger)
            return
        }
        try {
            withContext(Dispatchers.IO) { runLocked(context, trigger, scheduledAt) }
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun runLocked(context: Context, trigger: String, scheduledAt: Long) {
        val start = System.currentTimeMillis()
        val prefs = Prefs(context)
        val state = DeviceState.capture(context)
        val day = CheckWindow.isDay(LocalTime.now())
        val api = GmailApi(http)
        val seen = prefs.loadSeen()

        val results = mutableListOf<String>()
        val outcomes = mutableListOf<AccountOutcome>()
        var newCount = 0
        var notified = 0
        var maxLatency = -1L
        prefs.accounts.forEachIndexed { i, email ->
            val tag = "a${i + 1}"
            if (System.currentTimeMillis() - start > TIME_BUDGET_MS) {
                results.add("$tag:skip_time")
                outcomes.add(AccountOutcome(email, "skip_time"))
                return@forEachIndexed
            }
            val r = try {
                checkAccount(context, api, prefs, seen, email)
            } catch (e: GmailApi.HttpError) {
                AccountResult("http_${e.code}")
            } catch (e: java.io.IOException) {
                AccountResult(if (state.net == "none") "no_net" else "io_${e.javaClass.simpleName}")
            } catch (e: Exception) {
                // Một tài khoản lỗi không làm dừng các tài khoản khác (NTF-UC01/BR-9)
                AccountResult("err_${e.javaClass.simpleName}")
            }
            results.add("$tag:${r.code}")
            outcomes.add(AccountOutcome(email, r.code, r.newCount, r.notified))
            newCount += r.newCount
            notified += r.notified
            maxLatency = maxOf(maxLatency, r.maxLatencySec)
        }

        val uid = Process.myUid()
        val last = prefs.lastRunAt
        prefs.lastRunAt = start
        prefs.lastSummary = RunSummary(start, trigger, outcomes)
        RunLog.write(
            context,
            mapOf(
                "event" to "run",
                "ts" to start,
                "scheduled_delay_s" to if (scheduledAt > 0) (start - scheduledAt) / 1000 else null,
                "gap_s" to if (last > 0) (start - last) / 1000 else null,
                "mode" to prefs.mode,
                "trigger" to trigger,
                "window" to if (day) "day" else "night",
                "screen" to if (state.screenOn) "on" else "off",
                "deep_idle" to state.deepIdle,
                "light_idle" to state.lightIdle,
                "power_save" to state.powerSave,
                "bucket" to state.bucket,
                "battery" to state.battery,
                "charging" to state.charging,
                "net" to state.net,
                "results" to results.joinToString(" "),
                "new" to newCount,
                "notified" to notified,
                "max_latency_s" to if (maxLatency >= 0) maxLatency else null,
                // Bộ đếm cộng dồn của app; lưu lượng mỗi ngày tính bằng hiệu giữa các dòng
                "rx" to TrafficStats.getUidRxBytes(uid),
                "tx" to TrafficStats.getUidTxBytes(uid),
                "duration_ms" to System.currentTimeMillis() - start,
            ),
        )
        StatusWidget.update(context)
    }

    private suspend fun checkAccount(context: Context, api: GmailApi, prefs: Prefs, seen: SeenIds, email: String): AccountResult {
        val token = when (val t = GoogleAuth.silentToken(context, email)) {
            is GoogleAuth.Token.Ok -> t.accessToken
            is GoogleAuth.Token.NeedsUi -> {
                if (!prefs.needsReauth(email)) {
                    prefs.setNeedsReauth(email, true)
                    Notifier.reauth(context, email)
                }
                return AccountResult("auth_ui")
            }
            is GoogleAuth.Token.Failed -> return AccountResult("auth_${t.reason}")
        }
        prefs.setNeedsReauth(email, false)

        // Lần đầu chỉ lấy mốc, không báo thư cũ (NTF-UC01/BR-8)
        val startId = prefs.historyId(email)
        if (startId == null) {
            prefs.setHistoryId(email, api.profile(token).historyId)
            return AccountResult("init")
        }

        val history = try {
            api.history(token, startId)
        } catch (e: GmailApi.HttpError) {
            when (e.code) {
                // Mốc hết hạn: lấy mốc mới, bỏ qua thư trong khoảng bị mất thay vì báo dồn (BR-8)
                404 -> {
                    prefs.setHistoryId(email, api.profile(token).historyId)
                    return AccountResult("resync")
                }
                401 -> GoogleAuth.clearToken(context, token)
            }
            throw e
        }

        var notified = 0
        var maxLatency = -1L
        val fresh = history.messageIds.filter { "$email|$it" !in seen }
        for (id in fresh.take(MAX_META_PER_ACCOUNT)) {
            val meta = try {
                api.meta(token, id)
            } catch (e: GmailApi.HttpError) {
                if (e.code == 404) continue // thư đã bị xoá trước khi kịp đọc metadata
                throw e
            }
            if (!MailFilter.shouldNotify(meta.labelIds)) continue
            val key = "$email|$id"
            // Ghi "đã báo" trước rồi mới phát: app bị giết giữa chừng thì thà sót một thông báo còn hơn báo lặp (BR-7)
            if (!seen.add(key)) continue
            prefs.saveSeen(seen)
            if (Notifier.mail(context, email, meta)) {
                notified++
                if (meta.internalDate > 0) {
                    maxLatency = maxOf(maxLatency, (System.currentTimeMillis() - meta.internalDate) / 1000)
                }
            }
        }
        // Chỉ dời mốc sau khi đã xử lý xong các thư của lần này
        prefs.setHistoryId(email, history.historyId)
        return AccountResult("ok", fresh.size, notified, maxLatency)
    }
}
