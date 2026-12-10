package com.personalextension.gmail

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * Báo thức kêu: chạy một lần kiểm (chế độ A), hoặc bật dịch vụ nền trong giờ thông báo (chế độ B).
 * Bấm nút kiểm ngay trên tiện ích cũng tới đây, nhưng chỉ kiểm, không đụng tới lịch.
 */
class CheckReceiver : BroadcastReceiver() {
    companion object {
        const val TRIGGER_WIDGET = "widget"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val scheduledAt = intent.getLongExtra(AlarmScheduler.EXTRA_AT, 0)
        val trigger = intent.getStringExtra(AlarmScheduler.EXTRA_TRIGGER) ?: "alarm"
        // Giữ máy thức tới khi lần kiểm xong (hệ thống giữ wake lock của báo thức tới lúc finish)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                if (trigger == TRIGGER_WIDGET) {
                    // Kiểm theo yêu cầu, như "Kiểm ngay" trong app: không đặt lại chuỗi báo thức, không tính vào số đo
                    StatusWidget.update(app, checking = true)
                    try {
                        CheckRunner.run(app, trigger)
                    } finally {
                        // Lần kiểm khác đang chạy thì lần này bị bỏ: vẫn phải xoá chữ "Đang kiểm…"
                        StatusWidget.update(app)
                    }
                    return@launch
                }
                val prefs = Prefs(app)
                if (!prefs.enabled) return@launch
                val schedule = prefs.schedule
                if (!schedule.isActive(LocalDateTime.now())) {
                    // Ngoài giờ thông báo không kiểm (NTF-UC01/BR-1): chỉ hẹn lần kiểm ở đầu khung kế tiếp
                    AlarmScheduler.scheduleNext(app)
                    RunLog.event(app, "off_hours", trigger)
                    return@launch
                }
                if (prefs.mode == Prefs.MODE_DAY_SERVICE) {
                    // Service đang tự lặp: báo thức này chỉ là dự phòng khi service bị giết. Đặt lại dự phòng, vì app chỉ
                    // có một báo thức chờ: vừa vuốt app khỏi đa nhiệm mà process bị giết muộn hơn báo thức này thì
                    // vẫn còn báo thức bật lại service (NTF-UC01/BR-13)
                    if (DayService.running) {
                        val intervalMs = prefs.dayMinutes * 60_000L
                        AlarmScheduler.scheduleIn(app, SyncRules.backupDelayMs(intervalMs), "backup")
                        if (!SyncRules.serviceStalled(prefs.lastRunAt, System.currentTimeMillis(), intervalMs)) return@launch
                        // Dịch vụ còn nhưng vòng lặp đã đứng: kiểm thay ngay trong báo thức này thay vì chỉ hẹn lại, nếu
                        // không thì thư không tới cho tới khi người dùng mở app (NTF-UC01/BR-13)
                        RunLog.event(app, "service_stalled", trigger)
                        CheckRunner.run(app, trigger, scheduledAt)
                        return@launch
                    }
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
