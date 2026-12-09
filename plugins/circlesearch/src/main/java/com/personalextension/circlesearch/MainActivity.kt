package com.personalextension.circlesearch

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.personalextension.core.ui.AppTheme
import com.personalextension.core.ui.InfoRow
import com.personalextension.core.ui.SectionCard
import com.personalextension.core.ui.StatusDot
import com.personalextension.core.ui.TabPage
import kotlin.math.roundToInt

/** Màn tiện ích Khoanh tìm: bật và cài vùng kích hoạt (CTS-UC02), thử ngay, xem Lens/Gemini có sẵn không. */
class MainActivity : ComponentActivity() {

    /** Tăng mỗi lần quay lại màn để đọc lại quyền và trạng thái (người dùng vừa cấp quyền ở Cài đặt) */
    internal val tick = mutableIntStateOf(0)

    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { tick.intValue++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                Surface(Modifier.safeDrawingPadding(), color = MaterialTheme.colorScheme.background) { CircleScreen(this) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Vừa cấp quyền nổi mà vùng đang bật: hiện vùng ngay
        val s = CircleSettings(this)
        if (s.zoneEnabled && Settings.canDrawOverlays(this) && !TriggerZoneService.running) TriggerZoneService.start(this)
        tick.intValue++
    }

    internal fun canOverlay() = Settings.canDrawOverlays(this)

    internal fun canNotify() = Build.VERSION.SDK_INT < 33 ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** CTS-UC02/BR-1: bật mà thiếu quyền nổi thì dẫn tới trang cấp quyền, chưa bật vùng */
    internal fun setZoneEnabled(on: Boolean) {
        val s = CircleSettings(this)
        if (on && !canOverlay()) {
            Toast.makeText(this, "Cho phép \"Hiển thị trên ứng dụng khác\" rồi quay lại bật", Toast.LENGTH_LONG).show()
            openOverlaySettings()
            return
        }
        s.zoneEnabled = on
        if (on) TriggerZoneService.start(this) else TriggerZoneService.stop(this)
        tick.intValue++
    }

    internal fun saveZone(config: ZoneConfig) {
        CircleSettings(this).zone = config
        TriggerZoneService.refresh()
    }

    /** CTS-UC02/BR-2: kéo thả vùng trên màn hình thật */
    internal fun editZone() {
        startActivity(Intent(this, EditZoneActivity::class.java))
    }

    internal fun openOverlaySettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    internal fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    internal fun requestNotify() {
        if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    internal fun tryNow() {
        startActivity(Intent(this, ConsentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Android 13+: hệ thống hỏi thêm ô "Khoanh tìm" vào Cài đặt nhanh; máy cũ hơn thì thêm bằng tay */
    internal fun addTile() {
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(this, "Kéo bảng Cài đặt nhanh xuống → nút sửa → kéo ô Khoanh tìm vào", Toast.LENGTH_LONG).show()
            return
        }
        val sbm = getSystemService(StatusBarManager::class.java) ?: return
        sbm.requestAddTileService(
            ComponentName(this, CaptureTileService::class.java),
            getString(R.string.circle_app_name),
            Icon.createWithResource(this, R.drawable.circle_ic_notify),
            mainExecutor,
        ) { }
    }
}

@Composable
private fun CircleScreen(a: MainActivity) {
    // Đọc tick để vẽ lại khi quay về màn; mọi giá trị từ hệ thống tính ở đây, trước các khối nội dung
    a.tick.intValue
    val settings = CircleSettings(a)
    val enabled = settings.zoneEnabled
    val overlay = a.canOverlay()
    val notify = a.canNotify()
    val running = TriggerZoneService.running
    val lens = ShareTargets.unavailableReason(a, ShareTargets.GOOGLE, "app Google")
    val gemini = ShareTargets.unavailableReason(a, ShareTargets.GEMINI, "Gemini")
    // Đọc lại mỗi lần quay về màn: vừa lưu ở màn đặt vùng
    var zone by remember(a.tick.intValue) { mutableStateOf(settings.zone) }
    // Toạ độ nhập tay tính trên màn hình thật (dp, gốc ở góc trên trái)
    val (screenW, screenH) = ScreenInfo.realSize(a) ?: (a.resources.displayMetrics.widthPixels to a.resources.displayMetrics.heightPixels)
    val density = a.resources.displayMetrics.density
    var fromRight by remember(a.tick.intValue) { mutableStateOf(settings.zone.centerX > ZoneConfig.SCALE / 2) }
    val ok = Color(0xFF2E7D32)
    val off = MaterialTheme.colorScheme.outline

    TabPage("Khoanh tìm") {
        Text(
            "Giữ vùng kích hoạt vài giây (hoặc bấm ô Khoanh tìm trong Cài đặt nhanh) → bấm Bắt đầu trên hộp thoại của Android → khoanh thứ cần tìm → chọn Google Lens hoặc Gemini.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionCard("Vùng kích hoạt") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Bật vùng kích hoạt")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusDot(if (enabled && running) ok else off)
                        Text(
                            when {
                                enabled && running -> "Đang sẵn sàng"
                                enabled && !overlay -> "Thiếu quyền hiển thị trên ứng dụng khác"
                                enabled -> "Đang bật, chưa chạy: mở lại màn này"
                                else -> "Đang tắt"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Switch(checked = enabled, onCheckedChange = { a.setZoneEnabled(it) })
            }
            if (!overlay) {
                Button(onClick = { a.openOverlaySettings() }) { Text("Cho phép hiển thị trên ứng dụng khác") }
            }
            if (!notify) {
                Text("Thông báo \"Khoanh tìm đang sẵn sàng\" bị ẩn khi chưa cho phép thông báo; vùng vẫn chạy.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { a.requestNotify() }) { Text("Cho phép thông báo") }
            }
        }

        SectionCard("Hình, vị trí và cách giữ") {
            Button(onClick = { a.editZone() }, Modifier.fillMaxWidth()) { Text("Đặt vùng trên màn hình") }
            Text(
                "Kéo vùng tới chỗ muốn đặt, kéo nút tròn ở góc để đổi cỡ; có nút Xoay và đặt nhanh Quanh camera.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("Hình")
            for (pair in ZoneShape.values().toList().chunked(2)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (shape in pair) {
                        RadioButton(selected = zone.shape == shape, onClick = { zone = zone.copy(shape = shape).clamped(); a.saveZone(zone) })
                        Text(shape.label, Modifier.weight(1f))
                    }
                }
            }
            if (zone.shape != ZoneShape.CIRCLE) {
                OutlinedButton(onClick = { zone = zone.rotated(); a.saveZone(zone) }) {
                    Text(if (zone.widthDp > zone.heightDp) "Xoay thành dọc" else "Xoay thành ngang")
                }
            }

            // Vị trí bằng số: cách mép trái hoặc phải, cách mép trên (CTS-UC02/BR-2)
            val gap = ZoneGeometry.offsets(zone, screenW, screenH, density)
            Text("Vị trí (dp)")
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = !fromRight, onClick = { fromRight = false })
                Text("Tính từ mép trái", Modifier.weight(1f))
                RadioButton(selected = fromRight, onClick = { fromRight = true })
                Text("Tính từ mép phải", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DpField(if (fromRight) "Cách mép phải" else "Cách mép trái", if (fromRight) gap.rightDp else gap.leftDp, Modifier.weight(1f)) {
                    zone = ZoneGeometry.moveTo(zone, fromRight, it, gap.topDp, screenW, screenH, density)
                    a.saveZone(zone)
                }
                DpField("Cách mép trên", gap.topDp, Modifier.weight(1f)) {
                    zone = ZoneGeometry.moveTo(zone, fromRight, if (fromRight) gap.rightDp else gap.leftDp, it, screenW, screenH, density)
                    a.saveZone(zone)
                }
            }
            Text(
                "Màn hình ${(screenW / density).roundToInt()} × ${(screenH / density).roundToInt()} dp, gốc toạ độ ở góc trên trái. " +
                    "Vùng: trái ${gap.leftDp}, phải ${gap.rightDp}, trên ${gap.topDp}, dưới ${gap.bottomDp} dp.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { zone = zone.copy(centerX = 0); fromRight = false; a.saveZone(zone) }) { Text("Sát mép trái") }
                OutlinedButton(onClick = { zone = zone.copy(centerX = ZoneConfig.SCALE); fromRight = true; a.saveZone(zone) }) { Text("Sát mép phải") }
            }
            LabeledSlider("Chiều rộng", "${zone.widthDp} dp", zone.widthDp, ZoneConfig.MIN_SIZE_DP, ZoneConfig.MAX_WIDTH_DP, 0,
                { zone = zone.copy(widthDp = it).clamped() }, { a.saveZone(zone) })
            if (zone.shape == ZoneShape.CIRCLE) {
                Text("Hình tròn: chiều cao bằng chiều rộng.", style = MaterialTheme.typography.bodySmall)
            } else {
                LabeledSlider("Chiều cao", "${zone.heightDp} dp", zone.heightDp, ZoneConfig.MIN_SIZE_DP, ZoneConfig.MAX_HEIGHT_DP, 0,
                    { zone = zone.copy(heightDp = it) }, { a.saveZone(zone) })
            }
            LabeledSlider("Độ hiện", "${zone.alphaPercent}%", zone.alphaPercent, 0, ZoneConfig.MAX_ALPHA, 19,
                { zone = zone.copy(alphaPercent = it) }, { a.saveZone(zone) })
            LabeledSlider("Giữ trong", "${zone.holdSeconds} giây", zone.holdSeconds, ZoneConfig.MIN_HOLD, ZoneConfig.MAX_HOLD, 3,
                { zone = zone.copy(holdSeconds = it) }, { a.saveZone(zone) })
            Text(
                "Chạm vào vùng (cả góc ngoài hình tròn, bầu dục) không tới app bên dưới, nên để vùng ở chỗ ít dùng. " +
                    "Vùng chồng lên thanh trạng thái (vd quanh camera) có thể không nhận chạm, trừ khi app đang mở toàn màn hình.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard("Thử và lối tắt") {
            Button(onClick = { a.tryNow() }, Modifier.fillMaxWidth()) { Text("Thử khoanh tìm ngay") }
            OutlinedButton(onClick = { a.addTile() }, Modifier.fillMaxWidth()) { Text("Thêm ô Khoanh tìm vào Cài đặt nhanh") }
        }

        SectionCard("Nơi tìm") {
            InfoRow("Google Lens", lens ?: "Sẵn sàng", if (lens == null) ok else MaterialTheme.colorScheme.error)
            InfoRow("Gemini", gemini ?: "Sẵn sàng", if (gemini == null) ok else MaterialTheme.colorScheme.error)
            Text("Luôn có thêm Chia sẻ… để gửi ảnh cho app khác.", style = MaterialTheme.typography.bodySmall)
        }

        SectionCard("Lưu ý trên ColorOS") {
            Text(
                "Nếu vùng tự biến mất: cho Personal Extension chạy nền và tự khởi động. Nếu giữ đủ thời gian mà không hiện hộp thoại chụp: bật \"Hiện cửa sổ bật lên khi chạy nền\" trong quyền của app.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = { a.openAppSettings() }) { Text("Mở cài đặt app") }
        }
    }
}

/**
 * Ô nhập số dp. Chỉ nhận chữ số; số hợp lệ thì gọi [onValue] ngay. Giá trị thật (sau khi kẹp trong màn hình) đổi
 * thì ô hiện lại giá trị đó.
 */
@Composable
private fun DpField(label: String, value: Int, modifier: Modifier, onValue: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            val digits = input.filter { it.isDigit() }.take(4)
            text = digits
            digits.toIntOrNull()?.let(onValue)
        },
        label = { Text(label) },
        suffix = { Text("dp") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

/** Thanh trượt số nguyên: [onChange] khi kéo (vẽ lại ngay), [onDone] khi thả tay (lưu và áp lên vùng) */
@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Int,
    min: Int,
    max: Int,
    steps: Int,
    onChange: (Int) -> Unit,
    onDone: () -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.bodyMedium)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = min.toFloat()..max.toFloat(),
            steps = steps,
            onValueChangeFinished = onDone,
        )
    }
}
