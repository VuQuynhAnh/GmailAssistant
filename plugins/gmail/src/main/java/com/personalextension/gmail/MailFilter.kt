package com.personalextension.gmail

/**
 * Thư nào được báo, xét theo nhãn Gmail của thư:
 * - Chỉ thư trong Hộp thư đến; bỏ tab Mạng xã hội, Quảng cáo; không bao giờ báo thư rác (NTF-UC01/BR-2).
 *   Tab Chính, Nội dung cập nhật, Diễn đàn đều được báo.
 * - Thư đã được đọc ở thiết bị khác trước lúc kiểm thì không báo (NTF-UC01/BR-3).
 */
object MailFilter {
    private val SKIP = setOf("SPAM", "TRASH", "CATEGORY_SOCIAL", "CATEGORY_PROMOTIONS")

    fun shouldNotify(labelIds: Collection<String>): Boolean =
        "INBOX" in labelIds && "UNREAD" in labelIds && labelIds.none { it in SKIP }
}
