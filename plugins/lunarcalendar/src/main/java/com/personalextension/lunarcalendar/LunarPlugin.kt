package com.personalextension.lunarcalendar

import android.content.Context
import android.content.Intent
import com.personalextension.core.Plugin

/** Tiện ích Lịch âm: lịch tháng có ngày âm, đổi ngày âm ↔ dương, widget lịch tháng 4x4 và ô ngày 1x1. */
object LunarPlugin : Plugin {
    const val ID = "lunar"

    override val id = ID
    override val title = "Lịch âm"
    override val description = "Lịch âm Việt Nam, đổi ngày âm ↔ dương, widget lịch tháng và ô ngày chạy không cần mạng."
    override val icon = R.drawable.lunar_ic_launcher_foreground
    override val iconColor = 0xFFFFFDF7

    override val components = listOf(MonthWidgetProvider::class.java.name, DayWidgetProvider::class.java.name)

    override fun launchIntent(context: Context) = Intent(context, MainActivity::class.java)

    /** Bật lại: hẹn vẽ lại widget lúc 0 giờ để widget đang có sang đúng ngày. */
    override fun onEnable(context: Context) {
        MonthWidgetProvider.scheduleMidnight(context)
    }
}
