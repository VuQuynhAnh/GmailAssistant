package com.personalextension.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personalextension.app.MainActivity
import com.personalextension.app.PluginRegistry
import com.personalextension.app.R
import com.personalextension.app.UpdateUi
import com.personalextension.app.update.Updater
import com.personalextension.core.Plugin
import com.personalextension.core.ui.InfoRow
import com.personalextension.core.ui.SectionCard
import com.personalextension.core.ui.TabPage

private enum class PexTab(val label: String, @DrawableRes val icon: Int) {
    PLUGINS("Tiện ích", R.drawable.ic_tab_apps),
    SETTINGS("Cài đặt", R.drawable.ic_tab_settings),
}

@Composable
fun PexScreen(a: MainActivity) {
    var tab by rememberSaveable { mutableStateOf(PexTab.PLUGINS) }
    Scaffold(
        snackbarHost = { SnackbarHost(a.snackbar) },
        bottomBar = {
            NavigationBar {
                PexTab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(painterResource(t.icon), contentDescription = null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (tab) {
                PexTab.PLUGINS -> PluginsTab(a)
                PexTab.SETTINGS -> SettingsTab(a)
            }
        }
    }
}

/** Danh sách tiện ích: bấm thẻ để mở, công tắc để bật/tắt (PLG-UC01). */
@Composable
private fun PluginsTab(a: MainActivity) {
    a.tick.intValue // đọc để vẽ lại khi trạng thái đổi
    var confirmOff by remember { mutableStateOf<Plugin?>(null) }
    TabPage("Personal Extension") {
        Text("A Personal Android Extension Platform", color = MaterialTheme.colorScheme.onSurfaceVariant)
        PluginRegistry.all.forEach { p ->
            PluginCard(
                plugin = p,
                enabled = a.isEnabled(p),
                onOpen = { a.open(p) },
                // Bật thì làm ngay; tắt thì hỏi lại vì tiện ích ngừng chạy nền và mất widget (PLG-UC01/BR-3)
                onToggle = { on -> if (on) a.setEnabled(p, true) else confirmOff = p },
            )
        }
    }
    confirmOff?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmOff = null },
            title = { Text("Tắt ${p.title}?") },
            text = {
                Text(
                    "Tiện ích ngừng mọi việc chạy nền; widget của nó (nếu có) bị gỡ khỏi màn hình chính. " +
                        "Cài đặt và dữ liệu vẫn giữ, bật lại là dùng tiếp.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    a.setEnabled(p, false)
                    confirmOff = null
                }) { Text("Tắt") }
            },
            dismissButton = { TextButton(onClick = { confirmOff = null }) { Text("Huỷ") } },
        )
    }
}

@Composable
private fun PluginCard(plugin: Plugin, enabled: Boolean, onOpen: () -> Unit, onToggle: (Boolean) -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PluginIcon(plugin, Modifier.size(48.dp).alpha(if (enabled) 1f else 0.4f))
            Column(Modifier.weight(1f)) {
                Text(plugin.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(plugin.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!enabled) Text("Đã tắt", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
            }
            Switch(checked = enabled, onCheckedChange = onToggle)
        }
    }
}

/** Icon tiện ích như icon app: nền tròn màu của tiện ích, hình tiền cảnh phủ kín. */
@Composable
private fun PluginIcon(plugin: Plugin, modifier: Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(Color(plugin.iconColor))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
    ) {
        Image(painterResource(plugin.icon), contentDescription = null, modifier = Modifier.fillMaxSize())
    }
}

/** Cài đặt chung của app: phiên bản, cập nhật (APP-UC01). Cài đặt của từng tiện ích nằm trong màn của tiện ích. */
@Composable
private fun SettingsTab(a: MainActivity) {
    a.tick.intValue
    TabPage("Cài đặt") {
        SectionCard("Phiên bản") {
            InfoRow("Đang dùng", Updater.installedVersionName(a))
            UpdateBlock(a, a.update.value)
        }
        a.lastCrash()?.let { crash -> CrashCard(a, crash) }
        SectionCard("Giới thiệu") {
            Text("Personal Extension (PEX)", fontWeight = FontWeight.Medium)
            Text(
                "Gom các tiện ích cá nhân vào một app. Mỗi tiện ích bật/tắt riêng ở tab Tiện ích; " +
                    "cài đặt của từng tiện ích nằm trong màn hình của nó.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** APP-UC02: lỗi lần app bị đóng gần nhất, để chép gửi người sửa (máy dev không đọc được log điện thoại). */
@Composable
private fun CrashCard(a: MainActivity, crash: String) {
    SectionCard("Lỗi gần nhất") {
        Text(
            "App bị đóng vì lỗi. Bấm Chép rồi dán gửi người sửa app; chỉ có vị trí lỗi trong code, không có thư hay tài khoản.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            crash.lineSequence().take(12).joinToString("\n"),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { a.copyCrash() }) { Text("Chép") }
            OutlinedButton(onClick = { a.clearCrash() }) { Text("Xoá") }
        }
    }
}

/** Các bước của nút cập nhật (APP-UC01). */
@Composable
private fun UpdateBlock(a: MainActivity, update: UpdateUi) {
    when (update) {
        UpdateUi.Idle -> OutlinedButton(onClick = { a.checkUpdate() }) { Text("Kiểm tra bản mới") }
        UpdateUi.Checking -> Text("Đang hỏi GitHub…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        is UpdateUi.UpToDate -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (update.tag.isBlank()) "Chưa có bản mới" else "Đang dùng bản mới nhất",
                Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { a.checkUpdate() }) { Text("Kiểm lại") }
        }
        is UpdateUi.Available -> {
            val r = update.release
            Text("Có bản mới: ${r.title.ifBlank { r.tag }}", style = MaterialTheme.typography.titleSmall)
            // Chỉ tóm tắt thay đổi cho người dùng; cách cài, SHA-1 chỉ nằm trên trang GitHub (APP-UC01/BR-3)
            val changes = update.changes
            if (changes.lines.isNotEmpty()) {
                Text("Có gì mới", style = MaterialTheme.typography.labelLarge)
                changes.lines.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                if (changes.more > 0) {
                    Text(
                        "…và ${changes.more} thay đổi khác",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Button(onClick = { a.installUpdate(r) }, modifier = Modifier.fillMaxWidth()) { Text("Cập nhật ngay") }
        }
        is UpdateUi.Downloading -> {
            Text("Đang tải bản mới… ${update.percent}%")
            LinearProgressIndicator(progress = { update.percent / 100f }, modifier = Modifier.fillMaxWidth())
        }
        UpdateUi.Installing -> Text("Đang cài. Hệ thống có thể hỏi xác nhận; cài xong app tự đóng, mở lại là bản mới.")
        // Kiểm bản mới hỏng không ảnh hưởng tiện ích nào: chữ thường, không tô đỏ
        is UpdateUi.Error -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                update.message,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { a.checkUpdate() }) { Text("Thử lại") }
        }
    }
}
