package com.personalextension.gmail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class SyncRulesTest {
    private val zone = ZoneOffset.ofHours(7)
    private val day = NotifySchedule.parse("07:00-22:00")
    private fun t(d: Int, h: Int, m: Int) = LocalDateTime.of(2026, 12, d, h, m)
    private fun ms(d: Int, h: Int, m: Int) = t(d, h, m).toInstant(zone).toEpochMilli()
    private val MIN = 60_000L

    @Test
    fun `quá 20 thư mới thì phần vượt chỉ báo chung một thông báo`() {
        // SC: NTF-UC01-SC12
        assertEquals(5, SyncRules.overflow(25))
        assertEquals(0, SyncRules.overflow(20))
        assertEquals(0, SyncRules.overflow(3))
        assertEquals(listOf("m6", "m7"), SyncRules.newest(listOf("m1", "m2", "m3", "m4", "m5", "m6", "m7"), 2))
    }

    @Test
    fun `Google giới hạn tần suất hoặc lỗi máy chủ thì giãn lần kiểm`() {
        // SC: NTF-UC01-SC13
        assertTrue(SyncRules.isThrottle("http_429"))
        assertTrue(SyncRules.isThrottle("http_503"))
        assertFalse(SyncRules.isThrottle("http_403"))
        assertFalse(SyncRules.isThrottle("no_net"))
        assertFalse(SyncRules.isThrottle("ok"))
        assertEquals("http_429", ResultText.httpResult(403, "rateLimitExceeded"))
        assertEquals("http_429", ResultText.httpResult(403, "userRateLimitExceeded"))
    }

    @Test
    fun `thời gian giãn nhân đôi, tối đa 30 phút, theo Retry-After nếu lâu hơn`() {
        assertEquals(2 * MIN, SyncRules.backoffMs(1))
        assertEquals(4 * MIN, SyncRules.backoffMs(2))
        assertEquals(8 * MIN, SyncRules.backoffMs(3))
        assertEquals(16 * MIN, SyncRules.backoffMs(4))
        assertEquals(30 * MIN, SyncRules.backoffMs(5))
        assertEquals(30 * MIN, SyncRules.backoffMs(40))
        assertEquals(10 * MIN, SyncRules.backoffMs(1, retryAfterMs = 10 * MIN))
        assertEquals(30 * MIN, SyncRules.backoffMs(1, retryAfterMs = 120 * MIN))
        assertEquals(120_000L, GmailApi.retryAfterMs(" 120 "))
        assertEquals(0L, GmailApi.retryAfterMs("Wed, 09 Dec 2026 10:00:00 GMT"))
        assertEquals(0L, GmailApi.retryAfterMs(null))
    }

    @Test
    fun `đang giãn thì lần tự kiểm bỏ qua, bấm tay vẫn kiểm`() {
        // SC: NTF-UC01-SC13
        val now = ms(9, 10, 0)
        assertTrue(SyncRules.skipBackoff(now + MIN, now, "alarm"))
        assertTrue(SyncRules.skipBackoff(now + MIN, now, "service"))
        assertFalse(SyncRules.skipBackoff(now + MIN, now, "manual"))
        assertFalse(SyncRules.skipBackoff(now + MIN, now, "widget"))
        assertFalse(SyncRules.skipBackoff(now - MIN, now, "alarm"))
        assertFalse(SyncRules.skipBackoff(0, now, "alarm"))
    }

    @Test
    fun `trong giờ thông báo quá 30 phút không kiểm được thì báo`() {
        // SC: NTF-UC01-SC14
        assertNull(SyncRules.staleMinutes(day, t(9, 10, 0), zone, ms(9, 9, 50)))
        assertEquals(60L, SyncRules.staleMinutes(day, t(9, 10, 0), zone, ms(9, 9, 0)))
        // Lần kiểm cuối của hôm trước không làm khung mới bị coi là lâu không kiểm
        assertNull(SyncRules.staleMinutes(day, t(9, 7, 20), zone, ms(8, 21, 59)))
        assertEquals(45L, SyncRules.staleMinutes(day, t(9, 7, 45), zone, ms(8, 21, 59)))
        // Ngoài giờ thông báo không kiểm nên không tính
        assertNull(SyncRules.staleMinutes(day, t(9, 23, 0), zone, ms(9, 12, 0)))
    }

    @Test
    fun `dịch vụ nền bị giết thì chạy lại sau chu kỳ cộng 30 giây`() {
        // SC: NTF-UC01-SC17
        assertEquals(90_000L, SyncRules.backupDelayMs(60_000))
        assertEquals(150_000L, SyncRules.backupDelayMs(120_000))
        // Vuốt app khỏi đa nhiệm: chạy lại nhanh hơn hẳn báo thức dự phòng
        assertTrue(SyncRules.TASK_REMOVED_DELAY_MS < SyncRules.backupDelayMs(60_000))
    }

    @Test
    fun `dịch vụ nền còn mà quá chu kỳ cộng 30 giây không kiểm thì báo thức dự phòng kiểm thay`() {
        // SC: NTF-UC01-SC21
        val minute = 60_000L
        val last = 10_000_000L
        // Vòng lặp đứng: treo ở một bước kiểm, hoặc hệ thống cho CPU ngủ dù dịch vụ giữ máy thức
        assertTrue(SyncRules.serviceStalled(last, last + 91_000, minute))
        assertTrue(SyncRules.serviceStalled(last, last + 30 * minute, minute))
        // Vừa kiểm trong chu kỳ: dịch vụ khoẻ, báo thức chỉ đặt lại dự phòng
        assertFalse(SyncRules.serviceStalled(last, last + 60_000, minute))
        assertFalse(SyncRules.serviceStalled(last, last + 90_000, minute))
        // Chu kỳ 2 phút thì ngưỡng là 150 giây
        assertFalse(SyncRules.serviceStalled(last, last + 120_000, 2 * minute))
        assertTrue(SyncRules.serviceStalled(last, last + 151_000, 2 * minute))
        // Chưa kiểm lần nào mà dự phòng đã kêu: cũng là đứng
        assertTrue(SyncRules.serviceStalled(0, last, minute))
    }

    @Test
    fun `người dùng dừng app thì phải đặt lại chuỗi kiểm`() {
        // SC: NTF-UC01-SC15
        assertTrue(SyncRules.stoppedByUser(listOf(10)))
        assertTrue(SyncRules.stoppedByUser(listOf(3, 11)))
        assertFalse(SyncRules.stoppedByUser(listOf(3, 13)))
        assertFalse(SyncRules.stoppedByUser(emptyList()))
    }

    @Test
    fun `bật màn hình thì kiểm ngay nếu lần kiểm cuối đã cách 30 giây`() {
        // SC: NTF-UC01-SC19
        val last = 1_000_000L
        assertTrue(SyncRules.checkOnScreenOn(last, last + 30_000))
        assertTrue(SyncRules.checkOnScreenOn(last, last + 45_000))
        // Vừa kiểm xong thì không kiểm lại, bật tắt màn hình liên tục cũng không gọi Google dồn dập
        assertFalse(SyncRules.checkOnScreenOn(last, last + 10_000))
    }

    @Test
    fun `có mạng lại sau lần kiểm lỗi mạng thì kiểm ngay`() {
        // SC: NTF-UC01-SC20
        assertTrue(SyncRules.isNetworkError("no_net"))
        assertTrue(SyncRules.isNetworkError("io_SocketTimeoutException"))
        assertFalse(SyncRules.isNetworkError("ok"))
        assertFalse(SyncRules.isNetworkError("http_500"))
        val last = 1_000_000L
        assertTrue(SyncRules.checkOnNetwork(true, last, last + 10_000))
        // Lần trước kiểm được bình thường: đổi mạng không cần kiểm thêm
        assertFalse(SyncRules.checkOnNetwork(false, last, last + 60_000))
        // Mạng chập chờn bật tắt liên tục: không kiểm dồn
        assertFalse(SyncRules.checkOnNetwork(true, last, last + 3_000))
    }
}
