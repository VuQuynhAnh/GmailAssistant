package com.personalextension.gmail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Nhận ra và báo rõ trường hợp IT công ty chặn app (NTF-UC01/BR-10). */
class AdminBlockTest {
    @Test
    fun `đọc mã lý do trong thân lỗi của Google`() {
        val body = """{"error":{"code":403,"message":"Mail service not enabled","errors":[{"message":"x","domain":"global","reason":"domainPolicy"}],"status":"PERMISSION_DENIED"}}"""
        assertEquals("domainPolicy", GmailApi.errorReason(body))
        assertNull(GmailApi.errorReason(null))
        assertNull(GmailApi.errorReason("<html>lỗi</html>"))
    }

    @Test
    fun `403 domainPolicy là bị IT chặn, 403 khác giữ mã HTTP`() {
        // SC: NTF-UC01-SC8
        assertEquals(ResultText.ADMIN_BLOCKED, ResultText.httpResult(403, "domainPolicy"))
        assertEquals("http_403", ResultText.httpResult(403, "accessNotConfigured"))
        assertEquals("http_403", ResultText.httpResult(403, null))
        assertEquals("http_500", ResultText.httpResult(500, "backendError"))
        assertTrue(ResultText.isProblem(ResultText.ADMIN_BLOCKED))
        assertTrue(ResultText.describe(ResultText.ADMIN_BLOCKED).contains("IT"))
    }

    @Test
    fun `bị chặn thì ngừng tự kiểm, chỉ lần người dùng bấm mới thử lại`() {
        // SC: NTF-UC01-SC9
        assertTrue(ResultText.skipBlocked(blocked = true, trigger = "alarm"))
        assertTrue(ResultText.skipBlocked(blocked = true, trigger = "service"))
        assertFalse(ResultText.skipBlocked(blocked = true, trigger = "manual"))
        assertFalse(ResultText.skipBlocked(blocked = true, trigger = "widget"))
        assertFalse(ResultText.skipBlocked(blocked = false, trigger = "alarm"))
        assertTrue(ResultText.describe(ResultText.ADMIN_BLOCKED).contains("ngừng tự kiểm"))
    }

    @Test
    fun `báo khi vừa bị chặn và mỗi lần người dùng thử lại vẫn bị chặn`() {
        // SC: NTF-UC01-SC8, NTF-UC01-SC9
        assertTrue(ResultText.notifyBlocked(wasBlocked = false, trigger = "alarm"))
        assertTrue(ResultText.notifyBlocked(wasBlocked = true, trigger = "manual"))
        assertTrue(ResultText.notifyBlocked(wasBlocked = true, trigger = "widget"))
        assertFalse(ResultText.notifyBlocked(wasBlocked = true, trigger = "alarm"))
    }

    @Test
    fun `chú thích từng tài khoản chỉ có khi cần người dùng biết`() {
        val blocked = ResultText.accountNotice(ResultText.ADMIN_BLOCKED, reauth = false)
        assertTrue(blocked!!.contains("IT"))
        val reauth = ResultText.accountNotice("ok", reauth = true)
        assertTrue(reauth!!.contains("Cấp lại quyền"))
        assertTrue(ResultText.accountNotice("http_403", reauth = false)!!.contains("Gmail API"))
        assertNull(ResultText.accountNotice("ok", reauth = false))
        assertNull(ResultText.accountNotice(null, reauth = false))
        // Lỗi thoáng qua (mạng, Google lỗi) tự hết, không cần đánh dấu
        assertNull(ResultText.accountNotice("no_net", reauth = false))
        assertNull(ResultText.accountNotice("http_503", reauth = false))
    }

    @Test
    fun `thêm tài khoản công ty thất bại thì nhắc khả năng IT chặn`() {
        assertTrue(AuthError.message(null, "nv@congty.example").contains("admin_policy_enforced"))
        assertTrue(AuthError.message(16, "nv@congty.example").contains("admin_policy_enforced"))
        assertFalse(AuthError.message(null, "ban@gmail.com").contains("admin_policy_enforced"))
        // Mất mạng không liên quan tới IT
        assertFalse(AuthError.message(7, "nv@congty.example").contains("admin_policy_enforced"))
    }
}
