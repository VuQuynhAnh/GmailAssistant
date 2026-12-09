package com.personalextension.gmail

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Nhật ký đo: một dòng CSV cho mỗi lần kiểm hoặc sự kiện (process chết, chuỗi báo thức đứt, service bật/tắt…).
 * Không ghi địa chỉ email, người gửi, tiêu đề hay token; tài khoản ghi theo số thứ tự (a1, a2…).
 */
object RunLog {
    const val FILE_NAME = "runlog.csv"

    val COLUMNS = listOf(
        "event", "ts", "time", "scheduled_delay_s", "gap_s", "mode", "trigger", "window",
        "screen", "deep_idle", "light_idle", "power_save", "bucket", "battery", "charging", "net",
        "results", "new", "notified", "max_latency_s", "rx", "tx", "duration_ms", "detail",
    )

    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())

    fun file(context: Context) = File(context.filesDir, FILE_NAME)

    @Synchronized
    fun write(context: Context, values: Map<String, Any?>) {
        val f = file(context)
        if (!f.exists()) f.writeText(COLUMNS.joinToString(",") + "\n")
        val ts = (values["ts"] as? Long) ?: System.currentTimeMillis()
        val row = COLUMNS.map { col ->
            when (col) {
                "ts" -> ts.toString()
                "time" -> TIME.format(Instant.ofEpochMilli(ts))
                else -> clean(values[col])
            }
        }
        f.appendText(row.joinToString(",") + "\n")
    }

    fun event(context: Context, name: String, detail: String = "") =
        write(context, mapOf("event" to name, "detail" to detail))

    @Synchronized
    fun clear(context: Context) {
        file(context).delete()
    }

    private fun clean(v: Any?): String = when (v) {
        null -> ""
        is Boolean -> if (v) "1" else "0"
        else -> v.toString().replace(',', ';').replace('\n', ' ').replace('\r', ' ')
    }

    private const val KEEP_DAYS = 7L
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    /**
     * Chỉ giữ [KEEP_DAYS] ngày gần nhất để file không lớn mãi; dọn tối đa một lần mỗi ngày.
     * Nhật ký chỉ để xuất CSV phân tích trên máy tính (chọn chế độ chạy nền của PoC), app không đọc lại.
     */
    fun pruneIfDue(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val prefs = Prefs(context)
        if (nowMs - prefs.lastLogPruneAt < DAY_MS) return
        prefs.lastLogPruneAt = nowMs
        synchronized(this) {
            val f = file(context)
            if (!f.exists()) return
            f.writeText(keepRecent(f.readLines(), nowMs - KEEP_DAYS * DAY_MS).joinToString("\n", postfix = "\n"))
        }
    }

    /** Dòng tiêu đề và các dòng có `ts` từ [cutoffMs] trở đi; dòng không đọc được thời điểm thì giữ lại. */
    fun keepRecent(lines: List<String>, cutoffMs: Long): List<String> {
        val header = lines.firstOrNull() ?: return lines
        val idx = header.split(",").indexOf("ts")
        if (idx < 0) return lines
        return listOf(header) + lines.drop(1).filter { line ->
            line.isNotBlank() && (line.split(",").getOrNull(idx)?.toLongOrNull() ?: Long.MAX_VALUE) >= cutoffMs
        }
    }

    /**
     * Ghi lý do process của app bị chết kể từ lần ghi trước (Android 11+). Đây là cách đo ColorOS có dừng app không:
     * người dùng dừng (USER_REQUESTED, USER_STOPPED), thiếu bộ nhớ, hay lý do riêng của hãng (OTHER).
     * Trả về mã lý do của các lần chết mới ghi, để bên gọi biết có phải đặt lại báo thức không (NTF-UC01/BR-13).
     */
    fun recordExitReasons(context: Context): List<Int> {
        if (Build.VERSION.SDK_INT < 30) return emptyList()
        val prefs = Prefs(context)
        val am = context.getSystemService(ActivityManager::class.java)
        val infos = am.getHistoricalProcessExitReasons(context.packageName, 0, 16)
            .filter { it.timestamp > prefs.lastExitTs }
            .sortedBy { it.timestamp }
        for (info in infos) {
            write(
                context,
                mapOf(
                    "event" to "exit",
                    "ts" to info.timestamp,
                    "detail" to "reason=${reasonName(info.reason)} importance=${info.importance} desc=${info.description ?: ""}",
                ),
            )
        }
        infos.lastOrNull()?.let { prefs.lastExitTs = it.timestamp }
        return infos.map { it.reason }
    }

    private fun reasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INIT_FAILURE"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        14 -> "FREEZER"
        15 -> "PACKAGE_STATE_CHANGE"
        16 -> "PACKAGE_UPDATED"
        else -> reason.toString()
    }
}
