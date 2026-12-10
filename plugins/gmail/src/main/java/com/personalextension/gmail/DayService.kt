package com.personalextension.gmail

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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

    /** Lý do kiểm sớm hơn chu kỳ (bật màn hình, có mạng lại); vòng lặp nhận rồi kiểm ngay (NTF-UC01/BR-14). */
    private val early = Channel<String>(Channel.CONFLATED)
    private var listening = false

    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (SyncRules.checkOnScreenOn(Prefs(context).lastRunAt, System.currentTimeMillis())) early.trySend("screen_on")
        }
    }

    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(net: Network) {
            val prefs = Prefs(this@DayService)
            val failed = prefs.lastSummary?.hasNetworkError ?: false
            if (SyncRules.checkOnNetwork(failed, prefs.lastRunAt, System.currentTimeMillis())) early.trySend("network")
        }
    }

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
            // Bật màn hình chỉ nhận được khi đăng ký lúc chạy (không khai trong manifest được từ Android 8)
            val filter = IntentFilter(Intent.ACTION_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenOn, filter, RECEIVER_NOT_EXPORTED) else registerReceiver(screenOn, filter)
            getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(network)
            listening = true
            scope.launch { loop() }
        }
        return START_STICKY
    }

    private suspend fun loop() {
        val prefs = Prefs(this)
        var trigger = "service"
        while (prefs.enabled && prefs.mode == Prefs.MODE_DAY_SERVICE && prefs.schedule.isActive(LocalDateTime.now())) {
            val intervalMs = prefs.dayMinutes * 60_000L
            val start = System.currentTimeMillis()
            // Báo thức dự phòng: service bị giết thì báo thức này bật lại service hoặc kiểm thay
            AlarmScheduler.schedule(this, start + SyncRules.backupDelayMs(intervalMs), "backup")
            CheckRunner.run(this, trigger, start)
            // Tín hiệu tới trong lúc đang kiểm đã được lần này đáp ứng
            early.tryReceive()
            // Chờ tới lượt kế tiếp; bật màn hình hay có mạng lại thì kiểm sớm và chu kỳ tính lại từ lần đó, không chạy chồng
            val waitMs = (start + intervalMs - System.currentTimeMillis()).coerceAtLeast(1_000)
            trigger = withTimeoutOrNull(waitMs) { early.receive() } ?: "service"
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
        if (listening) {
            listening = false
            unregisterReceiver(screenOn)
            getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network)
        }
        wakeLock?.takeIf { it.isHeld }?.release()
        RunLog.event(this, "service_stop")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
