package app.gmailassistant.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import app.gmailassistant.AlarmScheduler
import app.gmailassistant.MainActivity
import app.gmailassistant.Notifier
import app.gmailassistant.Prefs
import app.gmailassistant.ResultText
import app.gmailassistant.StatusWidget

/** Một việc cần xử lý trên tab Tổng quan và hành động đưa tới chỗ xử lý. */
private class Warning(val text: String, val action: () -> Unit)

/**
 * Tổng quan: bật/tắt, việc cần xử lý, và chỉ lần kiểm gần nhất (NTF-UC02/BR-1, BR-2).
 * Số đo chi tiết ở tab Nhật ký.
 */
@Composable
fun OverviewTab(a: MainActivity, go: (Tab) -> Unit) {
    a.tick.intValue // đọc để tab vẽ lại khi trạng thái đổi
    val prefs = Prefs(a)
    val enabled = prefs.enabled
    val accounts = prefs.accounts
    val summary = prefs.lastSummary
    val next = StatusWidget.nextCheckAt(prefs)
    val now = System.currentTimeMillis()
    val checking = a.checking.value
    val modeText = (if (prefs.mode == Prefs.MODE_ALARM) "Báo thức chính xác" else "Dịch vụ nền ban ngày") +
        " · ban ngày mỗi ${prefs.dayMinutes} phút, ban đêm 30 phút"

    // Chỉ các thiếu sót làm app không báo được thư (BR-2)
    val warnings = mutableListOf<Warning>()
    if (accounts.isEmpty()) warnings.add(Warning("Chưa có tài khoản nào") { go(Tab.GUIDE) })
    accounts.filter { prefs.needsReauth(it) }.forEach { warnings.add(Warning("$it cần cấp lại quyền") { go(Tab.ACCOUNTS) }) }
    if (!Notifier.canPost(a)) warnings.add(Warning("Chưa cho phép thông báo") { a.requestNotifications() })
    if (!AlarmScheduler.canExact(a)) warnings.add(Warning("Chưa cho phép báo thức chính xác") { a.requestExactAlarm() })

    TabPage("Gmail Assistant") {
        SectionCard(
            container = if (enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (enabled) "Đang theo dõi" else "Đã tắt theo dõi",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(modeText, style = MaterialTheme.typography.bodySmall)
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
                if (summary.accounts.isEmpty()) Text("Không có tài khoản để kiểm")
                summary.accounts.forEach { o ->
                    Column {
                        Text(o.email, fontWeight = FontWeight.Medium)
                        Text(
                            ResultText.accountLine(o),
                            color = if (ResultText.isProblem(o.code)) MaterialTheme.colorScheme.error else Color.Unspecified,
                        )
                    }
                }
            }
            if (enabled) InfoRow("Lần kiểm kế tiếp", formatTime(next))
        }

        Button(onClick = { a.checkNow() }, enabled = !checking, modifier = Modifier.fillMaxWidth()) {
            Text(if (checking) "Đang kiểm…" else "Kiểm ngay")
        }
    }
}
