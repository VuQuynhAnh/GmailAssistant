package com.personalextension.circlesearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Khung bao nét khoanh và đổi toạ độ màn khoanh → ảnh (CTS-UC01/BR-2, BR-5) */
class CropMathTest {

    private fun pts(vararg xy: Float): List<Pair<Float, Float>> = xy.toList().chunked(2) { it[0] to it[1] }

    // SC: CTS-UC01-SC2
    @Test
    fun khungBao_congLe16_kepTrongAnh() {
        assertEquals(CropBox(84, 184, 316, 416), CropMath.bounds(pts(100f, 200f, 300f, 250f, 250f, 400f), 1080, 2400))
        val corner = CropMath.bounds(pts(5f, 5f, 60f, 60f), 1080, 2400)!!
        assertEquals(0, corner.left)
        assertEquals(0, corner.top)
        val edge = CropMath.bounds(pts(1000f, 2300f, 1079f, 2399f), 1080, 2400)!!
        assertEquals(1080, edge.right)
        assertEquals(2400, edge.bottom)
    }

    // SC: CTS-UC01-SC3
    @Test
    fun netQuaNho_khongCoKhung() {
        assertNull(CropMath.bounds(pts(500f, 500f), 1080, 2400))
        assertNull(CropMath.bounds(emptyList(), 1080, 2400))
        // Đường ngang dài nhưng mỏng vẫn đủ cao nhờ lề: 2*16 + 20 = 52 ≥ 48
        assertEquals(52, CropMath.bounds(pts(100f, 500f, 600f, 520f), 1080, 2400)!!.height)
    }

    @Test
    fun doiToaDo_anhVuaKhitManHinh() {
        val same = CropMath.fit(1080, 2400, 1080f, 2400f)
        assertEquals(1f, same.scale, 0.0001f)
        assertEquals(500f to 700f, same.toImage(500f, 700f))
        // View nhỏ hơn một nửa và rộng hơn tỉ lệ ảnh: ảnh nằm giữa theo chiều ngang
        val half = CropMath.fit(1080, 2400, 640f, 1200f)
        assertEquals(0.5f, half.scale, 0.0001f)
        assertEquals(50f, half.dx, 0.0001f)
        assertEquals(200f to 400f, half.toImage(150f, 200f))
    }

    // CTS-UC01/BR-5: màn hình có bảo vệ chụp ra ảnh đen
    @Test
    fun anhDen_nhanRa() {
        assertTrue(CropMath.isBlank(IntArray(100) { 0xFF000000.toInt() }))
        assertFalse(CropMath.isBlank(IntArray(100) { if (it == 50) 0xFF202020.toInt() else 0xFF000000.toInt() }))
    }
}
