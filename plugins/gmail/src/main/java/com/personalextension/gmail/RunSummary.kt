package com.personalextension.gmail

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Kết quả một tài khoản trong một lần kiểm; [code] là mã kết quả Gmail ghi trong nhật ký (ok, auth_ui, http_403…).
 * [chatCode] rỗng khi tài khoản không đọc Chat (Gmail cá nhân); [chatNotified] số tin Chat đã báo.
 */
data class AccountOutcome(
    val email: String,
    val code: String,
    val newCount: Int = 0,
    val notified: Int = 0,
    val chatCode: String = "",
    val chatNotified: Int = 0,
)

/**
 * Chấm trạng thái tài khoản ở tab Tổng quan (NTF-UC02/BR-9), xếp từ tốt tới xấu:
 * xanh lá đọc được bình thường, vàng cần người dùng cấp (lại) quyền, đỏ chưa kết nối.
 */
enum class AccountStatus { OK, NEEDS_GRANT, NOT_CONNECTED }

/**
 * Tóm tắt lần kiểm gần nhất, cho tab Tổng quan và tiện ích màn hình chính (NTF-UC02/BR-1, BR-4).
 * Lưu trong SharedPreferences riêng của app (nơi đã có danh sách tài khoản), không vào nhật ký CSV:
 * nhật ký không chứa địa chỉ email.
 */
data class RunSummary(val ts: Long, val trigger: String, val accounts: List<AccountOutcome>) {
    val newCount: Int get() = accounts.sumOf { it.newCount }
    /** Số thư và tin Chat đã báo. */
    val notified: Int get() = accounts.sumOf { it.notified + it.chatNotified }
    val hasProblem: Boolean
        get() = accounts.any { ResultText.isProblem(it.code) || (it.chatCode.isNotEmpty() && ResultText.isProblem(it.chatCode)) }

    /** Có tài khoản hỏng vì mạng ở Gmail hay Chat: có mạng lại thì kiểm ngay (NTF-UC01/BR-14). */
    val hasNetworkError: Boolean
        get() = accounts.any { SyncRules.isNetworkError(it.code) || SyncRules.isNetworkError(it.chatCode) }

    fun outcomeOf(email: String): AccountOutcome? = accounts.firstOrNull { it.email == email }

    /** Dòng đầu `ts<TAB>trigger`, mỗi tài khoản một dòng `email<TAB>code<TAB>new<TAB>notified<TAB>chatCode<TAB>chatNotified`. */
    fun serialize(): String =
        (
            listOf("$ts\t$trigger") +
                accounts.map { "${it.email}\t${it.code}\t${it.newCount}\t${it.notified}\t${it.chatCode}\t${it.chatNotified}" }
            )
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
                // Tóm tắt của bản trước chưa có hai cột Chat
                AccountOutcome(
                    c[0], c[1], c[2].toIntOrNull() ?: 0, c[3].toIntOrNull() ?: 0,
                    chatCode = c.getOrNull(4).orEmpty(), chatNotified = c.getOrNull(5)?.toIntOrNull() ?: 0,
                )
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

    /**
     * Thông báo của app (hoặc kênh Thư mới / Tin Chat mới) đang tắt: chưa xét thư, giữ nguyên mốc để cho phép lại
     * thì báo đủ (NTF-UC01/BR-7).
     */
    const val NOTIFY_OFF = "notify_off"

    /** Đang giãn lần tự kiểm vì Google vừa giới hạn tần suất hoặc lỗi máy chủ (NTF-UC01/BR-12). */
    const val BACKOFF = "backoff"

    /**
     * Google Play services quá lâu không trả quyền (không phải từ chối): lần kiểm sau tự thử lại, không bắt người
     * dùng cấp lại quyền (NTF-UC01/BR-13).
     */
    const val AUTH_TIMEOUT = "auth_timeout"

    /** Kiểm một tài khoản quá lâu chưa xong nên bỏ ở lần này, để các lần kiểm sau không bị chặn (NTF-UC01/BR-13). */
    const val TIMEOUT = "timeout"

    /** Lý do Google trả kèm 403 khi vượt hạn mức tần suất: xử lý như 429. */
    private val RATE_LIMIT_REASONS = setOf("rateLimitExceeded", "userRateLimitExceeded")

    /** Lỗi HTTP → mã kết quả; 403 lý do `domainPolicy` là IT tắt truy cập Gmail cho app. */
    fun httpResult(code: Int, reason: String?): String = when {
        code == 403 && reason == "domainPolicy" -> ADMIN_BLOCKED
        code == 403 && reason in RATE_LIMIT_REASONS -> "http_429"
        else -> "http_$code"
    }

    /** Chưa cấp quyền đọc Chat (hoặc Google báo thiếu quyền): bấm Cấp quyền Chat. */
    const val CHAT_GRANT = "chat_grant"

    /** Chưa cấu hình Chat app trong Google Cloud: Chat API trả 404 cho mọi lời gọi. */
    const val CHAT_NO_APP = "chat_no_app"

    /** Chưa bật Google Chat API trong project. */
    const val CHAT_API_OFF = "chat_api_off"

    /** Google từ chối đọc Chat dù đã bật API và cấp quyền: thường do IT công ty chặn (NTF-UC01/BR-10). */
    const val CHAT_BLOCKED = "chat_blocked"

    /** Lỗi khi đọc danh sách phòng Chat → mã kết quả có cách xử lý. */
    fun chatHttpResult(code: Int, reason: String?): String = when {
        code == 404 -> CHAT_NO_APP
        code == 403 && reason == "SERVICE_DISABLED" -> CHAT_API_OFF
        code == 403 && reason == "ACCESS_TOKEN_SCOPE_INSUFFICIENT" -> CHAT_GRANT
        code == 403 -> CHAT_BLOCKED
        else -> "http_$code"
    }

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
        code == NOTIFY_OFF ->
            "Thông báo của app, hoặc kênh Thư mới / Tin Chat mới, đang tắt nên app chưa xét thư, tin mới. " +
                "Cho phép lại (tab Tổng quan → Cần xử lý) thì lần kiểm sau báo các thư, tin đang chờ."
        code == "http_403" -> "Google từ chối (403): kiểm Gmail API đã bật trong project Google Cloud."
        code == CHAT_BLOCKED ->
            "Google từ chối đọc Chat (403) dù đã cấp quyền: thường do quản trị viên (IT) công ty chặn, chỉ IT mở được. " +
                "App đã ngừng tự kiểm Chat của tài khoản này; bấm Kiểm ngay hoặc Cấp quyền Chat để thử lại."
        code == CHAT_GRANT -> "Chưa cấp quyền đọc Google Chat: bấm Cấp quyền Chat."
        code == CHAT_NO_APP -> "Chat API trả 404: chưa cấu hình Chat app trong Google Cloud (README, Bước 3)."
        code == CHAT_API_OFF -> "Chưa bật Google Chat API trong project Google Cloud (README, Bước 3)."
        code == "http_401" -> "Quyền tạm hết hiệu lực; lần kiểm sau app tự xin lại. Vẫn lỗi thì bấm Cấp lại quyền."
        code != null && code != AUTH_TIMEOUT && code.startsWith("auth_") ->
            "Google Play services không trả quyền. Thử Cấp lại quyền."
        else -> null
    }

    fun isProblem(code: String): Boolean = code !in NORMAL

    /** Lỗi chỉ hết khi người dùng cấp (lại) quyền: quyền hết hạn, Play services không trả quyền, chưa cấp quyền Chat. */
    private fun needsGrant(code: String): Boolean =
        code == CHAT_GRANT || code == "http_401" || (code != AUTH_TIMEOUT && code.startsWith("auth_"))

    private fun statusOf(code: String): AccountStatus = when {
        !isProblem(code) -> AccountStatus.OK
        needsGrant(code) -> AccountStatus.NEEDS_GRANT
        else -> AccountStatus.NOT_CONNECTED
    }

    /**
     * Chấm trạng thái gộp Gmail và Chat, lấy bên xấu hơn (NTF-UC02/BR-9). Đang chờ cấp lại quyền Gmail là vàng;
     * chưa kiểm lần nào là chưa kết nối. Tài khoản không đọc Chat (Gmail cá nhân) chỉ xét Gmail.
     */
    fun accountStatus(outcome: AccountOutcome?, reauth: Boolean): AccountStatus {
        val gmail = when {
            reauth -> AccountStatus.NEEDS_GRANT
            outcome == null -> AccountStatus.NOT_CONNECTED
            else -> statusOf(outcome.code)
        }
        val chat = outcome?.chatCode?.takeIf { it.isNotEmpty() }?.let { statusOf(it) } ?: AccountStatus.OK
        return maxOf(gmail, chat)
    }

    /**
     * Chấm tổng ở đầu tab Tổng quan: chưa có tài khoản hay thiếu điều kiện chung để báo thư (chưa đặt giờ,
     * chưa cho thông báo, chưa cho báo thức chính xác) là chưa kết nối; còn lại lấy tài khoản xấu nhất (NTF-UC02/BR-1).
     */
    fun overallStatus(accounts: List<AccountStatus>, systemProblem: Boolean): AccountStatus =
        if (systemProblem || accounts.isEmpty()) AccountStatus.NOT_CONNECTED else accounts.maxOrNull() ?: AccountStatus.OK

    /** Đã cấp quyền Chat: lần kiểm gần nhất có đọc Chat và Google không báo thiếu quyền. Chưa kiểm lần nào là chưa biết, coi như chưa cấp. */
    fun chatGranted(outcome: AccountOutcome?): Boolean =
        outcome != null && outcome.chatCode.isNotEmpty() && outcome.chatCode != CHAT_GRANT

    /** Trạng thái hiện ở từng tài khoản: người dùng chỉ cần biết app đọc được hay không, lỗi thì kèm lý do. */
    const val CONNECTED = "Đã kết nối"
    const val NOT_CONNECTED = "Chưa kết nối"

    private fun connection(code: String, initText: String): String = when {
        code == "ok" -> CONNECTED
        code == "init" -> "$CONNECTED · $initText"
        isProblem(code) -> "$NOT_CONNECTED · ${describe(code)}"
        else -> "$CONNECTED · ${describe(code)}"
    }

    fun describe(code: String): String = when {
        code == "ok" -> CONNECTED
        code == "init" -> "Đã lấy mốc, từ giờ báo thư mới"
        code == "resync" -> "Đồng bộ lại mốc"
        code == "skip_time" -> "Để lần sau (hết thời gian)"
        code == "auth_ui" -> "Cần cấp lại quyền"
        code == ADMIN_BLOCKED -> "Bị IT công ty chặn · đã ngừng tự kiểm"
        code == CHAT_BLOCKED -> "Bị chặn (thường do IT) · đã ngừng tự kiểm Chat"
        code == CHAT_GRANT -> "Cần cấp quyền Chat"
        code == CHAT_NO_APP -> "Cần cấu hình Chat app trong Google Cloud"
        code == CHAT_API_OFF -> "Cần bật Google Chat API"
        code == NOTIFY_OFF -> "Thông báo đang tắt · chờ tới khi cho phép"
        code == BACKOFF -> "Google giới hạn hoặc đang lỗi · tạm giãn lần kiểm"
        code == AUTH_TIMEOUT -> "Google Play services chậm trả quyền · thử lại lần sau"
        code == TIMEOUT -> "Quá lâu chưa xong · thử lại lần sau"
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
        val text = connection(o.code, "Từ giờ báo thư mới")
        return when {
            o.code != "ok" || o.newCount == 0 -> text
            o.newCount == o.notified -> "$text · ${o.notified} thư đã báo"
            else -> "$text · ${o.newCount} thư mới, đã báo ${o.notified}"
        }
    }

    /** Số thư, tin vừa báo ở lần kiểm gần nhất cho dòng tài khoản của tab Tổng quan; không báo gì thì `null`. */
    fun notifiedText(o: AccountOutcome?): String? {
        if (o == null) return null
        val parts = listOfNotNull(
            o.notified.takeIf { it > 0 }?.let { "$it thư" },
            o.chatNotified.takeIf { it > 0 }?.let { "$it tin" },
        )
        return if (parts.isEmpty()) null else "Báo " + parts.joinToString(", ")
    }

    /** Dòng Chat của tài khoản; `null` khi tài khoản không đọc Chat. */
    fun chatLine(o: AccountOutcome): String? {
        if (o.chatCode.isEmpty()) return null
        val text = connection(o.chatCode, "Từ giờ báo tin mới")
        return if (o.chatCode == "ok" && o.chatNotified > 0) "$text · ${o.chatNotified} tin đã báo" else text
    }

    fun triggerLabel(trigger: String): String = when (trigger) {
        "manual" -> "bấm Kiểm ngay"
        "widget" -> "từ tiện ích"
        "screen_on" -> "khi bật màn hình"
        "network" -> "khi có mạng lại"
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

    /** [stale]: trong giờ thông báo mà lâu không kiểm được (NTF-UC01/BR-13), nặng hơn lỗi của một tài khoản. */
    fun widgetTitle(enabled: Boolean, hasAccounts: Boolean, problem: Boolean, checking: Boolean, stale: Boolean = false): String = when {
        checking -> "Đang kiểm…"
        !enabled -> "Đã tắt theo dõi"
        !hasAccounts -> "Chưa có tài khoản"
        stale -> "Lâu chưa kiểm được"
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
