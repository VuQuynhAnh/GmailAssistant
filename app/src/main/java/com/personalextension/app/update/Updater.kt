package com.personalextension.app.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Cập nhật cả app (mọi tiện ích) lên bản mới nhất ngay trong app (APP-UC01): hỏi GitHub Releases của repo công khai
 * PersonalExtension, tải APK rồi giao cho trình cài đặt của Android cài đè. Không cần token.
 * Cùng khoá ký nên dữ liệu và quyền giữ nguyên.
 */
object Updater {
    /** CI phát hành APK ở chính repo mã nguồn (công khai) sau mỗi lần build. */
    const val RELEASE_REPO = "VuQuynhAnh/PersonalExtension"
    private const val APK_NAME = "personalextension.apk"

    /** [sha256]: mã băm GitHub ghi cho tệp APK (`digest` của asset), `null` khi GitHub không ghi. */
    data class Release(
        val tag: String,
        val title: String,
        val notes: String,
        val assetUrl: String,
        val size: Long,
        val sha256: String? = null,
    )

    /** Tệp tải về không qua được bước kiểm trước khi cài (APP-UC01/BR-6); [message] là lời báo cho người dùng. */
    class RejectedApk(message: String) : Exception(message)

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
            var sha256: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name") == APK_NAME) {
                        url = a.optString("browser_download_url")
                        size = a.optLong("size")
                        sha256 = UpdateVersion.sha256FromDigest(a.optString("digest", ""))
                    }
                }
            }
            return Release(
                tag = json.optString("tag_name"),
                title = json.optString("name"),
                notes = json.optString("body"),
                assetUrl = url ?: throw IllegalStateException("no_apk"),
                size = size,
                sha256 = sha256,
            )
        }
    }

    /**
     * Ghi chú các bản phát hành gần đây (tối đa 30) để tóm tắt "Có gì mới" từ bản đang cài (APP-UC01/BR-3). Chỉ gọi khi
     * đã thấy bản mới. Gọi trên luồng IO. Không đọc được (mạng, giới hạn GitHub) thì rỗng: thiếu tóm tắt không được
     * chặn cập nhật.
     */
    fun recentNotes(): List<UpdateVersion.Notes> = try {
        http.newCall(request("https://api.github.com/repos/$RELEASE_REPO/releases?per_page=30", "application/vnd.github+json"))
            .execute().use { res ->
                if (!res.isSuccessful) {
                    emptyList()
                } else {
                    val list = JSONArray(res.body?.string() ?: "[]")
                    (0 until list.length()).map { i ->
                        val r = list.getJSONObject(i)
                        UpdateVersion.Notes(r.optString("tag_name"), r.optString("body"))
                    }
                }
            }
    } catch (e: IOException) {
        emptyList()
    } catch (e: JSONException) {
        emptyList()
    }

    /**
     * Tải APK vào bộ nhớ đệm riêng của app (link công khai, GitHub tự chuyển hướng sang máy chủ lưu file), băm SHA-256
     * trong lúc tải rồi kiểm trước khi trả về (APP-UC01/BR-6): không qua thì xoá tệp và ném [RejectedApk].
     */
    fun download(context: Context, release: Release, onProgress: (Int) -> Unit): File {
        val file = File(context.cacheDir, "update.apk")
        val digest = MessageDigest.getInstance("SHA-256")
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
                        digest.update(buf, 0, n)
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
        val reason = verify(context, file, release, digest.digest().toHex())
        if (reason != null) {
            file.delete()
            throw RejectedApk(reason)
        }
        return file
    }

    /** Đọc package, số bản, chứng chỉ ký của tệp vừa tải và của bản đang cài rồi so (APP-UC01/BR-6). */
    private fun verify(context: Context, apk: File, release: Release, sha256: String): String? {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(apk.path, flags)
        val installed = pm.getPackageInfo(context.packageName, flags)
        val downloaded = UpdateVersion.Downloaded(
            packageName = archive?.packageName,
            versionCode = archive?.let { versionCode(it) },
            certs = certs(archive),
            size = apk.length(),
            sha256 = sha256,
        )
        return UpdateVersion.rejectReason(
            downloaded, context.packageName, versionCode(installed), certs(installed), release.size, release.sha256,
        )
    }

    @Suppress("DEPRECATION")
    private fun versionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    /** Mã băm SHA-256 các chứng chỉ ký; máy không đọc được (vài bản Android với tệp chưa cài) → rỗng. */
    @Suppress("DEPRECATION")
    private fun certs(info: PackageInfo?): Set<String> {
        val signatures = when {
            info == null -> null
            Build.VERSION.SDK_INT >= 28 -> info.signingInfo?.apkContentsSigners
            else -> info.signatures
        } ?: return emptySet()
        val sha = MessageDigest.getInstance("SHA-256")
        return signatures.map { sha.digest(it.toByteArray()).toHex() }.toSet()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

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
