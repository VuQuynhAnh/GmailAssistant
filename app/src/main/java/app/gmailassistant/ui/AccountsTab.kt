package app.gmailassistant.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.gmailassistant.AlarmScheduler
import app.gmailassistant.DeviceState
import app.gmailassistant.MainActivity
import app.gmailassistant.Notifier
import app.gmailassistant.NotifySchedule
import app.gmailassistant.Prefs
import app.gmailassistant.ResultText
import app.gmailassistant.TimeRange
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Tài khoản và mọi cài đặt: danh sách tài khoản, giờ thông báo theo thứ, cách kiểm thư, quyền & thông báo,
 * token cập nhật app, xuất nhật ký đo.
 */
@Composable
fun AccountsTab(a: MainActivity) {
    a.tick.intValue
    val prefs = Prefs(a)
    val summary = prefs.lastSummary
    val rows = prefs.accounts.map { email -> Triple(email, prefs.needsReauth(email), summary?.outcomeOf(email)) }
    val notices = rows.map { (_, reauth, outcome) -> ResultText.accountNotice(outcome?.code, reauth) }
    val error = a.authError.value
    val schedule = prefs.schedule
    val mode = prefs.mode
    val minutes = prefs.dayMinutes
    val canNotify = Notifier.canPost(a)
    val canExact = AlarmScheduler.canExact(a)
    val battery = a.ignoringBattery()
    val bucket = DeviceState.bucketName(DeviceState.capture(a).bucket)
    val hasToken = prefs.hasGithubToken
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    var confirmClearLog by remember { mutableStateOf(false) }
    var tokenInput by remember { mutableStateOf("") }

    TabPage("Tài khoản") {
        if (error != null) AuthErrorCard(error) { a.authError.value = null }

        SectionCard("Tài khoản Gmail") {
            if (rows.isEmpty()) Text("Chưa có tài khoản nào.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            rows.forEachIndexed { i, (email, reauth, outcome) ->
                if (i > 0) HorizontalDivider()
                val line = when {
                    reauth -> "Cần cấp lại quyền"
                    outcome != null -> ResultText.accountLine(outcome)
                    else -> "Chưa kiểm lần nào"
                }
                val bad = reauth || (outcome != null && ResultText.isProblem(outcome.code))
                AccountName(email, notices[i])
                Text(line, color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { a.authorizeAccount(email) }) { Text("Cấp lại quyền") }
                    TextButton(onClick = { confirmRemove = email }) { Text("Xoá") }
                }
            }
            Button(onClick = { a.addAccount() }, modifier = Modifier.fillMaxWidth()) { Text("Thêm tài khoản Gmail") }
        }

        ScheduleCard(a, schedule)

        SectionCard("Cách kiểm thư") {
            Text("Chu kỳ trong giờ thông báo", style = MaterialTheme.typography.labelLarge)
            Row {
                Choice("1 phút", minutes == 1) { a.setDayMinutes(1) }
                Choice("2 phút", minutes == 2) { a.setDayMinutes(2) }
            }
            Text("Cách chạy nền", style = MaterialTheme.typography.labelLarge)
            Choice("A · Báo thức chính xác", mode == Prefs.MODE_ALARM) { a.setMode(Prefs.MODE_ALARM) }
            Choice("B · Dịch vụ nền trong giờ thông báo", mode == Prefs.MODE_DAY_SERVICE) { a.setMode(Prefs.MODE_DAY_SERVICE) }
        }

        SectionCard("Quyền và thông báo") {
            PermissionRow("Thông báo", canNotify) { a.requestNotifications() }
            PermissionRow("Báo thức chính xác", canExact) { a.requestExactAlarm() }
            PermissionRow("Bỏ tối ưu pin", battery) { a.requestIgnoreBattery() }
            InfoRow("Nhóm chờ của Android", bucket)
            OutlinedButton(onClick = { a.openAppSettings() }, modifier = Modifier.fillMaxWidth()) {
                Text("Cài đặt app (chạy nền, tự khởi động)")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { a.sendTestNotification() }) { Text("Gửi thử") }
                OutlinedButton(onClick = { a.openNotificationSettings() }) { Text("Cài đặt thông báo") }
            }
        }

        SectionCard("Cập nhật app") {
            if (hasToken) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Đã lưu token GitHub", Modifier.weight(1f))
                    TextButton(onClick = { a.clearGithubToken() }) { Text("Xoá token") }
                }
                Text("Nút cập nhật nằm ở tab Tổng quan.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("Dán token GitHub chỉ đọc (cách tạo: tab Hướng dẫn).", style = MaterialTheme.typography.bodySmall)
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

    confirmRemove?.let { email ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            confirmButton = {
                TextButton(onClick = {
                    a.removeAccount(email)
                    confirmRemove = null
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("Huỷ") } },
            title = { Text("Ngừng theo dõi?") },
            text = {
                Text("App thôi kiểm $email. Quyền đọc thư đã cấp vẫn còn trong tài khoản Google; muốn thu hồi thì vào myaccount.google.com → Bảo mật.")
            },
        )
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
 * Giờ thông báo theo từng thứ (NTF-UC01/BR-1): chọn thứ, sửa các khung giờ của thứ đó, chép sang ngày khác.
 * Mỗi thay đổi lưu ngay; ngoài các khung giờ app không kiểm và không báo.
 */
@Composable
private fun ScheduleCard(a: MainActivity, schedule: NotifySchedule) {
    var day by remember { mutableStateOf(LocalDate.now().dayOfWeek) }
    val ranges = schedule.ranges(day)
    val label = NotifySchedule.dayLabel(day)

    // Chọn giờ bằng hộp chọn giờ của hệ thống, kiểu 24 giờ
    fun pick(minute: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(a, { _, h, m -> onPicked(h * 60 + m) }, (minute % 1440) / 60, minute % 60, true).show()
    }

    fun save(newRanges: List<TimeRange>) = a.setSchedule(schedule.withDay(day, newRanges))

    SectionCard("Giờ thông báo") {
        Text(schedule.describe(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DayOfWeek.values().forEach { d ->
                val selected = d == day
                val off = schedule.ranges(d).isEmpty()
                Box(
                    Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                        .clickable { day = d },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        NotifySchedule.dayLabel(d),
                        style = MaterialTheme.typography.labelLarge,
                        color = when {
                            selected -> MaterialTheme.colorScheme.onPrimary
                            off -> MaterialTheme.colorScheme.outline
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }

        if (ranges.isEmpty()) Text("$label: nghỉ, không kiểm và không báo", color = MaterialTheme.colorScheme.onSurfaceVariant)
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

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                // Khung mới cách khung cuối một giờ; khung chạm nhau sẽ bị gộp làm một
                val start = (ranges.lastOrNull()?.end ?: (6 * 60)) + 60
                if (start >= 1440) {
                    a.say("$label không còn chỗ cho khung mới, sửa giờ của khung cuối")
                } else {
                    save(ranges + TimeRange(start, minOf(start + 60, 1440)))
                }
            }) { Text("+ Thêm khung giờ") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                val weekdays = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
                a.setSchedule(schedule.copyDay(day, weekdays))
            }) { Text("Chép $label sang T2–T6") }
            TextButton(onClick = { a.setSchedule(schedule.copyDay(day, DayOfWeek.values().toList())) }) {
                Text("Chép sang mọi ngày")
            }
        }
        Text(
            "Ngoài giờ thông báo app không kiểm và không báo; vào giờ, app kiểm ngay và báo gộp thư chưa đọc một lần.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
