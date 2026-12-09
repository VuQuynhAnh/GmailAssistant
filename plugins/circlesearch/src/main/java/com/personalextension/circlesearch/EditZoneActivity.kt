package com.personalextension.circlesearch

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Màn đặt vùng kích hoạt (CTS-UC02/BR-2): vùng hiện đè lên màn hình thật (màn trong suốt, tràn cả thanh trạng thái và
 * vùng khuyết, nên toạ độ trên màn này là toạ độ màn hình). Kéo vùng để dời, kéo nút tròn ở góc để đổi cỡ, chọn hình,
 * đặt nhanh quanh camera, rồi Lưu. Vùng thật được ẩn trong lúc chỉnh để không che màn này.
 */
class EditZoneActivity : Activity() {

    private lateinit var config: ZoneConfig
    private lateinit var editor: ZoneEditorView
    private lateinit var warn: TextView
    private lateinit var coords: TextView
    private val shapeButtons = mutableMapOf<ZoneShape, TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        config = CircleSettings(this).zone
        TriggerZoneService.setHidden(true, autoShowLater = false)

        val root = FrameLayout(this).apply { setBackgroundColor(0x66000000) }
        editor = ZoneEditorView(this, config.shape) { onEdited() }
        root.addView(editor, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        top.addView(pill("Kéo vùng để dời, kéo nút tròn ở góc để đổi cỡ"))
        coords = pill("")
        top.addView(coords, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        warn = pill("").apply {
            setTextColor(0xFFFFD54F.toInt())
            visibility = View.GONE
        }
        top.addView(warn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        root.addView(top, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })

        val shapes = row()
        for (shape in ZoneShape.values()) {
            val b = button(shape.label) { setShape(shape) }
            shapeButtons[shape] = b
            shapes.addView(b)
        }
        val actions = row()
        actions.addView(button("Xoay") { editor.rotate() })
        actions.addView(button("Quanh camera") { aroundCamera() })
        actions.addView(button("Huỷ") { finish() })
        actions.addView(button("Lưu") { save() })
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(shapes)
            addView(actions, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            })
        }
        root.addView(bottom, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM
            bottomMargin = dp(40)
        })
        setContentView(root)
        // Sau setContentView: trước đó cửa sổ chưa có DecorView, window.insetsController ném NullPointerException trên ColorOS
        goFullScreen()
        markShape()
        // Đợi màn đo xong mới biết vị trí của nó trên màn hình
        editor.post { editor.setScreenRect(screenRect(ZoneGeometry.place(config, screenW(), screenH(), density()))) }
    }

    override fun onDestroy() {
        TriggerZoneService.setHidden(false)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun goFullScreen() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            if (Build.VERSION.SDK_INT >= 28) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    private fun screenW() = ScreenInfo.realSize(this)?.first ?: resources.displayMetrics.widthPixels
    private fun screenH() = ScreenInfo.realSize(this)?.second ?: resources.displayMetrics.heightPixels
    private fun density() = resources.displayMetrics.density

    /** Vị trí của màn chỉnh trên màn hình: thường là (0,0) vì màn tràn hết; trừ đi cho chắc khi hệ thống chừa chỗ */
    private fun origin(): Pair<Int, Int> {
        val loc = IntArray(2)
        editor.getLocationOnScreen(loc)
        return loc[0] to loc[1]
    }

    /** Toạ độ màn hình → toạ độ trong màn chỉnh */
    private fun screenRect(r: ZoneRect): RectF {
        val (ox, oy) = origin()
        return RectF((r.x - ox).toFloat(), (r.y - oy).toFloat(), (r.x - ox + r.width).toFloat(), (r.y - oy + r.height).toFloat())
    }

    /** Khung đang chỉnh (toạ độ màn chỉnh) → toạ độ màn hình */
    private fun currentRect(): ZoneRect {
        val (ox, oy) = origin()
        val r = editor.rect
        return ZoneRect(r.left.roundToInt() + ox, r.top.roundToInt() + oy, r.width().roundToInt(), r.height().roundToInt())
    }

    private fun setShape(shape: ZoneShape) {
        config = config.copy(shape = shape)
        editor.setShape(shape)
        markShape()
    }

    private fun markShape() {
        for ((shape, b) in shapeButtons) b.alpha = if (shape == config.shape) 1f else 0.55f
    }

    /** Mẫu "Quanh camera": tròn ôm lỗ camera (vùng khuyết gần mép trên nhất); máy không có vùng khuyết thì giữa mép trên */
    private fun aroundCamera() {
        val cutout = if (Build.VERSION.SDK_INT >= 28) {
            window.decorView.rootWindowInsets?.displayCutout?.boundingRects?.minByOrNull { it.top }
        } else {
            null
        }
        val (ox, oy) = origin()
        val hole = cutout?.let { ZoneRect(it.left + ox, it.top + oy, it.width(), it.height()) }
        config = ZoneGeometry.aroundCamera(hole, screenW(), screenH(), density(), config)
        editor.setShape(config.shape)
        editor.setScreenRect(screenRect(ZoneGeometry.place(config, screenW(), screenH(), density())))
        markShape()
        if (hole == null) Toast.makeText(this, "Không thấy lỗ camera trên màn hình: đặt giữa mép trên", Toast.LENGTH_SHORT).show()
    }

    /**
     * Vùng nổi của app nằm dưới thanh trạng thái: chồng lên đó thì chạm có thể đi vào thanh trạng thái thay vì vùng
     * (trừ lúc app đang mở toàn màn hình). Nhắc để người dùng thử trên máy.
     */
    private fun onEdited() {
        val r = currentRect()
        val d = density()
        // Toạ độ dp tính từ góc trên trái màn hình, cùng số với ô nhập vị trí ở màn Khoanh tìm
        coords.text = "Cách trái ${(r.x / d).roundToInt()} · phải ${((screenW() - r.x - r.width) / d).roundToInt()} · " +
            "trên ${(r.y / d).roundToInt()} dp\nRộng ${(r.width / d).roundToInt()} × cao ${(r.height / d).roundToInt()} dp"
        val statusBar = statusBarHeight()
        val overlaps = statusBar > 0 && r.y < statusBar
        warn.text = "Vùng chồng lên thanh trạng thái: có thể không nhận chạm. Thử giữ; không được thì dời xuống dưới."
        warn.visibility = if (overlaps) View.VISIBLE else View.GONE
    }

    private fun statusBarHeight(): Int {
        if (Build.VERSION.SDK_INT >= 30) {
            window.decorView.rootWindowInsets?.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars())?.let { return it.top }
        }
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 0
    }

    private fun save() {
        val saved = ZoneGeometry.fromRect(currentRect(), screenW(), screenH(), density(), config)
        CircleSettings(this).zone = saved
        TriggerZoneService.refresh()
        Toast.makeText(this, "Đã lưu vùng kích hoạt", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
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
            setColor(0xE6202124.toInt())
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
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(0xE6202124.toInt())
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}

/**
 * Vùng đang chỉnh: kéo trong vùng để dời, kéo nút tròn ở góc dưới phải để đổi cỡ (hình tròn giữ vuông). Vùng luôn
 * nằm trong màn và trong khoảng cỡ cho phép; mỗi lần đổi gọi [onChange].
 */
@SuppressLint("ViewConstructor")
private class ZoneEditorView(context: Context, private var shape: ZoneShape, private val onChange: () -> Unit) : View(context) {

    val rect = RectF()
    private val density = resources.displayMetrics.density
    private val handle = 14 * density
    private val minPx = ZoneConfig.MIN_SIZE_DP * density
    private val maxW = ZoneConfig.MAX_WIDTH_DP * density
    private val maxH = ZoneConfig.MAX_HEIGHT_DP * density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x9900BFA5.toInt() }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        color = Color.WHITE
    }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    private var mode = 0 // 0: không, 1: dời, 2: đổi cỡ
    private var lastX = 0f
    private var lastY = 0f

    fun setScreenRect(r: RectF) {
        rect.set(r)
        keepInside()
        invalidate()
        onChange()
    }

    /** Xoay ngang ↔ dọc quanh tâm (đổi rộng và cao); hình tròn không đổi */
    fun rotate() {
        if (shape == ZoneShape.CIRCLE) return
        val w = rect.height().coerceIn(minPx, maxW)
        val h = rect.width().coerceIn(minPx, maxH)
        val cx = rect.centerX()
        val cy = rect.centerY()
        rect.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        keepInside()
        invalidate()
        onChange()
    }

    fun setShape(s: ZoneShape) {
        shape = s
        if (s == ZoneShape.CIRCLE) {
            val side = minOf(rect.width(), rect.height())
            rect.set(rect.centerX() - side / 2, rect.centerY() - side / 2, rect.centerX() + side / 2, rect.centerY() + side / 2)
            keepInside()
        }
        invalidate()
        onChange()
    }

    override fun onDraw(canvas: Canvas) {
        when (shape) {
            ZoneShape.CIRCLE, ZoneShape.OVAL -> {
                canvas.drawOval(rect, fill)
                canvas.drawOval(rect, border)
            }
            ZoneShape.PILL -> {
                val r = minOf(rect.width(), rect.height()) / 2
                canvas.drawRoundRect(rect, r, r, fill)
                canvas.drawRoundRect(rect, r, r, border)
            }
            ZoneShape.ROUNDED -> {
                canvas.drawRoundRect(rect, 8 * density, 8 * density, fill)
                canvas.drawRoundRect(rect, 8 * density, 8 * density, border)
            }
        }
        canvas.drawCircle(rect.right, rect.bottom, handle, knob)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                mode = when {
                    hypot(e.x - rect.right, e.y - rect.bottom) <= handle * 2 -> 2
                    rect.contains(e.x, e.y) -> 1
                    else -> 0
                }
                lastX = e.x
                lastY = e.y
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - lastX
                val dy = e.y - lastY
                lastX = e.x
                lastY = e.y
                when (mode) {
                    1 -> rect.offset(dx, dy)
                    2 -> resizeTo(e.x, e.y)
                }
                if (mode != 0) {
                    keepInside()
                    invalidate()
                    onChange()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> mode = 0
        }
        return true
    }

    private fun resizeTo(x: Float, y: Float) {
        var w = (x - rect.left).coerceIn(minPx, maxW)
        var h = (y - rect.top).coerceIn(minPx, maxH)
        if (shape == ZoneShape.CIRCLE) {
            w = maxOf(w, h).coerceAtMost(maxW)
            h = w
        }
        rect.right = rect.left + w
        rect.bottom = rect.top + h
    }

    /** Không cho vùng ra ngoài màn (vẫn cho sát mép) */
    private fun keepInside() {
        if (width == 0 || height == 0) return
        val w = rect.width().coerceAtMost(width.toFloat())
        val h = rect.height().coerceAtMost(height.toFloat())
        val left = rect.left.coerceIn(0f, width - w)
        val top = rect.top.coerceIn(0f, height - h)
        rect.set(left, top, left + w, top + h)
    }
}
