package com.personalextension.lunarcalendar

/**
 * Bảng màu của màn hình app (R-UI-05): nền đen than, điểm nhấn vàng kim, đỏ cho ngày nghỉ lễ và
 * Chủ nhật, xanh cho thứ Bảy. Hai bộ sáng/tối cùng tên màu; cặp chữ/nền đủ tương phản ≥ 4.5:1.
 * Widget màn hình chính có bảng riêng trong `MonthWidgetProvider` (cùng tông màu).
 */
class AppColors(
    val bg: Int,
    val surface: Int,
    val surface2: Int,
    val line: Int,
    val ink: Int,
    val muted: Int,
    val gold: Int,
    val bad: Int,
    val sat: Int,
) {
    companion object {
        val DARK = AppColors(
            bg = 0xFF0F0F10.toInt(), surface = 0xFF18181B.toInt(), surface2 = 0xFF232327.toInt(), line = 0xFF2C2C31.toInt(),
            ink = 0xFFF4F1EA.toInt(), muted = 0xFFA8A29E.toInt(), gold = 0xFFD4AF37.toInt(), bad = 0xFFF87171.toInt(), sat = 0xFF60A5FA.toInt(),
        )
        val LIGHT = AppColors(
            bg = 0xFFFAF8F3.toInt(), surface = 0xFFFFFFFF.toInt(), surface2 = 0xFFF1EDE4.toInt(), line = 0xFFE2DDD1.toInt(),
            ink = 0xFF1F1F23.toInt(), muted = 0xFF66615A.toInt(), gold = 0xFF8A6700.toInt(), bad = 0xFFC62828.toInt(), sat = 0xFF1D4ED8.toInt(),
        )
    }
}
