package com.personalextension.gmail

/**
 * Câu giải thích khi thêm tài khoản thất bại, theo mã trạng thái Google Play services trả về (NTF-UC02/BR-3).
 * Mục tiêu: người dùng biết phải sửa ở đâu, thay vì chỉ thấy "chưa cấp quyền".
 */
object AuthError {
    private const val SETUP_HINT =
        "Kiểm trong Google Cloud: đã bật Gmail API; đã tạo OAuth client loại Android với package com.personalextension.app " +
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
        return if (email != null && ChatFilter.isWorkspace(email) && !transient) "$base $ADMIN_HINT" else base
    }

    private fun baseMessage(statusCode: Int?): String = when (statusCode) {
        // DEVELOPER_ERROR: Google không nhận ra app (thiếu hoặc sai OAuth client)
        10 -> "Mã 10: Google không nhận ra app. $SETUP_HINT"
        // CANCELED / SIGN_IN_CANCELLED
        16, 12501 -> "Đã huỷ ở màn Google. Thêm lại và bấm Cho phép; gặp cảnh báo \"chưa xác minh\" thì bấm Nâng cao → Đi tới ứng dụng."
        // NETWORK_ERROR
        7 -> "Không có mạng (mã 7). Kiểm kết nối rồi thử lại."
        // INTERNAL_ERROR: hay gặp nhất khi Google Cloud chưa có OAuth client cho đúng package và SHA-1 của app
        // (vd vừa đổi package), chỉ đôi khi là lỗi tạm thời của Play services
        8 -> "Google Play services báo lỗi mã 8. Thường do Google Cloud chưa có OAuth client cho app này. " +
            "$SETUP_HINT Đã đúng hết thì thử lại sau ít phút."
        // TIMEOUT
        15 -> "Google Play services quá thời gian chờ (mã 15). Thử lại sau ít phút."
        null -> "Màn Google đóng mà không trả kết quả: đã huỷ, hoặc cấu hình Google Cloud chưa đúng. $SETUP_HINT"
        else -> "Google báo lỗi mã $statusCode. $SETUP_HINT"
    }
}
