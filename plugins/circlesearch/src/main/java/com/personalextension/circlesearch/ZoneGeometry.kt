package com.personalextension.circlesearch

import kotlin.math.roundToInt

/**
 * Cài đặt vùng kích hoạt (CTS-UC02/BR-2, BR-3). [centerPercent] là tâm vùng theo phần trăm chiều cao màn hình;
 * [alphaPercent] là độ hiện lúc chưa chạm (0 = trong suốt hẳn nhưng vẫn nhận chạm).
 */
data class ZoneConfig(
    val rightEdge: Boolean,
    val centerPercent: Int,
    val heightDp: Int,
    val widthDp: Int,
    val alphaPercent: Int,
    val holdSeconds: Int,
) {
    /** Giá trị đọc từ bộ nhớ hay thanh trượt đều kẹp về khoảng cho phép */
    fun clamped() = copy(
        centerPercent = centerPercent.coerceIn(0, 100),
        heightDp = heightDp.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP),
        widthDp = widthDp.coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP),
        alphaPercent = alphaPercent.coerceIn(0, MAX_ALPHA),
        holdSeconds = holdSeconds.coerceIn(MIN_HOLD, MAX_HOLD),
    )

    companion object {
        const val MIN_HEIGHT_DP = 60
        const val MAX_HEIGHT_DP = 300
        const val MIN_WIDTH_DP = 12
        const val MAX_WIDTH_DP = 48
        const val MAX_ALPHA = 60
        const val MIN_HOLD = 2
        const val MAX_HOLD = 6

        /** Mặc định: dải hẹp mép phải, hơi cao hơn giữa màn hình, mờ vừa đủ thấy, giữ 4 giây (user chốt 2026-12-09) */
        val DEFAULT = ZoneConfig(rightEdge = true, centerPercent = 35, heightDp = 120, widthDp = 20, alphaPercent = 15, holdSeconds = 4)
    }
}

/** Vị trí cửa sổ vùng kích hoạt, tính bằng điểm ảnh từ góc trên trái màn hình */
data class ZoneRect(val x: Int, val y: Int, val width: Int, val height: Int)

object ZoneGeometry {
    /** Đặt vùng sát mép đã chọn, tâm ở [ZoneConfig.centerPercent] chiều cao, không tràn khỏi màn hình. */
    fun place(config: ZoneConfig, screenWidth: Int, screenHeight: Int, density: Float): ZoneRect {
        val c = config.clamped()
        val w = (c.widthDp * density).roundToInt().coerceAtMost(screenWidth)
        val h = (c.heightDp * density).roundToInt().coerceAtMost(screenHeight)
        val centerY = screenHeight * c.centerPercent / 100
        val y = (centerY - h / 2).coerceIn(0, screenHeight - h)
        val x = if (c.rightEdge) screenWidth - w else 0
        return ZoneRect(x, y, w, h)
    }
}
