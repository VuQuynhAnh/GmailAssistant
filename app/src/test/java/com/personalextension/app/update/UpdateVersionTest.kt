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

    private fun notes(n: Int, vararg lines: String) = UpdateVersion.Notes(
        "pex-v$n",
        "<!-- PEX:CHANGES -->\r\n## Có gì mới\r\n" + lines.joinToString("") { "- $it\r\n" } +
            "<!-- /PEX:CHANGES -->\r\n\r\nTải personalextension.apk… SHA-1 khoá ký: FF:A4",
    )

    @Test
    fun `tóm tắt gộp mọi bản chưa cài, bản mới trước`() {
        // APP-UC01 SC5
        val releases = listOf(
            notes(12, "Gmail: Bản đang cài"),
            notes(14, "Khoanh tìm: Gửi cả màn hình không còn văng"),
            notes(13, "Lịch âm: Ô ngày rõ hơn", "Gmail: Thử cho đồng hồ"),
        )
        val c = UpdateVersion.changesSince(releases, installedCode = 12)
        assertEquals(
            listOf("Khoanh tìm: Gửi cả màn hình không còn văng", "Lịch âm: Ô ngày rõ hơn", "Gmail: Thử cho đồng hồ"),
            c.lines,
        )
        assertEquals(0, c.more)
    }

    @Test
    fun `không hiện thông số kỹ thuật, bản cũ không có khối tóm tắt thì bỏ qua`() {
        // APP-UC01 SC6
        val old = UpdateVersion.Notes("pex-v13", "Tải personalextension.apk về điện thoại… SHA-1 khoá ký: FF:A4:2C")
        val c = UpdateVersion.changesSince(listOf(old, notes(14, "Gmail: Mới")), installedCode = 12)
        assertEquals(listOf("Gmail: Mới"), c.lines)
        assertTrue(UpdateVersion.changesSince(listOf(old), installedCode = 12).lines.isEmpty())
    }

    @Test
    fun `tóm tắt bỏ dòng trùng và cắt theo số dòng tối đa`() {
        val releases = listOf(notes(14, "A", "B", "C"), notes(13, "B", "D", "E"))
        val c = UpdateVersion.changesSince(releases, installedCode = 12, max = 3)
        assertEquals(listOf("A", "B", "C"), c.lines)
        assertEquals(2, c.more)
    }

    @Test
    fun `tag không đọc được số thì không đưa vào tóm tắt`() {
        val bad = UpdateVersion.Notes("ban-moi", notes(99, "Lạ").body)
        assertTrue(UpdateVersion.changesSince(listOf(bad), installedCode = 12).lines.isEmpty())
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
