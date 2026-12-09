package app.gmailassistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gmailassistant.AlarmScheduler
import app.gmailassistant.MainActivity
import app.gmailassistant.Notifier
import app.gmailassistant.Prefs
import app.gmailassistant.SigningInfo

/**
 * Hướng dẫn thiết lập từng bước ngay trong app (NTF-UC02/BR-8). Bước kiểm được thì tự đánh dấu ✓ khi quay lại app;
 * bước app không tự kiểm được (cài đặt riêng của ColorOS) chỉ có hướng dẫn và nút mở đúng trang.
 */
@Composable
fun GuideTab(a: MainActivity, go: (Tab) -> Unit) {
    a.tick.intValue
    val prefs = Prefs(a)
    val hasAccount = prefs.accounts.isNotEmpty()
    val canNotify = Notifier.canPost(a)
    val canExact = AlarmScheduler.canExact(a)
    val battery = a.ignoringBattery()
    val enabled = prefs.enabled
    val widget = a.hasWidget()
    val hasToken = prefs.hasGithubToken
    val error = a.authError.value
    val sha1 = remember { SigningInfo.sha1(a) }
    val clipboard = LocalClipboardManager.current
    val copy: (String, String) -> Unit = { label, value ->
        clipboard.setText(AnnotatedString(value))
        a.say("Đã chép $label")
    }
    val required = listOf(hasAccount, canNotify, canExact, battery, enabled)
    val done = required.count { it }

    TabPage("Hướng dẫn thiết lập") {
        Text("Làm lần lượt từ trên xuống. Bước xong có dấu ✓; app tự nhận ra khi bạn quay lại.")
        Text("Đã xong $done/${required.size} bước bắt buộc", fontWeight = FontWeight.Medium)
        LinearProgressIndicator(progress = { done.toFloat() / required.size }, modifier = Modifier.fillMaxWidth())

        Step(1, "Cấu hình Google Cloud (một lần, trên máy tính)", hasAccount) {
            Text("Để Google cho app này đọc Gmail. Vào console.cloud.google.com bằng tài khoản cá nhân:")
            Text(
                "• Tạo project, bật Gmail API\n" +
                    "• Google Auth Platform → Get started: tên app trung tính (vd Mail Notifier), Audience External\n" +
                    "• Audience → Test users → Add users: thêm mọi Gmail sẽ dùng trong app\n" +
                    "• (Tuỳ chọn) Audience → Publish app; nút bị khoá thì cứ để Testing, quyền hết hạn sau 7 ngày thì bấm Cấp lại\n" +
                    "• Clients → Create client → loại Android, dán 2 giá trị dưới",
                style = MaterialTheme.typography.bodySmall,
            )
            CopyRow("Package name", a.packageName, copy)
            CopyRow("SHA-1", sha1 ?: "không đọc được", copy)
            Text("Chi tiết từng màn: README của repo, Bước 3.", style = MaterialTheme.typography.bodySmall)
        }

        Step(2, "Thêm tài khoản Gmail", hasAccount) {
            Text(
                "Chọn tài khoản. Gặp \"Google chưa xác minh ứng dụng này\" thì bấm Nâng cao → Đi tới … → Cho phép. " +
                    "Đây là app bạn tự build nên an toàn.",
                style = MaterialTheme.typography.bodySmall,
            )
            if (error != null) AuthErrorCard(error) { a.authError.value = null }
            Button(onClick = { a.addAccount() }) { Text(if (hasAccount) "Thêm tài khoản khác" else "Thêm tài khoản") }
        }

        Step(3, "Cho phép thông báo", canNotify) {
            if (!canNotify) Button(onClick = { a.requestNotifications() }) { Text("Cho phép") }
        }

        Step(4, "Cho phép báo thức chính xác", canExact) {
            Text("Để app thức dậy đúng giờ kiểm thư.", style = MaterialTheme.typography.bodySmall)
            if (!canExact) Button(onClick = { a.requestExactAlarm() }) { Text("Mở cài đặt") }
        }

        Step(5, "Bỏ tối ưu pin", battery) {
            Text("Để Android không cắt mạng của app khi máy nằm yên.", style = MaterialTheme.typography.bodySmall)
            if (!battery) Button(onClick = { a.requestIgnoreBattery() }) { Text("Cho phép") }
        }

        Step(6, "Cho chạy nền trong cài đặt ColorOS", null) {
            Text(
                "Trong trang cài đặt app, mục pin/dùng pin: cho phép chạy nền và tự khởi động. Tên mục tuỳ bản ColorOS.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = { a.openAppSettings() }) { Text("Mở cài đặt app") }
        }

        Step(7, "Khoá app ở màn đa nhiệm", null) {
            Text(
                "Mở màn đa nhiệm, kéo thẻ Gmail Assistant xuống (hoặc bấm biểu tượng khoá), để thao tác dọn app không tắt luôn app này.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Step(8, "Bật thông báo nổi rồi gửi thử", null) {
            Text(
                "ColorOS hay tắt sẵn thông báo nổi và thông báo màn khoá cho app mới. Bật trong kênh \"Thư mới\", rồi gửi thử.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { a.sendTestNotification() }) { Text("Gửi thử") }
                OutlinedButton(onClick = { a.openNotificationSettings() }) { Text("Cài đặt thông báo") }
            }
        }

        Step(9, "Bật theo dõi", enabled) {
            if (enabled) {
                Text("App đang tự kiểm thư.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { go(Tab.OVERVIEW) }) { Text("Xem Tổng quan") }
            } else {
                Button(onClick = { a.setEnabled(true) }) { Text("Bật theo dõi") }
            }
        }

        Step(10, "Thêm tiện ích ra màn hình chính (tuỳ chọn)", widget) {
            Text("Xem nhanh trạng thái và bấm kiểm ngay từ màn hình chính.", style = MaterialTheme.typography.bodySmall)
            if (!widget) Button(onClick = { a.pinWidget() }) { Text("Thêm tiện ích") }
        }

        Step(11, "Cập nhật ngay trong app (tuỳ chọn)", hasToken) {
            Text(
                "Trên GitHub: Settings → Developer settings → Personal access tokens → Fine-grained tokens → " +
                    "Generate new token. Repository access: Only select repositories → GmailAssistant. " +
                    "Permissions → Contents: Read-only. Chép token, dán ở Thiết lập → Cập nhật app.",
                style = MaterialTheme.typography.bodySmall,
            )
            if (!hasToken) OutlinedButton(onClick = { go(Tab.SETTINGS) }) { Text("Tới Thiết lập") }
        }
    }
}

/** Một bước; [done] `null` khi app không tự kiểm được bước này. */
@Composable
private fun Step(number: Int, title: String, done: Boolean?, content: @Composable ColumnScope.() -> Unit) {
    val ok = done == true
    SectionCard(
        container = if (ok) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(28.dp).background(
                    if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                    CircleShape,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (ok) "✓" else "$number",
                    color = if (ok) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (done == null) {
                    Text("app không tự kiểm được bước này", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        content()
    }
}

@Composable
private fun CopyRow(label: String, value: String, copy: (String, String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = { copy(label, value) }) { Text("Chép") }
    }
}
