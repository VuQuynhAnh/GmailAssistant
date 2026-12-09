package com.personalextension.circlesearch

import android.content.Context
import android.os.Build
import android.view.WindowManager

/** Kích thước màn hình thật (điểm ảnh, theo hướng đang xoay), gồm cả thanh trạng thái, thanh điều hướng, vùng khuyết. */
object ScreenInfo {
    @Suppress("DEPRECATION")
    fun realSize(context: Context): Pair<Int, Int>? {
        val wm = context.getSystemService(WindowManager::class.java) ?: return null
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.maximumWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val m = android.util.DisplayMetrics()
            wm.defaultDisplay.getRealMetrics(m)
            m.widthPixels to m.heightPixels
        }
    }
}
