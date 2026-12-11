package com.personalextension.gmail

/**
 * Quy tắc giúp thông báo thư/tin Chat sang được đồng hồ (NTF-UC01/BR-1, NTF-UC02/BR-2). Không gọi Android để JUnit
 * chạy được.
 */
object NotifyRules {
    /** Mức quan trọng của kênh theo `NotificationManager`: tắt hẳn, không hiện trên thanh trạng thái, im lặng. */
    private const val IMPORTANCE_NONE = 0
    private const val IMPORTANCE_DEFAULT = 3

    /**
     * Trong một lô thư/tin của một tài khoản, chỉ một thông báo kêu: thông báo của thư/tin mới nhất (thời điểm
     * [times] lớn nhất; bằng nhau thì cái đứng trước). Không để thông báo tóm tắt "n thư mới" kêu thay, vì app đồng hồ
     * thường bỏ qua thông báo tóm tắt và thông báo im lặng nên cả lô sẽ không sang đồng hồ. Trả về -1 khi lô rỗng.
     */
    fun loudIndex(times: List<Long>): Int {
        var best = -1
        times.forEachIndexed { i, t -> if (best < 0 || t > times[best]) best = i }
        return best
    }

    /**
     * Kênh vẫn bật nhưng im lặng (mức thấp hơn mặc định: không âm thanh, không rung). Thông báo vẫn nằm trong khay
     * nhưng app đồng hồ thường không chuyển sang đồng hồ, nên app cảnh báo để người dùng bật lại âm thanh của kênh.
     * Kênh tắt hẳn đã có cảnh báo riêng.
     */
    fun quiet(importance: Int): Boolean = importance in (IMPORTANCE_NONE + 1) until IMPORTANCE_DEFAULT
}
