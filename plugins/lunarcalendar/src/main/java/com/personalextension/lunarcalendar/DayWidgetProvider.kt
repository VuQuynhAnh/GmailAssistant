package com.personalextension.lunarcalendar

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews

/**
 * Widget ô ngày 1x1 (CAL-UC03): tờ lịch nhỏ thay cho icon "Lịch âm" đổi theo ngày, vì launcher ColorOS
 * không đưa được icon của tiện ích ra màn hình chính. Hiện thứ, ngày dương, ngày âm hôm nay; chạm thì mở
 * lịch ở hôm nay. Sang ngày mới được vẽ lại cùng widget lịch tháng (báo thức nửa đêm ở [MonthWidgetProvider]).
 */
class DayWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) render(ctx, manager, id)
        MonthWidgetProvider.scheduleMidnight(ctx)
    }

    override fun onDisabled(ctx: Context) {
        MonthWidgetProvider.cancelMidnightIfUnused(ctx)
    }

    companion object {
        private const val RED = 0xFFD83A34.toInt()
        // Cùng màu chữ với widget lịch tháng theo giao diện sáng/tối
        private const val INK_LIGHT = 0xFF1F1F23.toInt()
        private const val INK_DARK = 0xFFF4F1EA.toInt()
        private const val MUTED_LIGHT = 0xFF6B6B70.toInt()
        private const val MUTED_DARK = 0xFFA8A29E.toInt()
        private const val RED_DARK = 0xFFF87171.toInt()

        fun ids(ctx: Context): IntArray =
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, DayWidgetProvider::class.java))

        /** Vẽ lại mọi ô ngày đang có trên màn hình chính */
        fun renderAll(ctx: Context) {
            val manager = AppWidgetManager.getInstance(ctx)
            for (id in ids(ctx)) render(ctx, manager, id)
        }

        private fun render(ctx: Context, manager: AppWidgetManager, id: Int) {
            val dark = AppTheme.isDark(ctx)
            val red = if (dark) RED_DARK else RED
            val tile = DayText.tile(MonthGrid.todayJd())
            val views = RemoteViews(ctx.packageName, R.layout.lunar_day_widget)
            views.setInt(android.R.id.background, "setBackgroundResource",
                if (dark) R.drawable.lunar_widget_bg else R.drawable.lunar_widget_bg_light)
            views.setTextViewText(R.id.day_weekday, tile.weekday)
            views.setTextViewText(R.id.day_solar, tile.day)
            views.setTextColor(R.id.day_solar, if (tile.dayRed) red else if (dark) INK_DARK else INK_LIGHT)
            views.setTextViewText(R.id.day_lunar, tile.lunar)
            views.setTextColor(R.id.day_lunar, if (tile.lunarRed) red else if (dark) MUTED_DARK else MUTED_LIGHT)
            views.setOnClickPendingIntent(android.R.id.background, openIntent(ctx, id))
            manager.updateAppWidget(id, views)
        }

        /** Chạm ô ngày: mở lịch ở hôm nay (không kèm ngày thì màn lịch tự về hôm nay) */
        private fun openIntent(ctx: Context, id: Int): PendingIntent {
            val intent = Intent(ctx, MainActivity::class.java)
                .setData(Uri.parse("lunarcalendar://today/$id"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(ctx, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
