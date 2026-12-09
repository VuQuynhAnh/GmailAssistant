package app.gmailassistant

/**
 * So phiên bản để cập nhật trong app (APP-UC01). CI đặt tag phát hành `poc-v<n>` và `versionCode = n`
 * cùng một số build, nên số ở đuôi tag so thẳng được với versionCode của bản đang cài.
 */
object UpdateVersion {
    private val TRAILING_NUMBER = Regex("(\\d+)$")

    fun codeFromTag(tag: String): Int? = TRAILING_NUMBER.find(tag.trim())?.value?.toIntOrNull()

    /** Không đọc được số bản thì coi như không có bản mới: thà không cập nhật còn hơn cài nhầm bản cũ. */
    fun isNewer(tag: String, installedCode: Long): Boolean =
        codeFromTag(tag)?.let { it > installedCode } ?: false

    fun errorMessage(httpCode: Int): String = when (httpCode) {
        401 -> "GitHub từ chối token (401): token sai hoặc đã hết hạn. Tạo token mới rồi dán lại."
        // Repo private trả 404 (không phải 403) khi token không được đọc repo
        404 -> "Không thấy bản phát hành (404): token chưa được cấp quyền đọc repo GmailAssistant, hoặc repo chưa có bản nào."
        403 -> "GitHub chặn tạm thời (403), thường do gọi quá nhiều lần. Thử lại sau."
        else -> "GitHub lỗi HTTP $httpCode. Thử lại sau."
    }

    fun shortNotes(body: String, max: Int = 600): String {
        val t = body.trim()
        return if (t.length <= max) t else t.take(max) + "…"
    }
}
