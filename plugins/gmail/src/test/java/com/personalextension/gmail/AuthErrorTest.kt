package com.personalextension.gmail

import org.junit.Assert.assertTrue
import org.junit.Test

class AuthErrorTest {
    @Test
    fun `mã 10 chỉ ra cấu hình Google Cloud`() {
        // SC: NTF-UC02-SC2
        val m = AuthError.message(10)
        assertTrue(m.contains("Google Cloud"))
        assertTrue(m.contains("SHA-1"))
        assertTrue(m.contains("com.personalextension.app"))
    }

    @Test
    fun `mã 8 nhắc kiểm OAuth client trước khi bảo thử lại`() {
        // SC: NTF-UC02-SC2. Đổi package mà chưa tạo OAuth client mới thì Play services trả mã 8, không phải 10
        val m = AuthError.message(8)
        assertTrue(m.contains("mã 8"))
        assertTrue(m.contains("com.personalextension.app"))
        assertTrue(m.contains("SHA-1"))
        assertTrue(m.contains("thử lại"))
    }

    @Test
    fun `huỷ, mất mạng và mã lạ đều có câu riêng`() {
        assertTrue(AuthError.message(16).contains("huỷ"))
        assertTrue(AuthError.message(12501).contains("huỷ"))
        assertTrue(AuthError.message(7).contains("mạng"))
        assertTrue(AuthError.message(999).contains("999"))
    }

    @Test
    fun `màn Google đóng không trả kết quả thì gợi ý cả huỷ lẫn cấu hình`() {
        val m = AuthError.message(null)
        assertTrue(m.contains("huỷ"))
        assertTrue(m.contains("Google Cloud"))
        // App còn ở Testing: Google từ chối tài khoản không nằm trong danh sách test users
        assertTrue(m.contains("Test users"))
    }
}
