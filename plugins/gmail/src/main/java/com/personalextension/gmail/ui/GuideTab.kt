package com.personalextension.gmail.ui

import com.personalextension.core.ui.SectionCard
import com.personalextension.core.ui.TabPage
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personalextension.gmail.AlarmScheduler
import com.personalextension.gmail.MainActivity
import com.personalextension.gmail.Notifier
import com.personalextension.gmail.Prefs

/**
 * Hướng dẫn thiết lập ngắn ngay trong app (NTF-UC02/BR-8): chỉ các bước quan trọng, có nút mở thẳng trang cần làm.
 * Bước kiểm được thì tự đánh dấu ✓ khi quay lại app. Package và SHA-1 cho Google Cloud xem README của repo.
 */
@Composable
fun GuideTab(a: MainActivity, go: (Tab) -> Unit) {
    a.tick.intValue
    val prefs = Prefs(a)
    val hasAccount = prefs.accounts.isNotEmpty()
    val canNotify = Notifier.canPost(a)
    val canExact = AlarmScheduler.canExact(a)
    val battery = a.ignoringBattery()
    val permissions = canNotify && canExact && battery
    val enabled = prefs.enabled
    val widget = a.hasWidget()
    val error = a.authError.value
    val uri = LocalUriHandler.current
    val required = listOf(hasAccount, permissions, enabled)
    val done = required.count { it }

    TabPage("Hướng dẫn") {
        Text("Đã xong $done/${required.size} bước bắt buộc", fontWeight = FontWeight.Medium)
        LinearProgressIndicator(progress = { done.toFloat() / required.size }, modifier = Modifier.fillMaxWidth())

        Step(1, "Cho Google cấp quyền đọc Gmail (một lần, nên làm trên máy tính)", hasAccount) {
            Text(
                "Dùng tài khoản Google cá nhân, làm theo thứ tự các nút dưới. Giá trị package và SHA-1 ở README của repo.",
                style = MaterialTheme.typography.bodySmall,
            )
            LinkButton("1. Bật Gmail API") { uri.openUri("https://console.cloud.google.com/apis/library/gmail.googleapis.com") }
            LinkButton("2. Tạo màn đồng ý (Get started, chọn External)") { uri.openUri("https://console.cloud.google.com/auth/overview") }
            LinkButton("3. Thêm các Gmail vào Test users") { uri.openUri("https://console.cloud.google.com/auth/audience") }
            LinkButton("4. Tạo client Android (package + SHA-1)") { uri.openUri("https://console.cloud.google.com/auth/clients/create") }
            Text("Có tài khoản công ty muốn nhận tin Google Chat thì làm thêm:", style = MaterialTheme.typography.bodySmall)
            LinkButton("5. Bật Google Chat API") { uri.openUri("https://console.cloud.google.com/apis/library/chat.googleapis.com") }
            LinkButton("6. Cấu hình Chat app (tên, ảnh, bỏ tính năng tương tác)") {
                uri.openUri("https://console.cloud.google.com/apis/api/chat.googleapis.com/hangouts-chat")
            }
        }

        Step(2, "Thêm tài khoản Gmail", hasAccount) {
            Text(
                "Gặp \"Google chưa xác minh ứng dụng này\" thì bấm Tiếp tục. Ở chế độ Testing, 7 ngày phải bấm Cấp lại quyền một lần. " +
                    "Tài khoản công ty muốn nhận tin Chat: ở tab Tổng quan bấm vào tài khoản rồi Cấp quyền Chat.",
                style = MaterialTheme.typography.bodySmall,
            )
            if (error != null) AuthErrorCard(error) { a.authError.value = null }
            Button(onClick = { a.addAccount() }) { Text(if (hasAccount) "Thêm tài khoản khác" else "Thêm tài khoản") }
        }

        Step(3, "Cấp quyền cho app", permissions) {
            PermissionRow("Thông báo", canNotify) { a.requestNotifications() }
            PermissionRow("Báo thức chính xác", canExact) { a.requestExactAlarm() }
            PermissionRow("Bỏ tối ưu pin", battery) { a.requestIgnoreBattery() }
        }

        Step(4, "Giữ app chạy nền trên ColorOS", null) {
            Text(
                "Trong cài đặt app → Dùng pin: cho chạy nền và tự khởi động. Rồi ở màn đa nhiệm, khoá thẻ Personal Extension. " +
                    "Lỡ vuốt app khỏi đa nhiệm thì app tự chạy lại sau vài giây; nhưng nếu máy coi đó là Buộc dừng thì " +
                    "app chỉ chạy lại khi bạn mở nó, nên khoá thẻ là chắc nhất.",
                style = MaterialTheme.typography.bodySmall,
            )
            // ColorOS tự đoán giờ ngủ rồi cắt mạng, đóng băng app nền: thư buổi sớm bị trễ tới khi mở khoá máy
            Text(
                "Cài đặt → Pin → Cài đặt khác: tắt \"Tối ưu hoá chế độ chờ khi ngủ\" (tên có thể khác chút tuỳ bản ColorOS), " +
                    "để máy không cắt mạng của app lúc nó đoán bạn đang ngủ.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { a.openAppSettings() }) { Text("Mở cài đặt app") }
                OutlinedButton(onClick = { a.openAutoStartSettings() }) { Text("Tự khởi động") }
            }
        }

        Step(5, "Bật thông báo nổi rồi gửi thử", null) {
            Text("Trong kênh \"Thư mới\" và \"Tin Chat mới\", bật thông báo nổi và màn khoá.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { a.sendTestNotification() }) { Text("Gửi thử") }
                OutlinedButton(onClick = { a.openNotificationSettings() }) { Text("Cài đặt thông báo") }
            }
            // App đồng hồ (Huawei Health, Mi Fitness, Wear OS…) giữ danh sách app theo mã gói và thường bỏ qua thông báo
            // im lặng, nên cài đặt cũ của Gmail Assistant bản riêng không còn tác dụng
            Text(
                "Đồng hồ: trong app đồng hồ, bật Personal Extension trong danh sách nhận thông báo rồi tắt hẳn app đồng hồ " +
                    "và mở lại. Kênh \"Thư mới\", \"Tin Chat mới\" phải có âm thanh hoặc rung. Nhiều đồng hồ (vd Huawei) " +
                    "chỉ nhận khi điện thoại khoá màn hình: bấm Thử cho đồng hồ, về màn hình chính rồi khoá máy (đừng vuốt app khỏi đa nhiệm).",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = { a.sendWatchTest() }) { Text("Thử cho đồng hồ") }
        }

        Step(6, "Bật theo dõi", enabled) {
            if (enabled) {
                TextButton(onClick = { go(Tab.OVERVIEW) }) { Text("Xem Tổng quan") }
            } else {
                Button(onClick = { a.setEnabled(true) }) { Text("Bật theo dõi") }
            }
            Text("Giờ thông báo (mặc định 06:30–22:00) chỉnh ở tab Thiết lập.", style = MaterialTheme.typography.bodySmall)
        }

        Step(7, "Tiện ích màn hình chính (tuỳ chọn)", widget) {
            if (!widget) OutlinedButton(onClick = { a.pinWidget() }) { Text("Thêm tiện ích") }
        }

    }
}

@Composable
private fun LinkButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }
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
            Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall) }
        }
        content()
    }
}
