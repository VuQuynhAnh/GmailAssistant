package com.personalextension.gmail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class RunSummaryTest {
    private val zone = ZoneOffset.ofHours(7)
    private fun at(h: Int, m: Int) = LocalDateTime.of(2026, 12, 9, h, m).toInstant(zone).toEpochMilli()

    @Test
    fun `lưu rồi đọc lại tóm tắt lần kiểm`() {
        val s = RunSummary(
            at(10, 2), "alarm",
            listOf(AccountOutcome("a@example.com", "ok", 2, 1), AccountOutcome("b@example.com", "auth_ui")),
        )
        assertEquals(s, RunSummary.parse(s.serialize()))
        assertEquals(1, s.notified)
        assertEquals(2, s.newCount)
        assertTrue(s.hasProblem)
        assertEquals("auth_ui", s.outcomeOf("b@example.com")?.code)
    }

    @Test
    fun `kết quả Chat lưu cùng tài khoản, tóm tắt bản trước chưa có Chat vẫn đọc được`() {
        val s = RunSummary(
            at(10, 2), "alarm",
            listOf(AccountOutcome("nv@congty.example", "ok", 1, 1, chatCode = "ok", chatNotified = 2)),
        )
        assertEquals(s, RunSummary.parse(s.serialize()))
        assertEquals(3, s.notified)
        assertFalse(s.hasProblem)
        assertEquals("Đã kết nối · 2 tin đã báo", ResultText.chatLine(s.accounts[0]))
        val blocked = s.copy(accounts = listOf(AccountOutcome("nv@congty.example", "ok", chatCode = ResultText.CHAT_BLOCKED)))
        assertTrue(blocked.hasProblem)
        val old = RunSummary.parse("5\talarm\na@example.com\tok\t0\t0")!!
        assertEquals("", old.accounts[0].chatCode)
    }

    @Test
    fun `dữ liệu hỏng hoặc trống thì coi như chưa có lần kiểm`() {
        assertNull(RunSummary.parse(null))
        assertNull(RunSummary.parse(""))
        assertNull(RunSummary.parse("abc\talarm"))
        assertEquals(0, RunSummary.parse("5\talarm\nhỏng")!!.accounts.size)
    }

    @Test
    fun `kết quả từng tài khoản bằng lời`() {
        // SC: NTF-UC02-SC1
        assertEquals("Đã kết nối · 1 thư đã báo", ResultText.accountLine(AccountOutcome("a", "ok", 1, 1)))
        assertEquals("Đã kết nối · 3 thư mới, đã báo 1", ResultText.accountLine(AccountOutcome("a", "ok", 3, 1)))
        assertEquals("Đã kết nối", ResultText.accountLine(AccountOutcome("a", "ok")))
        assertEquals("Đã kết nối · Từ giờ báo thư mới", ResultText.accountLine(AccountOutcome("a", "init")))
        assertEquals("Chưa kết nối · Cần cấp lại quyền", ResultText.accountLine(AccountOutcome("b", "auth_ui")))
        assertEquals("Chưa kết nối · Không có mạng", ResultText.accountLine(AccountOutcome("b", "no_net")))
        assertEquals(
            "Chưa kết nối · Cần cấp quyền Chat",
            ResultText.chatLine(AccountOutcome("c", "ok", chatCode = ResultText.CHAT_GRANT)),
        )
        assertEquals("Không có mạng", ResultText.describe("no_net"))
        assertTrue(ResultText.describe("http_503").contains("Google"))
        assertTrue(ResultText.describe("http_403").contains("403"))
        assertTrue(ResultText.describe("err_IllegalStateException").contains("IllegalStateException"))
    }

    @Test
    fun `lần đầu lấy mốc, đồng bộ lại, bỏ qua vì hết giờ không phải lỗi`() {
        listOf("ok", "init", "resync", "skip_time").forEach { assertFalse(it, ResultText.isProblem(it)) }
        listOf("auth_ui", "auth_no_token", "http_401", "no_net", "io_SocketTimeoutException", "err_X")
            .forEach { assertTrue(it, ResultText.isProblem(it)) }
    }

    @Test
    fun `một bước kiểm quá lâu là lỗi thoáng qua, không bắt cấp lại quyền`() {
        // SC: NTF-UC01-SC21
        listOf(ResultText.AUTH_TIMEOUT, ResultText.TIMEOUT).forEach {
            assertTrue(it, ResultText.isProblem(it))
            // Lần kiểm sau tự thử lại: không hiện chú thích, chấm đỏ như lỗi mạng chứ không vàng "cần cấp quyền"
            assertNull(it, ResultText.accountNotice(it, reauth = false))
            assertEquals(it, AccountStatus.NOT_CONNECTED, ResultText.accountStatus(AccountOutcome("a", it), reauth = false))
        }
        assertEquals("Google Play services chậm trả quyền · thử lại lần sau", ResultText.describe(ResultText.AUTH_TIMEOUT))
        assertEquals("Quá lâu chưa xong · thử lại lần sau", ResultText.describe(ResultText.TIMEOUT))
        // Play services từ chối hẳn (không phải chậm) thì vẫn nhắc cấp lại quyền
        assertEquals(AccountStatus.NEEDS_GRANT, ResultText.accountStatus(AccountOutcome("a", "auth_no_token"), reauth = false))
    }

    @Test
    fun `chấm trạng thái gộp Gmail và Chat, lấy bên xấu hơn`() {
        // SC: NTF-UC02-SC5
        assertEquals(AccountStatus.OK, ResultText.accountStatus(AccountOutcome("a", "ok"), reauth = false))
        assertEquals(AccountStatus.OK, ResultText.accountStatus(AccountOutcome("a", "init", chatCode = "ok"), reauth = false))
        assertEquals(AccountStatus.NEEDS_GRANT, ResultText.accountStatus(AccountOutcome("a", "ok"), reauth = true))
        assertEquals(AccountStatus.NEEDS_GRANT, ResultText.accountStatus(AccountOutcome("a", "auth_ui"), reauth = false))
        assertEquals(
            AccountStatus.NEEDS_GRANT,
            ResultText.accountStatus(AccountOutcome("c", "ok", chatCode = ResultText.CHAT_GRANT), reauth = false),
        )
        assertEquals(AccountStatus.NOT_CONNECTED, ResultText.accountStatus(null, reauth = false))
        assertEquals(AccountStatus.NOT_CONNECTED, ResultText.accountStatus(AccountOutcome("a", "no_net"), reauth = false))
        assertEquals(AccountStatus.NOT_CONNECTED, ResultText.accountStatus(AccountOutcome("a", ResultText.ADMIN_BLOCKED), reauth = false))
        // Gmail cần cấp lại quyền nhưng Chat bị chặn: đỏ
        assertEquals(
            AccountStatus.NOT_CONNECTED,
            ResultText.accountStatus(AccountOutcome("c", "auth_ui", chatCode = ResultText.CHAT_BLOCKED), reauth = false),
        )
    }

    @Test
    fun `chấm tổng của tab Tổng quan`() {
        // SC: NTF-UC02-SC1
        assertEquals(AccountStatus.OK, ResultText.overallStatus(listOf(AccountStatus.OK, AccountStatus.OK), systemProblem = false))
        assertEquals(
            AccountStatus.NEEDS_GRANT,
            ResultText.overallStatus(listOf(AccountStatus.OK, AccountStatus.NEEDS_GRANT), systemProblem = false),
        )
        assertEquals(AccountStatus.NOT_CONNECTED, ResultText.overallStatus(listOf(AccountStatus.OK), systemProblem = true))
        assertEquals(AccountStatus.NOT_CONNECTED, ResultText.overallStatus(emptyList(), systemProblem = false))
    }

    @Test
    fun `nút Chat ghi Cấp lại quyền khi đã cấp`() {
        // SC: NTF-UC02-SC6
        assertTrue(ResultText.chatGranted(AccountOutcome("c", "ok", chatCode = "ok")))
        assertTrue(ResultText.chatGranted(AccountOutcome("c", "ok", chatCode = ResultText.CHAT_BLOCKED)))
        assertFalse(ResultText.chatGranted(AccountOutcome("c", "ok", chatCode = ResultText.CHAT_GRANT)))
        assertFalse(ResultText.chatGranted(AccountOutcome("a", "ok")))
        assertFalse(ResultText.chatGranted(null))
    }

    @Test
    fun `thời gian tương đối`() {
        val now = at(10, 30)
        assertEquals("vừa xong", ResultText.ago(now, now - 20_000))
        assertEquals("5 phút trước", ResultText.ago(now, at(10, 25)))
        assertEquals("2 giờ trước", ResultText.ago(now, at(8, 30)))
        assertEquals("1 ngày trước", ResultText.ago(now, now - 25 * 3_600_000L))
    }

    @Test
    fun `tiêu đề tiện ích theo trạng thái`() {
        // SC: NTF-UC02-SC3
        assertEquals("Đang kiểm…", ResultText.widgetTitle(enabled = true, hasAccounts = true, problem = true, checking = true))
        assertEquals("Đã tắt theo dõi", ResultText.widgetTitle(enabled = false, hasAccounts = true, problem = false, checking = false))
        assertEquals("Chưa có tài khoản", ResultText.widgetTitle(enabled = true, hasAccounts = false, problem = false, checking = false))
        assertEquals("Có tài khoản cần xử lý", ResultText.widgetTitle(enabled = true, hasAccounts = true, problem = true, checking = false))
        assertEquals("Đang theo dõi", ResultText.widgetTitle(enabled = true, hasAccounts = true, problem = false, checking = false))
        // SC: NTF-UC02-SC8
        assertEquals(
            "Lâu chưa kiểm được",
            ResultText.widgetTitle(enabled = true, hasAccounts = true, problem = true, checking = false, stale = true),
        )
    }

    @Test
    fun `thông báo đang tắt và đang giãn lần kiểm là có vấn đề, có lời giải thích`() {
        // SC: NTF-UC01-SC11, NTF-UC01-SC13
        assertTrue(ResultText.isProblem(ResultText.NOTIFY_OFF))
        assertTrue(ResultText.isProblem(ResultText.BACKOFF))
        assertEquals("Thông báo đang tắt · chờ tới khi cho phép", ResultText.describe(ResultText.NOTIFY_OFF))
        assertTrue(ResultText.describe(ResultText.BACKOFF).contains("giãn"))
        // Thông báo tắt thì người dùng phải xử lý: có chú thích; giãn lần kiểm tự hết nên không có
        assertTrue(ResultText.accountNotice(ResultText.NOTIFY_OFF, reauth = false)!!.contains("Cho phép lại"))
        assertNull(ResultText.accountNotice(ResultText.BACKOFF, reauth = false))
        assertEquals(AccountStatus.NOT_CONNECTED, ResultText.accountStatus(AccountOutcome("a", ResultText.NOTIFY_OFF), reauth = false))
    }

    @Test
    fun `dòng chi tiết tiện ích`() {
        // SC: NTF-UC02-SC3
        assertEquals("Kiểm 10:04 · báo 2 thư · tiếp 10:06", ResultText.widgetDetail(at(10, 4), 2, at(10, 6), zone))
        assertEquals("Kiểm 10:04", ResultText.widgetDetail(at(10, 4), 0, 0, zone))
        assertEquals("Chưa kiểm lần nào", ResultText.widgetDetail(0, 0, 0, zone))
    }

    @Test
    fun `lần kiểm có tài khoản lỗi mạng ở Gmail hay Chat`() {
        // SC: NTF-UC01-SC20
        val ok = RunSummary(1L, "service", listOf(AccountOutcome("a@example.com", "ok"), AccountOutcome("nv@congty.example", "ok", chatCode = "ok")))
        assertFalse(ok.hasNetworkError)
        assertTrue(ok.copy(accounts = listOf(AccountOutcome("a@example.com", "no_net"))).hasNetworkError)
        assertTrue(ok.copy(accounts = listOf(AccountOutcome("nv@congty.example", "ok", chatCode = "io_SocketException"))).hasNetworkError)
        assertEquals("khi bật màn hình", ResultText.triggerLabel("screen_on"))
        assertEquals("khi có mạng lại", ResultText.triggerLabel("network"))
    }
}
