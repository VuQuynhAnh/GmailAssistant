package com.personalextension.circlesearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hình, vị trí, cỡ vùng kích hoạt trên màn hình (CTS-UC02/BR-2) */
class ZoneGeometryTest {

    // SC: CTS-UC02-SC3 (cài đặt cũ mép phải 35% chuyển sang dạng mới vẫn ra đúng chỗ cũ)
    @Test
    fun caiDatCu_mepPhai35PhanTram_vanSatMepPhai() {
        val z = ZoneConfig.fromLegacy(rightEdge = true, centerPercent = 35, heightDp = 120, widthDp = 20, alphaPercent = 15, holdSeconds = 4)
        assertEquals(ZoneShape.PILL, z.shape)
        assertEquals(ZoneRect(x = 1020, y = 660, width = 60, height = 360), ZoneGeometry.place(z, 1080, 2400, 3f))
    }

    @Test
    fun caiDatCu_mepTrai() {
        val z = ZoneConfig.fromLegacy(rightEdge = false, centerPercent = 0, heightDp = 300, widthDp = 20, alphaPercent = 15, holdSeconds = 4)
        assertEquals(ZoneRect(x = 0, y = 0, width = 60, height = 900), ZoneGeometry.place(z, 1080, 2400, 3f))
    }

    // SC: CTS-UC02-SC4
    @Test
    fun datTuDoGiuaManHinh() {
        val z = ZoneConfig(ZoneShape.OVAL, centerX = 5000, centerY = 5000, widthDp = 100, heightDp = 60, alphaPercent = 30, holdSeconds = 3)
        assertEquals(ZoneRect(x = 390, y = 1110, width = 300, height = 180), ZoneGeometry.place(z, 1080, 2400, 3f))
    }

    @Test
    fun tamSatGoc_vungKhongTranKhoiManHinh() {
        val z = ZoneConfig(ZoneShape.ROUNDED, centerX = 10000, centerY = 10000, widthDp = 100, heightDp = 100, alphaPercent = 30, holdSeconds = 3)
        assertEquals(ZoneRect(x = 780, y = 2100, width = 300, height = 300), ZoneGeometry.place(z, 1080, 2400, 3f))
    }

    @Test
    fun caiDatNgoaiKhoang_biKepLai_hinhTronCaoBangRong() {
        val z = ZoneConfig(ZoneShape.CIRCLE, centerX = 20000, centerY = -5, widthDp = 1, heightDp = 1000, alphaPercent = 150, holdSeconds = 60).clamped()
        assertEquals(ZoneConfig.SCALE, z.centerX)
        assertEquals(0, z.centerY)
        assertEquals(ZoneConfig.MIN_SIZE_DP, z.widthDp)
        assertEquals(z.widthDp, z.heightDp)
        assertEquals(ZoneConfig.MAX_ALPHA, z.alphaPercent)
        assertEquals(ZoneConfig.MAX_HOLD, z.holdSeconds)
        val big = ZoneConfig(ZoneShape.OVAL, 0, 0, widthDp = 999, heightDp = 999, alphaPercent = 0, holdSeconds = 0).clamped()
        assertEquals(ZoneConfig.MAX_WIDTH_DP, big.widthDp)
        assertEquals(ZoneConfig.MAX_HEIGHT_DP, big.heightDp)
        assertEquals(ZoneConfig.MIN_HOLD, big.holdSeconds)
    }

    // Màn đặt vùng: kéo xong lưu lại, đặt lại phải ra đúng chỗ vừa kéo
    @Test
    fun luuTuKhungDaKeo_datLaiDungCho() {
        val z = ZoneGeometry.fromRect(ZoneRect(1020, 660, 60, 360), 1080, 2400, 3f, ZoneConfig.DEFAULT)
        assertEquals(9722, z.centerX)
        assertEquals(3500, z.centerY)
        assertEquals(20, z.widthDp)
        assertEquals(120, z.heightDp)
        assertEquals(ZoneRect(1020, 660, 60, 360), ZoneGeometry.place(z, 1080, 2400, 3f))
    }

    // SC: CTS-UC02-SC5
    @Test
    fun quanhCamera_hinhTronOmLoCamera() {
        val z = ZoneGeometry.aroundCamera(ZoneRect(700, 40, 40, 40), 1440, 3216, 3.5f, ZoneConfig.DEFAULT)
        assertEquals(ZoneShape.CIRCLE, z.shape)
        assertEquals(5000, z.centerX)
        assertEquals(187, z.centerY)
        assertEquals(35, z.widthDp)
        assertEquals(35, z.heightDp)
        // Giữ độ hiện, thời gian giữ đang cài
        assertEquals(ZoneConfig.DEFAULT.alphaPercent, z.alphaPercent)
        assertEquals(ZoneConfig.DEFAULT.holdSeconds, z.holdSeconds)
    }

    @Test
    fun quanhCamera_mayKhongCoVungKhuyet_giuaMepTren() {
        val z = ZoneGeometry.aroundCamera(null, 1440, 3216, 3.5f, ZoneConfig.DEFAULT)
        assertEquals(5000, z.centerX)
        assertEquals(218, z.centerY)
        assertEquals(ZoneGeometry.NO_CUTOUT_SIZE_DP, z.widthDp)
    }

    @Test
    fun chamNgoaiHinhTronBauDuc_khongTinh() {
        assertTrue(ZoneGeometry.contains(ZoneShape.OVAL, 100, 50, 50f, 25f))
        assertFalse(ZoneGeometry.contains(ZoneShape.OVAL, 100, 50, 2f, 2f))
        assertFalse(ZoneGeometry.contains(ZoneShape.CIRCLE, 100, 100, 5f, 95f))
        assertTrue(ZoneGeometry.contains(ZoneShape.PILL, 100, 50, 2f, 2f))
        assertTrue(ZoneGeometry.contains(ZoneShape.ROUNDED, 100, 50, 99f, 49f))
    }

    // SC: CTS-UC02-SC6 (nhập số: cách mép phải 0, cách mép trên 100dp)
    @Test
    fun nhapSo_cachMepPhaiVaMepTren() {
        val z = ZoneGeometry.moveTo(ZoneConfig.DEFAULT, fromRight = true, sideDp = 0, topDp = 100, screenWidth = 1080, screenHeight = 2400, density = 3f)
        assertEquals(ZoneRect(1020, 300, 60, 360), ZoneGeometry.place(z, 1080, 2400, 3f))
        assertEquals(ZoneOffsets(leftDp = 340, rightDp = 0, topDp = 100, bottomDp = 580), ZoneGeometry.offsets(z, 1080, 2400, 3f))
    }

    @Test
    fun nhapSo_cachMepTrai_doRongLe_vanDungDiemAnh() {
        val oval = ZoneConfig(ZoneShape.OVAL, 5000, 5000, widthDp = 100, heightDp = 60, alphaPercent = 30, holdSeconds = 3)
        val z = ZoneGeometry.moveTo(oval, fromRight = false, sideDp = 10, topDp = 50, screenWidth = 1080, screenHeight = 2400, density = 3f)
        assertEquals(ZoneRect(30, 150, 300, 180), ZoneGeometry.place(z, 1080, 2400, 3f))
        assertEquals(ZoneOffsets(10, 250, 50, 690), ZoneGeometry.offsets(z, 1080, 2400, 3f))
        // Rộng 21dp ra 63 điểm ảnh (lẻ): đặt lại vẫn đúng điểm ảnh vừa nhập
        val odd = ZoneGeometry.moveTo(oval.copy(widthDp = 21), false, 7, 0, 1080, 2400, 3f)
        assertEquals(21, ZoneGeometry.place(odd, 1080, 2400, 3f).x)
        assertEquals(7, ZoneGeometry.offsets(odd, 1080, 2400, 3f).leftDp)
    }

    @Test
    fun nhapSoQuaLon_vungSatMepDoiDien() {
        val z = ZoneGeometry.moveTo(ZoneConfig.DEFAULT, fromRight = true, sideDp = 1000, topDp = 5000, screenWidth = 1080, screenHeight = 2400, density = 3f)
        assertEquals(ZoneRect(0, 2040, 60, 360), ZoneGeometry.place(z, 1080, 2400, 3f))
    }

    // SC: CTS-UC02-SC7
    @Test
    fun xoayNgangDoc_doiRongCao_giuTam() {
        val oval = ZoneConfig(ZoneShape.OVAL, 4000, 6000, widthDp = 100, heightDp = 60, alphaPercent = 30, holdSeconds = 3)
        val r = oval.rotated()
        assertEquals(60, r.widthDp)
        assertEquals(100, r.heightDp)
        assertEquals(oval.centerX, r.centerX)
        assertEquals(oval.centerY, r.centerY)
        val bar = ZoneConfig(ZoneShape.ROUNDED, 5000, 5000, widthDp = 20, heightDp = 500, alphaPercent = 30, holdSeconds = 3)
        assertEquals(500, bar.rotated().widthDp)
        assertEquals(bar, bar.rotated().rotated())
        val circle = ZoneConfig(ZoneShape.CIRCLE, 5000, 5000, 40, 40, 30, 3)
        assertEquals(circle, circle.rotated())
    }

    // Giữ ngắn nhất 1 giây (user chốt 2026-12-09)
    @Test
    fun giuMotGiay_duocPhep() {
        assertEquals(1, ZoneConfig.DEFAULT.copy(holdSeconds = 1).clamped().holdSeconds)
        assertEquals(1, ZoneConfig.DEFAULT.copy(holdSeconds = 0).clamped().holdSeconds)
    }
}
