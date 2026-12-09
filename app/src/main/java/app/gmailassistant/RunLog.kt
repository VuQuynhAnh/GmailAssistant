package app.gmailassistant

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Nhật ký đo: một dòng CSV cho mỗi lần kiểm hoặc sự kiện (process chết, chuỗi báo thức đứt, service bật/tắt…).
 * Không ghi địa chỉ email, người gửi, tiêu đề hay token; tài khoản ghi theo số thứ tự (a1, a2…).
 */
object RunLog {
    const val FILE_NAME = "runlog.csv"

    val COLUMNS = listOf(
        "event", "ts", "time", "scheduled_delay_s", "gap_s", "mode", "trigger", "window",
        "screen", "deep_idle", "light_idle", "power_save", "bucket", "battery", "charging", "net",
        "results", "new", "notified", "max_latency_s", "rx", "tx", "duration_ms", "detail",
    )

    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())

    fun file(context: Context) = File(context.filesDir, FILE_NAME)

    @Synchronized
    fun write(context: Context, values: Map<String, Any?>) {
        val f = file(context)
        if (!f.exists()) f.writeText(COLUMNS.joinToString(",") + "\n")
        val ts = (values["ts"] as? Long) ?: System.currentTimeMillis()
        val row = COLUMNS.map { col ->
            when (col) {
                "ts" -> ts.toString()
                "time" -> TIME.format(Instant.ofEpochMilli(ts))
                else -> clean(values[col])
            }
        }
        f.appendText(row.joinToString(",") + "\n")
    }

    fun event(context: Context, name: String, detail: String = "") =
        write(context, mapOf("event" to name, "detail" to detail))

    @Synchronized
    fun clear(context: Context) {
        file(context).delete()
    }

    private fun clean(v: Any?): String = when (v) {
        null -> ""
        is Boolean -> if (v) "1" else "0"
        else -> v.toString().replace(',', ';').replace('\n', ' ').replace('\r', ' ')
    }

    /** Đọc các dòng của nhật ký thành map cột → giá trị. */
    fun rows(context: Context): List<Map<String, String>> {
        val f = file(context)
        if (!f.exists()) return emptyList()
        val lines = f.readLines()
        if (lines.isEmpty()) return emptyList()
        val header = lines.first().split(",")
        return lines.drop(1).filter { it.isNotBlank() }.map { line ->
            val cells = line.split(",")
            header.indices.associate { header[it] to cells.getOrElse(it) { "" } }
        }
    }

    /** Lần kiểm do người dùng bấm (trong app hoặc trên tiện ích): làm khoảng cách đo được ngắn đi giả tạo. */
    val USER_TRIGGERS = setOf("manual", "widget")

    /** Lần kiểm do lịch chạy, để đo chu kỳ thực tế (NTF-UC02/BR-6). */
    fun runPoints(rows: List<Map<String, String>>): List<RunPoint> = rows
        .filter { it["event"] == "run" && it["trigger"] !in USER_TRIGGERS }
        .mapNotNull { r ->
            val ts = r["ts"]?.toLongOrNull() ?: return@mapNotNull null
            val idle = when {
                r["deep_idle"] == "1" -> "doze"
                r["light_idle"] == "1" -> "light"
                else -> "none"
            }
            RunPoint(ts, "${r["window"]}/${r["screen"]}/$idle")
        }

    /**
     * Ghi lý do process của app bị chết kể từ lần ghi trước (Android 11+). Đây là cách đo ColorOS có dừng app không:
     * buộc dừng (USER_STOPPED), thiếu bộ nhớ, hay lý do riêng của hãng (OTHER).
     */
    fun recordExitReasons(context: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        val prefs = Prefs(context)
        val am = context.getSystemService(ActivityManager::class.java)
        val infos = am.getHistoricalProcessExitReasons(context.packageName, 0, 16)
            .filter { it.timestamp > prefs.lastExitTs }
            .sortedBy { it.timestamp }
        for (info in infos) {
            write(
                context,
                mapOf(
                    "event" to "exit",
                    "ts" to info.timestamp,
                    "detail" to "reason=${reasonName(info.reason)} importance=${info.importance} desc=${info.description ?: ""}",
                ),
            )
        }
        infos.lastOrNull()?.let { prefs.lastExitTs = it.timestamp }
    }

    private fun reasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INIT_FAILURE"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        14 -> "FREEZER"
        15 -> "PACKAGE_STATE_CHANGE"
        16 -> "PACKAGE_UPDATED"
        else -> reason.toString()
    }
}
