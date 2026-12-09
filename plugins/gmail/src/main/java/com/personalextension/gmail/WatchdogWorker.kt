package com.personalextension.gmail

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Bộ gác chạy khoảng 15 phút một lần (mức tối thiểu của WorkManager): lần kiểm cuối quá cũ nghĩa là chuỗi
 * báo thức đã đứt (bị huỷ, bị dồn quá lâu) → ghi nhật ký "chain_broken" và đặt lại chuỗi.
 * Bộ gác không tự kiểm thư: PoC cần đo riêng sức chịu của chuỗi báo thức.
 */
class WatchdogWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        val prefs = Prefs(ctx)
        if (!prefs.enabled) return Result.success()
        val nowMs = System.currentTimeMillis()
        val windowStart = prefs.schedule.currentStart(LocalDateTime.now())
        if (windowStart == null) {
            // Ngoài giờ thông báo không có lần kiểm nào: chỉ cần còn báo thức chờ đầu khung kế tiếp
            if (prefs.nextAlarmAt < nowMs - 5 * 60_000) {
                RunLog.event(ctx, "chain_broken", "off_hours")
                AlarmScheduler.scheduleNext(ctx)
            }
            return Result.success()
        }
        // Tính từ lúc khung bắt đầu: lần kiểm cuối của hôm trước không làm khung mới bị coi là đứt chuỗi
        val reference = maxOf(prefs.lastRunAt, windowStart.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        val sinceLast = nowMs - reference
        if (sinceLast > maxOf(prefs.dayMinutes * 3L, 10L) * 60_000) {
            RunLog.event(ctx, "chain_broken", "since_last_s=${sinceLast / 1000}")
            AlarmScheduler.scheduleIn(ctx, 5_000, "watchdog")
        }
        // Đặt lại chuỗi mà vẫn quá lâu không kiểm được: báo người dùng, vì thông báo thư lúc này không đáng tin
        // (NTF-UC01/BR-13). Lần kiểm kế tiếp tự gỡ thông báo
        SyncRules.staleMinutes(prefs.schedule, LocalDateTime.now(), ZoneId.systemDefault(), prefs.lastRunAt)?.let {
            RunLog.event(ctx, "stale", "min=$it")
            Notifier.stale(ctx, it)
            StatusWidget.update(ctx)
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "watchdog"

        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WatchdogWorker>(15, TimeUnit.MINUTES).build(),
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
