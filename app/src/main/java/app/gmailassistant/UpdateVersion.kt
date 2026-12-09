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
        404 -> "Chưa có bản phát hành (404): repo ${Updater.RELEASE_REPO} chưa tạo, chưa để công khai, " +
            "hoặc CI chưa đẩy bản nào (xem README, mục Cập nhật ngay trong app)."
        // GitHub cho mỗi địa chỉ mạng hỏi 60 lần/giờ khi không đăng nhập
        403, 429 -> "GitHub giới hạn số lần hỏi ($httpCode), thử lại sau ít phút."
        else -> "GitHub lỗi HTTP $httpCode. Thử lại sau."
    }

    fun shortNotes(body: String, max: Int = 600): String {
        val t = body.trim()
        return if (t.length <= max) t else t.take(max) + "…"
    }
}
