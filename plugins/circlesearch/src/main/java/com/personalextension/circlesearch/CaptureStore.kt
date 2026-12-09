package com.personalextension.circlesearch

import android.graphics.Bitmap

/**
 * Ảnh màn hình vừa chụp, giữ trong bộ nhớ để màn khoanh mở ngay (không ghi đĩa cả màn hình). Chỉ một ảnh;
 * màn khoanh đóng thì bỏ. Ảnh vùng khoanh mới ghi ra file khi gửi đi (CTS-UC01/BR-4).
 */
object CaptureStore {
    @Volatile
    var screen: Bitmap? = null
}
