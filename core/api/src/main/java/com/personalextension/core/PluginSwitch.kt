package com.personalextension.core

import android.content.Context

/**
 * Tiện ích đang bật hay tắt (PLG-UC01). Mới cài thì mọi tiện ích đều bật. Chỉ app chủ đổi trạng thái; tiện ích
 * đọc để không tự chạy lại khi đã bị tắt (vd không bật lại icon của mình).
 */
object PluginSwitch {
    private const val PREFS = "pex_plugins"

    fun isEnabled(context: Context, id: String): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(id, true)

    fun setEnabled(context: Context, id: String, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(id, enabled).apply()
    }
}
