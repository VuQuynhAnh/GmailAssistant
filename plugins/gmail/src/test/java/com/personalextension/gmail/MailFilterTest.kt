package com.personalextension.gmail

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MailFilterTest {
    @Test
    fun `thư chưa đọc ở tab Chính, Cập nhật, Diễn đàn được báo`() {
        // SC: NTF-UC01-SC1
        assertTrue(MailFilter.shouldNotify(listOf("INBOX", "UNREAD", "CATEGORY_PERSONAL")))
        assertTrue(MailFilter.shouldNotify(listOf("INBOX", "UNREAD", "CATEGORY_UPDATES")))
        assertTrue(MailFilter.shouldNotify(listOf("INBOX", "UNREAD", "CATEGORY_FORUMS")))
        assertTrue(MailFilter.shouldNotify(listOf("INBOX", "UNREAD", "IMPORTANT")))
    }

    @Test
    fun `tab Quảng cáo và Mạng xã hội không báo`() {
        // SC: NTF-UC01-SC2
        assertFalse(MailFilter.shouldNotify(listOf("INBOX", "UNREAD", "CATEGORY_PROMOTIONS")))
        assertFalse(MailFilter.shouldNotify(listOf("INBOX", "UNREAD", "CATEGORY_SOCIAL")))
    }

    @Test
    fun `thư rác, thùng rác, ngoài hộp thư đến, đã đọc không báo`() {
        assertFalse(MailFilter.shouldNotify(listOf("SPAM", "UNREAD")))
        assertFalse(MailFilter.shouldNotify(listOf("INBOX", "UNREAD", "TRASH")))
        assertFalse(MailFilter.shouldNotify(listOf("UNREAD", "CATEGORY_PERSONAL")))
        assertFalse(MailFilter.shouldNotify(listOf("INBOX", "CATEGORY_PERSONAL")))
    }
}
