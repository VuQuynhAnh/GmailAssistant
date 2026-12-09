package com.personalextension.circlesearch

import android.content.Context

/** Cài đặt của tiện ích Khoanh tìm, SharedPreferences theo id tiện ích (R-PREF-01). */
class CircleSettings(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences(CirclePlugin.ID, Context.MODE_PRIVATE)

    /** Người dùng đã bật vùng kích hoạt (CTS-UC02/BR-1); giữ nguyên khi tắt cả tiện ích để bật lại là có vùng. */
    var zoneEnabled: Boolean
        get() = sp.getBoolean(KEY_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_ENABLED, value).apply()

    var zone: ZoneConfig
        get() {
            val d = ZoneConfig.DEFAULT
            return ZoneConfig(
                rightEdge = sp.getBoolean(KEY_RIGHT, d.rightEdge),
                centerPercent = sp.getInt(KEY_CENTER, d.centerPercent),
                heightDp = sp.getInt(KEY_HEIGHT, d.heightDp),
                widthDp = sp.getInt(KEY_WIDTH, d.widthDp),
                alphaPercent = sp.getInt(KEY_ALPHA, d.alphaPercent),
                holdSeconds = sp.getInt(KEY_HOLD, d.holdSeconds),
            ).clamped()
        }
        set(value) {
            val c = value.clamped()
            sp.edit()
                .putBoolean(KEY_RIGHT, c.rightEdge)
                .putInt(KEY_CENTER, c.centerPercent)
                .putInt(KEY_HEIGHT, c.heightDp)
                .putInt(KEY_WIDTH, c.widthDp)
                .putInt(KEY_ALPHA, c.alphaPercent)
                .putInt(KEY_HOLD, c.holdSeconds)
                .apply()
        }

    private companion object {
        const val KEY_ENABLED = "zone_enabled"
        const val KEY_RIGHT = "zone_right"
        const val KEY_CENTER = "zone_center"
        const val KEY_HEIGHT = "zone_height"
        const val KEY_WIDTH = "zone_width"
        const val KEY_ALPHA = "zone_alpha"
        const val KEY_HOLD = "zone_hold"
    }
}
