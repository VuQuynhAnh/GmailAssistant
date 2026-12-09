package app.gmailassistant.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.gmailassistant.MainActivity
import app.gmailassistant.Prefs
import app.gmailassistant.ResultText

/** Tài khoản theo dõi: trạng thái theo lần kiểm gần nhất, cấp lại quyền, xoá, thêm. */
@Composable
fun AccountsTab(a: MainActivity) {
    a.tick.intValue
    val prefs = Prefs(a)
    val summary = prefs.lastSummary
    val rows = prefs.accounts.map { email -> Triple(email, prefs.needsReauth(email), summary?.outcomeOf(email)) }
    val error = a.authError.value
    var confirmRemove by remember { mutableStateOf<String?>(null) }

    TabPage("Tài khoản") {
        if (error != null) AuthErrorCard(error) { a.authError.value = null }
        if (rows.isEmpty()) {
            SectionCard { Text("Chưa có tài khoản nào. Bấm nút dưới để chọn tài khoản Google có trên máy.") }
        }
        rows.forEach { (email, reauth, outcome) ->
            val line = when {
                reauth -> "Cần cấp lại quyền"
                outcome != null -> ResultText.accountLine(outcome)
                else -> "Chưa kiểm lần nào"
            }
            val bad = reauth || (outcome != null && ResultText.isProblem(outcome.code))
            SectionCard(email) {
                Text(line, color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { a.authorizeAccount(email) }) { Text("Cấp lại quyền") }
                    TextButton(onClick = { confirmRemove = email }) { Text("Xoá") }
                }
            }
        }
        Button(onClick = { a.addAccount() }, modifier = Modifier.fillMaxWidth()) { Text("Thêm tài khoản Gmail") }
        Text(
            "Mỗi lần kiểm, app hỏi lần lượt mọi tài khoản ở đây; một tài khoản lỗi không làm dừng các tài khoản khác.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
