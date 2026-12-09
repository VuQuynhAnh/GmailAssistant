package com.personalextension.circlesearch

/** Một màn nhận ảnh chia sẻ (ACTION_SEND image) có trên máy */
data class Receiver(val pkg: String, val activity: String, val label: String)

/** Cách gửi ảnh vùng khoanh tới một nơi tìm (CTS-UC01/BR-3) */
sealed class Route {
    /** Chia sẻ thẳng tới [activity] của [pkg]; [activity] null = để Android chọn trong [pkg] */
    data class Share(val pkg: String, val activity: String?) : Route()

    /** App có trên máy nhưng không nhận ảnh chia sẻ: chép ảnh vào bộ nhớ tạm rồi mở app để dán */
    data class Paste(val pkg: String) : Route()

    data class Unavailable(val reason: String) : Route()
}

/**
 * Chọn đường gửi tới Lens, Gemini từ danh sách màn nhận ảnh trên máy. Không có API công khai nhận ảnh, và tuỳ máy
 * chỗ nhận ảnh nằm ở app khác nhau: Lens nằm trong app Google; "Chia sẻ sang Gemini" có máy nằm trong app Gemini, có
 * máy nằm trong app Google (app Gemini chỉ là lối tắt mở Gemini của app Google).
 */
object ShareRoute {
    /** App Google: Lens nằm trong app này */
    const val GOOGLE = "com.google.android.googlequicksearchbox"
    const val GEMINI = "com.google.android.apps.bard"

    fun lens(receivers: List<Receiver>, googleInstalled: Boolean): Route {
        if (!googleInstalled) return Route.Unavailable("Chưa cài app Google")
        val own = receivers.filter { it.pkg == GOOGLE }
        if (own.isEmpty()) return Route.Unavailable("App Google không nhận ảnh chia sẻ")
        // App Google có nhiều màn nhận ảnh (Lens, Gemini…): chọn đúng Lens; không thấy thì để Android hỏi
        return Route.Share(GOOGLE, own.firstOrNull { it.label.contains("Lens", ignoreCase = true) }?.activity)
    }

    fun gemini(receivers: List<Receiver>, geminiInstalled: Boolean): Route {
        val pick = receivers.firstOrNull { it.pkg == GEMINI }
            ?: receivers.firstOrNull { it.pkg == GOOGLE && it.label.contains("Gemini", ignoreCase = true) }
        if (pick != null) return Route.Share(pick.pkg, pick.activity)
        if (geminiInstalled) return Route.Paste(GEMINI)
        return Route.Unavailable("Chưa cài Gemini")
    }
}
