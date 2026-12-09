package com.personalextension.gmail

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Chuỗi báo thức (chế độ A): mỗi lần kiểm đặt báo thức cho lần kế tiếp. Chỉ có một báo thức chờ tại một thời điểm
 * (cùng requestCode), đặt lại là thay báo thức cũ.
 */
object AlarmScheduler {
    const val EXTRA_AT = "at"
    const val EXTRA_TRIGGER = "trigger"

    fun canExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /**
     * Đặt lần kiểm kế tiếp theo giờ thông báo (NTF-UC01/BR-1): trong giờ thì sau chu kỳ đã chọn,
     * hết giờ thì đầu khung kế tiếp. Lịch không có khung nào thì không đặt gì.
     */
    fun scheduleNext(context: Context) {
        val prefs = Prefs(context)
        val next = prefs.schedule.nextCheck(LocalDateTime.now(), prefs.dayMinutes)
        if (next == null) {
            cancel(context)
            RunLog.event(context, "no_schedule")
            return
        }
        schedule(context, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), "alarm")
    }

    fun scheduleIn(context: Context, delayMs: Long, trigger: String) =
        schedule(context, System.currentTimeMillis() + delayMs, trigger)

    fun schedule(context: Context, at: Long, trigger: String) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pendingIntent(context, at, trigger)
        if (canExact(context)) {
            // Chạy được cả khi Doze, nhưng Android giới hạn số lần mỗi giờ: PoC đo xem thực tế giãn tới đâu
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            // Người dùng chưa bật quyền báo thức chính xác: hệ thống được phép dời giờ, ghi lại để biết
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            RunLog.event(context, "inexact_alarm", trigger)
        }
        Prefs(context).nextAlarmAt = at
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context, 0, ""))
        Prefs(context).nextAlarmAt = 0
    }

    private fun pendingIntent(context: Context, at: Long, trigger: String): PendingIntent {
        val intent = Intent(context, CheckReceiver::class.java)
            .putExtra(EXTRA_AT, at)
            .putExtra(EXTRA_TRIGGER, trigger)
        return PendingIntent.getBroadcast(
            context, 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
