package com.personalextension.lunarcalendar

import android.content.Context
import android.content.res.Configuration

/**
 * Giao diện sáng/tối chọn ở tab Cài đặt (user chốt 2026-11-17), áp cho cả màn hình app và widget
 * màn hình chính.
 * "system" = theo chế độ sáng/tối của điện thoại.
 */
object AppTheme {
    // Tên SharedPreferences theo id tiện ích để không đụng dữ liệu của tiện ích khác trong cùng app
    private const val PREFS = LunarPlugin.ID
    private const val KEY_THEME = "theme"
    val MODES = setOf("light", "dark", "system")

    fun mode(ctx: Context): String = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, "system") ?: "system"

    /** Lưu lựa chọn mới; trả true nếu khác lựa chọn cũ (cần vẽ lại widget) */
    fun save(ctx: Context, mode: String): Boolean {
        if (mode !in MODES || mode == mode(ctx)) return false
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_THEME, mode).apply()
        return true
    }

    fun isDark(ctx: Context): Boolean = when (mode(ctx)) {
        "light" -> false
        "dark" -> true
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
}
