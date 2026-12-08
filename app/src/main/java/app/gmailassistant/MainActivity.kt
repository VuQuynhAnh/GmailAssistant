package app.gmailassistant

import android.Manifest
import android.accounts.AccountManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Một màn hình của PoC: bật/tắt, chọn chế độ đo, tài khoản, trạng thái quyền, số đo, xuất nhật ký. */
class MainActivity : ComponentActivity() {
    private val status = mutableStateOf("")
    private val tick = mutableStateOf(0)
    private var pendingEmail: String? = null

    private val chooseAccount = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val email = r.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (r.resultCode == RESULT_OK && email != null) authorizeAccount(email) else status.value = "Chưa chọn tài khoản"
    }

    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val email = pendingEmail ?: return@registerForActivityResult
        val data = r.data
        if (r.resultCode != RESULT_OK || data == null) {
            status.value = "Chưa cấp quyền đọc thư cho $email"
            return@registerForActivityResult
        }
        try {
            val token = Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data).accessToken
            if (token != null) finishAdd(email, token) else status.value = "Google không trả quyền cho $email"
        } catch (e: Exception) {
            status.value = "Lỗi cấp quyền: ${e.javaClass.simpleName}"
        }
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    private val exportCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { out -> RunLog.file(this).inputStream().use { it.copyTo(out) } }
            status.value = "Đã xuất nhật ký"
        } catch (e: Exception) {
            status.value = "Không xuất được: ${e.javaClass.simpleName}"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { Screen() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        tick.value++
    }

    // ---------- Hành động ----------

    private fun setEnabled(on: Boolean) {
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
        refresh()
    }

    private fun setMode(mode: String) {
        Prefs(this).mode = mode
        RunLog.event(this, "mode", mode)
        restartSchedule()
        refresh()
    }

    /** Áp chế độ đang chọn ngay; app đang mở trên màn hình nên được phép bật dịch vụ nền. */
    private fun restartSchedule() {
        val prefs = Prefs(this)
        if (!prefs.enabled) return
        if (prefs.mode == Prefs.MODE_DAY_SERVICE && CheckWindow.isDay(LocalTime.now())) {
            DayService.start(this)
        } else {
            DayService.stop(this)
            AlarmScheduler.scheduleIn(this, 5_000, "enabled")
        }
    }

    private fun checkNow() {
        status.value = "Đang kiểm…"
        lifecycleScope.launch {
            CheckRunner.run(this@MainActivity, "manual")
            status.value = "Đã kiểm xong"
            refresh()
        }
    }

    private fun authorizeAccount(email: String) {
        pendingEmail = email
        status.value = "Đang xin quyền đọc thư cho $email…"
        lifecycleScope.launch {
            try {
                val result = GoogleAuth.authorize(this@MainActivity, email)
                val pi = result.pendingIntent
                val token = result.accessToken
                when {
                    result.hasResolution() && pi != null -> consent.launch(IntentSenderRequest.Builder(pi).build())
                    token != null -> finishAdd(email, token)
                    else -> status.value = "Google không trả quyền cho $email"
                }
            } catch (e: Exception) {
                // Thường gặp: chưa tạo OAuth client Android đúng package + SHA-1 trong Google Cloud
                status.value = "Lỗi xin quyền: ${e.javaClass.simpleName} ${e.message ?: ""}"
            }
        }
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
                status.value = "Đã thêm $email"
            } catch (e: GmailApi.HttpError) {
                status.value = "Gmail API lỗi HTTP ${e.code} (đã bật Gmail API trong Google Cloud chưa?)"
            } catch (e: Exception) {
                status.value = "Lỗi: ${e.javaClass.simpleName}"
            }
            refresh()
        }
    }

    private fun openSettings(action: String) {
        try {
            startActivity(Intent(action, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            status.value = "Máy không mở được trang cài đặt này"
        }
    }

    // ---------- Giao diện ----------

    @Composable
    private fun Screen() {
        val t = tick.value
        LaunchedEffect(Unit) {
            while (true) {
                delay(5_000)
                tick.value++
            }
        }
        val prefs = Prefs(this)
        val rows = remember(t) { RunLog.rows(this) }
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Gmail Assistant · PoC đo chạy nền", style = MaterialTheme.typography.titleLarge)
            if (status.value.isNotEmpty()) Text(status.value, color = MaterialTheme.colorScheme.primary)
            Monitoring(prefs)
            Accounts(prefs)
            Permissions()
            Measurements(prefs, rows)
        }
    }

    @Composable
    private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                content()
            }
        }
    }

    @Composable
    private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = onClick)
            Text(label)
        }
    }

    @Composable
    private fun Monitoring(prefs: Prefs) = Section("Theo dõi") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Bật theo dõi", Modifier.weight(1f))
            Switch(checked = prefs.enabled, onCheckedChange = { setEnabled(it) })
        }
        Text("Chế độ đo")
        Choice("A · Báo thức chính xác", prefs.mode == Prefs.MODE_ALARM) { setMode(Prefs.MODE_ALARM) }
        Choice("B · Dịch vụ nền ban ngày (06:30–22:00)", prefs.mode == Prefs.MODE_DAY_SERVICE) { setMode(Prefs.MODE_DAY_SERVICE) }
        Text("Chu kỳ mục tiêu ban ngày (ban đêm 22:00–06:30 là 30 phút)")
        Row {
            Choice("1 phút", prefs.dayMinutes == 1) { prefs.dayMinutes = 1; refresh() }
            Choice("2 phút", prefs.dayMinutes == 2) { prefs.dayMinutes = 2; refresh() }
        }
        Button(onClick = { checkNow() }) { Text("Kiểm ngay") }
    }

    @Composable
    private fun Accounts(prefs: Prefs) = Section("Tài khoản") {
        prefs.accounts.forEach { email ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(email)
                    if (prefs.needsReauth(email)) Text("Cần đăng nhập lại", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = { authorizeAccount(email) }) { Text("Cấp lại") }
                TextButton(onClick = { prefs.removeAccount(email); refresh() }) { Text("Xoá") }
            }
        }
        Button(onClick = {
            chooseAccount.launch(
                AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null),
            )
        }) { Text("Thêm tài khoản Gmail") }
    }

    @Composable
    private fun Permissions() = Section("Quyền hệ thống") {
        val ignoringBattery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        PermissionRow("Thông báo", Notifier.canPost(this@MainActivity)) {
            if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        PermissionRow("Báo thức chính xác", AlarmScheduler.canExact(this@MainActivity)) {
            if (Build.VERSION.SDK_INT >= 31) openSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
        }
        PermissionRow("Bỏ tối ưu pin", ignoringBattery) {
            openSettings(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
        }
        Text("Nhóm chờ (standby bucket): ${DeviceState.bucketName(DeviceState.capture(this@MainActivity).bucket)}")
        OutlinedButton(onClick = { openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) }) {
            Text("Mở cài đặt app (chạy nền, tự khởi động của ColorOS)")
        }
    }

    @Composable
    private fun PermissionRow(label: String, granted: Boolean, onGrant: () -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$label: ${if (granted) "đã có" else "CHƯA CÓ"}", Modifier.weight(1f))
            if (!granted) TextButton(onClick = onGrant) { Text("Cấp") }
        }
    }

    @Composable
    private fun Measurements(prefs: Prefs, rows: List<Map<String, String>>) = Section("Số đo") {
        Text("Lần kiểm cuối: ${formatTime(prefs.lastRunAt)}")
        Text("Báo thức kế tiếp: ${formatTime(prefs.nextAlarmAt)}")
        Text("Dịch vụ ban ngày: ${if (DayService.running) "đang chạy" else "không chạy"}")

        val runs = rows.filter { it["event"] == "run" }
        val counts = rows.groupingBy { it["event"] ?: "" }.eachCount()
        Text("Lần kiểm: ${runs.size} · process chết: ${counts["exit"] ?: 0} · chuỗi đứt: ${counts["chain_broken"] ?: 0}")
        Text("Bị từ chối dịch vụ nền: ${counts["fgs_denied"] ?: 0} · báo thức không chính xác: ${counts["inexact_alarm"] ?: 0}")

        val traffic = Stats.trafficBytes(runs.mapNotNull { r ->
            val ts = r["ts"]?.toLongOrNull() ?: return@mapNotNull null
            val rx = r["rx"]?.toLongOrNull() ?: return@mapNotNull null
            val tx = r["tx"]?.toLongOrNull() ?: return@mapNotNull null
            ts to rx + tx
        })
        Text("Dữ liệu của app từ đầu nhật ký: ${"%.1f".format(traffic / 1_048_576.0)} MB")

        Text("Khoảng cách giữa hai lần kiểm (giây) · khung/màn hình/Doze", style = MaterialTheme.typography.titleSmall)
        val stats = Stats.gaps(RunLog.runPoints(rows))
        if (stats.isEmpty()) Text("Chưa đủ dữ liệu")
        stats.forEach { s ->
            Text("${s.group}: ${s.count} lần · trung vị ${s.medianSec} · p90 ${s.p90Sec} · lớn nhất ${s.maxSec}")
        }

        val exits = rows.filter { it["event"] == "exit" }.takeLast(5)
        if (exits.isNotEmpty()) {
            Text("Lý do process chết gần nhất", style = MaterialTheme.typography.titleSmall)
            exits.forEach { Text("${it["time"]}: ${it["detail"]}") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { exportCsv.launch("gmailassistant-runlog.csv") }) { Text("Xuất CSV") }
            OutlinedButton(onClick = { RunLog.clear(this@MainActivity); refresh() }) { Text("Xoá nhật ký") }
        }
    }

    private fun formatTime(ms: Long): String =
        if (ms <= 0) "—" else DateTimeFormatter.ofPattern("HH:mm:ss dd/MM").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms))
}
