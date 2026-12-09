package com.personalextension.circlesearch

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/** Vùng cắt trên ảnh màn hình, điểm ảnh; [right], [bottom] không tính vào vùng */
data class CropBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

/** Ảnh vẽ vừa khít trong màn khoanh: tỉ lệ thu và độ lệch để đổi toạ độ chạm sang toạ độ ảnh */
data class Fit(val scale: Float, val dx: Float, val dy: Float) {
    fun toImage(x: Float, y: Float): Pair<Float, Float> = (x - dx) / scale to (y - dy) / scale
}

/** Phép tính của màn khoanh, không đụng Android API để test được (CTS-UC01/BR-2, BR-5) */
object CropMath {
    /** Lề thêm quanh nét khoanh để không cắt sát mép vật cần tìm */
    const val MARGIN = 16

    /** Vùng nhỏ hơn mức này ở một chiều thì coi như chưa khoanh (vd chỉ chạm một chấm) */
    const val MIN_SIZE = 48

    /** Khung bao các điểm của nét khoanh (toạ độ ảnh), cộng lề, kẹp trong ảnh; quá nhỏ thì null. */
    fun bounds(points: List<Pair<Float, Float>>, imageWidth: Int, imageHeight: Int): CropBox? {
        if (points.isEmpty()) return null
        val left = (floor(points.minOf { it.first }).toInt() - MARGIN).coerceAtLeast(0)
        val top = (floor(points.minOf { it.second }).toInt() - MARGIN).coerceAtLeast(0)
        val right = (ceil(points.maxOf { it.first }).toInt() + MARGIN).coerceAtMost(imageWidth)
        val bottom = (ceil(points.maxOf { it.second }).toInt() + MARGIN).coerceAtMost(imageHeight)
        val box = CropBox(left, top, right, bottom)
        return if (box.width < MIN_SIZE || box.height < MIN_SIZE) null else box
    }

    /** Ảnh giữ tỉ lệ, vừa khít trong view và nằm giữa (thường khớp 1:1 vì ảnh chụp đúng cỡ màn hình). */
    fun fit(imageWidth: Int, imageHeight: Int, viewWidth: Float, viewHeight: Float): Fit {
        val scale = min(viewWidth / imageWidth, viewHeight / imageHeight)
        return Fit(scale, (viewWidth - imageWidth * scale) / 2, (viewHeight - imageHeight * scale) / 2)
    }

    /** Mọi điểm mẫu đều đen (bỏ qua độ trong suốt): màn hình có bảo vệ chống chụp. */
    fun isBlank(samples: IntArray): Boolean = samples.all { (it and 0x00FFFFFF) == 0 }
}
