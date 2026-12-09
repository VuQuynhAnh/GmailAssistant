package com.personalextension.circlesearch

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService

/** Ô Cài đặt nhanh "Khoanh tìm": đường phụ khi không muốn dùng vùng kích hoạt (CTS-UC01, phạm vi). */
class CaptureTileService : TileService() {

    @Suppress("DEPRECATION")
    override fun onClick() {
        val intent = Intent(this, ConsentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Đóng bảng Cài đặt nhanh rồi mới mở bước chụp, để ảnh là màn hình bên dưới
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
        } else {
            startActivityAndCollapse(intent)
        }
    }
}
