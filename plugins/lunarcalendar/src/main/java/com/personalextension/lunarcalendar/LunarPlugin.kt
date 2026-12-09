package com.personalextension.lunarcalendar

import android.content.Context
import android.content.Intent
import com.personalextension.core.Plugin

/** Tiện ích Lịch âm: lịch tháng có ngày âm, đổi ngày âm ↔ dương, widget lịch tháng, icon đổi theo ngày. */
object LunarPlugin : Plugin {
    const val ID = "lunar"

    override val id = ID
    override val title = "Lịch âm"
    override val description = "Lịch âm Việt Nam, đổi ngày âm ↔ dương, widget lịch tháng chạy không cần mạng."
    override val icon = R.drawable.lunar_ic_launcher_foreground
    override val iconColor = 0xFFFFFDF7

    // Các bí danh icon không nằm đây: DayIcon tự chọn bật đúng một bí danh mỗi ngày
    override val components = listOf(MonthWidgetProvider::class.java.name)

    override fun launchIntent(context: Context) = Intent(context, MainActivity::class.java)

    /** Bật lại: hiện lại icon Lịch âm đúng ngày hôm nay và hẹn đổi icon lúc 0 giờ. */
    override fun onEnable(context: Context) {
        DayIcon.update(context)
        MonthWidgetProvider.scheduleMidnight(context)
    }

    /** Tắt: gỡ icon Lịch âm. Widget lịch tháng do app chủ tắt cùng các thành phần khác của tiện ích. */
    override fun onDisable(context: Context) {
        DayIcon.hideAll(context)
    }
}
