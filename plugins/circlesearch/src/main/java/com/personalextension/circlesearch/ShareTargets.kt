package com.personalextension.circlesearch

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Gửi ảnh vùng khoanh đi tìm (CTS-UC01/BR-3, BR-4). Lens và Gemini không có API công khai nhận ảnh: chỉ đi được
 * qua chia sẻ ảnh (ACTION_SEND) tới đúng màn nhận ảnh; chọn màn nào ở [ShareRoute].
 */
object ShareTargets {
    private const val MIME = "image/png"
    private const val DIR = "capture"

    fun lens(context: Context): Route = ShareRoute.lens(receivers(context), installed(context, ShareRoute.GOOGLE))

    fun gemini(context: Context): Route = ShareRoute.gemini(receivers(context), installed(context, ShareRoute.GEMINI))

    /** Màn nhận ảnh chia sẻ của app Google và Gemini trên máy */
    @Suppress("DEPRECATION")
    private fun receivers(context: Context): List<Receiver> {
        val pm = context.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_SEND).setType(MIME), 0)
            .map { it.activityInfo }
            .filter { it.packageName == ShareRoute.GOOGLE || it.packageName == ShareRoute.GEMINI }
            .map { Receiver(it.packageName, it.name, it.loadLabel(pm).toString()) }
    }

    @Suppress("DEPRECATION")
    private fun installed(context: Context, pkg: String): Boolean =
        try {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }

    /**
     * App không nhận ảnh chia sẻ ([Route.Paste]): chép ảnh vào bộ nhớ tạm, cho app đó quyền đọc ảnh, rồi mở app để
     * người dùng dán. Trả false nếu không mở được app.
     */
    fun copyAndOpen(context: Context, uri: Uri, pkg: String): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newUri(context.contentResolver, "Ảnh vùng khoanh", uri))
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    /**
     * Cắt vùng [box] (null = cả màn hình), ghi PNG vào bộ nhớ tạm riêng của app và trả đường dẫn cấp quyền đọc tạm.
     * Ảnh cũ bị xoá trước: chỉ giữ ảnh vừa gửi.
     */
    fun write(context: Context, screen: Bitmap, box: CropBox?): Uri {
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val crop = if (box == null) screen else Bitmap.createBitmap(screen, box.left, box.top, box.width, box.height)
        val file = File(dir, "circle-${System.currentTimeMillis()}.png")
        file.outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (crop !== screen) crop.recycle()
        return FileProvider.getUriForFile(context, authority(context), file)
    }

    /** Xoá ảnh tạm khi không còn cần (vd tắt tiện ích) */
    fun clear(context: Context) {
        File(context.cacheDir, DIR).listFiles()?.forEach { it.delete() }
    }

    /** [route] null = bảng chia sẻ của hệ thống */
    fun intent(uri: Uri, route: Route.Share?): Intent {
        val send = Intent(Intent.ACTION_SEND)
            .setType(MIME)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // ClipData để quyền đọc tạm đi theo cả khi hệ thống chuyển qua bảng chia sẻ
        send.clipData = ClipData.newRawUri(null, uri)
        if (route != null) {
            return if (route.activity != null) send.setComponent(ComponentName(route.pkg, route.activity)) else send.setPackage(route.pkg)
        }
        return Intent.createChooser(send, "Tìm vùng đã khoanh bằng")
    }

    private fun authority(context: Context) = context.packageName + ".circlesearch.files"
}
