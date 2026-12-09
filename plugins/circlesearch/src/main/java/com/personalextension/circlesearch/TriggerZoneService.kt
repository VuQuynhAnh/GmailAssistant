package com.personalextension.circlesearch

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.hypot

/**
 * Vùng kích hoạt (CTS-UC02): cửa sổ nổi nhỏ sát mép màn hình, giữ đủ thời gian thì mở Khoanh tìm.
 * Chạy dạng dịch vụ nền có thông báo thường trực (loại specialUse: không loại chuẩn nào hợp với việc giữ một
 * vùng chạm trên màn hình) để ColorOS không dọn mất vùng.
 */
class TriggerZoneService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private var zoneView: ZoneView? = null
    private var hidden = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val settings = CircleSettings(this)
        // Gọi startForeground trước mọi lối ra: dừng trước bước này sau startForegroundService là Android đóng app
        try {
            val notification = CircleNotify.zone(this, settings.zone)
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(CircleNotify.ZONE_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(CircleNotify.ZONE_ID, notification)
            }
        } catch (e: Exception) {
            // Hệ thống không cho chạy nền lúc này (vd khởi động từ nền): bỏ, lần mở app hay khởi động máy sau bật lại
            stopSelf()
            return START_NOT_STICKY
        }
        if (!settings.zoneEnabled || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        instance = this
        applyConfig()
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Xoay màn hình: kích thước màn hình đổi nên đặt lại vùng sát mép
        applyConfig()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        removeView()
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** Thêm vùng (hoặc đặt lại vị trí, độ hiện theo cài đặt mới) nếu không đang ẩn vì chụp màn hình. */
    private fun applyConfig() {
        if (hidden) return
        val config = CircleSettings(this).zone
        val wm = getSystemService(WindowManager::class.java) ?: return
        val (sw, sh) = screenSize(wm)
        val rect = ZoneGeometry.place(config, sw, sh, resources.displayMetrics.density)
        val params = (zoneView?.layoutParams as? WindowManager.LayoutParams) ?: newParams()
        params.x = rect.x
        params.y = rect.y
        params.width = rect.width
        params.height = rect.height
        val view = zoneView
        if (view == null) {
            val v = ZoneView(this, config) { onHeld() }
            try {
                wm.addView(v, params)
                zoneView = v
            } catch (e: Exception) {
                // Quyền nổi bị thu hồi giữa chừng
                stopSelf()
            }
        } else {
            view.config = config
            wm.updateViewLayout(view, params)
        }
        getSystemService(android.app.NotificationManager::class.java)
            ?.notify(CircleNotify.ZONE_ID, CircleNotify.zone(this, config))
    }

    private fun newParams() = WindowManager.LayoutParams(
        0, 0,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        // Không lấy bàn phím, chạm ngoài vùng đi thẳng xuống app bên dưới; toạ độ tính từ góc màn hình thật
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    @Suppress("DEPRECATION")
    private fun screenSize(wm: WindowManager): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.maximumWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val m = android.util.DisplayMetrics()
            wm.defaultDisplay.getRealMetrics(m)
            m.widthPixels to m.heightPixels
        }

    private fun removeView() {
        val v = zoneView ?: return
        zoneView = null
        try {
            getSystemService(WindowManager::class.java)?.removeView(v)
        } catch (_: Exception) {
        }
    }

    /** Giữ đủ thời gian (CTS-UC02/BR-3): rung nhẹ rồi mở bước xin chụp màn hình. */
    private fun onHeld() {
        vibrate()
        startActivity(Intent(this, ConsentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun vibrate() {
        val effect = VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE)
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(effect)
            } else {
                getSystemService(Vibrator::class.java)?.vibrate(effect)
            }
        } catch (_: Exception) {
        }
    }

    private fun applyHidden(value: Boolean) {
        main.removeCallbacks(autoShow)
        hidden = value
        if (value) {
            removeView()
            // Phòng khi bước chụp hỏng giữa chừng mà không ai gọi hiện lại: vùng không bao giờ mất hẳn
            main.postDelayed(autoShow, 60_000)
        } else {
            applyConfig()
        }
    }

    private val autoShow = Runnable { applyHidden(false) }

    companion object {
        @Volatile
        private var instance: TriggerZoneService? = null

        val running: Boolean get() = instance != null

        /** Bật vùng: gọi từ màn đang mở, lúc khởi động máy hay sau khi cập nhật app (được phép chạy nền). */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, TriggerZoneService::class.java))
            } catch (_: Exception) {
                // Android chặn khởi động dịch vụ từ nền: đợi lần mở app sau
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TriggerZoneService::class.java))
        }

        /** Áp ngay cài đặt mới lên vùng đang bật (CTS-UC02/BR-2). */
        fun refresh() {
            Handler(Looper.getMainLooper()).post { instance?.applyConfig() }
        }

        /** Ẩn vùng trước khi chụp để nó không lọt vào ảnh và không đè lên màn khoanh; hiện lại khi xong (CTS-UC01/BR-1). */
        fun setHidden(hidden: Boolean) {
            Handler(Looper.getMainLooper()).post { instance?.applyHidden(hidden) }
        }
    }
}

/**
 * Dải vùng kích hoạt: mờ theo cài đặt, sáng dần trong lúc giữ. Giữ đủ [ZoneConfig.holdSeconds] thì gọi [onHeld];
 * nhấc tay hay kéo ngón ra xa trước đó thì huỷ (CTS-UC02/BR-3).
 */
@SuppressLint("ViewConstructor")
private class ZoneView(context: Context, config: ZoneConfig, private val onHeld: () -> Unit) : View(context) {

    var config: ZoneConfig = config
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private var downAt = 0L
    private var downX = 0f
    private var downY = 0f
    private var holding = false
    private val slop = 24 * resources.displayMetrics.density

    private val tick = object : Runnable {
        override fun run() {
            if (!holding) return
            if (progress() >= 1f) {
                holding = false
                invalidate()
                onHeld()
            } else {
                invalidate()
                postOnAnimation(this)
            }
        }
    }

    private fun progress(): Float =
        if (!holding) 0f else ((SystemClock.uptimeMillis() - downAt) / (config.holdSeconds * 1000f)).coerceIn(0f, 1f)

    override fun onDraw(canvas: Canvas) {
        val radius = width / 2f
        box.set(0f, 0f, width.toFloat(), height.toFloat())
        // Nền: xám trung tính để thấy được trên cả hình nền sáng lẫn tối
        paint.color = GRAY
        paint.alpha = (config.alphaPercent * 255 / 100)
        canvas.drawRoundRect(box, radius, radius, paint)
        val p = progress()
        if (p > 0f) {
            // Tiến trình dâng từ dưới lên, đủ thời gian là đầy dải
            box.set(0f, height * (1 - p), width.toFloat(), height.toFloat())
            paint.color = ACCENT
            paint.alpha = 220
            canvas.drawRoundRect(box, radius, radius, paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downAt = SystemClock.uptimeMillis()
                downX = e.rawX
                downY = e.rawY
                holding = true
                postOnAnimation(tick)
            }
            MotionEvent.ACTION_MOVE ->
                if (holding && hypot(e.rawX - downX, e.rawY - downY) > slop) cancelHold()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> cancelHold()
        }
        return true
    }

    private fun cancelHold() {
        holding = false
        removeCallbacks(tick)
        invalidate()
    }

    companion object {
        private const val GRAY = 0xFF808080.toInt()
        private const val ACCENT = 0xFF00BFA5.toInt()
    }
}
