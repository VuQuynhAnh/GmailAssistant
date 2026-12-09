package app.gmailassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime

class NotifyScheduleTest {
    // 2026-12-07 là thứ Hai
    private fun at(day: Int, h: Int, m: Int) = LocalDateTime.of(2026, 12, day, h, m)
    private val MON = 7
    private val FRI = 11
    private val SAT = 12

    /** T2–T6: 07:00–12:00 và 13:00–22:00; T7, CN nghỉ. */
    private val work = NotifySchedule.parse("1=07:00-12:00,13:00-22:00;2=07:00-12:00,13:00-22:00;3=07:00-12:00,13:00-22:00;4=07:00-12:00,13:00-22:00;5=07:00-12:00,13:00-22:00;6=;7=")

    @Test
    fun `mặc định như lịch cũ - mọi ngày 06h30 đến 22h00`() {
        val d = NotifySchedule.parse(null)
        assertEquals(NotifySchedule.DEFAULT, d)
        assertFalse(d.isActive(at(MON, 6, 29)))
        assertTrue(d.isActive(at(MON, 6, 30)))
        assertTrue(d.isActive(at(SAT, 21, 59)))
        assertFalse(d.isActive(at(SAT, 22, 0)))
    }

    @Test
    fun `trong giờ kiểm theo chu kỳ người dùng chọn`() {
        assertEquals(at(MON, 10, 2), work.nextCheck(at(MON, 10, 0), 2))
        assertEquals(at(MON, 10, 1), work.nextCheck(at(MON, 10, 0), 1))
    }

    @Test
    fun `hết khung thì lần kế tiếp là đầu khung sau, ngoài giờ không kiểm`() {
        // SC: NTF-UC01-SC5
        assertEquals(at(MON, 13, 0), work.nextCheck(at(MON, 11, 59), 2))
        assertEquals(at(MON, 13, 0), work.nextCheck(at(MON, 12, 30), 2))
        assertEquals(at(MON + 1, 7, 0), work.nextCheck(at(MON, 21, 59), 2))
    }

    @Test
    fun `cuối tuần nghỉ thì nhảy sang thứ Hai`() {
        // SC: NTF-UC01-SC6
        assertFalse(work.isActive(at(SAT, 10, 0)))
        assertEquals(at(14, 7, 0), work.nextCheck(at(FRI, 21, 59), 2))
        assertEquals(at(14, 7, 0), work.nextStart(at(SAT, 10, 0)))
    }

    @Test
    fun `khung tới 24h00 nối sang 00h00 hôm sau không bị ngắt`() {
        val s = NotifySchedule.DEFAULT.withDay(DayOfWeek.MONDAY, listOf(TimeRange(1200, 1440)))
            .withDay(DayOfWeek.TUESDAY, listOf(TimeRange(0, 60)))
        assertEquals(at(MON + 1, 0, 1), s.nextCheck(at(MON, 23, 59), 2))
    }

    @Test
    fun `đầu và cuối khung đang chạy`() {
        assertEquals(at(MON, 13, 0), work.currentStart(at(MON, 15, 0)))
        assertEquals(at(MON, 22, 0), work.currentEnd(at(MON, 15, 0)))
        assertNull(work.currentEnd(at(MON, 12, 30)))
    }

    @Test
    fun `khung trùng hoặc nối nhau được gộp, khung sai bị bỏ`() {
        val s = NotifySchedule.DEFAULT.withDay(
            DayOfWeek.MONDAY,
            listOf(TimeRange(600, 720), TimeRange(420, 600), TimeRange(700, 800), TimeRange(900, 900), TimeRange(1000, 900)),
        )
        assertEquals(listOf(TimeRange(420, 800)), s.ranges(DayOfWeek.MONDAY))
    }

    @Test
    fun `lịch trống thì không có lần kiểm nào`() {
        val empty = NotifySchedule(emptyMap())
        assertTrue(empty.isEmpty)
        assertNull(empty.nextCheck(at(MON, 10, 0), 2))
    }

    @Test
    fun `lưu rồi đọc lại, phần hỏng bị bỏ`() {
        assertEquals(work, NotifySchedule.parse(work.serialize()))
        val broken = NotifySchedule.parse("1=07:00-25:00,08:00-09:00;x=1;9=07:00-08:00")
        assertEquals(listOf(TimeRange(480, 540)), broken.ranges(DayOfWeek.MONDAY))
        assertEquals(emptyList<TimeRange>(), broken.ranges(DayOfWeek.TUESDAY))
    }

    @Test
    fun `chép khung sang các ngày khác`() {
        val s = NotifySchedule(emptyMap()).withDay(DayOfWeek.MONDAY, listOf(TimeRange(420, 1320)))
            .copyDay(DayOfWeek.MONDAY, listOf(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY))
        assertEquals(listOf(TimeRange(420, 1320)), s.ranges(DayOfWeek.WEDNESDAY))
        assertEquals(emptyList<TimeRange>(), s.ranges(DayOfWeek.THURSDAY))
    }

    @Test
    fun `dòng trạng thái trong và ngoài giờ`() {
        // SC: NTF-UC02-SC1
        assertEquals("Trong giờ thông báo, tới 12:00", work.statusText(at(MON, 9, 0)))
        assertEquals("Ngoài giờ thông báo, kiểm lại lúc 13:00", work.statusText(at(MON, 12, 30)))
        assertEquals("Ngoài giờ thông báo, kiểm lại lúc 07:00 ngày mai", work.statusText(at(MON, 23, 0)))
        assertEquals("Ngoài giờ thông báo, kiểm lại lúc 07:00 T2", work.statusText(at(SAT, 10, 0)))
        assertEquals("Chưa đặt giờ thông báo nào", NotifySchedule(emptyMap()).statusText(at(MON, 9, 0)))
    }

    @Test
    fun `tóm tắt gộp các ngày liền nhau giống nhau`() {
        assertEquals("T2–T6: 07:00–12:00, 13:00–22:00 · T7, CN: nghỉ", work.describe())
        assertEquals("T2–CN: 06:30–22:00", NotifySchedule.DEFAULT.describe())
        assertEquals("00:00–24:00", TimeRange(0, 1440).format())
    }
}
