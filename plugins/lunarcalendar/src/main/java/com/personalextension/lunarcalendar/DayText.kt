package com.personalextension.lunarcalendar

/** Các dòng chữ của phần chi tiết một ngày trên tab Lịch (CAL-UC01/BR-4) */
data class DayDetail(
    /** "Thứ Ba, 17/11/2026" */
    val title: String,
    /** "Ngày 9 tháng 10 năm Bính Ngọ", tháng nhuận ghi "(nhuận)" */
    val lunar: String,
    /** Tên các ngày lễ nối bằng " · "; null khi không có lễ */
    val holidays: String?,
    /** "Ngày Mậu Ngọ, tháng Bính Tý" */
    val canChi: String,
    /** "Đông chí", ngày chuyển tiết ghi thêm "(bắt đầu hôm nay)" */
    val tietKhi: String,
)

/** Chữ trên widget ô ngày 1x1 (CAL-UC03/BR-2) */
data class DayTile(
    /** "THỨ BA", "CHỦ NHẬT" */
    val weekday: String,
    /** Ngày dương: "17" */
    val day: String,
    /** Ngày âm kèm tháng: "9/10 ÂL", tháng nhuận "9/6n ÂL" */
    val lunar: String,
    /** Chủ nhật hoặc ngày nghỉ lễ: số ngày dương tô đỏ */
    val dayRed: Boolean,
    /** Mùng 1 hoặc rằm: ngày âm tô đỏ để thấy ngay ngày cúng */
    val lunarRed: Boolean,
)

/** Kết quả đổi ngày: câu hiện ra, kèm ngày dương để "Xem trên lịch" (null khi không đổi được) */
data class ConvertResult(val text: String, val date: SolarDate?)

object DayText {

    fun longDate(jd: Int): String = "${MonthGrid.weekdayName(jd)}, ${MonthGrid.solarText(LunarCalendar.jdToDate(jd))}"

    fun detail(jd: Int): DayDetail {
        val s = LunarCalendar.jdToDate(jd)
        val lunar = LunarCalendar.solarToLunar(s.day, s.month, s.year)
        val holidays = Holidays.holidaysOf(s.day, s.month, s.year, lunar)
        val tiet = LunarCalendar.tietKhi(jd)
        return DayDetail(
            title = longDate(jd),
            lunar = MonthGrid.lunarLongText(lunar),
            holidays = if (holidays.isEmpty()) null else holidays.joinToString(" · ") { it.name },
            canChi = MonthGrid.canChiText(lunar),
            tietKhi = tiet.name + if (tiet.startsToday) " (bắt đầu hôm nay)" else "",
        )
    }

    fun tile(jd: Int): DayTile {
        val s = LunarCalendar.jdToDate(jd)
        val lunar = LunarCalendar.solarToLunar(s.day, s.month, s.year)
        val off = Holidays.holidaysOf(s.day, s.month, s.year, lunar).any { it.off }
        return DayTile(
            weekday = MonthGrid.weekdayName(jd).uppercase(),
            day = s.day.toString(),
            lunar = "${lunar.day}/${lunar.month}${if (lunar.leap) "n" else ""} ÂL",
            dayRed = off || MonthGrid.weekdayIndex(jd) == 6,
            lunarRed = lunar.day == 1 || lunar.day == 15,
        )
    }

    const val TILE_MIN_DP = 40
    const val TILE_MAX_DP = 72
    const val TILE_DEFAULT_DP = 56

    /**
     * CAL-UC03/BR-6: cỡ ô ngày người dùng chỉnh cho khớp icon trên máy (launcher không cho widget biết cỡ icon).
     * Gáy thứ và dòng ngày âm co giãn theo tỉ lệ ô gốc 56dp (15dp và 12dp), phần còn lại cho số ngày dương.
     */
    fun tileLayout(sizeDp: Int): TileLayout {
        val s = sizeDp.coerceIn(TILE_MIN_DP, TILE_MAX_DP)
        return TileLayout(s, Math.round(s * 15f / TILE_DEFAULT_DP), Math.round(s * 12f / TILE_DEFAULT_DP))
    }
}

/** Cỡ ô ngày và chiều cao gáy thứ, dòng ngày âm (dp) */
data class TileLayout(val sizeDp: Int, val headerDp: Int, val lunarDp: Int)

/**
 * Đổi ngày âm ↔ dương ở tab Tiện ích (CAL-UC01/BR-5). Lịch âm chỉ đúng trong 1900–2100; ngày dương
 * nhỏ nhất là 31/01/1900 (mùng 1 Tết năm 1900).
 */
object DateConvert {
    val MIN = SolarDate(31, 1, 1900)
    val MAX = SolarDate(31, 12, 2100)

    private fun jdOf(s: SolarDate) = LunarCalendar.jdFromDate(s.day, s.month, s.year)

    fun toLunar(s: SolarDate): ConvertResult {
        val jd = jdOf(s)
        if (jd < jdOf(MIN) || jd > jdOf(MAX)) return ConvertResult("Chọn ngày từ 31/01/1900 đến 31/12/2100", null)
        val l = LunarCalendar.solarToLunar(s.day, s.month, s.year)
        val leap = if (l.leap) " nhuận" else ""
        return ConvertResult("Ngày ${l.day} tháng ${l.month}$leap năm ${LunarCalendar.yearCanChi(l.year).name} (âm lịch)", s)
    }

    /**
     * Ngày, tháng, năm âm lấy nguyên chữ người dùng gõ. Ô trống, không phải số, năm ngoài 1900–2100,
     * tháng nhuận sai năm hay ngày 30 của tháng thiếu đều báo "Ngày âm không tồn tại".
     */
    fun toSolar(day: String, month: String, year: String, leap: Boolean): ConvertResult {
        val d = day.trim().toIntOrNull()
        val m = month.trim().toIntOrNull()
        val y = year.trim().toIntOrNull()
        val s = if (d != null && m != null && y != null && y in 1900..2100) LunarCalendar.lunarToSolar(d, m, y, leap) else null
        if (s == null) return ConvertResult("Ngày âm không tồn tại", null)
        return ConvertResult("${DayText.longDate(jdOf(s))} (dương lịch)", s)
    }
}
