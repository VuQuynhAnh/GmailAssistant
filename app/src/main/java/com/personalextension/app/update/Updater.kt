package com.personalextension.app.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Cập nhật cả app (mọi tiện ích) lên bản mới nhất ngay trong app (APP-UC01): hỏi GitHub Releases của repo công khai
 * chỉ chứa APK (mã nguồn vẫn ở repo private), tải APK rồi giao cho trình cài đặt của Android cài đè. Không cần token.
 * Cùng khoá ký nên dữ liệu và quyền giữ nguyên.
 */
object Updater {
    /** CI đẩy APK sang đây sau mỗi lần build. */
    const val RELEASE_REPO = "VuQuynhAnh/PersonalExtension-releases"
    private const val APK_NAME = "personalextension.apk"

    data class Release(val tag: String, val title: String, val notes: String, val assetUrl: String, val size: Long)

    class GithubError(val code: Int) : Exception("HTTP $code")

    /** Lời nhắn của bước cài (từ [InstallReceiver]) cho màn hình đang mở. */
    val installMessage = MutableStateFlow<String?>(null)

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    @Suppress("DEPRECATION")
    fun installedVersionCode(context: Context): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    fun installedVersionName(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"

    private fun request(url: String, accept: String) = Request.Builder()
        .url(url)
        .header("Accept", accept)
        .header("X-GitHub-Api-Version", "2022-11-28")
        .header("User-Agent", "PersonalExtension-Updater")
        .build()

    /** Bản phát hành mới nhất. Gọi trên luồng IO. */
    fun latest(): Release {
        val req = request("https://api.github.com/repos/$RELEASE_REPO/releases/latest", "application/vnd.github+json")
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw GithubError(res.code)
            val json = JSONObject(res.body?.string() ?: "{}")
            val assets = json.optJSONArray("assets")
            var url: String? = null
            var size = 0L
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name") == APK_NAME) {
                        url = a.optString("browser_download_url")
                        size = a.optLong("size")
                    }
                }
            }
            return Release(
                tag = json.optString("tag_name"),
                title = json.optString("name"),
                notes = json.optString("body"),
                assetUrl = url ?: throw IllegalStateException("no_apk"),
                size = size,
            )
        }
    }

    /** Tải APK vào bộ nhớ đệm riêng của app (link công khai, GitHub tự chuyển hướng sang máy chủ lưu file). */
    fun download(context: Context, release: Release, onProgress: (Int) -> Unit): File {
        val file = File(context.cacheDir, "update.apk")
        http.newCall(request(release.assetUrl, "application/octet-stream")).execute().use { res ->
            if (!res.isSuccessful) throw GithubError(res.code)
            val body = res.body ?: throw IllegalStateException("empty")
            val total = if (release.size > 0) release.size else body.contentLength()
            body.byteStream().use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastPercent = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val p = (done * 100 / total).toInt()
                            if (p != lastPercent) {
                                lastPercent = p
                                onProgress(p)
                            }
                        }
                    }
                }
            }
        }
        return file
    }

    /** Giao APK cho trình cài đặt của Android; kết quả về [InstallReceiver]. */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            // Được hệ thống cho phép (app là bên cài bản đang chạy) thì cài không cần hỏi; không thì vẫn hỏi xác nhận
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite(APK_NAME, 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // Hệ thống ghi kết quả vào intent này nên PendingIntent phải sửa được (MUTABLE)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val callback = PendingIntent.getBroadcast(context, sessionId, Intent(context, InstallReceiver::class.java), flags)
            session.commit(callback.intentSender)
        }
    }
}
