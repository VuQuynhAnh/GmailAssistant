package com.personalextension.gmail.ui

import com.personalextension.core.ui.SectionCard
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personalextension.core.ui.StatusDot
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
        if (hint != null) HelpMark(label, hint)
    }
}

/** Tên cách chạy nền cho người dùng (NTF-UC02/BR-10). */
fun modeLabel(mode: String): String = if (mode == Prefs.MODE_ALARM) "Ưu tiên tối ưu pin" else "Ưu tiên thông báo chính xác"

/** Giải thích cụ thể từng cách chạy nền, hiện khi bấm dấu ! (NTF-UC02/BR-10). */
fun modeHint(mode: String): String = if (mode == Prefs.MODE_ALARM) {
    "Mỗi lần kiểm, app hẹn Android đánh thức máy sau chu kỳ đã chọn, kiểm xong lại ngủ. Không có thông báo thường trực, " +
        "ít tốn pin. Đổi lại, khi màn hình tắt lâu và máy nằm yên, Android giới hạn số lần đánh thức mỗi giờ nên thư " +
        "có thể tới chậm hơn chu kỳ. Cần quyền Báo thức chính xác."
} else {
    "Trong giờ thông báo app chạy liên tục và tự kiểm theo chu kỳ, kể cả khi máy nằm yên, nên thư được báo đúng chu kỳ hơn. " +
        "Android bắt buộc hiện thông báo thường trực trong lúc chạy; tốn pin hơn. Hết giờ thông báo app tự dừng, " +
        "tới khung giờ sau tự chạy lại."
}

/** Màu chấm trạng thái tài khoản (cả chấm tổng của tab Tổng quan): xanh lá bình thường, vàng cần cấp quyền, đỏ chưa kết nối (NTF-UC02/BR-9). */
fun statusColor(status: AccountStatus): Color = when (status) {
    AccountStatus.OK -> Color(0xFF2E7D32)
    AccountStatus.NEEDS_GRANT -> Color(0xFFF9A825)
    AccountStatus.NOT_CONNECTED -> Color(0xFFD32F2F)
}

@Composable
fun AccountDot(status: AccountStatus) = StatusDot(statusColor(status))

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
                AccountDot(status)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HelpMark(title: String, text: String) {
    // Giữ chú thích tới khi bấm ra ngoài, vì câu dài cần thời gian đọc
    val state = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberRichTooltipPositionProvider(),
        tooltip = { RichTooltip(title = { Text(title) }) { Text(text) } },
        state = state,
    ) {
        // Icon tròn viền có dấu hỏi, vùng bấm rộng hơn icon cho dễ chạm
        val color = MaterialTheme.colorScheme.primary
        Box(Modifier.clickable { scope.launch { state.show() } }.padding(8.dp)) {
            Box(Modifier.size(18.dp).border(1.5.dp, color, CircleShape), contentAlignment = Alignment.Center) {
                // Dòng chữ mặc định cao 24sp nên dấu hỏi bị đẩy xuống dưới tâm vòng tròn: ép cao dòng bằng cỡ chữ và căn giữa
                Text(
                    "?",
                    color = color,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(
                        fontSize = 12.sp,
                        lineHeight = 12.sp,
                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                    ),
                )
            }
        }
    }
}

/** Dấu ba chấm dọc cuối dòng tài khoản: bấm dòng để xem chi tiết và thao tác. */
@Composable
fun MoreDots() {
    Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(3) { Box(Modifier.size(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant)) }
    }
}
