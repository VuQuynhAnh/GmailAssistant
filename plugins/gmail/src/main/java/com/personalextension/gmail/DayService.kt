package com.personalextension.gmail

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * Chế độ B: trong giờ thông báo, dịch vụ nền có thông báo thường trực giữ CPU thức và tự lặp lần kiểm,
 * để không phụ thuộc giới hạn báo thức khi Doze. Hết khung giờ thì tự dừng và hẹn báo thức cho khung giờ kế tiếp.
 */
class DayService : Service() {
    companion object {
        @Volatile
        var running = false
            private set

        fun start(context: Context) {
            context.startForegroundService(Intent(context, DayService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DayService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = Notifier.serviceNotification(this)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(Notifier.SERVICE_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(Notifier.SERVICE_ID, notification)
            }
        } catch (e: Exception) {
            // Hệ thống khởi động lại service từ nền mà không cho chạy foreground: quay về chuỗi báo thức
            RunLog.event(this, "fgs_denied", "service:${e.javaClass.simpleName}")
            if (Prefs(this).enabled) AlarmScheduler.scheduleIn(this, 30_000, "fgs_denied")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            running = true
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gmailassistant:day")
                .apply {
                    setReferenceCounted(false)
                    // Khung giờ dài nhất là 24 giờ; giới hạn để wake lock không bao giờ bị giữ mãi nếu có lỗi
                    acquire(24 * 60 * 60 * 1000L)
                }
            RunLog.event(this, "service_start")
            scope.launch { loop() }
        }
        return START_STICKY
    }

    private suspend fun loop() {
        val prefs = Prefs(this)
        while (prefs.enabled && prefs.mode == Prefs.MODE_DAY_SERVICE && prefs.schedule.isActive(LocalDateTime.now())) {
            val intervalMs = prefs.dayMinutes * 60_000L
            val start = System.currentTimeMillis()
            // Báo thức dự phòng: service bị giết thì báo thức này bật lại service hoặc kiểm thay
            AlarmScheduler.schedule(this, start + SyncRules.backupDelayMs(intervalMs), "backup")
            CheckRunner.run(this, "service", start)
            delay((start + intervalMs - System.currentTimeMillis()).coerceAtLeast(1_000))
        }
        if (prefs.enabled) AlarmScheduler.scheduleNext(this)
        stopSelf()
    }

    /**
     * Người dùng vuốt app khỏi đa nhiệm: ColorOS thường giết process theo, kể cả dịch vụ nền, nhưng báo thức vẫn còn
     * (khác Buộc dừng). Hẹn báo thức vài giây để dịch vụ chạy lại ngay thay vì chờ báo thức dự phòng (NTF-UC01/BR-13).
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        RunLog.event(this, "task_removed")
        if (Prefs(this).enabled) AlarmScheduler.scheduleIn(this, SyncRules.TASK_REMOVED_DELAY_MS, "task_removed")
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        RunLog.event(this, "service_stop")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
