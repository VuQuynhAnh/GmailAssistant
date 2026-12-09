package com.personalextension.circlesearch

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import android.widget.Toast

/**
 * Chụp **một** khung hình màn hình rồi dừng ngay (CTS-UC01/BR-1, phương án A): dịch vụ nền loại mediaProjection
 * chỉ sống trong lúc chụp, biểu tượng chia sẻ màn hình chỉ hiện chừng đó. Android 14 bắt khởi động dịch vụ này
 * **sau** khi người dùng đồng ý và gọi startForeground **trước** khi lấy MediaProjection.
 */
class CaptureService : Service() {

    private var thread: HandlerThread? = null
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var done = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(CircleNotify.CAPTURE_ID, CircleNotify.capture(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else {
                startForeground(CircleNotify.CAPTURE_ID, CircleNotify.capture(this))
            }
        } catch (e: Exception) {
            // Khởi động bằng startService (không hứa chạy nổi) nên dừng ở đây không làm Android đóng app;
            // báo đúng lý do Android từ chối (CTS-UC01/BR-5)
            ConsentActivity.release()
            fail("Android không cho chụp màn hình: ${reason(e)}")
            return START_NOT_STICKY
        }
        ConsentActivity.release()
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        val data = intent?.let { resultData(it) }
        if (data == null || projection != null) {
            if (projection == null) fail("Không chụp được màn hình")
            return START_NOT_STICKY
        }
        val mp = try {
            getSystemService(MediaProjectionManager::class.java)?.getMediaProjection(code, data)
        } catch (e: Exception) {
            fail("Không chụp được màn hình: ${reason(e)}")
            return START_NOT_STICKY
        }
        if (mp == null) {
            fail("Không chụp được màn hình")
            return START_NOT_STICKY
        }
        projection = mp
        val t = HandlerThread("pex-capture").also { it.start() }
        thread = t
        val handler = Handler(t.looper)
        // Android 14+ bắt đăng ký callback trước khi tạo màn hình ảo; hệ thống dừng phiên (khoá máy…) thì dọn
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                if (!done) fail("Máy đã dừng chụp màn hình")
            }
        }, handler)
        startCapture(mp, handler)
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun resultData(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        else intent.getParcelableExtra(EXTRA_DATA)

    @Suppress("DEPRECATION")
    private fun startCapture(mp: MediaProjection, handler: Handler) {
        // Kích thước thật của màn hình theo hướng đang xoay, để ảnh khớp 1:1 với điểm ảnh trên màn khoanh
        val wm = getSystemService(WindowManager::class.java)
        if (wm == null) {
            fail("Không chụp được màn hình")
            return
        }
        val (w, h) = if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.maximumWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val m = android.util.DisplayMetrics()
            wm.defaultDisplay.getRealMetrics(m)
            m.widthPixels to m.heightPixels
        }
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        reader = r
        display = try {
            mp.createVirtualDisplay(
                "pex-circle", w, h, resources.displayMetrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, handler,
            )
        } catch (e: Exception) {
            fail("Không chụp được màn hình: ${reason(e)}")
            return
        }
        // Đợi hộp thoại đồng ý tắt hẳn rồi mới lấy khung hình, không thì ảnh còn dính hộp thoại
        handler.postDelayed({ grab(w, h, handler, 0) }, SETTLE_MS)
    }

    private fun grab(w: Int, h: Int, handler: Handler, attempt: Int) {
        if (done) return
        val image = try {
            reader?.acquireLatestImage()
        } catch (e: Exception) {
            null
        }
        if (image == null) {
            // Màn hình đứng yên thì có thể chưa có khung mới: thử lại vài lần
            if (attempt < 20) handler.postDelayed({ grab(w, h, handler, attempt + 1) }, 100) else fail("Không lấy được ảnh màn hình")
            return
        }
        val bitmap = try {
            val plane = image.planes[0]
            val pixelStride = plane.pixelStride
            // Mỗi dòng có thể có phần đệm ở cuối: tạo ảnh rộng hơn rồi cắt về đúng kích thước màn hình
            val rowPadding = plane.rowStride - pixelStride * w
            val padded = Bitmap.createBitmap(w + rowPadding / pixelStride, h, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(plane.buffer)
            if (padded.width == w) padded else Bitmap.createBitmap(padded, 0, 0, w, h).also { padded.recycle() }
        } catch (e: Exception) {
            null
        } finally {
            image.close()
        }
        if (bitmap == null) {
            fail("Không lấy được ảnh màn hình")
            return
        }
        if (looksBlank(bitmap)) {
            bitmap.recycle()
            fail("Màn hình này không cho chụp (ảnh ra đen)")
            return
        }
        done = true
        stopProjection()
        CaptureStore.screen = bitmap
        startActivity(
            Intent(this, SelectActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        stopSelf()
    }

    /** CTS-UC01/BR-5: lấy mẫu một lưới 16x16 điểm; toàn đen là màn hình có bảo vệ chống chụp */
    private fun looksBlank(b: Bitmap): Boolean {
        val samples = IntArray(16 * 16)
        for (i in 0 until 16) for (j in 0 until 16) {
            samples[i * 16 + j] = b.getPixel((b.width - 1) * i / 15, (b.height - 1) * j / 15)
        }
        return CropMath.isBlank(samples)
    }

    /** Tên lỗi kèm câu của Android, đủ để biết vì sao bị từ chối khi người dùng chụp lại màn báo */
    private fun reason(e: Exception): String =
        e.javaClass.simpleName + (e.message?.take(160)?.let { " ($it)" } ?: "")

    private fun fail(message: String) {
        done = true
        stopProjection()
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
        }
        TriggerZoneService.setHidden(false)
        stopSelf()
    }

    private fun stopProjection() {
        try {
            display?.release()
        } catch (_: Exception) {
        }
        display = null
        try {
            reader?.close()
        } catch (_: Exception) {
        }
        reader = null
        val mp = projection
        projection = null
        try {
            mp?.stop()
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        done = true
        stopProjection()
        thread?.quitSafely()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"
        private const val SETTLE_MS = 350L

        /**
         * Gọi từ màn xin quyền khi nó còn ở tiền cảnh. Cố ý dùng startService chứ không startForegroundService:
         * startForegroundService là hứa chạy nổi, Android từ chối chạy nổi loại chụp màn hình thì lời hứa hỏng và
         * Android đóng cả app. Dịch vụ tự gọi startForeground ngay khi chạy.
         */
        fun start(context: Context, resultCode: Int, data: Intent) {
            context.startService(
                Intent(context, CaptureService::class.java).putExtra(EXTRA_CODE, resultCode).putExtra(EXTRA_DATA, data),
            )
        }
    }
}
