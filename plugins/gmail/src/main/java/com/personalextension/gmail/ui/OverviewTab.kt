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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import com.personalextension.gmail.AlarmScheduler
import com.personalextension.gmail.ChatFilter
import com.personalextension.gmail.MainActivity
import com.personalextension.gmail.Notifier
import com.personalextension.gmail.Prefs
import com.personalextension.gmail.ResultText
import com.personalextension.gmail.StatusWidget
import java.time.LocalDateTime

/** Một việc cần xử lý trên tab Tổng quan và hành động đưa tới chỗ xử lý. */
private class Warning(val text: String, val action: () -> Unit)

/**
 * Tổng quan: bật/tắt, giờ thông báo, việc cần xử lý, lần kiểm gần nhất (NTF-UC02/BR-1, BR-2).
 * Cập nhật app nằm ở màn Cài đặt của Personal Extension (APP-UC01).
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
    // Trạng thái từng tài khoản theo lần kiểm gần nhất, cùng cách tính với tab Tài khoản (NTF-UC02/BR-9)
    val rows = accounts.map { email -> Triple(email, prefs.needsReauth(email), summary?.outcomeOf(email)) }
    var opened by remember { mutableStateOf<String?>(null) }
    val checking = a.checking.value
    val statusLine = if (enabled) schedule.statusText(LocalDateTime.now()) else "Bật để app tự kiểm thư"
    val modeText = modeLabel(prefs.mode) +
        " · trong giờ kiểm mỗi ${prefs.dayMinutes} phút"

    // Chỉ các thiếu sót làm app không báo được thư (BR-2)
    val warnings = mutableListOf<Warning>()
    if (accounts.isEmpty()) warnings.add(Warning("Chưa có tài khoản nào") { go(Tab.GUIDE) })
    accounts.filter { prefs.needsReauth(it) }.forEach { warnings.add(Warning("$it cần cấp lại quyền") { go(Tab.ACCOUNTS) }) }
    accounts.filter { prefs.adminBlocked(it) }.forEach { warnings.add(Warning("$it bị IT công ty chặn, đã ngừng tự kiểm") { go(Tab.ACCOUNTS) }) }
    accounts.filter { prefs.chatBlocked(it) }.forEach { warnings.add(Warning("Chat của $it bị chặn, đã ngừng tự kiểm Chat") { go(Tab.ACCOUNTS) }) }
    if (schedule.isEmpty) warnings.add(Warning("Chưa đặt giờ thông báo nào") { go(Tab.ACCOUNTS) })
    if (!Notifier.canPost(a)) warnings.add(Warning("Chưa cho phép thông báo") { a.requestNotifications() })
    if (!AlarmScheduler.canExact(a)) warnings.add(Warning("Chưa cho phép báo thức chính xác") { a.requestExactAlarm() })
    // Chấm tổng cùng bảng màu với tài khoản; tắt theo dõi thì xám
    val systemProblem = schedule.isEmpty || !Notifier.canPost(a) || !AlarmScheduler.canExact(a)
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

        SectionCard("Lần kiểm gần nhất") {
            if (summary == null) {
                Text("Chưa có lần kiểm nào", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(
                    "${formatTime(summary.ts)} · ${ResultText.ago(now, summary.ts)} · ${ResultText.triggerLabel(summary.trigger)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Mỗi tài khoản: chấm + địa chỉ + số thư/tin vừa báo; bấm vào hiện chi tiết như ở tab Tài khoản
            rows.forEach { (email, reauth, o) ->
                Row(
                    Modifier.fillMaxWidth().clickable { opened = email }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccountDot(ResultText.accountStatus(o, reauth))
                    Text(email, Modifier.weight(1f).padding(start = 12.dp), fontWeight = FontWeight.Medium)
                    ResultText.notifiedText(o)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("›", Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.titleLarge)
                }
            }
            if (enabled) InfoRow("Lần kiểm kế tiếp", formatTime(next))
            Button(onClick = { a.checkNow() }, enabled = !checking, modifier = Modifier.fillMaxWidth()) {
                Text(if (checking) "Đang kiểm…" else "Kiểm ngay")
            }
        }
    }

    opened?.let { email ->
        rows.firstOrNull { it.first == email }?.let { (_, reauth, o) ->
            AccountDialog(a, email, reauth, o, ChatFilter.isWorkspace(email), onRemove = null, onClose = { opened = null })
        }
    }
}
