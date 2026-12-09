package com.personalextension.gmail

import java.time.LocalDateTime

/** Một khung giờ trong ngày, tính bằng phút từ 00:00. [end] tối đa 1440 (hết ngày); khung không qua nửa đêm. */
data class TimeRange(val start: Int, val end: Int) {
    operator fun contains(minute: Int): Boolean = minute in start until end

    fun format(): String = "${hm(start)}–${hm(end)}"

    companion object {
        /** 1440 hiện là 24:00. */
        fun hm(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)

        /** "HH:mm", nhận cả "24:00"; sai định dạng → `null`. */
        fun parseMinute(text: String): Int? {
            val p = text.trim().split(":")
            if (p.size != 2) return null
            val h = p[0].toIntOrNull() ?: return null
            val m = p[1].toIntOrNull() ?: return null
            if (h !in 0..24 || m !in 0..59 || (h == 24 && m != 0)) return null
            return h * 60 + m
        }
    }
}

/**
 * Giờ thông báo (NTF-UC01/BR-1): 0..n khung giờ, dùng chung cho mọi ngày trong tuần.
 * - Trong khung: kiểm theo chu kỳ người dùng chọn.
 * - Ngoài khung: không kiểm, không báo. Lần kiểm đầu của khung kế tiếp báo gộp các thư còn chưa đọc.
 * Khung trùng hoặc nối nhau được gộp lại; khung sai (bắt đầu ≥ kết thúc) bị bỏ.
 */
class NotifySchedule(ranges: List<TimeRange>) {
    val ranges: List<TimeRange> = normalize(ranges)

    /** Không có khung nào: app không bao giờ tự kiểm. */
    val isEmpty: Boolean get() = ranges.isEmpty()

    private fun minuteOf(t: LocalDateTime) = t.hour * 60 + t.minute

    fun isActive(now: LocalDateTime): Boolean = currentRange(now) != null

    fun currentRange(now: LocalDateTime): TimeRange? = ranges.firstOrNull { minuteOf(now) in it }

    /** Lúc khung đang chứa [now] kết thúc; ngoài khung → `null`. */
    fun currentEnd(now: LocalDateTime): LocalDateTime? =
        currentRange(now)?.let { now.toLocalDate().atStartOfDay().plusMinutes(it.end.toLong()) }

    /** Lúc khung đang chứa [now] bắt đầu; ngoài khung → `null`. */
    fun currentStart(now: LocalDateTime): LocalDateTime? =
        currentRange(now)?.let { now.toLocalDate().atStartOfDay().plusMinutes(it.start.toLong()) }

    /** Đầu khung kế tiếp sau [now], hôm nay hoặc ngày mai; lịch trống → `null`. */
    fun nextStart(now: LocalDateTime): LocalDateTime? {
        for (d in 0L..1L) {
            val day = now.toLocalDate().plusDays(d).atStartOfDay()
            ranges.map { day.plusMinutes(it.start.toLong()) }.firstOrNull { it.isAfter(now) }?.let { return it }
        }
        return null
    }

    /**
     * Lần kiểm kế tiếp: sau [minutes] phút nếu lúc đó còn trong giờ thông báo; không thì đầu khung kế tiếp.
     * Ngoài giờ không có lần kiểm nào. Lịch trống → `null`.
     */
    fun nextCheck(now: LocalDateTime, minutes: Int): LocalDateTime? {
        val candidate = now.plusMinutes(minutes.toLong())
        return if (isActive(candidate)) candidate else nextStart(now)
    }

    /** `HH:mm-HH:mm,…`; không có khung nào ghi [EMPTY] để phân biệt với "chưa lưu" (dùng mặc định). */
    fun serialize(): String =
        if (isEmpty) EMPTY else ranges.joinToString(",") { "${TimeRange.hm(it.start)}-${TimeRange.hm(it.end)}" }

    fun describe(): String =
        if (isEmpty) "Chưa đặt giờ nào: app không kiểm thư" else "Mỗi ngày " + ranges.joinToString(", ") { it.format() }

    /** Dòng trạng thái cho tab Tổng quan: đang trong giờ tới mấy giờ, hoặc ngoài giờ thì khi nào kiểm lại. */
    fun statusText(now: LocalDateTime): String {
        currentEnd(now)?.let { return "Trong giờ thông báo, tới ${clock(it, now)}" }
        val next = nextStart(now) ?: return "Chưa đặt giờ thông báo nào"
        return "Ngoài giờ thông báo, kiểm lại lúc ${clock(next, now)}"
    }

    private fun clock(t: LocalDateTime, now: LocalDateTime): String {
        val hm = TimeRange.hm(t.hour * 60 + t.minute)
        return if (t.toLocalDate() == now.toLocalDate()) hm else "$hm ngày mai"
    }

    override fun equals(other: Any?): Boolean = other is NotifySchedule && other.ranges == ranges

    override fun hashCode(): Int = ranges.hashCode()

    companion object {
        private const val EMPTY = "none"

        /** Mặc định giữ như lịch cũ: mọi ngày 06:30–22:00. */
        val DEFAULT = NotifySchedule(listOf(TimeRange(390, 1320)))

        /**
         * Chưa lưu → [DEFAULT]; phần hỏng thì bỏ phần đó. Bản trước lưu theo thứ (`1=…;2=…`): lấy khung của
         * ngày đầu tiên (từ thứ Hai) có giờ, để người đã đặt lịch không bị trả về mặc định.
         */
        fun parse(text: String?): NotifySchedule {
            if (text.isNullOrBlank()) return DEFAULT
            if (text == EMPTY) return NotifySchedule(emptyList())
            val body = if ("=" in text) {
                text.split(";").map { it.substringAfter("=", "") }.firstOrNull { it.isNotBlank() }.orEmpty()
            } else {
                text
            }
            return NotifySchedule(
                body.split(",").mapNotNull { r ->
                    val s = TimeRange.parseMinute(r.substringBefore("-"))
                    val e = TimeRange.parseMinute(r.substringAfter("-", ""))
                    if (s != null && e != null) TimeRange(s, e) else null
                },
            )
        }

        private fun normalize(ranges: List<TimeRange>): List<TimeRange> {
            val valid = ranges.filter { it.start in 0..1439 && it.end in 1..1440 && it.start < it.end }.sortedBy { it.start }
            val merged = mutableListOf<TimeRange>()
            for (r in valid) {
                val last = merged.lastOrNull()
                if (last != null && r.start <= last.end) merged[merged.size - 1] = TimeRange(last.start, maxOf(last.end, r.end))
                else merged.add(r)
            }
            return merged
        }
    }
}
