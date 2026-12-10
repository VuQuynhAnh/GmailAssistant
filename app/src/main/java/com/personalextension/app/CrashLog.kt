package com.personalextension.app

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Ghi lỗi gần nhất (APP-UC02): máy dev không đọc được log của điện thoại, nên khi app bị Android đóng vì lỗi
 * ("… tiếp tục dừng") thì lưu stack trace vào bộ nhớ riêng của app để người dùng chép gửi người sửa.
 * Chỉ giữ một lỗi (lỗi sau đè lỗi trước), không gửi đi đâu.
 */
object CrashLog {
    private const val FILE = "last-crash.txt"
    const val MAX_CHARS = 8_000

    /** Gắn một lần lúc process khởi động; vẫn chuyển lỗi cho bộ xử lý cũ để Android đóng app như bình thường. */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                val version = try {
                    app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?"
                } catch (_: Exception) {
                    "?"
                }
                File(app.filesDir, FILE).writeText(format(time, version, thread.name, error.stackTraceToString()))
            } catch (_: Throwable) {
                // Ghi hỏng thì thôi, không được che lỗi gốc
            }
            previous?.uncaughtException(thread, error)
        }
    }

    private val EMAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val TOKEN = Regex("ya29\\.[A-Za-z0-9._-]+|Bearer\\s+\\S+")

    /**
     * Che địa chỉ email và chuỗi giống access token Google trong lời lỗi (APP-UC02/BR-3): người dùng chép bản ghi gửi
     * đi, mà lời lỗi của thư viện có thể kèm dữ liệu đó. Vị trí lỗi trong code giữ nguyên.
     */
    fun redact(text: String): String = TOKEN.replace(EMAIL.replace(text, "<email>"), "<token>")

    /** Nội dung lưu: dòng đầu là giờ, phiên bản, luồng; sau là stack trace đã che dữ liệu riêng, cắt cho vừa [MAX_CHARS]. */
    fun format(time: String, version: String, thread: String, stackTrace: String): String {
        val text = "$time · bản $version · luồng $thread\n${redact(stackTrace)}"
        return if (text.length <= MAX_CHARS) text else text.take(MAX_CHARS) + "\n…(đã cắt bớt)"
    }

    fun read(context: Context): String? =
        File(context.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    fun clear(context: Context) {
        File(context.filesDir, FILE).delete()
    }
}
