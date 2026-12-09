package app.gmailassistant

/**
 * Câu giải thích khi thêm tài khoản thất bại, theo mã trạng thái Google Play services trả về (NTF-UC02/BR-3).
 * Mục tiêu: người dùng biết phải sửa ở đâu, thay vì chỉ thấy "chưa cấp quyền".
 */
object AuthError {
    private const val SETUP_HINT =
        "Kiểm trong Google Cloud: đã bật Gmail API; đã tạo OAuth client loại Android với package app.gmailassistant " +
            "và đúng SHA-1 khoá ký (ở mục Bản mới nhất của README); app còn ở Testing thì tài khoản phải có trong " +
            "Audience → Test users. Xem README Bước 3."

    private const val ADMIN_HINT =
        "Tài khoản công ty: nếu màn Google ghi bị quản trị viên chặn (admin_policy_enforced) thì IT công ty " +
            "đã chặn app này, chỉ IT mở được."

    /**
     * [statusCode] `null` khi màn Google đóng mà không trả kết quả nào. [email] không phải Gmail cá nhân thì
     * thêm câu nhắc IT chặn: khi đó Google chỉ hiện lỗi trên màn của nó, app nhận về như bị huỷ (NTF-UC01/BR-10).
     */
    fun message(statusCode: Int?, email: String? = null): String {
        val base = baseMessage(statusCode)
        val transient = statusCode == 7 || statusCode == 8 || statusCode == 15
        return if (email != null && isWorkspace(email) && !transient) "$base $ADMIN_HINT" else base
    }

    private fun isWorkspace(email: String): Boolean {
        val domain = email.substringAfterLast("@", "").lowercase()
        return domain.isNotEmpty() && domain != "gmail.com" && domain != "googlemail.com"
    }

    private fun baseMessage(statusCode: Int?): String = when (statusCode) {
        // DEVELOPER_ERROR: Google không nhận ra app (thiếu hoặc sai OAuth client)
        10 -> "Mã 10: Google không nhận ra app. $SETUP_HINT"
        // CANCELED / SIGN_IN_CANCELLED
        16, 12501 -> "Đã huỷ ở màn Google. Thêm lại và bấm Cho phép; gặp cảnh báo \"chưa xác minh\" thì bấm Nâng cao → Đi tới ứng dụng."
        // NETWORK_ERROR
        7 -> "Không có mạng (mã 7). Kiểm kết nối rồi thử lại."
        // INTERNAL_ERROR / TIMEOUT
        8, 15 -> "Google Play services lỗi tạm thời (mã $statusCode). Thử lại sau ít phút."
        null -> "Màn Google đóng mà không trả kết quả: đã huỷ, hoặc cấu hình Google Cloud chưa đúng. $SETUP_HINT"
        else -> "Google báo lỗi mã $statusCode. $SETUP_HINT"
    }
}
