package app.gmailassistant

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Kết quả một tài khoản trong một lần kiểm; [code] là mã kết quả ghi trong nhật ký (ok, auth_ui, http_403…). */
data class AccountOutcome(val email: String, val code: String, val newCount: Int = 0, val notified: Int = 0)

/**
 * Tóm tắt lần kiểm gần nhất, cho tab Tổng quan và tiện ích màn hình chính (NTF-UC02/BR-1, BR-4).
 * Lưu trong SharedPreferences riêng của app (nơi đã có danh sách tài khoản), không vào nhật ký CSV:
 * nhật ký không chứa địa chỉ email.
 */
data class RunSummary(val ts: Long, val trigger: String, val accounts: List<AccountOutcome>) {
    val newCount: Int get() = accounts.sumOf { it.newCount }
    val notified: Int get() = accounts.sumOf { it.notified }
    val hasProblem: Boolean get() = accounts.any { ResultText.isProblem(it.code) }

    fun outcomeOf(email: String): AccountOutcome? = accounts.firstOrNull { it.email == email }

    /** Dòng đầu `ts<TAB>trigger`, mỗi tài khoản một dòng `email<TAB>code<TAB>new<TAB>notified`. */
    fun serialize(): String =
        (listOf("$ts\t$trigger") + accounts.map { "${it.email}\t${it.code}\t${it.newCount}\t${it.notified}" })
            .joinToString("\n")

    companion object {
        /** Dữ liệu trống hoặc hỏng → `null` (coi như chưa có lần kiểm); dòng tài khoản hỏng thì bỏ dòng đó. */
        fun parse(text: String?): RunSummary? {
            val lines = text?.split("\n")?.filter { it.isNotBlank() }.orEmpty()
            val head = lines.firstOrNull()?.split("\t") ?: return null
            val ts = head.getOrNull(0)?.toLongOrNull() ?: return null
            val accounts = lines.drop(1).mapNotNull { line ->
                val c = line.split("\t")
                if (c.size < 4) return@mapNotNull null
                AccountOutcome(c[0], c[1], c[2].toIntOrNull() ?: 0, c[3].toIntOrNull() ?: 0)
            }
            return RunSummary(ts, head.getOrNull(1).orEmpty(), accounts)
        }
    }
}

/** Mã kết quả lần kiểm → lời tiếng Việt cho người dùng. */
object ResultText {
    /** Kết quả bình thường: lấy mốc lần đầu, đồng bộ lại mốc, hay để dành tài khoản tới lần sau vì hết giờ. */
    private val NORMAL = setOf("ok", "init", "resync", "skip_time")

    /** Quản trị viên Google Workspace của công ty chặn app đọc Gmail (NTF-UC01/BR-10). */
    const val ADMIN_BLOCKED = "admin_blocked"

    /** Lỗi HTTP → mã kết quả; 403 lý do `domainPolicy` là IT tắt truy cập Gmail cho app. */
    fun httpResult(code: Int, reason: String?): String =
        if (code == 403 && reason == "domainPolicy") ADMIN_BLOCKED else "http_$code"

    /** Lần kiểm do người dùng bấm, trong app hay trên tiện ích. */
    fun isUserTrigger(trigger: String): Boolean = trigger == "manual" || trigger == "widget"

    /**
     * Tài khoản đang bị IT chặn thì lần tự kiểm bỏ qua, không gọi Google: gọi thất bại liên tục để lại
     * hàng trăm dòng trong nhật ký của IT. Chỉ lần người dùng bấm mới thử lại (NTF-UC01/BR-10).
     */
    fun skipBlocked(blocked: Boolean, trigger: String): Boolean = blocked && !isUserTrigger(trigger)

    /** Báo khi vừa bị chặn, và mỗi lần người dùng thử lại mà vẫn bị chặn. */
    fun notifyBlocked(wasBlocked: Boolean, trigger: String): Boolean = !wasBlocked || isUserTrigger(trigger)

    /**
     * Chú thích hiện sau dấu * cạnh tài khoản: lý do và cách xử lý. `null` khi tài khoản ổn
     * hoặc lỗi chỉ thoáng qua (mạng, Google lỗi tạm) vì lần kiểm sau tự hết.
     */
    fun accountNotice(code: String?, reauth: Boolean): String? = when {
        code == ADMIN_BLOCKED ->
            "Quản trị viên (IT) công ty đã chặn app đọc Gmail của tài khoản này, chỉ IT mở lại được. " +
                "App đã ngừng tự kiểm tài khoản này; bấm Kiểm ngay hoặc Cấp lại quyền để thử lại, vẫn bị chặn thì app báo lại. " +
                "Các tài khoản khác không bị ảnh hưởng."
        reauth || code == "auth_ui" ->
            "Quyền đọc thư đã hết hạn (app còn ở chế độ Testing của Google nên 7 ngày hết một lần). Bấm Cấp lại quyền. " +
                "Tài khoản công ty mà Google báo bị quản trị viên chặn thì chỉ IT mở được."
        code == "http_403" -> "Google từ chối (403): kiểm Gmail API đã bật trong project Google Cloud."
        code == "http_401" -> "Quyền tạm hết hiệu lực; lần kiểm sau app tự xin lại. Vẫn lỗi thì bấm Cấp lại quyền."
        code != null && code.startsWith("auth_") -> "Google Play services không trả quyền. Thử Cấp lại quyền."
        else -> null
    }

    fun isProblem(code: String): Boolean = code !in NORMAL

    fun describe(code: String): String = when {
        code == "ok" -> "Ổn"
        code == "init" -> "Đã lấy mốc, từ giờ báo thư mới"
        code == "resync" -> "Đồng bộ lại mốc"
        code == "skip_time" -> "Để lần sau (hết thời gian)"
        code == "auth_ui" -> "Cần cấp lại quyền"
        code == ADMIN_BLOCKED -> "Bị IT công ty chặn · đã ngừng tự kiểm"
        code.startsWith("auth_") -> "Không lấy được quyền (${code.removePrefix("auth_")})"
        code == "http_401" -> "Quyền hết hạn (401)"
        code == "http_403" -> "Bị từ chối (403): Gmail API chưa bật hoặc bị chặn"
        code == "http_429" -> "Google giới hạn tần suất (429)"
        code.startsWith("http_5") -> "Google đang lỗi (${code.removePrefix("http_")})"
        code.startsWith("http_") -> "Lỗi HTTP ${code.removePrefix("http_")}"
        code == "no_net" -> "Không có mạng"
        code.startsWith("io_") -> "Lỗi kết nối"
        code.startsWith("err_") -> "Lỗi (${code.removePrefix("err_")})"
        else -> code
    }

    fun accountLine(o: AccountOutcome): String {
        val text = describe(o.code)
        return when {
            o.code != "ok" || o.newCount == 0 -> text
            o.newCount == o.notified -> "$text · ${o.notified} thư đã báo"
            else -> "$text · ${o.newCount} thư mới, đã báo ${o.notified}"
        }
    }

    fun triggerLabel(trigger: String): String = when (trigger) {
        "manual" -> "bấm Kiểm ngay"
        "widget" -> "từ tiện ích"
        else -> "tự động"
    }

    fun ago(nowMs: Long, tsMs: Long): String {
        val sec = (nowMs - tsMs) / 1000
        return when {
            sec < 60 -> "vừa xong"
            sec < 3_600 -> "${sec / 60} phút trước"
            sec < 86_400 -> "${sec / 3_600} giờ trước"
            else -> "${sec / 86_400} ngày trước"
        }
    }

    fun widgetTitle(enabled: Boolean, hasAccounts: Boolean, problem: Boolean, checking: Boolean): String = when {
        checking -> "Đang kiểm…"
        !enabled -> "Đã tắt theo dõi"
        !hasAccounts -> "Chưa có tài khoản"
        problem -> "Có tài khoản cần xử lý"
        else -> "Đang theo dõi"
    }

    fun widgetDetail(lastTs: Long, notified: Int, nextAt: Long, zone: ZoneId): String {
        if (lastTs <= 0) return "Chưa kiểm lần nào"
        val hm = DateTimeFormatter.ofPattern("HH:mm").withZone(zone)
        val parts = mutableListOf("Kiểm ${hm.format(Instant.ofEpochMilli(lastTs))}")
        if (notified > 0) parts.add("báo $notified thư")
        if (nextAt > 0) parts.add("tiếp ${hm.format(Instant.ofEpochMilli(nextAt))}")
        return parts.joinToString(" · ")
    }
}
