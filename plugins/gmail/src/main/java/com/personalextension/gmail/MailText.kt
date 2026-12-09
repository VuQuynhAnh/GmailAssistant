package com.personalextension.gmail

/** Chuẩn bị chữ hiển thị trên thông báo thư từ dữ liệu Gmail trả về (header From, đoạn trích). */
object MailText {
    /**
     * Tên người gửi từ header `From` (`"Tên" <địa chỉ>`): có tên thì lấy tên, không thì lấy địa chỉ.
     * Gmail API đã giải mã sẵn header mã hoá kiểu RFC 2047. Header rỗng → `null`.
     */
    fun senderName(from: String?): String? {
        val raw = from?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val lt = raw.lastIndexOf('<')
        val name = (if (lt >= 0) raw.substring(0, lt) else "").trim().trim('"').trim()
        if (name.isNotEmpty()) return name
        val address = if (lt >= 0) raw.substring(lt + 1).substringBefore('>') else raw
        return address.trim().ifEmpty { null }
    }

    /** Chữ cái hoặc chữ số đầu tiên, viết hoa, cho ảnh đại diện tròn; không có thì "?". */
    fun initial(name: String): String =
        name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"

    /** Mỗi người gửi luôn cùng một màu ảnh đại diện, để nhận ra nhanh trên thanh thông báo. */
    fun colorIndex(name: String, paletteSize: Int): Int = Math.floorMod(name.hashCode(), paletteSize)

    private val ENTITY = Regex("&(#[0-9]+|#[xX][0-9a-fA-F]+|amp|lt|gt|quot|apos|nbsp);")

    /** Gmail trả đoạn trích (snippet) đã mã hoá ký tự HTML (`&#39;`, `&amp;`…); giải mã để hiện đúng chữ. */
    fun decodeEntities(text: String): String = ENTITY.replace(text) { m ->
        when (val e = m.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> {
                val code = if (e.startsWith("#x") || e.startsWith("#X")) e.substring(2).toIntOrNull(16) else e.substring(1).toIntOrNull()
                if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
            }
        }
    }

    /**
     * Link Gmail web mở đúng một thư (NTF-UC01/BR-6): app Gmail Android không cho app khác mở thẳng một thư, nên nút
     * "Xem thư" mở link này bằng trình duyệt. `authuser` chọn đúng tài khoản khi trình duyệt đăng nhập nhiều tài khoản.
     * [messageId] là id thư của Gmail API (chuỗi hex). Thiếu địa chỉ hoặc id không phải hex (vd thông báo thử) → `null`.
     */
    fun webUrl(email: String, messageId: String): String? {
        if (email.isBlank() || messageId.isEmpty() || !messageId.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return "https://mail.google.com/mail/?authuser=" + java.net.URLEncoder.encode(email, "UTF-8") + "#all/" + messageId
    }
}

