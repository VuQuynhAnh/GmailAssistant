package app.gmailassistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.gmailassistant.DayService
import app.gmailassistant.MainActivity
import app.gmailassistant.RunLog
import app.gmailassistant.Stats

/** Nhật ký: mọi số đo của PoC (chu kỳ thực tế, process bị dừng, dữ liệu…) và các sự kiện gần nhất. */
@Composable
fun LogTab(a: MainActivity) {
    val t = a.tick.intValue
    val rows = remember(t) { RunLog.rows(a) }
    val runs = rows.filter { it["event"] == "run" }
    val counts = rows.groupingBy { it["event"] ?: "" }.eachCount()
    val traffic = Stats.trafficBytes(
        runs.mapNotNull { r ->
            val ts = r["ts"]?.toLongOrNull() ?: return@mapNotNull null
            val rx = r["rx"]?.toLongOrNull() ?: return@mapNotNull null
            val tx = r["tx"]?.toLongOrNull() ?: return@mapNotNull null
            ts to rx + tx
        },
    )
    val gaps = Stats.gaps(RunLog.runPoints(rows))
    val exits = rows.filter { it["event"] == "exit" }.takeLast(5).reversed()
    val recent = rows.takeLast(30).reversed()
    val serviceRunning = DayService.running
    var confirmClear by remember { mutableStateOf(false) }

    TabPage("Nhật ký") {
        SectionCard("Tổng hợp") {
            InfoRow("Số lần kiểm", "${runs.size}")
            InfoRow("Process bị dừng", "${counts["exit"] ?: 0}")
            InfoRow("Chuỗi báo thức đứt", "${counts["chain_broken"] ?: 0}")
            InfoRow("Bị từ chối dịch vụ nền", "${counts["fgs_denied"] ?: 0}")
            InfoRow("Báo thức không chính xác", "${counts["inexact_alarm"] ?: 0}")
            InfoRow("Dịch vụ ban ngày", if (serviceRunning) "đang chạy" else "không chạy")
            InfoRow("Dữ liệu dùng từ đầu nhật ký", "%.1f MB".format(traffic / 1_048_576.0))
        }

        SectionCard("Chu kỳ thực tế (giây)") {
            Text(
                "Theo nhóm khung giờ / màn hình / Doze. Không tính lần bấm Kiểm ngay hay kiểm từ tiện ích.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (gaps.isEmpty()) Text("Chưa đủ dữ liệu")
            gaps.forEach { s ->
                InfoRow(s.group, "${s.count} lần")
                Text(
                    "trung vị ${s.medianSec} · p90 ${s.p90Sec} · lớn nhất ${s.maxSec}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        if (exits.isNotEmpty()) {
            SectionCard("Lý do process bị dừng gần nhất") {
                exits.forEach { Text("${it["time"]}: ${it["detail"]}", style = MaterialTheme.typography.bodySmall) }
            }
        }

        SectionCard("Sự kiện gần nhất") {
            if (recent.isEmpty()) Text("Nhật ký trống")
            recent.forEach {
                Text(eventLine(it), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { a.exportLog() }) { Text("Xuất CSV") }
            OutlinedButton(onClick = { confirmClear = true }) { Text("Xoá nhật ký") }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            confirmButton = {
                TextButton(onClick = {
                    a.clearLog()
                    confirmClear = false
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Huỷ") } },
            title = { Text("Xoá nhật ký?") },
            text = { Text("Mất mọi số đo đã ghi. Nên Xuất CSV trước nếu còn cần.") },
        )
    }
}

/** Một dòng nhật ký dạng đọc được: "MM-dd HH:mm:ss sự_kiện chi_tiết"; tài khoản vẫn ghi theo số thứ tự. */
private fun eventLine(r: Map<String, String>): String {
    val time = r["time"].orEmpty().let { if (it.length >= 19) it.substring(5, 19) else it }
    return if (r["event"] == "run") {
        "$time kiểm(${r["trigger"]}) ${r["results"]} mới ${r["new"]} báo ${r["notified"]}"
    } else {
        "$time ${r["event"]} ${r["detail"].orEmpty()}"
    }
}
