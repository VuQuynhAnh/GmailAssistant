package com.personalextension.gmail

import android.content.Context
import android.content.Intent
import com.personalextension.core.Plugin
import java.time.LocalDateTime

/** Tiện ích Gmail Assistant: tự kiểm Gmail và Google Chat theo khung giờ rồi phát thông báo. */
object GmailPlugin : Plugin {
    const val ID = "gmail"

    override val id = ID
    override val title = "Gmail Assistant"
    override val description = "Tự kiểm Gmail và Google Chat theo khung giờ, báo khi có thư hoặc tin mới."
    override val icon = R.drawable.gmail_ic_launcher_fg
    override val iconColor = 0xFF1A73E8

    override val components = listOf(
        CheckReceiver::class.java.name,
        RecoveryReceiver::class.java.name,
        StatusWidget::class.java.name,
        DayService::class.java.name,
    )

    override fun launchIntent(context: Context) = Intent(context, MainActivity::class.java)

    override fun onProcessStart(context: Context) {
        Notifier.createChannels(context)
        // Mỗi lần process khởi động lại là dịp ghi lý do lần trước nó bị chết (đo ColorOS dừng app)
        RunLog.event(context, "process_start")
        val exits = RunLog.recordExitReasons(context)
        if (!Prefs(context).enabled) return
        WatchdogWorker.enqueue(context)
        if (SyncRules.stoppedByUser(exits)) {
            // Bị buộc dừng thì Android đã huỷ mọi báo thức; process chỉ chạy lại khi người dùng mở app, nên đặt lại
            // chuỗi kiểm ngay thay vì đợi bộ gác 15 phút. Báo thức đặt từ đây cũng bật lại được dịch vụ nền (chế độ B)
            // (NTF-UC01/BR-13)
            AlarmScheduler.scheduleIn(context, 5_000, "user_stop")
            RunLog.event(context, "recover", "user_stop")
        }
    }

    /** Bật lại tiện ích: người dùng vẫn để "Đang theo dõi" thì chạy lại lịch kiểm như trước khi tắt. */
    override fun onEnable(context: Context) {
        Notifier.createChannels(context)
        RunLog.event(context, "plugin_enabled")
        if (!Prefs(context).enabled) return
        WatchdogWorker.enqueue(context)
        restartSchedule(context)
    }

    /**
     * Tắt tiện ích: dừng mọi việc nền nhưng giữ lựa chọn "Theo dõi", để bật lại tiện ích là chạy tiếp, không phải
     * cài đặt lại.
     */
    override fun onDisable(context: Context) {
        RunLog.event(context, "plugin_disabled")
        AlarmScheduler.cancel(context)
        DayService.stop(context)
        WatchdogWorker.cancel(context)
    }

    /** Áp chế độ đang chọn ngay; chỉ gọi khi màn hình đang mở nên được phép bật dịch vụ nền. */
    fun restartSchedule(context: Context) {
        val prefs = Prefs(context)
        if (!prefs.enabled) return
        if (prefs.mode == Prefs.MODE_DAY_SERVICE && prefs.schedule.isActive(LocalDateTime.now())) {
            DayService.start(context)
        } else {
            DayService.stop(context)
            AlarmScheduler.scheduleIn(context, 5_000, "enabled")
        }
    }
}
