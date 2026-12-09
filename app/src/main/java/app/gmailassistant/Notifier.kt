package app.gmailassistant

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import java.time.LocalDateTime

object Notifier {
    const val CH_MAIL = "mail"
    private const val CH_STATUS = "status"
    const val SERVICE_ID = 1
    private const val GMAIL_PACKAGE = "com.google.android.gm"
    private const val TAG_MAIL = "mail"
    private const val TAG_SUMMARY = "mail-summary"
    private const val TAG_BLOCKED = "admin-blocked"

    /** Màu nhấn của app (xanh của icon), cho tên app và nút trên thông báo. */
    const val ACCENT = 0xFF1A73E8.toInt()

    /** Bảng màu ảnh đại diện người gửi: đủ tương phản với chữ trắng. */
    private val AVATAR_COLORS = intArrayOf(
        0xFF1A73E8.toInt(), 0xFFD93025.toInt(), 0xFF188038.toInt(),
        0xFFE37400.toInt(), 0xFF9334E6.toInt(), 0xFF007B83.toInt(),
    )

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_MAIL, "Thư mới", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Mỗi thư mới cần báo một thông báo"
                // Màn hình khoá theo cài đặt ẩn nội dung nhạy cảm của Android (NTF-UC01/BR-5)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_STATUS, "Trạng thái theo dõi", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Cần cấp lại quyền, dịch vụ nền đang chạy"
            },
        )
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Trang cài đặt của kênh "Thư mới": ColorOS thường tắt sẵn thông báo nổi và thông báo màn khoá cho app mới cài. */
    fun channelSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, CH_MAIL)

    /**
     * Báo các thư mới của một tài khoản trong một lần kiểm (NTF-UC01/BR-1, BR-5, BR-6):
     * - tiêu đề là tên người gửi, dòng chính là tiêu đề thư, mở rộng ra thì thấy thêm đoạn trích;
     * - thiếu người gửi hay tiêu đề vẫn báo, vì ưu tiên phát được thông báo;
     * - bấm vào mở app Gmail; Gmail Assistant không tự hiển thị nội dung;
     * - thư của cùng tài khoản gom thành nhóm. Nhiều thư một lúc (vd thư dồn trong giờ nghỉ) thì các thư lẻ
     *   im lặng, chỉ thông báo tóm tắt "n thư mới" kêu một lần.
     * Trả về số thư đã báo (0 khi chưa có quyền thông báo).
     */
    fun mails(context: Context, email: String, metas: List<GmailApi.Meta>): Int {
        if (metas.isEmpty() || !canPost(context)) return 0
        val batch = metas.size > 1
        metas.forEach { post(context, email, it.id, it.from, it.subject, it.snippet, it.internalDate, silent = batch) }
        postGroupSummary(context, email, alert = batch)
        return metas.size
    }

    /** Thông báo thử với dữ liệu giả, để xem cách hiển thị và quyền thông báo mà không cần thư thật (NTF-UC02/BR-7). */
    fun test(context: Context): Boolean = post(
        context,
        email = "thông báo thử",
        messageId = "test",
        from = "Người gửi thử <thu@example.com>",
        subject = "Đây là thông báo thử của Gmail Assistant",
        snippet = "Thấy thông báo này nổi lên đầu màn hình và trên màn khoá là cài đặt thông báo đã ổn.",
        receivedAt = System.currentTimeMillis(),
        silent = false,
    )

    private fun post(
        context: Context,
        email: String,
        messageId: String,
        from: String?,
        subject: String?,
        snippet: String?,
        receivedAt: Long,
        silent: Boolean,
    ): Boolean {
        if (!canPost(context)) return false
        val nm = context.getSystemService(NotificationManager::class.java)
        val sender = MailText.senderName(from) ?: "Người gửi không rõ"
        val title = subject?.takeIf { it.isNotBlank() } ?: "(không tiêu đề)"
        val excerpt = snippet?.let { MailText.decodeEntities(it).trim() }?.takeIf { it.isNotEmpty() }
        val group = "mail:$email"

        val n = Notification.Builder(context, CH_MAIL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(ACCENT)
            .setLargeIcon(avatar(context, sender))
            .setContentTitle(sender)
            .setContentText(title)
            .setSubText(email)
            .setStyle(
                Notification.BigTextStyle()
                    .setBigContentTitle(sender)
                    .bigText(if (excerpt != null) "$title\n$excerpt" else title),
            )
            .setWhen(if (receivedAt > 0) receivedAt else System.currentTimeMillis())
            .setShowWhen(true)
            .setCategory(Notification.CATEGORY_EMAIL)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion(context, "Có thư mới", email))
            .setGroup(group)
            // Trong nhóm: thư lẻ im lặng khi báo gộp, để tóm tắt kêu thay
            .setGroupAlertBehavior(if (silent) Notification.GROUP_ALERT_SUMMARY else Notification.GROUP_ALERT_ALL)
            .setContentIntent(openGmail(context, messageId.hashCode()))
            .setAutoCancel(true)
            .build()
        nm.notify(TAG_MAIL, "$email|$messageId".hashCode(), n)
        return true
    }

    /**
     * Từ hai thư trở lên của một tài khoản: một thông báo tóm tắt "n thư mới" liệt kê người gửi và tiêu đề.
     * [alert]: tóm tắt kêu (báo gộp); không thì im vì thư lẻ vừa kêu rồi.
     */
    private fun postGroupSummary(context: Context, email: String, alert: Boolean) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val group = "mail:$email"
        val items = nm.activeNotifications.filter {
            it.tag == TAG_MAIL && it.notification.group == group &&
                (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
        }
        if (items.size < 2) return
        val style = Notification.InboxStyle().setSummaryText(email)
        items.sortedByDescending { it.notification.`when` }.take(6).forEach {
            val ex = it.notification.extras
            style.addLine("${ex.getCharSequence(Notification.EXTRA_TITLE) ?: ""}  ${ex.getCharSequence(Notification.EXTRA_TEXT) ?: ""}")
        }
        val text = "${items.size} thư mới"
        val summary = Notification.Builder(context, CH_MAIL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(ACCENT)
            .setContentTitle(text)
            .setContentText(email)
            .setSubText(email)
            .setStyle(style)
            .setCategory(Notification.CATEGORY_EMAIL)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion(context, text, email))
            .setGroup(group)
            .setGroupSummary(true)
            .setGroupAlertBehavior(if (alert) Notification.GROUP_ALERT_SUMMARY else Notification.GROUP_ALERT_CHILDREN)
            .setContentIntent(openGmail(context, group.hashCode()))
            .setAutoCancel(true)
            .build()
        nm.notify(TAG_SUMMARY, email.hashCode(), summary)
    }

    /** Bản hiện trên màn khoá khi Android ẩn nội dung nhạy cảm: không lộ người gửi hay tiêu đề. */
    private fun publicVersion(context: Context, title: String, email: String): Notification =
        Notification.Builder(context, CH_MAIL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(ACCENT)
            .setContentTitle(title)
            .setContentText(email)
            .build()

    /** Ảnh đại diện tròn có chữ cái đầu của người gửi, màu cố định theo người gửi. */
    private fun avatar(context: Context, name: String): Icon {
        val size = (48 * context.resources.displayMetrics.density).toInt().coerceAtLeast(48)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = AVATAR_COLORS[MailText.colorIndex(name, AVATAR_COLORS.size)]
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.color = Color.WHITE
        paint.textSize = size * 0.45f
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        val baseline = size / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(MailText.initial(name), size / 2f, baseline, paint)
        return Icon.createWithBitmap(bmp)
    }

    private fun openGmail(context: Context, requestCode: Int): PendingIntent {
        val open = context.packageManager.getLaunchIntentForPackage(GMAIL_PACKAGE)
            ?: Intent(context, MainActivity::class.java)
        return PendingIntent.getActivity(
            context, requestCode, open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    /** Tài khoản cần cấp lại quyền: chỉ làm được trong app, nên báo một lần để người dùng mở app. */
    fun reauth(context: Context, email: String) {
        if (!canPost(context)) return
        val n = Notification.Builder(context, CH_STATUS)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(ACCENT)
            .setContentTitle("Cần cấp lại quyền đọc thư")
            .setContentText(email)
            .setStyle(Notification.BigTextStyle().bigText("$email\nMở Gmail Assistant → tab Tài khoản → Cấp lại."))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify("reauth", email.hashCode(), n)
    }

    /** IT công ty chặn app đọc Gmail của tài khoản: báo một lần để người dùng biết vì sao không còn thông báo thư. */
    fun adminBlocked(context: Context, email: String) {
        if (!canPost(context)) return
        val n = Notification.Builder(context, CH_STATUS)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(ACCENT)
            .setContentTitle("IT công ty đã chặn quyền đọc thư")
            .setContentText(email)
            .setStyle(
                Notification.BigTextStyle().bigText(
                    "$email\nQuản trị viên Google Workspace không cho app đọc Gmail của tài khoản này, chỉ IT mở lại được. " +
                        "App đã ngừng tự kiểm tài khoản này; bấm Kiểm ngay hoặc Cấp lại quyền trong app để thử lại.",
                ),
            )
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(TAG_BLOCKED, email.hashCode(), n)
    }

    fun cancelAdminBlocked(context: Context, email: String) =
        context.getSystemService(NotificationManager::class.java).cancel(TAG_BLOCKED, email.hashCode())

    /** Thông báo thường trực bắt buộc của dịch vụ nền trong giờ thông báo (chế độ B). */
    fun serviceNotification(context: Context): Notification =
        Notification.Builder(context, CH_STATUS)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(ACCENT)
            .setContentTitle("Đang theo dõi thư")
            .setContentText(serviceText(context))
            .setShowWhen(false)
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .build()

    private fun serviceText(context: Context): String {
        val prefs = Prefs(context)
        val end = prefs.schedule.currentEnd(LocalDateTime.now())
        val until = if (end != null) " tới %02d:%02d".format(end.hour, end.minute) else ""
        return "Kiểm mỗi ${prefs.dayMinutes} phút$until"
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
