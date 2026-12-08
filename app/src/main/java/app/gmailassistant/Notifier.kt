package app.gmailassistant

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

object Notifier {
    private const val CH_MAIL = "mail"
    private const val CH_STATUS = "status"
    const val SERVICE_ID = 1
    private const val GMAIL_PACKAGE = "com.google.android.gm"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_MAIL, "Thư mới", NotificationManager.IMPORTANCE_HIGH).apply {
                // Màn hình khoá theo cài đặt ẩn nội dung nhạy cảm của Android (NTF-UC01/BR-5)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_STATUS, "Trạng thái theo dõi", NotificationManager.IMPORTANCE_LOW),
        )
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /**
     * Báo một thư mới. Ưu tiên phát được thông báo: thiếu người gửi/tiêu đề vẫn báo "Có thư mới".
     * Bấm vào mở app Gmail, Gmail Assistant không tự hiển thị nội dung (NTF-UC01/BR-5, BR-6).
     */
    fun mail(context: Context, email: String, messageId: String, from: String?, subject: String?): Boolean {
        if (!canPost(context)) return false
        val open = context.packageManager.getLaunchIntentForPackage(GMAIL_PACKAGE)
            ?: Intent(context, MainActivity::class.java)
        val tap = PendingIntent.getActivity(
            context, messageId.hashCode(), open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val publicVersion = Notification.Builder(context, CH_MAIL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Có thư mới")
            .setContentText(email)
            .build()
        val title = from?.takeIf { it.isNotBlank() } ?: "Có thư mới"
        val text = subject?.takeIf { it.isNotBlank() } ?: "(không tiêu đề)"
        val n = Notification.Builder(context, CH_MAIL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setSubText(email)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_EMAIL)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify("mail", "$email|$messageId".hashCode(), n)
        return true
    }

    /** Tài khoản cần đăng nhập lại: chỉ làm được trong app, nên báo một lần để người dùng mở app. */
    fun reauth(context: Context, email: String) {
        if (!canPost(context)) return
        val n = Notification.Builder(context, CH_STATUS)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Cần đăng nhập lại Google")
            .setContentText("$email: mở Gmail Assistant để cấp lại quyền đọc thư")
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify("reauth", email.hashCode(), n)
    }

    /** Thông báo thường trực bắt buộc của dịch vụ nền ban ngày (chế độ B). */
    fun serviceNotification(context: Context): Notification =
        Notification.Builder(context, CH_STATUS)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Đang theo dõi thư (ban ngày)")
            .setContentText("Kiểm Gmail định kỳ tới 22:00")
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .build()

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
