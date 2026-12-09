package app.gmailassistant

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * SHA-1 của khoá ký bản đang cài: đúng chuỗi cần dán vào OAuth client Android trong Google Cloud.
 * Hiện ngay trong app để người dùng khỏi phải tìm trong log CI.
 */
object SigningInfo {
    @Suppress("DEPRECATION")
    fun sha1(context: Context): String? = try {
        val pm = context.packageManager
        val signers = if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
        } else {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        signers?.firstOrNull()?.let { hex(MessageDigest.getInstance("SHA-1").digest(it.toByteArray())) }
    } catch (e: Exception) {
        null
    }

    fun hex(bytes: ByteArray): String = bytes.joinToString(":") { "%02X".format(it) }
}
