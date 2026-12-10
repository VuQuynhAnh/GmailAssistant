package com.personalextension.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {
    @Test
    fun `dòng đầu ghi giờ, phiên bản, luồng rồi tới stack trace`() {
        val text = CrashLog.format("2026-12-09 10:00:00", "0.2.23", "main", "java.lang.SecurityException: x\n\tat A.b(A.kt:1)")
        assertEquals("2026-12-09 10:00:00 · bản 0.2.23 · luồng main\njava.lang.SecurityException: x\n\tat A.b(A.kt:1)", text)
    }

    @Test
    fun `stack trace quá dài thì cắt và ghi chú`() {
        val text = CrashLog.format("t", "v", "main", "x".repeat(20_000))
        assertTrue(text.length <= CrashLog.MAX_CHARS + 20)
        assertTrue(text.endsWith("…(đã cắt bớt)"))
    }

    @Test
    fun `bản ghi lỗi che email và token trước khi lưu`() {
        // SC: APP-UC02-SC3
        val text = CrashLog.format(
            "t", "v", "main",
            "java.lang.IllegalStateException: nguoidung@example.com hết quyền, token ya29.a0Af_xyz-123\n" +
                "Authorization: Bearer abc.def\n\tat A.b(A.kt:1)",
        )
        assertFalse(text.contains("nguoidung@example.com"))
        assertFalse(text.contains("ya29.a0Af_xyz-123"))
        assertFalse(text.contains("abc.def"))
        assertTrue(text.contains("<email>"))
        assertTrue(text.contains("<token>"))
        // Vị trí lỗi trong code giữ nguyên
        assertTrue(text.contains("at A.b(A.kt:1)"))
    }
}

