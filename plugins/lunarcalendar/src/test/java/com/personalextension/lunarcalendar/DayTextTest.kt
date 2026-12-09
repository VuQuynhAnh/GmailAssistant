package com.personalextension.lunarcalendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Chữ của chi tiết ngày (CAL-UC01/BR-4) và đổi ngày âm ↔ dương (CAL-UC01/BR-5) trên màn hình app */
class DayTextTest {

    private fun jd(d: Int, m: Int, y: Int) = LunarCalendar.jdFromDate(d, m, y)

    // SC: CAL-UC01-SC5
    @Test
    fun chiTietNgay_ngayAmCanChiTietKhiNgayLe() {
        // 17/11/2026 là mùng 9 tháng 10 năm Bính Ngọ, không có lễ
        val today = DayText.detail(jd(17, 11, 2026))
        assertEquals("Thứ Ba, 17/11/2026", today.title)
        assertEquals("Ngày 9 tháng 10 năm Bính Ngọ", today.lunar)
        assertNull(today.holidays)
        assertEquals("Nhà giáo Việt Nam", DayText.detail(jd(20, 11, 2026)).holidays)
        // 01/01/2000: ngày Mậu Ngọ, tháng Bính Tý, tiết Đông chí, Tết Dương lịch
        assertEquals(
            DayDetail(
                title = "Thứ Bảy, 01/01/2000",
                lunar = "Ngày 25 tháng 11 năm Kỷ Mão",
                holidays = "Tết Dương lịch",
                canChi = "Ngày Mậu Ngọ, tháng Bính Tý",
                tietKhi = "Đông chí",
            ),
            DayText.detail(jd(1, 1, 2000)),
        )
        // Ngày chuyển tiết ghi "bắt đầu hôm nay" (03/02/2025: Lập xuân)
        assertEquals("Lập xuân (bắt đầu hôm nay)", DayText.detail(jd(3, 2, 2025)).tietKhi)
    }

    // SC: CAL-UC01-SC7
    @Test
    fun doiNgay_duongSangAm() {
        assertEquals(
            ConvertResult("Ngày 15 tháng 8 năm Ất Tỵ (âm lịch)", SolarDate(6, 10, 2025)),
            DateConvert.toLunar(SolarDate(6, 10, 2025)),
        )
        // Năm 2025 nhuận tháng 6: 25/07/2025 là mùng 1 tháng 6 nhuận
        assertEquals("Ngày 1 tháng 6 nhuận năm Ất Tỵ (âm lịch)", DateConvert.toLunar(SolarDate(25, 7, 2025)).text)
        // Ngoài 31/01/1900 – 31/12/2100: không đổi
        assertEquals(ConvertResult("Chọn ngày từ 31/01/1900 đến 31/12/2100", null), DateConvert.toLunar(SolarDate(30, 1, 1900)))
    }

    // SC: CAL-UC01-SC7
    @Test
    fun doiNgay_amSangDuong_ngayKhongTonTai() {
        assertEquals(
            ConvertResult("Thứ Bảy, 06/02/2027 (dương lịch)", SolarDate(6, 2, 2027)),
            DateConvert.toSolar("1", "1", "2027", leap = false),
        )
        val missing = ConvertResult("Ngày âm không tồn tại", null)
        // 2027 không nhuận tháng Giêng
        assertEquals(missing, DateConvert.toSolar("1", "1", "2027", leap = true))
        assertEquals(missing, DateConvert.toSolar("", "1", "2027", leap = false))
        assertEquals(missing, DateConvert.toSolar("1", "1", "2101", leap = false))
        assertEquals(missing, DateConvert.toSolar("31", "1", "2024", leap = false))
    }

    // SC: CAL-UC03-SC1
    @Test
    fun oNgayWidget_thuNgayDuongNgayAm() {
        // 17/11/2026: thứ Ba, mùng 9 tháng 10 âm, không lễ
        assertEquals(DayTile("THỨ BA", "17", "9/10 ÂL", dayRed = false, lunarRed = false), DayText.tile(jd(17, 11, 2026)))
    }

    // SC: CAL-UC03-SC2
    @Test
    fun oNgayWidget_toDoChuNhatNghiLeMung1Ram() {
        // 22/11/2026 Chủ nhật; 02/09/2026 nghỉ Quốc khánh
        assertEquals(true, DayText.tile(jd(22, 11, 2026)).dayRed)
        assertEquals("CHỦ NHẬT", DayText.tile(jd(22, 11, 2026)).weekday)
        assertEquals(true, DayText.tile(jd(2, 9, 2026)).dayRed)
        // 09/11/2026 mùng 1 tháng 10, 23/11/2026 rằm tháng 10
        assertEquals(true, DayText.tile(jd(9, 11, 2026)).lunarRed)
        assertEquals("1/10 ÂL", DayText.tile(jd(9, 11, 2026)).lunar)
        assertEquals(true, DayText.tile(jd(23, 11, 2026)).lunarRed)
        assertEquals(false, DayText.tile(jd(23, 11, 2026)).dayRed)
    }

    // SC: CAL-UC03-SC4
    @Test
    fun coONgay_coGianTheoTiLe_vaKepTrongKhoang() {
        assertEquals(TileLayout(56, 15, 12), DayText.tileLayout(56))
        assertEquals(TileLayout(40, 11, 9), DayText.tileLayout(40))
        assertEquals(TileLayout(72, 19, 15), DayText.tileLayout(100))
        assertEquals(TileLayout(40, 11, 9), DayText.tileLayout(10))
    }
}
