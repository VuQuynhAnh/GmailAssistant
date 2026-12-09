package app.gmailassistant

import java.time.DayOfWeek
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
 * Giờ thông báo theo từng thứ trong tuần (NTF-UC01/BR-1). Mỗi thứ có 0..n khung giờ.
 * - Trong khung: kiểm theo chu kỳ người dùng chọn.
 * - Ngoài khung: không kiểm, không báo. Lần kiểm đầu của khung kế tiếp báo gộp các thư còn chưa đọc.
 * Khung trùng hoặc nối nhau được gộp lại; khung sai (bắt đầu ≥ kết thúc) bị bỏ.
 */
class NotifySchedule(days: Map<DayOfWeek, List<TimeRange>>) {
    val days: Map<DayOfWeek, List<TimeRange>> = DayOfWeek.values().associateWith { normalize(days[it].orEmpty()) }

    fun ranges(day: DayOfWeek): List<TimeRange> = days.getValue(day)

    /** Không có khung nào cả tuần: app không bao giờ kiểm. */
    val isEmpty: Boolean get() = days.values.all { it.isEmpty() }

    private fun minuteOf(t: LocalDateTime) = t.hour * 60 + t.minute

    fun isActive(now: LocalDateTime): Boolean = currentRange(now) != null

    fun currentRange(now: LocalDateTime): TimeRange? = ranges(now.dayOfWeek).firstOrNull { minuteOf(now) in it }

    /** Lúc khung đang chứa [now] kết thúc; ngoài khung → `null`. */
    fun currentEnd(now: LocalDateTime): LocalDateTime? =
        currentRange(now)?.let { now.toLocalDate().atStartOfDay().plusMinutes(it.end.toLong()) }

    /** Lúc khung đang chứa [now] bắt đầu; ngoài khung → `null`. */
    fun currentStart(now: LocalDateTime): LocalDateTime? =
        currentRange(now)?.let { now.toLocalDate().atStartOfDay().plusMinutes(it.start.toLong()) }

    /** Đầu khung kế tiếp sau [now] (tìm trong 8 ngày tới); lịch trống → `null`. */
    fun nextStart(now: LocalDateTime): LocalDateTime? {
        for (d in 0L..7L) {
            val date = now.toLocalDate().plusDays(d)
            for (r in ranges(date.dayOfWeek)) {
                val start = date.atStartOfDay().plusMinutes(r.start.toLong())
                if (start.isAfter(now)) return start
            }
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

    fun withDay(day: DayOfWeek, ranges: List<TimeRange>): NotifySchedule = NotifySchedule(days + (day to ranges))

    /** Chép các khung của [from] sang [targets] (vd áp cho T2–T6). */
    fun copyDay(from: DayOfWeek, targets: Collection<DayOfWeek>): NotifySchedule =
        NotifySchedule(days + targets.associateWith { ranges(from) })

    /** Mỗi thứ một phần `số_thứ_ISO=HH:mm-HH:mm,…`, nối bằng `;`. */
    fun serialize(): String = DayOfWeek.values().joinToString(";") { d ->
        "${d.value}=" + ranges(d).joinToString(",") { "${TimeRange.hm(it.start)}-${TimeRange.hm(it.end)}" }
    }

    /** Tóm tắt gọn, gộp các ngày liền nhau giống nhau: "T2–T6: 07:00–22:00 · T7, CN: nghỉ". */
    fun describe(): String {
        val runs = mutableListOf<MutableList<DayOfWeek>>()
        for (d in DayOfWeek.values()) {
            val last = runs.lastOrNull()
            if (last != null && ranges(last.first()) == ranges(d)) last.add(d) else runs.add(mutableListOf(d))
        }
        return runs.joinToString(" · ") { run ->
            val label = when (run.size) {
                1 -> dayLabel(run[0])
                2 -> "${dayLabel(run[0])}, ${dayLabel(run[1])}"
                else -> "${dayLabel(run.first())}–${dayLabel(run.last())}"
            }
            val r = ranges(run[0])
            "$label: " + if (r.isEmpty()) "nghỉ" else r.joinToString(", ") { it.format() }
        }
    }

    /** Dòng trạng thái cho tab Tổng quan: đang trong giờ tới mấy giờ, hoặc ngoài giờ thì khi nào kiểm lại. */
    fun statusText(now: LocalDateTime): String {
        currentEnd(now)?.let { return "Trong giờ thông báo, tới ${clock(it, now)}" }
        val next = nextStart(now) ?: return "Chưa đặt giờ thông báo nào"
        return "Ngoài giờ thông báo, kiểm lại lúc ${clock(next, now)}"
    }

    private fun clock(t: LocalDateTime, now: LocalDateTime): String {
        val hm = TimeRange.hm(t.hour * 60 + t.minute)
        return when (t.toLocalDate()) {
            now.toLocalDate() -> hm
            now.toLocalDate().plusDays(1) -> "$hm ngày mai"
            else -> "$hm ${dayLabel(t.dayOfWeek)}"
        }
    }

    override fun equals(other: Any?): Boolean = other is NotifySchedule && other.days == days

    override fun hashCode(): Int = days.hashCode()

    companion object {
        /** Mặc định giữ như lịch cũ: mọi ngày 06:30–22:00. */
        val DEFAULT = NotifySchedule(DayOfWeek.values().associateWith { listOf(TimeRange(390, 1320)) })

        fun dayLabel(d: DayOfWeek): String = if (d == DayOfWeek.SUNDAY) "CN" else "T${d.value + 1}"

        /** Chưa lưu → [DEFAULT]; phần hỏng thì bỏ phần đó. */
        fun parse(text: String?): NotifySchedule {
            if (text.isNullOrBlank()) return DEFAULT
            val days = mutableMapOf<DayOfWeek, List<TimeRange>>()
            for (part in text.split(";")) {
                val day = part.substringBefore("=").trim().toIntOrNull()?.takeIf { it in 1..7 }?.let { DayOfWeek.of(it) } ?: continue
                days[day] = part.substringAfter("=", "").split(",").mapNotNull { r ->
                    val s = TimeRange.parseMinute(r.substringBefore("-"))
                    val e = TimeRange.parseMinute(r.substringAfter("-", ""))
                    if (s != null && e != null) TimeRange(s, e) else null
                }
            }
            return NotifySchedule(days)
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
