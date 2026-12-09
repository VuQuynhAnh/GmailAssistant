package com.personalextension.circlesearch

import android.content.Context

/** Cài đặt của tiện ích Khoanh tìm, SharedPreferences theo id tiện ích (R-PREF-01). */
class CircleSettings(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences(CirclePlugin.ID, Context.MODE_PRIVATE)

    /** Người dùng đã bật vùng kích hoạt (CTS-UC02/BR-1); giữ nguyên khi tắt cả tiện ích để bật lại là có vùng. */
    var zoneEnabled: Boolean
        get() = sp.getBoolean(KEY_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_ENABLED, value).apply()

    /** Cài đặt bản đầu (chưa có tâm X) đọc theo kiểu cũ rồi chuyển, để vùng vẫn ở đúng chỗ người dùng đã chỉnh */
    var zone: ZoneConfig
        get() {
            val d = ZoneConfig.DEFAULT
            if (!sp.contains(KEY_CENTER_X) && (sp.contains(KEY_LEGACY_RIGHT) || sp.contains(KEY_LEGACY_CENTER))) {
                return ZoneConfig.fromLegacy(
                    rightEdge = sp.getBoolean(KEY_LEGACY_RIGHT, true),
                    centerPercent = sp.getInt(KEY_LEGACY_CENTER, 35),
                    heightDp = sp.getInt(KEY_HEIGHT, d.heightDp),
                    widthDp = sp.getInt(KEY_WIDTH, d.widthDp),
                    alphaPercent = sp.getInt(KEY_ALPHA, d.alphaPercent),
                    holdSeconds = sp.getInt(KEY_HOLD, d.holdSeconds),
                )
            }
            // Chỉ có thanh dài hoặc chữ nhật (user chốt 2026-12-09); hình khác đã lưu từ bản trước (tròn, bầu dục) đọc thành
            // thanh dài cùng cỡ
            val saved = ZoneShape.values().firstOrNull { it.name == sp.getString(KEY_SHAPE, null) }
            val shape = if (saved == ZoneShape.ROUNDED) ZoneShape.ROUNDED else ZoneShape.PILL
            return ZoneConfig(
                shape = shape,
                centerX = sp.getInt(KEY_CENTER_X, d.centerX),
                centerY = sp.getInt(KEY_CENTER_Y, d.centerY),
                widthDp = sp.getInt(KEY_WIDTH, d.widthDp),
                heightDp = sp.getInt(KEY_HEIGHT, d.heightDp),
                alphaPercent = sp.getInt(KEY_ALPHA, d.alphaPercent),
                holdSeconds = sp.getInt(KEY_HOLD, d.holdSeconds),
            ).clamped()
        }
        set(value) {
            val c = value.clamped()
            sp.edit()
                .putString(KEY_SHAPE, c.shape.name)
                .putInt(KEY_CENTER_X, c.centerX)
                .putInt(KEY_CENTER_Y, c.centerY)
                .putInt(KEY_WIDTH, c.widthDp)
                .putInt(KEY_HEIGHT, c.heightDp)
                .putInt(KEY_ALPHA, c.alphaPercent)
                .putInt(KEY_HOLD, c.holdSeconds)
                .remove(KEY_LEGACY_RIGHT)
                .remove(KEY_LEGACY_CENTER)
                .apply()
        }

    private companion object {
        const val KEY_ENABLED = "zone_enabled"
        const val KEY_SHAPE = "zone_shape"
        const val KEY_CENTER_X = "zone_cx"
        const val KEY_CENTER_Y = "zone_cy"
        const val KEY_HEIGHT = "zone_height"
        const val KEY_WIDTH = "zone_width"
        const val KEY_ALPHA = "zone_alpha"
        const val KEY_HOLD = "zone_hold"
        /** Bản đầu: mép trái/phải và vị trí dọc theo % */
        const val KEY_LEGACY_RIGHT = "zone_right"
        const val KEY_LEGACY_CENTER = "zone_center"
    }
}
