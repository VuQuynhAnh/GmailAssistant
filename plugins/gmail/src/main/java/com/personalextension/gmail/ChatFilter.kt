package com.personalextension.gmail

/**
 * Tin Google Chat nào được báo, theo cài đặt thông báo từng phòng của người dùng trong Google Chat (NTF-UC01/BR-4):
 * - tin nhắn riêng: luôn báo;
 * - phòng nhóm: «Tất cả» báo mọi tin, «Cuộc trò chuyện chính» chỉ tin mở chủ đề (trả lời trong chủ đề thì khi được nhắc),
 *   «Chỉ khi nhắc tới bạn» chỉ tin @nhắc mình hoặc @mọi người, «Tắt» không báo;
 * - phòng đã tắt tiếng: không báo, bất kể cài đặt trên;
 * - tin do chính mình gửi, tin đã đọc ở thiết bị khác (NTF-UC01/BR-3): không báo.
 */
object ChatFilter {
    const val DM = "DIRECT_MESSAGE"
    const val SPACE = "SPACE"

    // Giá trị notificationSetting của Chat API
    const val ALL = "ALL"
    const val MAIN = "MAIN_CONVERSATIONS"
    const val FOR_YOU = "FOR_YOU"
    const val OFF = "OFF"

    /** Tên người dùng Chat API đặt cho @mọi người trong phòng. */
    const val MENTION_ALL = "users/all"

    /** Phần của một tin cần để quyết có báo không; [mentions] là tên người dùng (`users/…`) được @nhắc. */
    data class Msg(
        val name: String,
        val spaceType: String,
        val sender: String,
        val createTimeMs: Long,
        val threadReply: Boolean,
        val mentions: List<String>,
    )

    /**
     * [level] `null` khi không đọc được cài đặt của phòng: khi đó vẫn báo, vì mục tiêu của app là không bỏ lỡ tin.
     * [me] `null` khi chưa biết mình là ai trong Chat: không lọc được tin mình gửi hay tin @nhắc riêng mình.
     * [readUpToMs]: mốc đã đọc của phòng; tin tạo trước hoặc đúng mốc này coi như đã đọc.
     */
    fun shouldNotify(m: Msg, level: String?, muted: Boolean, me: String?, readUpToMs: Long): Boolean {
        if (muted) return false
        if (me != null && m.sender == me) return false
        if (m.createTimeMs <= readUpToMs) return false
        if (m.spaceType == DM) return true
        val mentioned = MENTION_ALL in m.mentions || (me != null && me in m.mentions)
        return when (level) {
            ALL -> true
            MAIN -> !m.threadReply || mentioned
            FOR_YOU -> mentioned
            OFF -> false
            else -> true
        }
    }

    /** Google Chat API chỉ có cho tài khoản Google Workspace, không cho Gmail cá nhân. */
    fun isWorkspace(email: String): Boolean {
        val domain = email.substringAfterLast("@", "").lowercase()
        return domain.isNotEmpty() && domain != "gmail.com" && domain != "googlemail.com"
    }
}
