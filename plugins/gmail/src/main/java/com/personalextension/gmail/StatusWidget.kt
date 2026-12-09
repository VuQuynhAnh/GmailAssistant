package com.personalextension.gmail

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Tiện ích màn hình chính (NTF-UC02/BR-4, BR-5): trạng thái theo dõi, lần kiểm gần nhất, lần kế tiếp, nút kiểm ngay.
 * Chỉ cập nhật khi có lần kiểm hoặc đổi cài đặt; không đặt chu kỳ tự cập nhật để không đánh thức máy thêm.
 */
class StatusWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context, checking = false))
    }

    companion object {
        /** Khác requestCode 1 của chuỗi báo thức, để bấm tiện ích không thay mất báo thức đang chờ. */
        private const val REQUEST_REFRESH = 2

        fun update(context: Context, checking: Boolean = false) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, StatusWidget::class.java))
                if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context, checking))
            } catch (e: Exception) {
                // Tiện ích chỉ để xem: lỗi vẽ tiện ích không được làm hỏng lần kiểm
                RunLog.event(context, "widget_error", e.javaClass.simpleName)
            }
        }

        /** Lần kiểm kế tiếp: chế độ B đang chạy dịch vụ thì tính theo chu kỳ, còn lại là báo thức đang chờ. */
        fun nextCheckAt(prefs: Prefs): Long =
            if (DayService.running && prefs.lastRunAt > 0) prefs.lastRunAt + prefs.dayMinutes * 60_000L else prefs.nextAlarmAt

        private fun views(context: Context, checking: Boolean): RemoteViews {
            val prefs = Prefs(context)
            val summary = prefs.lastSummary
            val accounts = prefs.accounts
            val problem = summary?.hasProblem == true || accounts.any { prefs.needsReauth(it) }
            // Bộ gác vẽ lại tiện ích khi lâu không kiểm được (NTF-UC01/BR-13)
            val stale = SyncRules.staleMinutes(prefs.schedule, LocalDateTime.now(), ZoneId.systemDefault(), prefs.lastRunAt) != null
            val title = ResultText.widgetTitle(prefs.enabled, accounts.isNotEmpty(), problem, checking, stale)
            val detail = ResultText.widgetDetail(
                summary?.ts ?: prefs.lastRunAt,
                summary?.notified ?: 0,
                if (prefs.enabled) nextCheckAt(prefs) else 0,
                ZoneId.systemDefault(),
            )
            val v = RemoteViews(context.packageName, R.layout.gmail_widget_status)
            v.setTextViewText(R.id.widget_title, title)
            v.setTextViewText(R.id.widget_detail, detail)
            val warn = !checking && (problem || stale || !prefs.enabled || accounts.isEmpty())
            v.setTextColor(R.id.widget_title, context.getColor(if (warn) R.color.gmail_widget_warn else R.color.gmail_widget_text))

            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.widget_root, open)
            val refresh = PendingIntent.getBroadcast(
                context, REQUEST_REFRESH,
                Intent(context, CheckReceiver::class.java).putExtra(AlarmScheduler.EXTRA_TRIGGER, CheckReceiver.TRIGGER_WIDGET),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.widget_refresh, refresh)
            return v
        }
    }
}
