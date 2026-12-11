package com.personalextension.gmail.ui

import com.personalextension.core.ui.InfoRow
import com.personalextension.core.ui.SectionCard
import com.personalextension.core.ui.TabPage
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.personalextension.gmail.AlarmScheduler
import com.personalextension.gmail.ChatFilter
import com.personalextension.gmail.DeviceState
import com.personalextension.gmail.MainActivity
import com.personalextension.gmail.Notifier
import com.personalextension.gmail.NotifySchedule
import com.personalextension.gmail.Prefs
import com.personalextension.gmail.TimeRange

/**
 * Thiết lập: giờ thông báo, cách kiểm thư, quyền & thông báo, xuất nhật ký đo (NTF-UC02/BR-9). Danh sách và thao tác
 * tài khoản nằm ở tab Tổng quan.
 */
@Composable
fun SettingsTab(a: MainActivity) {
    a.tick.intValue
    val prefs = Prefs(a)
    // Chỉ tài khoản công ty (Workspace) có tin Chat
    val hasChat = prefs.accounts.any { ChatFilter.isWorkspace(it) }
    val schedule = prefs.schedule
    val mode = prefs.mode
    val minutes = prefs.dayMinutes
    val chatOpensGmail = prefs.chatOpensGmail
    val canNotify = Notifier.canPost(a)
    val canExact = AlarmScheduler.canExact(a)
    val battery = a.ignoringBattery()
    val bucket = DeviceState.bucketName(DeviceState.capture(a).bucket)
    var confirmClearLog by remember { mutableStateOf(false) }

    TabPage("Thiết lập") {
        ScheduleCard(a, schedule)

        SectionCard("Cách kiểm thư") {
            Text("Chu kỳ trong giờ thông báo", style = MaterialTheme.typography.labelLarge)
            Row {
                Choice("1 phút", minutes == 1) { a.setDayMinutes(1) }
                Choice("2 phút", minutes == 2) { a.setDayMinutes(2) }
            }
            Text("Cách chạy nền", style = MaterialTheme.typography.labelLarge)
            for (m in listOf(Prefs.MODE_ALARM, Prefs.MODE_DAY_SERVICE)) {
                Choice(modeLabel(m), mode == m, modeHint(m)) { a.setMode(m) }
            }
        }

        SectionCard("Quyền và thông báo") {
            PermissionRow("Thông báo", canNotify) { a.requestNotifications() }
            PermissionRow("Báo thức chính xác", canExact) { a.requestExactAlarm() }
            PermissionRow("Bỏ tối ưu pin", battery) { a.requestIgnoreBattery() }
            InfoRow("Nhóm chờ của Android", bucket)
            if (hasChat) {
                Text("Bấm thông báo Chat thì mở", style = MaterialTheme.typography.labelLarge)
                Row {
                    Choice("Gmail", chatOpensGmail) { a.setChatOpensGmail(true) }
                    Choice("Google Chat", !chatOpensGmail) { a.setChatOpensGmail(false) }
                }
            }
            OutlinedButton(onClick = { a.openAppSettings() }, modifier = Modifier.fillMaxWidth()) {
                Text("Cài đặt app (chạy nền, tự khởi động)")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { a.sendTestNotification() }) { Text("Gửi thử") }
                OutlinedButton(onClick = { a.openNotificationSettings() }) { Text("Cài đặt thông báo") }
            }
            OutlinedButton(onClick = { a.sendWatchTest() }, modifier = Modifier.fillMaxWidth()) { Text("Thử cho đồng hồ") }
        }

        SectionCard("Nhật ký đo") {
            Text(
                "App ghi số lần kiểm và lỗi (không ghi thư) để đo khả năng chạy nền; tự xoá bản ghi quá 7 ngày.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { a.exportLog() }) { Text("Xuất CSV") }
                TextButton(onClick = { confirmClearLog = true }) { Text("Xoá nhật ký") }
            }
        }
    }

    if (confirmClearLog) {
        AlertDialog(
            onDismissRequest = { confirmClearLog = false },
            confirmButton = {
                TextButton(onClick = {
                    a.clearLog()
                    confirmClearLog = false
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { confirmClearLog = false }) { Text("Huỷ") } },
            title = { Text("Xoá nhật ký đo?") },
            text = { Text("Mọi số đo đã ghi sẽ mất. Muốn giữ thì Xuất CSV trước.") },
        )
    }
}

/**
 * Giờ thông báo (NTF-UC01/BR-1): các khung giờ dùng chung cho mọi ngày. Mỗi thay đổi lưu ngay;
 * ngoài các khung giờ app không kiểm và không báo.
 */
@Composable
private fun ScheduleCard(a: MainActivity, schedule: NotifySchedule) {
    val ranges = schedule.ranges

    // Chọn giờ bằng hộp chọn giờ của hệ thống, kiểu 24 giờ
    fun pick(minute: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(a, { _, h, m -> onPicked(h * 60 + m) }, (minute % 1440) / 60, minute % 60, true).show()
    }

    fun save(newRanges: List<TimeRange>) = a.setSchedule(NotifySchedule(newRanges))

    SectionCard("Giờ thông báo") {
        Text("Áp dụng cho mọi ngày trong tuần.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (ranges.isEmpty()) Text("Chưa có khung giờ nào: app không tự kiểm thư", color = MaterialTheme.colorScheme.error)
        ranges.forEachIndexed { i, r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    pick(r.start) { s ->
                        // Kéo giờ kết thúc theo khi giờ bắt đầu vượt qua nó
                        val e = if (r.end > s) r.end else minOf(s + 60, 1440)
                        save(ranges.toMutableList().also { it[i] = TimeRange(s, e) })
                    }
                }) { Text(TimeRange.hm(r.start), style = MaterialTheme.typography.titleMedium) }
                Text("–")
                TextButton(onClick = {
                    pick(r.end) { picked ->
                        val e = if (picked == 0) 1440 else picked // 00:00 ở giờ kết thúc nghĩa là hết ngày
                        if (e <= r.start) {
                            a.say("Giờ kết thúc phải sau giờ bắt đầu")
                        } else {
                            save(ranges.toMutableList().also { it[i] = TimeRange(r.start, e) })
                        }
                    }
                }) { Text(TimeRange.hm(r.end), style = MaterialTheme.typography.titleMedium) }
                Box(Modifier.weight(1f))
                TextButton(onClick = { save(ranges.filterIndexed { j, _ -> j != i }) }) { Text("Xoá") }
            }
        }
        OutlinedButton(onClick = {
            // Khung mới cách khung cuối một giờ; khung chạm nhau sẽ bị gộp làm một
            val start = (ranges.lastOrNull()?.end ?: (6 * 60)) + 60
            if (start >= 1440) {
                a.say("Không còn chỗ cho khung mới, sửa giờ của khung cuối")
            } else {
                save(ranges + TimeRange(start, minOf(start + 60, 1440)))
            }
        }) { Text("+ Thêm khung giờ") }
        Text(
            "Ngoài giờ thông báo app không kiểm và không báo; vào giờ, app kiểm ngay và báo gộp thư chưa đọc một lần.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
