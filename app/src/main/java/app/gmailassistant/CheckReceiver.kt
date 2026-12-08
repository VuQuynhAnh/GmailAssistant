package app.gmailassistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalTime

/** Báo thức kêu: chạy một lần kiểm (chế độ A), hoặc bật dịch vụ ban ngày (chế độ B). */
class CheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val scheduledAt = intent.getLongExtra(AlarmScheduler.EXTRA_AT, 0)
        val trigger = intent.getStringExtra(AlarmScheduler.EXTRA_TRIGGER) ?: "alarm"
        // Giữ máy thức tới khi lần kiểm xong (hệ thống giữ wake lock của báo thức tới lúc finish)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val prefs = Prefs(app)
                if (!prefs.enabled) return@launch
                if (prefs.mode == Prefs.MODE_DAY_SERVICE && CheckWindow.isDay(LocalTime.now())) {
                    // Service đang tự lặp: báo thức này chỉ là dự phòng khi service bị giết
                    if (DayService.running) return@launch
                    try {
                        DayService.start(app)
                        RunLog.event(app, "service_launch", trigger)
                        return@launch
                    } catch (e: Exception) {
                        // Android/ColorOS không cho bật dịch vụ nền lúc này: lần này kiểm như chế độ A
                        RunLog.event(app, "fgs_denied", e.javaClass.simpleName)
                    }
                }
                // Đặt lần kế tiếp trước khi gọi mạng: lần này bị giết giữa chừng thì chuỗi vẫn không đứt
                AlarmScheduler.scheduleNext(app)
                CheckRunner.run(app, trigger, scheduledAt)
            } finally {
                pending.finish()
            }
        }
    }
}
