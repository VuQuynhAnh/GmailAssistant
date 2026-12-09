package app.gmailassistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.gmailassistant.AlarmScheduler
import app.gmailassistant.DeviceState
import app.gmailassistant.MainActivity
import app.gmailassistant.Notifier
import app.gmailassistant.Prefs
import app.gmailassistant.SigningInfo
import app.gmailassistant.UpdateUi
import app.gmailassistant.UpdateVersion
import app.gmailassistant.Updater

/** Thiết lập: lịch kiểm, quyền hệ thống, thông báo, cập nhật app, thông tin app. */
@Composable
fun SettingsTab(a: MainActivity) {
    a.tick.intValue
    val prefs = Prefs(a)
    val mode = prefs.mode
    val minutes = prefs.dayMinutes
    val canNotify = Notifier.canPost(a)
    val canExact = AlarmScheduler.canExact(a)
    val battery = a.ignoringBattery()
    val bucket = DeviceState.bucketName(DeviceState.capture(a).bucket)
    val hasToken = prefs.hasGithubToken
    val version = Updater.installedVersionName(a)
    val sha1 = remember { SigningInfo.sha1(a) }
    val update = a.update.value
    var tokenInput by remember { mutableStateOf("") }

    TabPage("Thiết lập") {
        SectionCard("Lịch kiểm") {
            Text("Cách chạy nền", style = MaterialTheme.typography.labelLarge)
            Choice("A · Báo thức chính xác", mode == Prefs.MODE_ALARM) { a.setMode(Prefs.MODE_ALARM) }
            Choice("B · Dịch vụ nền ban ngày (06:30–22:00)", mode == Prefs.MODE_DAY_SERVICE) { a.setMode(Prefs.MODE_DAY_SERVICE) }
            Text("Chu kỳ ban ngày (ban đêm 22:00–06:30 luôn 30 phút)", style = MaterialTheme.typography.labelLarge)
            Row {
                Choice("1 phút", minutes == 1) { a.setDayMinutes(1) }
                Choice("2 phút", minutes == 2) { a.setDayMinutes(2) }
            }
        }

        SectionCard("Quyền hệ thống") {
            PermissionRow("Thông báo", canNotify) { a.requestNotifications() }
            PermissionRow("Báo thức chính xác", canExact) { a.requestExactAlarm() }
            PermissionRow("Bỏ tối ưu pin", battery) { a.requestIgnoreBattery() }
            InfoRow("Nhóm chờ (standby bucket)", bucket)
            OutlinedButton(onClick = { a.openAppSettings() }, modifier = Modifier.fillMaxWidth()) {
                Text("Mở cài đặt app (chạy nền, tự khởi động)")
            }
        }

        SectionCard("Thông báo") {
            Text(
                "ColorOS có thể tắt sẵn thông báo nổi và thông báo trên màn khoá cho app mới cài. " +
                    "Bật trong cài đặt kênh \"Thư mới\" rồi gửi thử.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { a.sendTestNotification() }) { Text("Gửi thông báo thử") }
                OutlinedButton(onClick = { a.openNotificationSettings() }) { Text("Cài đặt thông báo") }
            }
        }

        SectionCard("Cập nhật app") {
            InfoRow("Phiên bản đang cài", version)
            if (hasToken) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Đã lưu token GitHub", Modifier.weight(1f))
                    TextButton(onClick = { a.clearGithubToken() }) { Text("Xoá token") }
                }
            } else {
                Text(
                    "Dán token GitHub chỉ đọc (cách tạo: tab Hướng dẫn, bước Cập nhật ngay trong app).",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Token GitHub") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = {
                    a.saveGithubToken(tokenInput)
                    tokenInput = ""
                }, enabled = tokenInput.isNotBlank()) { Text("Lưu token") }
            }
            UpdateBlock(a, update, hasToken)
        }

        SectionCard("Thông tin") {
            InfoRow("Gói (package)", a.packageName)
            Text("SHA-1 khoá ký", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(sha1 ?: "không đọc được", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Các bước của nút cập nhật (APP-UC01). */
@Composable
private fun UpdateBlock(a: MainActivity, update: UpdateUi, hasToken: Boolean) {
    when (update) {
        UpdateUi.Idle -> Button(onClick = { a.checkUpdate() }, enabled = hasToken) { Text("Kiểm tra bản mới") }
        UpdateUi.Checking -> Text("Đang hỏi GitHub…")
        is UpdateUi.UpToDate -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Đang dùng bản mới nhất (${update.tag})", Modifier.weight(1f))
            TextButton(onClick = { a.checkUpdate() }) { Text("Kiểm lại") }
        }
        is UpdateUi.Available -> {
            val r = update.release
            Text("Có bản mới: ${r.title.ifBlank { r.tag }}", style = MaterialTheme.typography.titleSmall)
            if (r.notes.isNotBlank()) Text(UpdateVersion.shortNotes(r.notes), style = MaterialTheme.typography.bodySmall)
            Button(onClick = { a.installUpdate(r) }, modifier = Modifier.fillMaxWidth()) { Text("Cập nhật") }
        }
        is UpdateUi.Downloading -> {
            Text("Đang tải bản mới… ${update.percent}%")
            LinearProgressIndicator(progress = { update.percent / 100f }, modifier = Modifier.fillMaxWidth())
        }
        UpdateUi.Installing -> Text("Đang cài. Hệ thống có thể hỏi xác nhận; cài xong app tự đóng, mở lại là bản mới.")
        is UpdateUi.Error -> {
            Text(update.message, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { a.checkUpdate() }) { Text("Thử lại") }
        }
    }
}
