package app.gmailassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class CheckWindowTest {
    private fun at(h: Int, m: Int, day: Int = 8) = LocalDateTime.of(2026, 12, day, h, m)

    @Test
    fun `biên khung giờ ngày - 06h30 là ngày, 22h00 là đêm`() {
        assertFalse(CheckWindow.isDay(LocalTime.of(6, 29)))
        assertTrue(CheckWindow.isDay(LocalTime.of(6, 30)))
        assertTrue(CheckWindow.isDay(LocalTime.of(21, 59)))
        assertFalse(CheckWindow.isDay(LocalTime.of(22, 0)))
    }

    @Test
    fun `ban ngày kiểm theo chu kỳ 1 hoặc 2 phút người dùng chọn`() {
        assertEquals(at(10, 2), CheckWindow.nextCheck(at(10, 0), 2))
        assertEquals(at(10, 1), CheckWindow.nextCheck(at(10, 0), 1))
        assertEquals(at(22, 1), CheckWindow.nextCheck(at(21, 59), 2))
    }

    @Test
    fun `ban đêm kiểm mỗi 30 phút`() {
        // SC: NTF-UC01-SC5
        assertEquals(at(23, 30), CheckWindow.nextCheck(at(23, 0), 2))
        assertEquals(at(22, 30), CheckWindow.nextCheck(at(22, 0), 2))
    }

    @Test
    fun `ban đêm qua nửa đêm sang ngày hôm sau`() {
        assertEquals(at(0, 10, day = 9), CheckWindow.nextCheck(at(23, 40), 2))
    }

    @Test
    fun `gần 06h30 thì lần kế tiếp đúng 06h30, không đợi đủ 30 phút`() {
        assertEquals(at(6, 30), CheckWindow.nextCheck(at(6, 10), 2))
        assertEquals(at(6, 30), CheckWindow.nextCheck(at(6, 0), 2))
    }

    @Test
    fun `đầu giờ ngày kế tiếp`() {
        assertEquals(at(6, 30), CheckWindow.nextDayStart(at(3, 0)))
        assertEquals(at(6, 30, day = 9), CheckWindow.nextDayStart(at(6, 30)))
        assertEquals(at(6, 30, day = 9), CheckWindow.nextDayStart(at(23, 0)))
    }
}
