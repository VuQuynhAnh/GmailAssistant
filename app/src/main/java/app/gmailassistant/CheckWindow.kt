package app.gmailassistant

import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Lịch kiểm theo khung giờ (NTF-UC01/BR-1):
 * - 06:30–22:00 (ban ngày): mục tiêu mỗi 1 hoặc 2 phút, người dùng chọn.
 * - 22:00–06:30 (ban đêm): mục tiêu mỗi 30 phút.
 * Đây là mục tiêu; giờ chạy thật do Android/ColorOS quyết định và được ghi lại để đo.
 */
object CheckWindow {
    val DAY_START: LocalTime = LocalTime.of(6, 30)
    val DAY_END: LocalTime = LocalTime.of(22, 0)
    const val NIGHT_MINUTES = 30L

    fun isDay(t: LocalTime): Boolean = !t.isBefore(DAY_START) && t.isBefore(DAY_END)

    /** Thời điểm mục tiêu của lần kiểm kế tiếp tính từ [now]. */
    fun nextCheck(now: LocalDateTime, dayMinutes: Int): LocalDateTime {
        if (isDay(now.toLocalTime())) return now.plusMinutes(dayMinutes.toLong())
        // Ban đêm kiểm thưa, nhưng không để lỡ đầu giờ ngày: tới 06:30 thì quay về kiểm dày ngay
        val night = now.plusMinutes(NIGHT_MINUTES)
        val dayStart = nextDayStart(now)
        return if (night.isAfter(dayStart)) dayStart else night
    }

    /** Lần bắt đầu khung giờ ngày gần nhất sau [now]. */
    fun nextDayStart(now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate().atTime(DAY_START)
        return if (now.isBefore(today)) today else today.plusDays(1)
    }
}
