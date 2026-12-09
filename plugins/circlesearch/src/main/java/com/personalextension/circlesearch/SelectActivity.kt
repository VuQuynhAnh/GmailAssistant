package com.personalextension.circlesearch

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Màn khoanh (CTS-UC01/BR-2, BR-3): ảnh màn hình vừa chụp phủ kín màn hình, khoanh một nét quanh thứ cần tìm,
 * rồi gửi vùng đó cho Google Lens, Gemini hay bảng chia sẻ. View dựng trong code, không cần thư viện.
 */
class SelectActivity : Activity() {

    private var screen: Bitmap? = null
    private var circle: CircleView? = null
    private var hint: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bitmap = CaptureStore.screen
        if (bitmap == null) {
            finish()
            return
        }
        screen = bitmap

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val view = CircleView(this, bitmap) { box, drew -> onCircled(box, drew) }
        circle = view
        root.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val tip = pill("Khoanh quanh thứ cần tìm")
        hint = tip
        root.addView(tip, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = dp(48)
        })

        root.addView(buildBar(), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM
            bottomMargin = dp(32)
        })
        setContentView(root)
        // Sau setContentView: trước đó cửa sổ chưa có DecorView, window.insetsController ném NullPointerException trên ColorOS
        goFullScreen()
    }

    override fun onDestroy() {
        // Màn khoanh đóng (gửi xong, Quay lại): bỏ ảnh trong bộ nhớ và trả lại vùng kích hoạt
        if (CaptureStore.screen === screen) CaptureStore.screen = null
        TriggerZoneService.setHidden(false)
        super.onDestroy()
    }

    /** Vẽ tràn cả thanh trạng thái, thanh điều hướng và vùng khuyết để ảnh khớp 1:1 với màn hình vừa chụp */
    @Suppress("DEPRECATION")
    private fun goFullScreen() {
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    private fun buildBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        bar.addView(target("Google Lens", ShareTargets.lens(this)))
        bar.addView(target("Gemini", ShareTargets.gemini(this)))
        bar.addView(button("Chia sẻ…") { send(null) })
        return bar
    }

    /** Nút gửi tới một nơi tìm; không gửi được thì nút mờ, bấm vào chỉ báo lý do (CTS-UC01/BR-3) */
    private fun target(label: String, route: Route): View = when (route) {
        is Route.Share -> button(label) { send(route) }
        is Route.Paste -> button(label) { copyAndOpen(route.pkg, label) }
        is Route.Unavailable -> button(label) {
            Toast.makeText(this, "${route.reason}. Dùng Chia sẻ… thay.", Toast.LENGTH_LONG).show()
        }.apply { alpha = 0.4f }
    }

    /** App không nhận ảnh chia sẻ: chép ảnh rồi mở app để dán (CTS-UC01/BR-3) */
    private fun copyAndOpen(pkg: String, label: String) {
        val bitmap = screen ?: return
        try {
            val uri = ShareTargets.write(this, bitmap, circle?.selection)
            if (ShareTargets.copyAndOpen(this, uri, pkg)) {
                Toast.makeText(this, "Đã chép ảnh: giữ ô nhập trong $label rồi chọn Dán", Toast.LENGTH_LONG).show()
                finish()
            } else {
                Toast.makeText(this, "Không mở được $label. Dùng Chia sẻ… thay.", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Không gửi được ảnh (${e.javaClass.simpleName})", Toast.LENGTH_LONG).show()
        }
    }

    private fun onCircled(box: CropBox?, drew: Boolean) {
        hint?.text = when {
            box != null -> "Chọn nơi tìm bên dưới"
            drew -> "Khoanh rộng hơn"
            else -> "Khoanh quanh thứ cần tìm"
        }
    }

    /** Chưa khoanh thì gửi cả màn hình (CTS-UC01/BR-3) */
    private fun send(route: Route.Share?) {
        val bitmap = screen ?: return
        try {
            val uri = ShareTargets.write(this, bitmap, circle?.selection)
            startActivity(ShareTargets.intent(uri, route))
            finish()
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Không mở được app tìm kiếm. Dùng Chia sẻ… thay.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Không gửi được ảnh (${e.javaClass.simpleName})", Toast.LENGTH_LONG).show()
        }
    }

    private fun button(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(14), 0, dp(14), 0)
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(0xCC202124.toInt())
        }
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(4)
            marginEnd = dp(4)
        }
    }

    private fun pill(label: String) = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(0xCC202124.toInt())
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}

/**
 * Ảnh màn hình và nét khoanh. Nhấc tay thì tính khung bao (toạ độ ảnh) bằng [CropMath] và làm tối phần ngoài
 * khung; [onCircled] nhận khung (null khi nét quá nhỏ) và cờ có vẽ hay không.
 */
@SuppressLint("ViewConstructor")
private class CircleView(
    context: Context,
    private val image: Bitmap,
    private val onCircled: (CropBox?, Boolean) -> Unit,
) : View(context) {

    var selection: CropBox? = null
        private set

    private var fit = Fit(1f, 0f, 0f)
    private val path = Path()
    private val points = ArrayList<Pair<Float, Float>>()
    private val density = resources.displayMetrics.density

    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 12 * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0x6600BFA5
    }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4 * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    private val dim = Paint().apply { color = 0x99000000.toInt() }

    /** Hệ thống huỷ lần chạm giữa chừng: bỏ nét đang vẽ */
    private fun reset() {
        path.reset()
        points.clear()
        selection = null
        invalidate()
        onCircled(null, false)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        fit = CropMath.fit(image.width, image.height, w.toFloat(), h.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(fit.dx, fit.dy)
        canvas.scale(fit.scale, fit.scale)
        canvas.drawBitmap(image, 0f, 0f, null)
        selection?.let { b ->
            val w = image.width.toFloat()
            val h = image.height.toFloat()
            // Làm tối bốn phía ngoài vùng đã khoanh
            canvas.drawRect(0f, 0f, w, b.top.toFloat(), dim)
            canvas.drawRect(0f, b.bottom.toFloat(), w, h, dim)
            canvas.drawRect(0f, b.top.toFloat(), b.left.toFloat(), b.bottom.toFloat(), dim)
            canvas.drawRect(b.right.toFloat(), b.top.toFloat(), w, b.bottom.toFloat(), dim)
        }
        canvas.restore()
        canvas.drawPath(path, glow)
        canvas.drawPath(path, stroke)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                path.reset()
                points.clear()
                selection = null
                path.moveTo(e.x, e.y)
                add(e.x, e.y)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.historySize) {
                    path.lineTo(e.getHistoricalX(i), e.getHistoricalY(i))
                    add(e.getHistoricalX(i), e.getHistoricalY(i))
                }
                path.lineTo(e.x, e.y)
                add(e.x, e.y)
            }
            MotionEvent.ACTION_UP -> {
                selection = CropMath.bounds(points, image.width, image.height)
                onCircled(selection, true)
            }
            MotionEvent.ACTION_CANCEL -> reset()
        }
        invalidate()
        return true
    }

    private fun add(x: Float, y: Float) {
        points.add(fit.toImage(x, y))
    }
}
