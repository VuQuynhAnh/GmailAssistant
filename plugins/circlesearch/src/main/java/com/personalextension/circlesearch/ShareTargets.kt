package com.personalextension.circlesearch

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Gửi ảnh vùng khoanh đi tìm (CTS-UC01/BR-3, BR-4). Lens và Gemini không có API công khai nhận ảnh: chỉ đi được
 * qua chia sẻ ảnh (ACTION_SEND) tới đúng app, nên phải kiểm app có nhận không rồi mới cho bấm.
 */
object ShareTargets {
    /** App Google: Lens nằm trong app này */
    const val GOOGLE = "com.google.android.googlequicksearchbox"
    const val GEMINI = "com.google.android.apps.bard"
    private const val MIME = "image/png"
    private const val DIR = "capture"

    /** null nếu gửi được; không thì là lý do để hiện cạnh nút mờ */
    @Suppress("DEPRECATION")
    fun unavailableReason(context: Context, pkg: String, name: String): String? {
        val pm = context.packageManager
        try {
            pm.getPackageInfo(pkg, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            return "Chưa cài $name"
        }
        val receivers = pm.queryIntentActivities(Intent(Intent.ACTION_SEND).setType(MIME).setPackage(pkg), 0)
        return if (receivers.isEmpty()) "$name không nhận ảnh chia sẻ" else null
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

    /** [pkg] null = bảng chia sẻ của hệ thống */
    fun intent(uri: Uri, pkg: String?): Intent {
        val send = Intent(Intent.ACTION_SEND)
            .setType(MIME)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // ClipData để quyền đọc tạm đi theo cả khi hệ thống chuyển qua bảng chia sẻ
        send.clipData = ClipData.newRawUri(null, uri)
        if (pkg != null) return send.setPackage(pkg)
        return Intent.createChooser(send, "Tìm vùng đã khoanh bằng")
    }

    private fun authority(context: Context) = context.packageName + ".circlesearch.files"
}
