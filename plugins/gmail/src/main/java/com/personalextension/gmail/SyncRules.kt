package com.personalextension.gmail

import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Quy tắc giữ cho việc kiểm thư không sót thư, không gọi Google dồn dập khi Google đang giới hạn, và nhận ra khi
 * app lâu không kiểm được (NTF-UC01/BR-11, BR-12, BR-13). Không gọi Android để JUnit chạy được.
 */
object SyncRules {
    /** Số thư mỗi tài khoản được lấy metadata và báo từng thư trong một lần kiểm (NTF-UC01/BR-11). */
    const val MAX_MAIL_PER_RUN = 20

    /** Số thư mới vượt giới hạn, chỉ báo chung một thông báo; 0 khi không vượt. */
    fun overflow(freshCount: Int, limit: Int = MAX_MAIL_PER_RUN): Int = (freshCount - limit).coerceAtLeast(0)

    /** Thư báo từng thư: các thư mới nhất ([ids] theo thứ tự tới Hộp thư, cũ trước), vì người dùng cần thư vừa tới nhất. */
    fun newest(ids: List<String>, limit: Int = MAX_MAIL_PER_RUN): List<String> = ids.takeLast(limit)

    /** Google giới hạn tần suất (429) hoặc máy chủ Google lỗi (5xx): lần tự kiểm sau phải giãn ra (NTF-UC01/BR-12). */
    fun isThrottle(code: String): Boolean = code == "http_429" || code.startsWith("http_5")

    private const val BACKOFF_BASE_MS = 2 * 60_000L
    private const val BACKOFF_MAX_MS = 30 * 60_000L

    /**
     * Thời gian chờ sau [failures] lần lỗi giới hạn liền nhau (từ 1): 2, 4, 8, 16 rồi tối đa 30 phút.
     * Google bảo chờ lâu hơn ([retryAfterMs], header `Retry-After`) thì theo Google, nhưng cũng không quá 30 phút.
     */
    fun backoffMs(failures: Int, retryAfterMs: Long = 0): Long {
        val shift = (failures - 1).coerceIn(0, 10)
        val exp = (BACKOFF_BASE_MS shl shift).coerceAtMost(BACKOFF_MAX_MS)
        return maxOf(exp, retryAfterMs.coerceAtMost(BACKOFF_MAX_MS))
    }

    /** Đang trong thời gian giãn thì lần tự kiểm bỏ qua nguồn đó; người dùng bấm kiểm thì vẫn thử (NTF-UC01/BR-12). */
    fun skipBackoff(untilMs: Long, nowMs: Long, trigger: String): Boolean =
        untilMs > nowMs && !ResultText.isUserTrigger(trigger)

    /** Trong giờ thông báo mà quá lâu thế này không có lần kiểm nào thì coi là lâu không kiểm được (NTF-UC01/BR-13). */
    private const val STALE_MS = 30 * 60_000L

    /**
     * Số phút đã không kiểm được, tính từ lần kiểm cuối hoặc từ đầu khung giờ đang chạy nếu muộn hơn (lần kiểm của
     * khung trước không tính); `null` khi ngoài giờ thông báo hoặc chưa quá 30 phút.
     */
    fun staleMinutes(schedule: NotifySchedule, now: LocalDateTime, zone: ZoneId, lastRunAt: Long): Long? {
        val start = schedule.currentStart(now) ?: return null
        val nowMs = now.atZone(zone).toInstant().toEpochMilli()
        val since = nowMs - maxOf(lastRunAt, start.atZone(zone).toInstant().toEpochMilli())
        return if (since > STALE_MS) since / 60_000 else null
    }

    /**
     * Báo thức dự phòng của dịch vụ nền: dịch vụ bị giết (ColorOS dọn, người dùng vuốt app khỏi đa nhiệm) thì chạy
     * lại sau một chu kỳ cộng 30 giây. Vòng lặp đặt lại báo thức này mỗi lượt nên lúc dịch vụ khoẻ nó không kêu
     * (NTF-UC01/BR-13).
     */
    fun backupDelayMs(intervalMs: Long): Long = intervalMs + 30_000

    /**
     * Báo thức dự phòng kêu mà dịch vụ nền vẫn còn: quá một chu kỳ cộng 30 giây chưa có lần kiểm nào nghĩa là vòng
     * lặp của dịch vụ đã đứng (một bước kiểm treo, hoặc hệ thống cho CPU ngủ dù dịch vụ giữ máy thức), nên báo thức
     * phải kiểm thay. Dịch vụ còn sống không có nghĩa là còn kiểm (NTF-UC01/BR-13).
     */
    fun serviceStalled(lastRunAt: Long, nowMs: Long, intervalMs: Long): Boolean =
        nowMs - lastRunAt > backupDelayMs(intervalMs)

    /**
     * Người dùng vuốt app khỏi đa nhiệm: báo thức sau ngần này bật lại dịch vụ nếu process bị giết theo; dịch vụ còn
     * sống thì báo thức thấy đang chạy và bỏ qua (NTF-UC01/BR-13).
     */
    const val TASK_REMOVED_DELAY_MS = 5_000L

    // Mã lý do của ApplicationExitInfo (Android 11+): REASON_USER_REQUESTED, REASON_USER_STOPPED
    private const val REASON_USER_REQUESTED = 10
    private const val REASON_USER_STOPPED = 11

    /**
     * Process trước bị người dùng dừng (Buộc dừng trong Cài đặt, trình quản lý tác vụ; một số máy cả khi dọn khỏi
     * đa nhiệm): Android huỷ mọi báo thức của app nên phải đặt lại chuỗi kiểm (NTF-UC01/BR-13).
     */
    fun stoppedByUser(reasons: List<Int>): Boolean =
        reasons.any { it == REASON_USER_REQUESTED || it == REASON_USER_STOPPED }

    /** Khoảng cách tối thiểu tới lần kiểm cuối để bật màn hình là kiểm ngay (NTF-UC01/BR-14). */
    const val SCREEN_ON_MIN_GAP_MS = 30_000L

    /** Khoảng cách tối thiểu giữa hai lần kiểm do có mạng lại, phòng mạng chập chờn bật tắt liên tục (NTF-UC01/BR-14). */
    const val NETWORK_MIN_GAP_MS = 10_000L

    /**
     * Người dùng bật màn hình: thư tới giữa hai lượt kiểm hiện ngay lúc cầm máy lên thay vì chờ hết chu kỳ. Vừa kiểm
     * xong thì thôi, để bật tắt màn hình liên tục không gọi Google dồn dập (NTF-UC01/BR-14).
     */
    fun checkOnScreenOn(lastRunAt: Long, nowMs: Long): Boolean = nowMs - lastRunAt >= SCREEN_ON_MIN_GAP_MS

    /** Mã kết quả do mất mạng hoặc mạng lỗi giữa chừng (không phải lỗi của Google). */
    fun isNetworkError(code: String): Boolean = code == "no_net" || code.startsWith("io_")

    /**
     * Có mạng lại (bật Wi-Fi, chuyển sang 4G…) mà lần kiểm gần nhất hỏng vì mạng: kiểm ngay thay vì chờ lượt sau.
     * Lần trước kiểm được bình thường thì đổi mạng không cần kiểm thêm (NTF-UC01/BR-14).
     */
    fun checkOnNetwork(lastHadNetworkError: Boolean, lastRunAt: Long, nowMs: Long): Boolean =
        lastHadNetworkError && nowMs - lastRunAt >= NETWORK_MIN_GAP_MS
}
