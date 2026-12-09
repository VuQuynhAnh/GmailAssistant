package com.personalextension.circlesearch

import org.junit.Assert.assertEquals
import org.junit.Test

/** Vị trí vùng kích hoạt trên màn hình (CTS-UC02/BR-2) */
class ZoneGeometryTest {

    // SC: CTS-UC02-SC3
    @Test
    fun mepPhai_tamO35PhanTram() {
        val z = ZoneConfig(rightEdge = true, centerPercent = 35, heightDp = 120, widthDp = 20, alphaPercent = 15, holdSeconds = 4)
        assertEquals(ZoneRect(x = 1020, y = 660, width = 60, height = 360), ZoneGeometry.place(z, 1080, 2400, 3f))
    }

    @Test
    fun mepTrai_vaKhongTranKhoiManHinh() {
        val top = ZoneConfig(rightEdge = false, centerPercent = 0, heightDp = 300, widthDp = 20, alphaPercent = 15, holdSeconds = 4)
        assertEquals(ZoneRect(x = 0, y = 0, width = 60, height = 900), ZoneGeometry.place(top, 1080, 2400, 3f))
        val bottom = top.copy(centerPercent = 100)
        assertEquals(1500, ZoneGeometry.place(bottom, 1080, 2400, 3f).y)
    }

    @Test
    fun caiDatNgoaiKhoang_biKepLai() {
        val z = ZoneConfig(rightEdge = true, centerPercent = 150, heightDp = 1000, widthDp = 1, alphaPercent = 99, holdSeconds = 60).clamped()
        assertEquals(100, z.centerPercent)
        assertEquals(ZoneConfig.MAX_HEIGHT_DP, z.heightDp)
        assertEquals(ZoneConfig.MIN_WIDTH_DP, z.widthDp)
        assertEquals(ZoneConfig.MAX_ALPHA, z.alphaPercent)
        assertEquals(ZoneConfig.MAX_HOLD, z.holdSeconds)
    }
}
