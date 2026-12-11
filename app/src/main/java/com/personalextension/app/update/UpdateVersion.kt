package com.personalextension.app.update

/**
 * So phiên bản để cập nhật trong app (APP-UC01). CI đặt tag phát hành `pex-v<n>` và `versionCode = n`
 * cùng một số build, nên số ở đuôi tag so thẳng được với versionCode của bản đang cài.
 */
object UpdateVersion {
    private val TRAILING_NUMBER = Regex("(\\d+)$")

    fun codeFromTag(tag: String): Int? = TRAILING_NUMBER.find(tag.trim())?.value?.toIntOrNull()

    /** Không đọc được số bản thì coi như không có bản mới: thà không cập nhật còn hơn cài nhầm bản cũ. */
    fun isNewer(tag: String, installedCode: Long): Boolean =
        codeFromTag(tag)?.let { it > installedCode } ?: false

    fun errorMessage(httpCode: Int): String = when (httpCode) {
        // Lúc kiểm bản mới, 404 đã báo là "Chưa có bản mới"; tới đây là lúc tải tệp APK
        404 -> "Không tìm thấy tệp trên ${Updater.RELEASE_REPO} (404). Thử lại sau."
        // GitHub cho mỗi địa chỉ mạng hỏi 60 lần/giờ khi không đăng nhập
        403, 429 -> "GitHub giới hạn số lần hỏi ($httpCode), thử lại sau ít phút."
        else -> "GitHub lỗi HTTP $httpCode. Thử lại sau."
    }

    /** Những gì đọc được từ tệp APK vừa tải; [certs] là mã băm SHA-256 của chứng chỉ ký, rỗng khi máy không đọc được. */
    data class Downloaded(
        val packageName: String?,
        val versionCode: Long?,
        val certs: Set<String>,
        val size: Long,
        val sha256: String,
    )

    /**
     * Lý do không được cài tệp vừa tải, `null` khi được cài (APP-UC01/BR-6). Chặn tệp bị tráo hoặc hỏng trên đường
     * tải (kích thước, mã băm GitHub ghi cho tệp), tệp không phải app này, bản không mới hơn (chống cài lại bản cũ có lỗ
     * hổng), và khác khoá ký. Thiếu thông tin để so (GitHub không ghi mã băm, máy không đọc được chứng chỉ) thì không
     * chặn: Android vẫn tự từ chối bản khác khoá ký.
     */
    fun rejectReason(
        apk: Downloaded,
        appPackage: String,
        installedCode: Long,
        installedCerts: Set<String>,
        releaseSize: Long,
        releaseSha256: String?,
    ): String? = when {
        releaseSize > 0 && apk.size != releaseSize -> "Tệp tải về không đủ hoặc bị đổi (sai kích thước). Thử lại sau."
        releaseSha256 != null && !releaseSha256.equals(apk.sha256, ignoreCase = true) ->
            "Tệp tải về bị hỏng hoặc bị tráo (sai mã kiểm tra). Đã huỷ cài, thử lại sau."
        apk.packageName != appPackage -> "Tệp tải về không phải Personal Extension. Đã huỷ cài."
        apk.versionCode == null || apk.versionCode <= installedCode -> "Tệp tải về không mới hơn bản đang cài. Đã huỷ cài."
        apk.certs.isNotEmpty() && installedCerts.isNotEmpty() && apk.certs != installedCerts ->
            "Tệp tải về khác khoá ký với bản đang cài. Đã huỷ cài."
        else -> null
    }

    private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")

    /** Mã băm GitHub ghi cho tệp phát hành, dạng `sha256:<64 ký tự hex>`; dạng khác hoặc không có → `null`. */
    fun sha256FromDigest(digest: String?): String? =
        digest?.trim()?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
            ?.takeIf { SHA256_HEX.matches(it) }?.lowercase()

    /** Ghi chú một bản phát hành: [tag] dạng `pex-v<n>`, [body] nguyên văn GitHub trả về. */
    data class Notes(val tag: String, val body: String)

    /** Mục "Có gì mới": [lines] hiện ra, [more] số dòng bị cắt bớt. */
    data class Changes(val lines: List<String>, val more: Int)

    /** CI ghi tóm tắt cho người dùng giữa hai dấu này; phần sau (cách cài, SHA-1) chỉ dành cho trang GitHub. */
    private const val CHANGES_START = "<!-- PEX:CHANGES -->"
    private const val CHANGES_END = "<!-- /PEX:CHANGES -->"

    /**
     * "Có gì mới" khi cập nhật (APP-UC01/BR-3): gộp tóm tắt của mọi bản mới hơn bản đang cài (có thể bỏ qua nhiều
     * bản mới cập nhật một lần), bản mới trước, bỏ dòng trùng, tối đa [max] dòng. Chỉ đọc khối tóm tắt, không bao giờ
     * hiện thông số kỹ thuật; bản không có khối (0.2.46 trở về trước) hay tag không đọc được số thì bỏ qua.
     */
    fun changesSince(releases: List<Notes>, installedCode: Long, max: Int = 8): Changes {
        val lines = releases
            .mapNotNull { r -> codeFromTag(r.tag)?.takeIf { it > installedCode }?.let { it to r.body } }
            .sortedByDescending { it.first }
            .flatMap { changeLines(it.second) }
            .distinct()
        return Changes(lines.take(max), (lines.size - max).coerceAtLeast(0))
    }

    /** Các dòng "- …" trong khối tóm tắt; không có khối thì rỗng. */
    private fun changeLines(body: String): List<String> {
        val start = body.indexOf(CHANGES_START)
        if (start < 0) return emptyList()
        val end = body.indexOf(CHANGES_END, start)
        if (end < 0) return emptyList()
        return body.substring(start + CHANGES_START.length, end).lines()
            .map { it.trim() }
            .filter { it.startsWith("- ") }
            .map { it.removePrefix("- ").trim() }
            .filter { it.isNotEmpty() }
    }
}
