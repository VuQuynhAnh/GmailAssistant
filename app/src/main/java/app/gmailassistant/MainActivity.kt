package app.gmailassistant

import android.Manifest
import android.accounts.AccountManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import app.gmailassistant.ui.AppScreen
import app.gmailassistant.ui.AppTheme
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.IOException
import java.time.LocalDateTime

/** Trạng thái nút cập nhật ở tab Tổng quan (APP-UC01). */
sealed class UpdateUi {
    data object Idle : UpdateUi()
    data object Checking : UpdateUi()
    /** `tag` rỗng: GitHub chưa có bản phát hành nào, với người dùng cũng là "chưa có bản mới". */
    data class UpToDate(val tag: String) : UpdateUi()
    data class Available(val release: Updater.Release) : UpdateUi()
    data class Downloading(val percent: Int) : UpdateUi()
    data object Installing : UpdateUi()
    data class Error(val message: String) : UpdateUi()
}

/**
 * Màn hình duy nhất của app, chia tab (giao diện ở gói `ui`). Activity giữ trạng thái màn hình và mọi hành động;
 * các tab chỉ đọc trạng thái và gọi hành động.
 */
class MainActivity : ComponentActivity() {
    /** Tăng để vẽ lại phần đọc từ Prefs/hệ thống (quyền, lần kiểm…) sau mỗi hành động và mỗi 5 giây. */
    internal val tick = mutableIntStateOf(0)
    internal val authError = mutableStateOf<String?>(null)
    internal val checking = mutableStateOf(false)
    internal val update = mutableStateOf<UpdateUi>(UpdateUi.Idle)
    internal val snackbar = SnackbarHostState()

    /** Tài khoản đang chờ màn đồng ý của Google; giữ qua lúc Activity bị tạo lại khi ColorOS dọn bộ nhớ. */
    private var pendingEmail: String? = null

    /** Màn đồng ý đang chờ là quyền đọc Chat (không phải Gmail). */
    private var pendingChat = false

    private val chooseAccount = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val email = r.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (r.resultCode == RESULT_OK && email != null) authorizeAccount(email) else say("Chưa chọn tài khoản")
    }

    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val email = pendingEmail ?: return@registerForActivityResult
        pendingEmail = null
        // Đọc data cả khi resultCode không OK: mã lỗi thật của Google (vd 10 = sai cấu hình) nằm trong đó (NTF-UC02/BR-3)
        val data = r.data
        if (data == null) {
            authFailed(email, null)
            return@registerForActivityResult
        }
        try {
            val token = Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data).accessToken
            when {
                token == null -> authFailed(email, null)
                pendingChat -> chatGranted(email)
                else -> finishAdd(email, token)
            }
        } catch (e: ApiException) {
            authFailed(email, e.statusCode)
        } catch (e: Exception) {
            authError.value = "$email: lỗi ${e.javaClass.simpleName}"
        }
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    private val exportCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { out -> RunLog.file(this).inputStream().use { it.copyTo(out) } }
            say("Đã xuất nhật ký")
        } catch (e: Exception) {
            say("Không xuất được: ${e.javaClass.simpleName}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingEmail = savedInstanceState?.getString(KEY_PENDING_EMAIL)
        pendingChat = savedInstanceState?.getBoolean(KEY_PENDING_CHAT) ?: false
        Prefs(this).forgetGithubToken()
        enableEdgeToEdge()
        setContent { AppTheme { AppScreen(this) } }
        lifecycleScope.launch {
            Updater.installMessage.collect { m ->
                if (m != null) {
                    Updater.installMessage.value = null
                    update.value = UpdateUi.Idle
                    say(m)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PENDING_EMAIL, pendingEmail)
        outState.putBoolean(KEY_PENDING_CHAT, pendingChat)
    }

    override fun onResume() {
        super.onResume()
        refresh()
        autoCheckUpdate()
    }

    internal fun refresh() {
        tick.intValue++
    }

    internal fun say(message: String) {
        lifecycleScope.launch { snackbar.showSnackbar(message) }
    }

    // ---------- Theo dõi ----------

    internal fun setEnabled(on: Boolean) {
        Prefs(this).enabled = on
        RunLog.event(this, if (on) "enabled" else "disabled")
        if (on) {
            WatchdogWorker.enqueue(this)
            restartSchedule()
        } else {
            AlarmScheduler.cancel(this)
            DayService.stop(this)
            WatchdogWorker.cancel(this)
        }
        StatusWidget.update(this)
        refresh()
    }

    internal fun setMode(mode: String) {
        Prefs(this).mode = mode
        RunLog.event(this, "mode", mode)
        restartSchedule()
        refresh()
    }

    internal fun setChatOpensGmail(v: Boolean) {
        Prefs(this).chatOpensGmail = v
        refresh()
    }

    internal fun setDayMinutes(minutes: Int) {
        Prefs(this).dayMinutes = minutes
        refresh()
    }

    /** Lưu giờ thông báo và áp ngay: báo thức đang chờ được đặt lại theo lịch mới (NTF-UC01/BR-1). */
    internal fun setSchedule(schedule: NotifySchedule) {
        Prefs(this).schedule = schedule
        RunLog.event(this, "schedule")
        restartSchedule()
        StatusWidget.update(this)
        refresh()
    }

    /** Áp chế độ đang chọn ngay; app đang mở trên màn hình nên được phép bật dịch vụ nền. */
    private fun restartSchedule() {
        val prefs = Prefs(this)
        if (!prefs.enabled) return
        if (prefs.mode == Prefs.MODE_DAY_SERVICE && prefs.schedule.isActive(LocalDateTime.now())) {
            DayService.start(this)
        } else {
            DayService.stop(this)
            AlarmScheduler.scheduleIn(this, 5_000, "enabled")
        }
    }

    internal fun checkNow() {
        if (checking.value) return
        checking.value = true
        lifecycleScope.launch {
            CheckRunner.run(this@MainActivity, "manual")
            checking.value = false
            refresh()
        }
    }

    // ---------- Tài khoản ----------

    internal fun addAccount() {
        authError.value = null
        chooseAccount.launch(AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null))
    }

    internal fun authorizeAccount(email: String) = authorize(email, chat = false)

    /** Xin quyền đọc Google Chat cho tài khoản Workspace (NTF-UC01/BR-4); quyền Gmail không đổi. */
    internal fun authorizeChat(email: String) = authorize(email, chat = true)

    private fun authorize(email: String, chat: Boolean) {
        authError.value = null
        pendingEmail = email
        pendingChat = chat
        lifecycleScope.launch {
            try {
                val result = GoogleAuth.authorize(this@MainActivity, email, if (chat) GoogleAuth.CHAT else GoogleAuth.GMAIL)
                val pi = result.pendingIntent
                val token = result.accessToken
                when {
                    result.hasResolution() && pi != null -> consent.launch(IntentSenderRequest.Builder(pi).build())
                    token == null -> authFailed(email, null)
                    chat -> chatGranted(email)
                    else -> finishAdd(email, token)
                }
            } catch (e: ApiException) {
                authFailed(email, e.statusCode)
            } catch (e: Exception) {
                authError.value = "$email: lỗi ${e.javaClass.simpleName} ${e.message ?: ""}"
            }
        }
    }

    /** Lý do kèm cách xử lý; nhật ký chỉ ghi mã, không ghi địa chỉ email. */
    private fun authFailed(email: String, statusCode: Int?) {
        pendingEmail = null
        authError.value = "$email: ${AuthError.message(statusCode, email)}"
        RunLog.event(this, "auth_error", "code=${statusCode ?: "none"}")
        refresh()
    }

    /** Đã cấp quyền Chat: hết bị chặn (nếu có) và kiểm ngay để lấy mốc, từ lần sau báo tin mới. */
    private fun chatGranted(email: String) {
        pendingEmail = null
        val prefs = Prefs(this)
        if (prefs.chatBlocked(email)) {
            prefs.setChatBlocked(email, false)
            Notifier.cancelAdminBlocked(this, email, chat = true)
        }
        say("Đã cấp quyền đọc Chat cho $email")
        checkNow()
    }

    private fun finishAdd(email: String, token: String) {
        lifecycleScope.launch {
            try {
                val profile = withContext(Dispatchers.IO) { GmailApi(OkHttpClient()).profile(token) }
                val prefs = Prefs(this@MainActivity)
                prefs.addAccount(email)
                prefs.setNeedsReauth(email, false)
                // Lấy mốc ngay khi thêm: thư có trước lúc thêm tài khoản không được báo (NTF-UC01/BR-8)
                if (prefs.historyId(email) == null) prefs.setHistoryId(email, profile.historyId)
                // Cấp lại quyền và đọc được Gmail: hết bị IT chặn, tự kiểm lại như thường (NTF-UC01/BR-10)
                if (prefs.adminBlocked(email)) {
                    prefs.setAdminBlocked(email, false)
                    Notifier.cancelAdminBlocked(this@MainActivity, email)
                }
                authError.value = null
                say("Đã thêm $email")
                StatusWidget.update(this@MainActivity)
            } catch (e: GmailApi.HttpError) {
                if (ResultText.httpResult(e.code, e.reason) == ResultText.ADMIN_BLOCKED) {
                    // Người dùng chủ động thử lại mà vẫn bị chặn: báo lại; tài khoản đã theo dõi thì vẫn ngừng tự kiểm
                    val prefs = Prefs(this@MainActivity)
                    if (email in prefs.accounts) prefs.setAdminBlocked(email, true)
                    Notifier.adminBlocked(this@MainActivity, email)
                    authError.value = "$email: IT công ty đã chặn app đọc Gmail của tài khoản này, chỉ IT mở lại được."
                } else {
                    authError.value = "$email: Gmail API lỗi HTTP ${e.code}. " +
                        if (e.code == 403) "Gmail API chưa bật trong Google Cloud (README Bước 3)." else "Thử lại sau."
                }
            } catch (e: Exception) {
                authError.value = "$email: lỗi ${e.javaClass.simpleName}"
            }
            refresh()
        }
    }

    internal fun removeAccount(email: String) {
        Prefs(this).removeAccount(email)
        StatusWidget.update(this)
        say("Đã xoá $email")
        refresh()
    }

    // ---------- Quyền và cài đặt hệ thống ----------

    internal fun ignoringBattery(): Boolean =
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    internal fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else openNotificationSettings()
    }

    internal fun requestExactAlarm() {
        if (Build.VERSION.SDK_INT >= 31) openSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
    }

    internal fun requestIgnoreBattery() = openSettings(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)

    internal fun openAppSettings() = openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)

    internal fun openNotificationSettings() {
        try {
            startActivity(Notifier.channelSettingsIntent(this))
        } catch (e: Exception) {
            openAppSettings()
        }
    }

    internal fun sendTestNotification() {
        if (!Notifier.canPost(this)) {
            requestNotifications()
            return
        }
        Notifier.test(this)
        say("Đã gửi thông báo thử: kéo thanh thông báo xuống để xem")
    }

    private fun openSettings(action: String) {
        try {
            startActivity(Intent(action, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            say("Máy không mở được trang cài đặt này")
        }
    }

    // ---------- Tiện ích màn hình chính ----------

    internal fun hasWidget(): Boolean =
        AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, StatusWidget::class.java)).isNotEmpty()

    /** Nhờ launcher đặt tiện ích; launcher không hỗ trợ thì hướng dẫn thêm bằng tay. */
    internal fun pinWidget() {
        val manager = AppWidgetManager.getInstance(this)
        val pinned = manager.isRequestPinAppWidgetSupported &&
            manager.requestPinAppWidget(ComponentName(this, StatusWidget::class.java), null, null)
        if (!pinned) say("Máy không cho thêm tự động: giữ tay lên chỗ trống ở màn hình chính → Tiện ích → Gmail Assistant")
    }

    // ---------- Nhật ký ----------

    internal fun exportLog() = exportCsv.launch("gmailassistant-runlog.csv")

    internal fun clearLog() {
        RunLog.clear(this)
        refresh()
    }

    // ---------- Cập nhật app (APP-UC01) ----------

    /** Mở app thì tự hỏi bản mới, tối đa 6 giờ một lần (APP-UC01/BR-2). */
    private fun autoCheckUpdate() {
        val prefs = Prefs(this)
        val u = update.value
        // Đang hỏi, đang tải/cài, hoặc đã thấy bản mới thì không hỏi lại
        if (u == UpdateUi.Checking || u is UpdateUi.Downloading || u == UpdateUi.Installing || u is UpdateUi.Available) return
        if (System.currentTimeMillis() - prefs.lastUpdateCheckAt < 6 * 60 * 60 * 1000L) return
        checkUpdate()
    }

    internal fun checkUpdate() {
        update.value = UpdateUi.Checking
        Prefs(this).lastUpdateCheckAt = System.currentTimeMillis()
        lifecycleScope.launch {
            update.value = try {
                val release = withContext(Dispatchers.IO) { Updater.latest() }
                if (UpdateVersion.isNewer(release.tag, Updater.installedVersionCode(this@MainActivity))) {
                    UpdateUi.Available(release)
                } else {
                    UpdateUi.UpToDate(release.tag)
                }
            } catch (e: Updater.GithubError) {
                // Chưa có bản phát hành công khai không phải lỗi của người dùng: báo như không có bản mới
                if (e.code == 404) UpdateUi.UpToDate("") else UpdateUi.Error(UpdateVersion.errorMessage(e.code))
            } catch (e: IOException) {
                UpdateUi.Error("Không kết nối được GitHub. Kiểm mạng rồi thử lại.")
            } catch (e: Exception) {
                UpdateUi.Error("Bản phát hành mới nhất không dùng được (${e.message ?: e.javaClass.simpleName})")
            }
        }
    }

    internal fun installUpdate(release: Updater.Release) {
        // Android bắt người dùng cho phép app cài ứng dụng một lần, trong cài đặt
        if (!packageManager.canRequestPackageInstalls()) {
            say("Bật \"Cho phép cài ứng dụng\" cho Gmail Assistant rồi quay lại bấm Cập nhật")
            openSettings(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            return
        }
        update.value = UpdateUi.Downloading(0)
        lifecycleScope.launch {
            try {
                val apk = withContext(Dispatchers.IO) {
                    Updater.download(this@MainActivity, release) { p -> update.value = UpdateUi.Downloading(p) }
                }
                RunLog.event(this@MainActivity, "update_start", "from=${Updater.installedVersionCode(this@MainActivity)} to=${release.tag}")
                withContext(Dispatchers.IO) { Updater.install(this@MainActivity, apk) }
                update.value = UpdateUi.Installing
            } catch (e: Updater.GithubError) {
                update.value = UpdateUi.Error(UpdateVersion.errorMessage(e.code))
            } catch (e: Exception) {
                update.value = UpdateUi.Error("Không tải hoặc cài được: ${e.javaClass.simpleName}")
            }
        }
    }

    private companion object {
        const val KEY_PENDING_EMAIL = "pending_email"
        const val KEY_PENDING_CHAT = "pending_chat"
    }
}
