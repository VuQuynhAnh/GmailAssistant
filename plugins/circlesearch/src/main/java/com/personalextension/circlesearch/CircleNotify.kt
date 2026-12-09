package com.personalextension.circlesearch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Thông báo thường trực Android bắt buộc khi giữ vùng kích hoạt và trong lúc chụp màn hình. */
object CircleNotify {
    private const val CHANNEL = "circle_status"
    // Số riêng của tiện ích, không trùng thông báo của tiện ích khác trong cùng app
    const val ZONE_ID = 7101
    const val CAPTURE_ID = 7102

    private fun channel(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, "Khoanh tìm", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Vùng kích hoạt đang sẵn sàng, đang chụp màn hình"
                setShowBadge(false)
            },
        )
    }

    /** CTS-UC02/BR-1: bấm thông báo mở màn Khoanh tìm để chỉnh hay tắt vùng */
    fun zone(context: Context, config: ZoneConfig): Notification {
        channel(context)
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val edge = if (config.rightEdge) "phải" else "trái"
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.circle_ic_notify)
            .setContentTitle("Khoanh tìm đang sẵn sàng")
            .setContentText("Giữ vùng ở mép $edge ${config.holdSeconds} giây để khoanh tìm")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    fun capture(context: Context): Notification {
        channel(context)
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.circle_ic_notify)
            .setContentTitle("Đang chụp màn hình để khoanh tìm")
            .setOngoing(true)
            .build()
    }
}
