package app.gmailassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionTest {
    @Test
    fun `số bản lấy từ đuôi tag phát hành`() {
        // SC: APP-UC01-SC1
        assertEquals(12, UpdateVersion.codeFromTag("poc-v12"))
        assertEquals(3, UpdateVersion.codeFromTag(" v3 "))
        assertNull(UpdateVersion.codeFromTag("poc"))
        assertNull(UpdateVersion.codeFromTag(""))
    }

    @Test
    fun `chỉ bản có số lớn hơn bản đang cài mới là bản mới`() {
        // SC: APP-UC01-SC1, APP-UC01-SC2
        assertTrue(UpdateVersion.isNewer("poc-v13", 12))
        assertFalse(UpdateVersion.isNewer("poc-v12", 12))
        assertFalse(UpdateVersion.isNewer("poc-v11", 12))
        assertFalse(UpdateVersion.isNewer("không-số", 1))
    }

    @Test
    fun `mã lỗi GitHub ra câu hướng dẫn`() {
        // SC: APP-UC01-SC3
        assertTrue(UpdateVersion.errorMessage(401).contains("token"))
        assertTrue(UpdateVersion.errorMessage(404).contains("quyền"))
        assertTrue(UpdateVersion.errorMessage(403).contains("403"))
        assertTrue(UpdateVersion.errorMessage(500).contains("500"))
    }

    @Test
    fun `ghi chú phát hành dài thì cắt gọn`() {
        assertEquals("ngắn", UpdateVersion.shortNotes("  ngắn  "))
        val long = "x".repeat(1000)
        val cut = UpdateVersion.shortNotes(long, 100)
        assertEquals(101, cut.length)
        assertTrue(cut.endsWith("…"))
    }
}
