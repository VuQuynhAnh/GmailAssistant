package com.personalextension.circlesearch

import android.app.Activity
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import java.lang.ref.WeakReference
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/**
 * Màn trong suốt chỉ để hiện hộp thoại "Bắt đầu chụp màn hình" của Android (CTS-UC01/BR-1). Từ Android 14 mỗi
 * lần chụp phải hỏi lại; người dùng đồng ý thì giao kết quả cho [CaptureService] rồi đóng ngay.
 */
class ConsentActivity : ComponentActivity() {

    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == Activity.RESULT_OK && data != null) {
            try {
                CaptureService.start(this, r.resultCode, data)
            } catch (e: Exception) {
                // Android không cho khởi động dịch vụ chụp: báo lý do thay vì để app bị đóng
                Toast.makeText(this, "Không chụp được màn hình: ${e.javaClass.simpleName} ${e.message?.take(120) ?: ""}", Toast.LENGTH_LONG).show()
                TriggerZoneService.setHidden(false)
                close()
                return@registerForActivityResult
            }
            // Màn trong suốt này ở lại tới khi dịch vụ chụp đã chạy nổi (hoặc bị từ chối): app còn ở tiền cảnh thì
            // Android mới cho chạy nổi loại chụp màn hình. Phòng dịch vụ không báo lại thì tự đóng sau 3 giây.
            waiting = WeakReference(this)
            window.decorView.postDelayed({ close() }, 3_000)
        } else {
            // Từ chối: không làm gì thêm, trả lại vùng kích hoạt
            TriggerZoneService.setHidden(false)
            close()
        }
    }

    private fun close() {
        if (isFinishing) return
        finish()
        overridePendingTransitionCompat()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Mở lại sau khi xoay màn hình: hộp thoại đang hiện rồi, không xin lần hai
        if (savedInstanceState != null) return
        // Ẩn vùng kích hoạt để nó không lọt vào ảnh (mở từ ô Cài đặt nhanh hay "Thử ngay" cũng vậy)
        TriggerZoneService.setHidden(true)
        val mpm = getSystemService(MediaProjectionManager::class.java)
        if (mpm == null) {
            Toast.makeText(this, "Máy không hỗ trợ chụp màn hình", Toast.LENGTH_LONG).show()
            TriggerZoneService.setHidden(false)
            finish()
            return
        }
        // Android 14+: ép chụp cả màn hình, không cho chọn "Một ứng dụng" (ảnh phải là đúng thứ đang thấy)
        val intent = if (Build.VERSION.SDK_INT >= 34) {
            mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            mpm.createScreenCaptureIntent()
        }
        try {
            consent.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Không mở được hộp thoại chụp màn hình", Toast.LENGTH_LONG).show()
            TriggerZoneService.setHidden(false)
            finish()
        }
    }

    override fun onDestroy() {
        if (waiting?.get() === this) waiting = null
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun overridePendingTransitionCompat() {
        // Đóng không hiệu ứng để khung hình chụp không dính màn đang mờ dần
        overridePendingTransition(0, 0)
    }

    companion object {
        private var waiting: WeakReference<ConsentActivity>? = null

        /** Dịch vụ chụp đã chạy nổi xong (hay bị từ chối): đóng màn trong suốt đang đợi. Gọi trên luồng chính. */
        fun release() {
            waiting?.get()?.close()
            waiting = null
        }
    }
}
