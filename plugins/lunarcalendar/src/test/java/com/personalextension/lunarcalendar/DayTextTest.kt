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
}
