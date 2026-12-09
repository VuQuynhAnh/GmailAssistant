package com.personalextension.gmail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MailTextTest {
    @Test
    fun `tên người gửi bỏ phần địa chỉ trong ngoặc nhọn`() {
        assertEquals("Nguyễn Văn A", MailText.senderName("\"Nguyễn Văn A\" <a@example.com>"))
        assertEquals("Shop B", MailText.senderName("Shop B <no-reply@example.com>"))
    }

    @Test
    fun `chỉ có địa chỉ thì dùng địa chỉ`() {
        assertEquals("a@example.com", MailText.senderName("a@example.com"))
        assertEquals("a@example.com", MailText.senderName("<a@example.com>"))
        assertEquals("a@example.com", MailText.senderName("\"\" <a@example.com>"))
    }

    @Test
    fun `header rỗng thì không có tên`() {
        assertNull(MailText.senderName(null))
        assertNull(MailText.senderName("   "))
    }

    @Test
    fun `chữ cái đầu cho ảnh đại diện`() {
        assertEquals("N", MailText.initial("nguyễn"))
        assertEquals("Đ", MailText.initial("\"Đỗ\""))
        assertEquals("7", MailText.initial("7-Eleven"))
        assertEquals("?", MailText.initial(""))
        assertEquals("?", MailText.initial("…"))
    }

    @Test
    fun `màu ảnh đại diện cố định theo tên và nằm trong bảng màu`() {
        val a = MailText.colorIndex("Nguyễn Văn A", 6)
        assertEquals(a, MailText.colorIndex("Nguyễn Văn A", 6))
        assertTrue(a in 0 until 6)
        assertTrue(MailText.colorIndex("", 6) in 0 until 6)
    }

    @Test
    fun `đoạn trích Gmail được giải mã ký tự HTML`() {
        assertEquals("It's A & B <ok> \"x\" é", MailText.decodeEntities("It&#39;s A &amp; B &lt;ok&gt; &quot;x&quot; &#xE9;"))
        assertEquals("không đổi", MailText.decodeEntities("không đổi"))
        assertEquals("&unknown; &#;", MailText.decodeEntities("&unknown; &#;"))
    }
}
