package com.personalextension.circlesearch

import org.junit.Assert.assertEquals
import org.junit.Test

/** Vị trí, cỡ, toạ độ của thanh kích hoạt trên màn hình (CTS-UC02/BR-2, BR-3) */
class ZoneGeometryTest {

    // SC: CTS-UC02-SC3 (cài đặt bản đầu mép phải 35% chuyển sang dạng mới vẫn ra đúng chỗ cũ)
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
    fun nhapToaDo_cachTraiCachTren() {
        val bar = ZoneConfig(ZoneShape.ROUNDED, 5000, 5000, widthDp = 100, heightDp = 60, alphaPercent = 30, holdSeconds = 3)
        val z = ZoneGeometry.moveTo(bar, leftDp = 10, topDp = 50, screenWidth = 1080, screenHeight = 2400, density = 3f)
        assertEquals(ZoneRect(30, 150, 300, 180), ZoneGeometry.place(z, 1080, 2400, 3f))
        assertEquals(ZoneOffsets(leftDp = 10, rightDp = 250, topDp = 50, bottomDp = 690), ZoneGeometry.offsets(z, 1080, 2400, 3f))
    }

    @Test
    fun nhapToaDo_doRongLe_vanDungDiemAnh() {
        // Rộng 21dp ra 63 điểm ảnh (lẻ): đặt lại vẫn đúng điểm ảnh vừa nhập
        val bar = ZoneConfig(ZoneShape.PILL, 5000, 5000, widthDp = 21, heightDp = 60, alphaPercent = 30, holdSeconds = 3)
        val z = ZoneGeometry.moveTo(bar, 7, 0, 1080, 2400, 3f)
        assertEquals(21, ZoneGeometry.place(z, 1080, 2400, 3f).x)
        assertEquals(7, ZoneGeometry.offsets(z, 1080, 2400, 3f).leftDp)
    }

    // SC: CTS-UC02-SC5
    @Test
    fun nhapSoQuaLon_thanhSatMepDoiDien() {
        val z = ZoneGeometry.moveTo(ZoneConfig.DEFAULT, leftDp = 1000, topDp = 5000, screenWidth = 1080, screenHeight = 2400, density = 3f)
        assertEquals(ZoneRect(1020, 2040, 60, 360), ZoneGeometry.place(z, 1080, 2400, 3f))
    }

    @Test
    fun tamSatGoc_thanhKhongTranKhoiManHinh() {
        val z = ZoneConfig(ZoneShape.ROUNDED, centerX = 10000, centerY = 10000, widthDp = 100, heightDp = 100, alphaPercent = 30, holdSeconds = 3)
        assertEquals(ZoneRect(x = 780, y = 2100, width = 300, height = 300), ZoneGeometry.place(z, 1080, 2400, 3f))
    }

    // SC: CTS-UC02-SC6 (đổi cỡ thì góc trên trái đứng yên)
    @Test
    fun doiCo_giuGocTrenTrai() {
        val placed = ZoneGeometry.moveTo(ZoneConfig.DEFAULT, 10, 50, 1080, 2400, 3f)
        val wider = ZoneGeometry.moveTo(placed.copy(widthDp = 100).clamped(), 10, 50, 1080, 2400, 3f)
        assertEquals(ZoneRect(30, 150, 300, 360), ZoneGeometry.place(wider, 1080, 2400, 3f))
    }

    @Test
    fun caiDatNgoaiKhoang_biKepLai() {
        val z = ZoneConfig(ZoneShape.PILL, centerX = 20000, centerY = -5, widthDp = 1, heightDp = 1000, alphaPercent = 150, holdSeconds = 60).clamped()
        assertEquals(ZoneConfig.SCALE, z.centerX)
        assertEquals(0, z.centerY)
        assertEquals(ZoneConfig.MIN_SIZE_DP, z.widthDp)
        assertEquals(ZoneConfig.MAX_HEIGHT_DP, z.heightDp)
        assertEquals(ZoneConfig.MAX_ALPHA, z.alphaPercent)
        assertEquals(ZoneConfig.MAX_HOLD, z.holdSeconds)
        val big = ZoneConfig(ZoneShape.ROUNDED, 0, 0, widthDp = 999, heightDp = 999, alphaPercent = 0, holdSeconds = 0).clamped()
        assertEquals(ZoneConfig.MAX_WIDTH_DP, big.widthDp)
        assertEquals(ZoneConfig.MAX_HEIGHT_DP, big.heightDp)
        assertEquals(ZoneConfig.MIN_HOLD, big.holdSeconds)
    }

    // SC: CTS-UC02-SC8 (giữ ngắn nhất 1 giây)
    @Test
    fun giuMotGiay_duocPhep() {
        assertEquals(1, ZoneConfig.DEFAULT.copy(holdSeconds = 1).clamped().holdSeconds)
        assertEquals(1, ZoneConfig.DEFAULT.copy(holdSeconds = 0).clamped().holdSeconds)
    }

    // Màn kéo thả: kéo xong lưu lại, đặt lại phải ra đúng chỗ vừa kéo
    @Test
    fun luuTuKhungDaKeo_datLaiDungCho() {
        val z = ZoneGeometry.fromRect(ZoneRect(1020, 660, 60, 360), 1080, 2400, 3f, ZoneConfig.DEFAULT)
        assertEquals(9722, z.centerX)
        assertEquals(3500, z.centerY)
        assertEquals(20, z.widthDp)
        assertEquals(120, z.heightDp)
        assertEquals(ZoneRect(1020, 660, 60, 360), ZoneGeometry.place(z, 1080, 2400, 3f))
    }

    // SC: CTS-UC02-SC7
    @Test
    fun xoayNgangDoc_doiRongCao_giuTam() {
        val bar = ZoneConfig(ZoneShape.ROUNDED, 4000, 6000, widthDp = 100, heightDp = 60, alphaPercent = 30, holdSeconds = 3)
        val r = bar.rotated()
        assertEquals(60, r.widthDp)
        assertEquals(100, r.heightDp)
        assertEquals(bar.centerX, r.centerX)
        assertEquals(bar.centerY, r.centerY)
        val tall = ZoneConfig(ZoneShape.PILL, 5000, 5000, widthDp = 20, heightDp = 500, alphaPercent = 30, holdSeconds = 3)
        assertEquals(500, tall.rotated().widthDp)
        assertEquals(tall, tall.rotated().rotated())
    }

    // SC: CTS-UC02-SC10
    @Test
    fun canGiua_cachTraiBangCachPhai_giuCachTren() {
        val placed = ZoneGeometry.moveTo(ZoneConfig.DEFAULT, 10, 50, 1080, 2400, 3f)
        val gap = ZoneGeometry.offsets(placed.centeredHorizontally(), 1080, 2400, 3f)
        assertEquals(gap.leftDp, gap.rightDp)
        assertEquals(170, gap.leftDp)
        assertEquals(50, gap.topDp)
    }
}
