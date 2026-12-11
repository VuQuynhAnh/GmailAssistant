package com.personalextension.gmail.ui

import com.personalextension.core.ui.InfoRow
import com.personalextension.core.ui.SectionCard
import com.personalextension.core.ui.StatusDot
import com.personalextension.core.ui.TabPage
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import com.personalextension.gmail.MainActivity
import com.personalextension.gmail.Notifier
import com.personalextension.gmail.Prefs
import com.personalextension.gmail.ResultText
import com.personalextension.gmail.StatusWidget
import com.personalextension.gmail.SyncRules
import java.time.LocalDateTime
import java.time.ZoneId

/** Một việc cần xử lý trên tab Tổng quan và hành động đưa tới chỗ xử lý. */
private class Warning(val text: String, val action: () -> Unit)

/**
 * Tổng quan (trang chủ): bật/tắt, việc cần xử lý, tài khoản (danh sách, thêm, chi tiết, xoá), lần kiểm gần nhất
 * (NTF-UC02/BR-1, BR-2, BR-9). Thiết lập nằm ở tab Thiết lập; cập nhật app ở màn Cài đặt của Personal Extension (APP-UC01).
 */
@Composable
fun OverviewTab(a: MainActivity, go: (Tab) -> Unit) {
    a.tick.intValue // đọc để tab vẽ lại khi trạng thái đổi
    val prefs = Prefs(a)
    val enabled = prefs.enabled
    val accounts = prefs.accounts
    val schedule = prefs.schedule
    val summary = prefs.lastSummary
    val next = StatusWidget.nextCheckAt(prefs)
    val now = System.currentTimeMillis()
    // Trạng thái từng tài khoản theo lần kiểm gần nhất (NTF-UC02/BR-9)
    val rows = accounts.map { email -> Triple(email, prefs.needsReauth(email), summary?.outcomeOf(email)) }
    val error = a.authError.value
    var opened by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    val checking = a.checking.value
    val statusLine = if (enabled) schedule.statusText(LocalDateTime.now()) else "Bật để app tự kiểm thư"
    val modeText = modeLabel(prefs.mode) +
        " · trong giờ kiểm mỗi ${prefs.dayMinutes} phút"

    // Chỉ các thiếu sót làm app không báo được thư (BR-2). Việc của một tài khoản thì mở thẳng popup của tài khoản đó
    val warnings = mutableListOf<Warning>()
    if (accounts.isEmpty()) warnings.add(Warning("Chưa có tài khoản nào") { a.addAccount() })
    accounts.filter { prefs.needsReauth(it) }.forEach { warnings.add(Warning("$it cần cấp lại quyền") { opened = it }) }
    accounts.filter { prefs.adminBlocked(it) }.forEach { warnings.add(Warning("$it bị IT công ty chặn, đã ngừng tự kiểm") { opened = it }) }
    accounts.filter { prefs.chatBlocked(it) }.forEach { warnings.add(Warning("Chat của $it bị chặn, đã ngừng tự kiểm Chat") { opened = it }) }
    if (schedule.isEmpty) warnings.add(Warning("Chưa đặt giờ thông báo nào") { go(Tab.SETTINGS) })
    val canPost = Notifier.canPost(a)
    // Kênh bị tắt thì app không xét thư/tin của kênh đó (NTF-UC01/BR-7) nên cũng là chưa báo được
    val mailOn = Notifier.channelOn(a, Notifier.CH_MAIL)
    if (!canPost) {
        warnings.add(Warning("Chưa cho phép thông báo") { a.requestNotifications() })
    } else {
        val hasChat = accounts.any { ChatFilter.isWorkspace(it) }
        if (!mailOn) warnings.add(Warning("Thông báo Thư mới đang tắt") { a.openNotificationSettings(Notifier.CH_MAIL) })
        if (hasChat && !Notifier.channelOn(a, Notifier.CH_CHAT)) {
            warnings.add(Warning("Thông báo Tin Chat mới đang tắt") { a.openNotificationSettings(Notifier.CH_CHAT) })
        }
        // Kênh im lặng vẫn báo trên điện thoại nên chỉ cảnh báo, không tính vào chấm tổng: đồng hồ có thể không nhận
        if (Notifier.channelQuiet(a, Notifier.CH_MAIL)) {
            warnings.add(Warning("Thư mới đang im lặng, đồng hồ có thể không nhận") { a.openNotificationSettings(Notifier.CH_MAIL) })
        }
        if (hasChat && Notifier.channelQuiet(a, Notifier.CH_CHAT)) {
            warnings.add(Warning("Tin Chat mới đang im lặng, đồng hồ có thể không nhận") { a.openNotificationSettings(Notifier.CH_CHAT) })
        }
    }
    if (!AlarmScheduler.canExact(a)) warnings.add(Warning("Chưa cho phép báo thức chính xác") { a.requestExactAlarm() })
    // Không bỏ tối ưu pin thì app vẫn chạy nhưng dễ bị hệ thống dồn lần kiểm: chỉ cảnh báo, không tính vào chấm tổng
    if (!a.ignoringBattery()) warnings.add(Warning("Chưa bỏ tối ưu pin") { a.requestIgnoreBattery() })
    // Pin "Hạn chế" chặn hẳn chạy nền nên tính vào chấm tổng; tiết kiệm dữ liệu chỉ cắt mạng lúc app không ở trước
    // (dịch vụ nền vẫn có mạng) nên chỉ cảnh báo
    val restricted = a.backgroundRestricted()
    if (restricted) warnings.add(Warning("Hệ thống đang hạn chế chạy nền của app") { a.openAppSettings() })
    if (a.backgroundDataBlocked()) warnings.add(Warning("Tiết kiệm dữ liệu đang chặn dữ liệu nền") { a.openBackgroundDataSettings() })
    // Trong giờ thông báo mà lâu không có lần kiểm nào: đặt lại lịch kiểm (NTF-UC01/BR-13)
    val stale = if (enabled) SyncRules.staleMinutes(schedule, LocalDateTime.now(), ZoneId.systemDefault(), prefs.lastRunAt) else null
    stale?.let { warnings.add(Warning("Đã $it phút chưa kiểm được thư") { a.restartChecks() }) }
    // Chấm tổng cùng bảng màu với tài khoản; tắt theo dõi thì xám
    val systemProblem = schedule.isEmpty || !mailOn || !AlarmScheduler.canExact(a) || restricted || stale != null
    val dot = if (!enabled) {
        MaterialTheme.colorScheme.outline
    } else {
        statusColor(ResultText.overallStatus(rows.map { (_, reauth, o) -> ResultText.accountStatus(o, reauth) }, systemProblem))
    }

    TabPage("Gmail Assistant") {
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatusDot(dot)
                Column(Modifier.weight(1f)) {
                    Text(
                        if (enabled) "Đang theo dõi" else "Đã tắt theo dõi",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(statusLine, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (enabled) Text(modeText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = enabled, onCheckedChange = { a.setEnabled(it) })
            }
        }

        if (warnings.isNotEmpty()) {
            SectionCard("Cần xử lý", container = MaterialTheme.colorScheme.errorContainer) {
                warnings.forEach { w ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(w.text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                        TextButton(onClick = w.action) { Text("Xử lý") }
                    }
                }
            }
        }

        if (error != null) AuthErrorCard(error) { a.authError.value = null }

        SectionCard("Tài khoản") {
            if (rows.isEmpty()) Text("Chưa có tài khoản nào.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Mỗi tài khoản: chấm + địa chỉ + số thư/tin vừa báo; bấm vào mới hiện chi tiết và thao tác (NTF-UC02/BR-9)
            rows.forEach { (email, reauth, o) ->
                Row(
                    Modifier.fillMaxWidth().clickable { opened = email }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccountDot(ResultText.accountStatus(o, reauth))
                    Text(email, Modifier.weight(1f).padding(start = 12.dp), fontWeight = FontWeight.Medium)
                    ResultText.notifiedText(o)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    MoreDots()
                }
            }
            if (rows.isNotEmpty()) StatusLegend()
            Button(onClick = { a.addAccount() }, modifier = Modifier.fillMaxWidth()) { Text("Thêm tài khoản Gmail") }
        }

        SectionCard("Lần kiểm gần nhất") {
            if (summary == null) {
                Text("Chưa có lần kiểm nào", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(
                    "${formatTime(summary.ts)} · ${ResultText.ago(now, summary.ts)} · ${ResultText.triggerLabel(summary.trigger)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (enabled) InfoRow("Lần kiểm kế tiếp", formatTime(next))
            Button(onClick = { a.checkNow() }, enabled = !checking, modifier = Modifier.fillMaxWidth()) {
                Text(if (checking) "Đang kiểm…" else "Kiểm ngay")
            }
        }
    }

    opened?.let { email ->
        rows.firstOrNull { it.first == email }?.let { (_, reauth, o) ->
            AccountDialog(
                a, email, reauth, o, workspace = ChatFilter.isWorkspace(email),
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
}

/**
 * Chi tiết một tài khoản (NTF-UC02/BR-9): trạng thái Gmail, Chat bằng lời, lý do và cách xử lý; cấp lại quyền; xoá.
 * Nút Chat ghi "Cấp lại quyền Chat" khi đã cấp, để thống nhất với Gmail.
 */
@Composable
private fun AccountDialog(
    a: MainActivity,
    email: String,
    reauth: Boolean,
    outcome: AccountOutcome?,
    workspace: Boolean,
    onRemove: () -> Unit,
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
                TextButton(onClick = onRemove, modifier = Modifier.fillMaxWidth()) { Text("Xoá tài khoản", color = error) }
            }
        },
    )
}
