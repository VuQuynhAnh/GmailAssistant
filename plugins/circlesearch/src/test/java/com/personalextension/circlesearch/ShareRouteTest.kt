package com.personalextension.circlesearch

import org.junit.Assert.assertEquals
import org.junit.Test

/** Chọn đường gửi ảnh vùng khoanh tới Lens, Gemini (CTS-UC01/BR-3) */
class ShareRouteTest {
    private val google = ShareRoute.GOOGLE
    private val gemini = ShareRoute.GEMINI
    private val lensShare = Receiver(google, "g.LensShare", "Tìm bằng Google Lens")
    private val geminiInGoogle = Receiver(google, "g.GeminiShare", "Gemini")
    private val geminiApp = Receiver(gemini, "b.Share", "Gemini")

    @Test
    fun lens_chonDungManLensTrongAppGoogle() {
        assertEquals(Route.Share(google, "g.LensShare"), ShareRoute.lens(listOf(geminiInGoogle, lensShare), googleInstalled = true))
    }

    @Test
    fun lens_khongThayNhanLens_deAndroidChonTrongAppGoogle() {
        assertEquals(Route.Share(google, null), ShareRoute.lens(listOf(Receiver(google, "g.Share", "Google")), googleInstalled = true))
    }

    @Test
    fun lens_chuaCaiHoacKhongNhanAnh() {
        assertEquals(Route.Unavailable("Chưa cài app Google"), ShareRoute.lens(emptyList(), googleInstalled = false))
        assertEquals(Route.Unavailable("App Google không nhận ảnh chia sẻ"), ShareRoute.lens(listOf(geminiApp), googleInstalled = true))
    }

    // SC: CTS-UC01-SC5 (Gemini nhận ảnh qua app Google)
    @Test
    fun gemini_appGeminiKhongNhanAnh_guiQuaAppGoogle() {
        assertEquals(Route.Share(google, "g.GeminiShare"), ShareRoute.gemini(listOf(lensShare, geminiInGoogle), geminiInstalled = true))
    }

    @Test
    fun gemini_uuTienAppGemini() {
        assertEquals(Route.Share(gemini, "b.Share"), ShareRoute.gemini(listOf(geminiInGoogle, geminiApp), geminiInstalled = true))
    }

    // SC: CTS-UC01-SC6 (không nơi nào nhận ảnh: chép ảnh rồi mở Gemini để dán)
    @Test
    fun gemini_khongNoiNaoNhanAnh_chepRoiMoApp() {
        assertEquals(Route.Paste(gemini), ShareRoute.gemini(listOf(lensShare), geminiInstalled = true))
    }

    // SC: CTS-UC01-SC4
    @Test
    fun gemini_chuaCai() {
        assertEquals(Route.Unavailable("Chưa cài Gemini"), ShareRoute.gemini(listOf(lensShare), geminiInstalled = false))
    }
}
