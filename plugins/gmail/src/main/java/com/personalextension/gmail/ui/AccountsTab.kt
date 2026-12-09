package com.personalextension.gmail.ui

import com.personalextension.core.ui.InfoRow
import com.personalextension.core.ui.SectionCard
import com.personalextension.core.ui.TabPage
import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personalextension.gmail.AccountOutcome
import com.personalextension.gmail.AlarmScheduler
import com.personalextension.gmail.ChatFilter
import com.personalextension.gmail.DeviceState
import com.personalextension.gmail.MainActivity
import com.personalextension.gmail.Notifier
import com.personalextension.gmail.NotifySchedule
import com.personalextension.gmail.Prefs
import com.personalextension.gmail.ResultText
import com.personalextension.gmail.TimeRange

/**
 * Tài khoản và mọi cài đặt: danh sách tài khoản, giờ thông báo, cách kiểm thư, quyền & thông báo,
 * xuất nhật ký đo.
 */
@Composable
fun AccountsTab(a: MainActivity) {
    a.tick.intValue
    val prefs = Prefs(a)
    val summary = prefs.lastSummary
    val rows = prefs.accounts.map { email -> Triple(email, prefs.needsReauth(email), summary?.outcomeOf(email)) }
    // Chỉ tài khoản công ty (Workspace) có tin Chat
    val hasChat = rows.any { ChatFilter.isWorkspace(it.first) }
    val error = a.authError.value
    val schedule = prefs.schedule
    val mode = prefs.mode
    val minutes = prefs.dayMinutes
    val chatOpensGmail = prefs.chatOpensGmail
    val canNotify = Notifier.canPost(a)
    val canExact = AlarmScheduler.canExact(a)
    val battery = a.ignoringBattery()
    val bucket = DeviceState.bucketName(DeviceState.capture(a).bucket)
    var opened by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    var confirmClearLog by remember { mutableStateOf(false) }

    TabPage("Tài khoản") {
        if (error != null) AuthErrorCard(error) { a.authError.value = null }

        SectionCard("Tài khoản Gmail") {
            if (rows.isEmpty()) Text("Chưa có tài khoản nào.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Mỗi tài khoản một dòng: chấm trạng thái + địa chỉ; bấm vào mới hiện chi tiết và thao tác (NTF-UC02/BR-9)
            rows.forEach { (email, reauth, outcome) ->
                Row(
                    Modifier.fillMaxWidth().clickable { opened = email }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccountDot(ResultText.accountStatus(outcome, reauth))
                    Text(email, Modifier.weight(1f).padding(start = 12.dp), fontWeight = FontWeight.Medium)
                    Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleLarge)
                }
            }
            if (rows.isNotEmpty()) StatusLegend()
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

    opened?.let { email ->
        rows.firstOrNull { it.first == email }?.let { (_, reauth, outcome) ->
            AccountDialog(
                a, email, reauth, outcome, workspace = ChatFilter.isWorkspace(email),
                onRemove = { opened = null; confirmRemove = email },
                onClose = { opened = null },
            )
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
 * Chi tiết một tài khoản (NTF-UC02/BR-9), dùng ở tab Tài khoản và Tổng quan: trạng thái Gmail, Chat bằng lời, lý do và
 * cách xử lý; cấp lại quyền; xoá khi có [onRemove] (chỉ ở tab Tài khoản). Nút Chat ghi "Cấp lại quyền Chat" khi đã cấp,
 * để thống nhất với Gmail.
 */
@Composable
fun AccountDialog(
    a: MainActivity,
    email: String,
    reauth: Boolean,
    outcome: AccountOutcome?,
    workspace: Boolean,
    onRemove: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val gmailLine = when {
        reauth -> "${ResultText.NOT_CONNECTED} · Cần cấp lại quyền"
        outcome != null -> ResultText.accountLine(outcome)
        else -> ResultText.NOT_CONNECTED
    }
    val gmailBad = reauth || outcome == null || ResultText.isProblem(outcome.code)
    // Dòng Chat chỉ có ở tài khoản công ty; chưa kiểm Chat lần nào là chưa kết nối
    val chatLine = if (workspace) outcome?.let { ResultText.chatLine(it) } ?: ResultText.NOT_CONNECTED else null
    val chatBad = outcome == null || outcome.chatCode.isEmpty() || ResultText.isProblem(outcome.chatCode)
    val notice = ResultText.accountNotice(outcome?.code, reauth) ?: ResultText.accountNotice(outcome?.chatCode, reauth = false)
    val normal = MaterialTheme.colorScheme.onSurfaceVariant
    val error = MaterialTheme.colorScheme.error

    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Đóng") } },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccountDot(ResultText.accountStatus(outcome, reauth))
                Text(email, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gmail: $gmailLine", color = if (gmailBad) error else normal)
                chatLine?.let { Text("Chat: $it", color = if (chatBad) error else normal) }
                notice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = normal) }
                OutlinedButton(onClick = { onClose(); a.authorizeAccount(email) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Cấp lại quyền Gmail")
                }
                if (chatLine != null) {
                    OutlinedButton(onClick = { onClose(); a.authorizeChat(email) }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (ResultText.chatGranted(outcome)) "Cấp lại quyền Chat" else "Cấp quyền Chat")
                    }
                }
                if (onRemove != null) {
                    TextButton(onClick = onRemove, modifier = Modifier.fillMaxWidth()) { Text("Xoá tài khoản", color = error) }
                }
            }
        },
    )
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
