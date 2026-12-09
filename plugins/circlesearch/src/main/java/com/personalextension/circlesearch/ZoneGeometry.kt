package com.personalextension.circlesearch

import kotlin.math.roundToInt

/** Hình của vùng kích hoạt (CTS-UC02/BR-2); [label] là chữ trên nút chọn */
enum class ZoneShape(val label: String) {
    PILL("Thanh dài"),
    CIRCLE("Tròn"),
    OVAL("Bầu dục"),
    ROUNDED("Chữ nhật"),
}

/**
 * Cài đặt vùng kích hoạt (CTS-UC02/BR-2, BR-3). Vùng đặt tự do: [centerX], [centerY] là tâm vùng tính theo phần vạn
 * chiều rộng / chiều cao màn hình (đủ mịn để ôm đúng lỗ camera, và không phụ thuộc độ phân giải hay xoay màn hình).
 * [alphaPercent] là độ hiện lúc chưa chạm (0 = trong suốt hẳn nhưng vẫn nhận chạm). Hình tròn: cao luôn bằng rộng.
 */
data class ZoneConfig(
    val shape: ZoneShape,
    val centerX: Int,
    val centerY: Int,
    val widthDp: Int,
    val heightDp: Int,
    val alphaPercent: Int,
    val holdSeconds: Int,
) {
    /** Giá trị đọc từ bộ nhớ, thanh trượt hay màn đặt vùng đều kẹp về khoảng cho phép */
    fun clamped(): ZoneConfig {
        val w = widthDp.coerceIn(MIN_SIZE_DP, MAX_WIDTH_DP)
        return copy(
            centerX = centerX.coerceIn(0, SCALE),
            centerY = centerY.coerceIn(0, SCALE),
            widthDp = w,
            heightDp = if (shape == ZoneShape.CIRCLE) w else heightDp.coerceIn(MIN_SIZE_DP, MAX_HEIGHT_DP),
            alphaPercent = alphaPercent.coerceIn(0, MAX_ALPHA),
            holdSeconds = holdSeconds.coerceIn(MIN_HOLD, MAX_HOLD),
        )
    }

    /** Xoay ngang ↔ dọc quanh tâm: đổi chỗ rộng và cao (hình tròn không đổi) */
    fun rotated(): ZoneConfig = copy(widthDp = heightDp, heightDp = widthDp).clamped()

    companion object {
        /** Toạ độ tâm tính theo phần vạn màn hình */
        const val SCALE = 10_000
        const val MIN_SIZE_DP = 12
        // Rộng và cao cùng khoảng để xoay ngang ↔ dọc không mất cỡ
        const val MAX_WIDTH_DP = 600
        const val MAX_HEIGHT_DP = 600
        const val MAX_ALPHA = 100
        const val MIN_HOLD = 1
        const val MAX_HOLD = 6

        /** Mặc định: dải hẹp sát mép phải, hơi cao hơn giữa màn hình, mờ vừa đủ thấy, giữ 4 giây (user chốt 2026-12-09) */
        val DEFAULT = ZoneConfig(ZoneShape.PILL, centerX = SCALE, centerY = 3_500, widthDp = 20, heightDp = 120, alphaPercent = 15, holdSeconds = 4)

        /** Cài đặt bản đầu (mép trái/phải + vị trí dọc theo %) chuyển sang dạng đặt tự do, vùng vẫn nằm đúng chỗ cũ */
        fun fromLegacy(rightEdge: Boolean, centerPercent: Int, heightDp: Int, widthDp: Int, alphaPercent: Int, holdSeconds: Int) =
            ZoneConfig(ZoneShape.PILL, if (rightEdge) SCALE else 0, centerPercent * 100, widthDp, heightDp, alphaPercent, holdSeconds).clamped()
    }
}

/** Vị trí cửa sổ vùng kích hoạt, tính bằng điểm ảnh từ góc trên trái màn hình */
data class ZoneRect(val x: Int, val y: Int, val width: Int, val height: Int)

/** Khoảng cách (dp) từ cạnh vùng tới mép trái, phải, trên, dưới của màn hình */
data class ZoneOffsets(val leftDp: Int, val rightDp: Int, val topDp: Int, val bottomDp: Int)

object ZoneGeometry {
    /** Lề quanh lỗ camera để ngón tay chạm trúng dễ hơn */
    const val CAMERA_MARGIN_DP = 12
    /** Máy không có vùng khuyết: vòng tròn giữa mép trên */
    const val NO_CUTOUT_TOP_DP = 20
    const val NO_CUTOUT_SIZE_DP = 40

    /** Đặt vùng quanh tâm đã cài, không tràn khỏi màn hình (tâm sát mép thì vùng nằm sát mép). */
    fun place(config: ZoneConfig, screenWidth: Int, screenHeight: Int, density: Float): ZoneRect {
        val c = config.clamped()
        val w = (c.widthDp * density).roundToInt().coerceIn(1, screenWidth)
        val h = (c.heightDp * density).roundToInt().coerceIn(1, screenHeight)
        val cx = (screenWidth * c.centerX.toDouble() / ZoneConfig.SCALE).roundToInt()
        val cy = (screenHeight * c.centerY.toDouble() / ZoneConfig.SCALE).roundToInt()
        return ZoneRect((cx - w / 2).coerceIn(0, screenWidth - w), (cy - h / 2).coerceIn(0, screenHeight - h), w, h)
    }

    /** Vị trí vùng đang cài theo khoảng cách tới các mép màn hình, để hiện và nhập bằng số */
    fun offsets(config: ZoneConfig, screenWidth: Int, screenHeight: Int, density: Float): ZoneOffsets {
        val r = place(config, screenWidth, screenHeight, density)
        return ZoneOffsets(
            leftDp = (r.x / density).roundToInt(),
            rightDp = ((screenWidth - r.x - r.width) / density).roundToInt(),
            topDp = (r.y / density).roundToInt(),
            bottomDp = ((screenHeight - r.y - r.height) / density).roundToInt(),
        )
    }

    /**
     * Đặt vùng theo số nhập tay: cách mép trái (hoặc mép phải khi [fromRight]) [sideDp], cách mép trên [topDp].
     * Giữ hình và cỡ. Số quá lớn thì vùng nằm sát mép đối diện (không tràn khỏi màn hình).
     */
    fun moveTo(config: ZoneConfig, fromRight: Boolean, sideDp: Int, topDp: Int, screenWidth: Int, screenHeight: Int, density: Float): ZoneConfig {
        val c = config.clamped()
        val w = (c.widthDp * density).roundToInt().coerceIn(1, screenWidth)
        val h = (c.heightDp * density).roundToInt().coerceIn(1, screenHeight)
        val side = (sideDp.coerceAtLeast(0) * density).roundToInt()
        val x = (if (fromRight) screenWidth - w - side else side).coerceIn(0, screenWidth - w)
        val y = (topDp.coerceAtLeast(0) * density).roundToInt().coerceIn(0, screenHeight - h)
        // Tâm tính đúng như place() (x = tâm - rộng/2) để đặt lại ra đúng điểm ảnh vừa nhập
        return c.copy(
            centerX = ((x + w / 2) * ZoneConfig.SCALE.toDouble() / screenWidth).roundToInt(),
            centerY = ((y + h / 2) * ZoneConfig.SCALE.toDouble() / screenHeight).roundToInt(),
        ).clamped()
    }

    /** Màn đặt vùng: khung người dùng vừa kéo (điểm ảnh) thành cài đặt; giữ hình, độ hiện, thời gian giữ của [base]. */
    fun fromRect(rect: ZoneRect, screenWidth: Int, screenHeight: Int, density: Float, base: ZoneConfig): ZoneConfig =
        base.copy(
            centerX = ((rect.x + rect.width / 2.0) * ZoneConfig.SCALE / screenWidth).roundToInt(),
            centerY = ((rect.y + rect.height / 2.0) * ZoneConfig.SCALE / screenHeight).roundToInt(),
            widthDp = (rect.width / density).roundToInt(),
            heightDp = (rect.height / density).roundToInt(),
        ).clamped()

    /**
     * Mẫu "Quanh camera": hình tròn tâm ở giữa lỗ camera, rộng hơn lỗ [CAMERA_MARGIN_DP] mỗi phía.
     * [cutout]: khung vùng khuyết trên màn hình (điểm ảnh), null khi máy không có.
     */
    fun aroundCamera(cutout: ZoneRect?, screenWidth: Int, screenHeight: Int, density: Float, base: ZoneConfig): ZoneConfig {
        if (cutout == null) {
            return base.copy(
                shape = ZoneShape.CIRCLE,
                centerX = ZoneConfig.SCALE / 2,
                centerY = (NO_CUTOUT_TOP_DP * density * ZoneConfig.SCALE / screenHeight).roundToInt(),
                widthDp = NO_CUTOUT_SIZE_DP,
                heightDp = NO_CUTOUT_SIZE_DP,
            ).clamped()
        }
        val size = (maxOf(cutout.width, cutout.height) / density + 2 * CAMERA_MARGIN_DP).roundToInt()
        return base.copy(
            shape = ZoneShape.CIRCLE,
            centerX = ((cutout.x + cutout.width / 2.0) * ZoneConfig.SCALE / screenWidth).roundToInt(),
            centerY = ((cutout.y + cutout.height / 2.0) * ZoneConfig.SCALE / screenHeight).roundToInt(),
            widthDp = size,
            heightDp = size,
        ).clamped()
    }

    /**
     * Điểm ([x], [y]) trong cửa sổ cỡ [width]x[height] có nằm trong hình không. Cửa sổ nổi luôn là chữ nhật nên góc
     * ngoài hình tròn/bầu dục vẫn chặn chạm xuống app bên dưới; chỉ không tính là đang giữ vùng (CTS-UC02/BR-4).
     */
    fun contains(shape: ZoneShape, width: Int, height: Int, x: Float, y: Float): Boolean {
        if (shape == ZoneShape.PILL || shape == ZoneShape.ROUNDED) return x in 0f..width.toFloat() && y in 0f..height.toFloat()
        val rx = width / 2f
        val ry = height / 2f
        val dx = (x - rx) / rx
        val dy = (y - ry) / ry
        return dx * dx + dy * dy <= 1f
    }
}
