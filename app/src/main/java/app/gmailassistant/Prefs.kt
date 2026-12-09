package app.gmailassistant

import android.content.Context

/**
 * Cài đặt và trạng thái lưu trên máy (SharedPreferences riêng của app, không sao lưu lên đám mây).
 * Không lưu token: token do Google Play services giữ, app xin lại mỗi lần kiểm.
 */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("gmailassistant", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** Chế độ đo của PoC: [MODE_ALARM] hoặc [MODE_DAY_SERVICE]. */
    var mode: String
        get() = sp.getString("mode", MODE_ALARM) ?: MODE_ALARM
        set(v) = sp.edit().putString("mode", v).apply()

    /** Chu kỳ mục tiêu trong giờ thông báo, 1 hoặc 2 phút. */
    var dayMinutes: Int
        get() = sp.getInt("day_minutes", 2)
        set(v) = sp.edit().putInt("day_minutes", v).apply()

    /** Giờ thông báo, dùng chung cho mọi ngày (NTF-UC01/BR-1); chưa đặt thì mọi ngày 06:30–22:00. */
    var schedule: NotifySchedule
        get() = NotifySchedule.parse(sp.getString("schedule", null))
        set(v) = sp.edit().putString("schedule", v.serialize()).apply()

    /** Lần tự hỏi GitHub có bản mới gần nhất, để không hỏi mỗi lần mở app (APP-UC01/BR-2). */
    var lastUpdateCheckAt: Long
        get() = sp.getLong("last_update_check_at", 0)
        set(v) = sp.edit().putLong("last_update_check_at", v).apply()

    /** Lần dọn nhật ký gần nhất (giữ 7 ngày). */
    var lastLogPruneAt: Long
        get() = sp.getLong("last_log_prune_at", 0)
        set(v) = sp.edit().putLong("last_log_prune_at", v).apply()

    var lastRunAt: Long
        get() = sp.getLong("last_run_at", 0)
        set(v) = sp.edit().putLong("last_run_at", v).apply()

    var nextAlarmAt: Long
        get() = sp.getLong("next_alarm_at", 0)
        set(v) = sp.edit().putLong("next_alarm_at", v).apply()

    /** Mốc thời gian của lý do process chết đã ghi vào nhật ký, để không ghi lặp. */
    var lastExitTs: Long
        get() = sp.getLong("last_exit_ts", 0)
        set(v) = sp.edit().putLong("last_exit_ts", v).apply()

    var accounts: List<String>
        get() = sp.getString("accounts", "")!!.split("\n").filter { it.isNotBlank() }
        set(v) = sp.edit().putString("accounts", v.joinToString("\n")).apply()

    fun addAccount(email: String) {
        if (accounts.none { it.equals(email, ignoreCase = true) }) accounts = accounts + email
    }

    /** Xoá tài khoản cùng mốc đồng bộ và trạng thái đăng nhập của nó. */
    fun removeAccount(email: String) {
        accounts = accounts.filterNot { it == email }
        sp.edit().remove("hid_$email").remove("reauth_$email").remove("blocked_$email").apply()
    }

    fun historyId(email: String): String? = sp.getString("hid_$email", null)

    fun setHistoryId(email: String, id: String) = sp.edit().putString("hid_$email", id).apply()

    fun needsReauth(email: String): Boolean = sp.getBoolean("reauth_$email", false)

    fun setNeedsReauth(email: String, v: Boolean) = sp.edit().putBoolean("reauth_$email", v).apply()

    /** Tài khoản đang bị IT công ty chặn và đã được báo (NTF-UC01/BR-10). */
    fun adminBlocked(email: String): Boolean = sp.getBoolean("blocked_$email", false)

    fun setAdminBlocked(email: String, v: Boolean) = sp.edit().putBoolean("blocked_$email", v).apply()

    /** Tóm tắt lần kiểm gần nhất cho tab Tổng quan và tiện ích (NTF-UC02); `null` khi chưa kiểm lần nào. */
    var lastSummary: RunSummary?
        get() = RunSummary.parse(sp.getString("last_summary", null))
        set(v) = sp.edit().putString("last_summary", v?.serialize()).apply()

    /**
     * Token GitHub chỉ đọc để tải bản cập nhật (APP-UC01), lưu dạng đã mã hoá bằng khoá trong Android Keystore.
     * Không giải mã được (vd khoá bị xoá) thì coi như chưa có token.
     */
    var githubToken: String?
        get() = sp.getString("github_token", null)?.let { SecretStore.decrypt(it) }
        set(v) = sp.edit().putString("github_token", v?.let { SecretStore.encrypt(it) }).apply()

    /** Có token đã lưu hay không, không cần giải mã (để vẽ màn hình). */
    val hasGithubToken: Boolean get() = sp.getString("github_token", null) != null

    fun loadSeen(): SeenIds = SeenIds.parse(sp.getString("seen", null))

    /** Ghi đồng bộ (commit) trước khi phát thông báo: app bị giết ngay sau đó cũng không báo lại (BR-7). */
    fun saveSeen(seen: SeenIds) {
        sp.edit().putString("seen", seen.serialize()).commit()
    }

    companion object {
        const val MODE_ALARM = "A"
        const val MODE_DAY_SERVICE = "B"
    }
}
