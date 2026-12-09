package com.personalextension.gmail.ui

import com.personalextension.core.ui.SectionCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RichTooltip
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm dd/MM").withZone(ZoneId.systemDefault())

fun formatTime(ms: Long): String = if (ms <= 0) "—" else CLOCK.format(Instant.ofEpochMilli(ms))

@Composable
fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}

/** Một quyền hệ thống: đã có thì hiện "Đã có", chưa thì có nút Cấp. */
@Composable
fun PermissionRow(label: String, granted: Boolean, onGrant: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        if (granted) {
            Text("Đã có", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
        } else {
            FilledTonalButton(onClick = onGrant) { Text("Cấp") }
        }
    }
}

/** Lý do thêm tài khoản thất bại kèm cách xử lý (NTF-UC02/BR-3). */
@Composable
fun AuthErrorCard(message: String, onDismiss: () -> Unit) =
    SectionCard("Chưa thêm được tài khoản", container = MaterialTheme.colorScheme.errorContainer) {
        Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
        TextButton(onClick = onDismiss) { Text("Đóng") }
    }

/** Địa chỉ tài khoản; có [notice] thì thêm dấu * đỏ, bấm vào hiện chú thích lý do và cách xử lý. */
@Composable
fun AccountName(email: String, notice: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(email, fontWeight = FontWeight.Medium)
        if (notice != null) NoticeMark(notice)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoticeMark(text: String) {
    // Giữ chú thích tới khi bấm ra ngoài, vì câu dài cần thời gian đọc
    val state = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberRichTooltipPositionProvider(),
        tooltip = { RichTooltip(title = { Text("Lưu ý") }) { Text(text) } },
        state = state,
    ) {
        Text(
            "*",
            Modifier.clickable { scope.launch { state.show() } }.padding(horizontal = 8.dp),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}
