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

    /** Chu kỳ mục tiêu ban ngày, 1 hoặc 2 phút. */
    var dayMinutes: Int
        get() = sp.getInt("day_minutes", 2)
        set(v) = sp.edit().putInt("day_minutes", v).apply()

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
        sp.edit().remove("hid_$email").remove("reauth_$email").apply()
    }

    fun historyId(email: String): String? = sp.getString("hid_$email", null)

    fun setHistoryId(email: String, id: String) = sp.edit().putString("hid_$email", id).apply()

    fun needsReauth(email: String): Boolean = sp.getBoolean("reauth_$email", false)

    fun setNeedsReauth(email: String, v: Boolean) = sp.edit().putBoolean("reauth_$email", v).apply()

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
