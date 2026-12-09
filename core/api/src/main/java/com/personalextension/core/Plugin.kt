package com.personalextension.core

import android.content.Context
import android.content.Intent

/**
 * Hợp đồng giữa app chủ Personal Extension và một tiện ích (PLG-UC01). Mỗi tiện ích là một module riêng, chỉ
 * phụ thuộc core, không phụ thuộc tiện ích khác. App chủ liệt kê tiện ích, mở màn hình của nó và bật/tắt nó;
 * phần bên trong (giao diện, dữ liệu, việc chạy nền) do tiện ích tự lo.
 */
interface Plugin {
    /** Mã cố định, không bao giờ đổi: là khoá trạng thái bật/tắt và tên dữ liệu riêng của tiện ích. */
    val id: String

    val title: String

    val description: String

    /** Drawable vector kiểu tiền cảnh icon thích ứng (khung 108dp), app chủ vẽ trên nền tròn màu [iconColor]. */
    val icon: Int

    /** Màu nền icon, dạng ARGB. */
    val iconColor: Long

    /**
     * Tên đầy đủ các lớp receiver, service, widget của tiện ích. Tắt tiện ích thì app chủ tắt chúng, để hệ thống
     * không đánh thức tiện ích đã tắt (khởi động máy, báo thức, widget).
     */
    val components: List<String>

    /** Màn hình chính của tiện ích. */
    fun launchIntent(context: Context): Intent

    /** Mỗi lần process của app khởi động, chỉ gọi khi tiện ích đang bật. */
    fun onProcessStart(context: Context) {}

    /** Người dùng vừa bật tiện ích, từ màn hình đang mở (được phép bật dịch vụ nền). Thành phần đã được bật lại. */
    fun onEnable(context: Context) {}

    /** Người dùng vừa tắt tiện ích: dừng mọi việc nền. Gọi trước khi app chủ tắt các thành phần. */
    fun onDisable(context: Context) {}
}
