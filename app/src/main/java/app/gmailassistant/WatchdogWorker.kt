package app.gmailassistant

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.LocalTime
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
        val limitMin = if (CheckWindow.isDay(LocalTime.now())) maxOf(prefs.dayMinutes * 3L, 10L) else 75L
        val sinceLast = System.currentTimeMillis() - prefs.lastRunAt
        if (prefs.lastRunAt == 0L || sinceLast > limitMin * 60_000) {
            RunLog.event(ctx, "chain_broken", "since_last_s=${if (prefs.lastRunAt == 0L) -1 else sinceLast / 1000}")
            AlarmScheduler.scheduleIn(ctx, 5_000, "watchdog")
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
