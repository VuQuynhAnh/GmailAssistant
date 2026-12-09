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
import com.personalextension.gmail.AccountStatus
import com.personalextension.gmail.Prefs
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm dd/MM").withZone(ZoneId.systemDefault())

fun formatTime(ms: Long): String = if (ms <= 0) "—" else CLOCK.format(Instant.ofEpochMilli(ms))

/** Một lựa chọn; có [hint] thì thêm dấu ! bấm vào hiện giải thích. */
@Composable
fun Choice(label: String, selected: Boolean, hint: String? = null, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
        if (hint != null) NoticeMark("!", label, hint, MaterialTheme.colorScheme.primary)
    }
}

/** Tên cách chạy nền cho người dùng (NTF-UC02/BR-10). */
fun modeLabel(mode: String): String = if (mode == Prefs.MODE_ALARM) "Hẹn giờ từng lần" else "Chạy liên tục trong giờ"

/** Giải thích cụ thể từng cách chạy nền, hiện khi bấm dấu ! (NTF-UC02/BR-10). */
fun modeHint(mode: String): String = if (mode == Prefs.MODE_ALARM) {
    "Mỗi lần kiểm, app hẹn Android đánh thức máy sau chu kỳ đã chọn, kiểm xong lại ngủ. Không có thông báo thường trực, " +
        "ít tốn pin. Khi màn hình tắt lâu và máy nằm yên, Android giới hạn số lần đánh thức mỗi giờ nên các lần kiểm " +
        "có thể thưa hơn chu kỳ. Cần quyền Báo thức chính xác."
} else {
    "Trong giờ thông báo app chạy liên tục và tự kiểm theo chu kỳ, kể cả khi máy nằm yên, nên kiểm đều hơn. " +
        "Android bắt buộc hiện thông báo thường trực trong lúc chạy; tốn pin hơn. Hết giờ thông báo app tự dừng, " +
        "tới khung giờ sau tự chạy lại."
}

/** Màu chấm trạng thái tài khoản: xanh lá bình thường, vàng cần cấp quyền, đỏ chưa kết nối (NTF-UC02/BR-9). */
private fun statusColor(status: AccountStatus): Color = when (status) {
    AccountStatus.OK -> Color(0xFF2E7D32)
    AccountStatus.NEEDS_GRANT -> Color(0xFFF9A825)
    AccountStatus.NOT_CONNECTED -> Color(0xFFD32F2F)
}

@Composable
fun StatusDot(status: AccountStatus) {
    Box(Modifier.size(12.dp).clip(CircleShape).background(statusColor(status)))
}

/** Một dòng chú thích ba màu, dưới danh sách tài khoản. */
@Composable
fun StatusLegend() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(
            AccountStatus.OK to "Bình thường",
            AccountStatus.NEEDS_GRANT to "Cần cấp quyền",
            AccountStatus.NOT_CONNECTED to "Chưa kết nối",
        ).forEach { (status, label) ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusDot(status)
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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
        if (notice != null) NoticeMark("*", "Lưu ý", notice, MaterialTheme.colorScheme.error)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoticeMark(mark: String, title: String, text: String, color: Color) {
    // Giữ chú thích tới khi bấm ra ngoài, vì câu dài cần thời gian đọc
    val state = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberRichTooltipPositionProvider(),
        tooltip = { RichTooltip(title = { Text(title) }) { Text(text) } },
        state = state,
    ) {
        Text(
            mark,
            Modifier.clickable { scope.launch { state.show() } }.padding(horizontal = 8.dp),
            color = color,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}
