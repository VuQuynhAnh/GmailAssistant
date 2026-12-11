package com.personalextension.gmail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifyRulesTest {
    @Test
    fun `nhiều thư một lần thì chỉ thư mới nhất kêu`() {
        // SC: NTF-UC01-SC22
        assertEquals(1, NotifyRules.loudIndex(listOf(100L, 300L, 200L)))
        assertEquals(0, NotifyRules.loudIndex(listOf(500L)))
        // Trùng thời điểm thì thư đứng trước kêu, chỉ một thư
        assertEquals(0, NotifyRules.loudIndex(listOf(300L, 300L)))
        assertEquals(-1, NotifyRules.loudIndex(emptyList()))
    }

    @Test
    fun `kênh bật mà im lặng thì cảnh báo, kênh tắt hay có âm thanh thì không`() {
        // SC: NTF-UC02-SC11
        assertTrue(NotifyRules.quiet(1)) // không hiện trên thanh trạng thái
        assertTrue(NotifyRules.quiet(2)) // im lặng
        assertFalse(NotifyRules.quiet(0)) // tắt hẳn: cảnh báo "đang tắt" riêng
        assertFalse(NotifyRules.quiet(3))
        assertFalse(NotifyRules.quiet(4))
        assertFalse(NotifyRules.quiet(-1000)) // chưa đặt mức
    }
}
