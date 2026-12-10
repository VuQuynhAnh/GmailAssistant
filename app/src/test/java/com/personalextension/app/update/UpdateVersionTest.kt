package com.personalextension.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionTest {
    @Test
    fun `số bản lấy từ đuôi tag phát hành`() {
        // SC: APP-UC01-SC1
        assertEquals(12, UpdateVersion.codeFromTag("poc-v12"))
        assertEquals(3, UpdateVersion.codeFromTag(" v3 "))
        assertNull(UpdateVersion.codeFromTag("poc"))
        assertNull(UpdateVersion.codeFromTag(""))
    }

    @Test
    fun `chỉ bản có số lớn hơn bản đang cài mới là bản mới`() {
        // SC: APP-UC01-SC1, APP-UC01-SC2
        assertTrue(UpdateVersion.isNewer("poc-v13", 12))
        assertFalse(UpdateVersion.isNewer("poc-v12", 12))
        assertFalse(UpdateVersion.isNewer("poc-v11", 12))
        assertFalse(UpdateVersion.isNewer("không-số", 1))
    }

    @Test
    fun `mã lỗi GitHub ra câu hướng dẫn`() {
        // APP-UC01 BR-5
        assertTrue(UpdateVersion.errorMessage(404).contains("404"))
        assertTrue(UpdateVersion.errorMessage(403).contains("thử lại sau"))
        assertTrue(UpdateVersion.errorMessage(500).contains("500"))
    }

    @Test
    fun `ghi chú phát hành dài thì cắt gọn`() {
        assertEquals("ngắn", UpdateVersion.shortNotes("  ngắn  "))
        val long = "x".repeat(1000)
        val cut = UpdateVersion.shortNotes(long, 100)
        assertEquals(101, cut.length)
        assertTrue(cut.endsWith("…"))
    }

    private val good = UpdateVersion.Downloaded(
        packageName = "com.personalextension.app",
        versionCode = 13,
        certs = setOf("aa"),
        size = 100,
        sha256 = "ab".repeat(32),
    )

    private fun reject(d: UpdateVersion.Downloaded, releaseSize: Long = 100, releaseSha256: String? = "ab".repeat(32)) =
        UpdateVersion.rejectReason(d, "com.personalextension.app", 12, setOf("aa"), releaseSize, releaseSha256)

    @Test
    fun `tệp tải về đúng mọi điều kiện thì được cài`() {
        // SC: APP-UC01-SC4
        assertNull(reject(good))
        // GitHub không ghi mã băm, hay không đọc được chứng chỉ của tệp: không chặn, để Android tự kiểm khoá ký
        assertNull(reject(good, releaseSha256 = null))
        assertNull(reject(good.copy(certs = emptySet())))
        assertNull(reject(good, releaseSize = 0))
    }

    @Test
    fun `tệp bị tráo, hỏng, bản cũ hay khác khoá ký thì không cài`() {
        // SC: APP-UC01-SC4
        assertNotNull(reject(good.copy(sha256 = "cd".repeat(32))))
        assertNotNull(reject(good.copy(size = 99)))
        assertNotNull(reject(good.copy(packageName = "com.evil.app")))
        assertNotNull(reject(good.copy(packageName = null)))
        assertNotNull(reject(good.copy(versionCode = 12)))
        assertNotNull(reject(good.copy(versionCode = null)))
        assertNotNull(reject(good.copy(certs = setOf("bb"))))
    }

    @Test
    fun `mã băm GitHub dạng sha256 mới dùng được`() {
        assertEquals("ab".repeat(32), UpdateVersion.sha256FromDigest("sha256:" + "AB".repeat(32)))
        assertNull(UpdateVersion.sha256FromDigest("md5:abc"))
        assertNull(UpdateVersion.sha256FromDigest("sha256:abc"))
        assertNull(UpdateVersion.sha256FromDigest(null))
        assertNull(UpdateVersion.sha256FromDigest(""))
    }
}
