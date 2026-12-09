package com.personalextension.lunarcalendar

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import kotlin.math.abs

/**
 * App lịch âm thuần Android (user chốt 2026-12-09: bỏ webview), mọi thứ tính trên máy, không cần
 * mạng (trừ kiểm tra bản cập nhật). 3 tab Lịch / Tiện ích / Cài đặt (CAL-UC01/BR-10). Mở app luôn vào
 * tab Lịch ở hôm nay; chạm một ô ngày trên widget thì mở đúng ngày đó (CAL-UC01/BR-7).
 */
class MainActivity : Activity() {
    private lateinit var c: AppColors
    private lateinit var content: FrameLayout
    private val tabViews = ArrayList<TextView>()

    private var tab = TAB_CALENDAR
    private var selectedJd = 0
    private var viewYear = 0
    private var viewMonth = 0

    // Tab Tiện ích: giữ chữ đang gõ khi đảo chiều hay xoay màn hình
    private var toLunar = true
    private var convSolarJd = 0
    private var lunarDay = ""
    private var lunarMonth = ""
    private var lunarYear = ""
    private var lunarLeap = false
    private var convResult: ConvertResult? = null

    // Tab Lịch: các view cập nhật lại khi đổi tháng, đổi ngày
    private lateinit var titleView: TextView
    private lateinit var backToToday: TextView
    private val cellViews = ArrayList<LinearLayout>()
    private val cellDay = ArrayList<TextView>()
    private val cellLunar = ArrayList<TextView>()
    private val cellJd = IntArray(MonthGrid.CELLS)
    private lateinit var detailTitle: TextView
    private lateinit var detailLunar: TextView
    private lateinit var detailHolidays: TextView
    private lateinit var detailCanChi: TextView
    private lateinit var detailTiet: TextView

    /** Lần quay lại này mở từ ô ngày trên widget: đã chuyển tới ngày đó, đừng về hôm nay */
    private var openedFromWidget = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Áp sáng/tối đã chọn trước khi vẽ để không nháy màu (CAL-UC02/BR-3); hộp thoại, lịch chọn
        // ngày của Android cũng theo
        val dark = AppTheme.isDark(this)
        setTheme(if (dark) android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar)
        super.onCreate(savedInstanceState)
        c = if (dark) AppColors.DARK else AppColors.LIGHT
        // Vẽ lại widget để ăn theo ngày hôm nay và chế độ sáng/tối hiện tại của máy (khi chọn "Theo hệ thống")
        MonthWidgetProvider.scheduleMidnight(this)
        MonthWidgetProvider.renderAll(this)
        DayWidgetProvider.renderAll(this)

        val todayJd = MonthGrid.todayJd()
        if (savedInstanceState != null) {
            tab = savedInstanceState.getInt(STATE_TAB, TAB_CALENDAR)
            selectedJd = savedInstanceState.getInt(STATE_SELECTED, todayJd)
            viewYear = savedInstanceState.getInt(STATE_YEAR)
            viewMonth = savedInstanceState.getInt(STATE_MONTH)
            toLunar = savedInstanceState.getBoolean(STATE_TO_LUNAR, true)
            convSolarJd = savedInstanceState.getInt(STATE_CONV_SOLAR, todayJd)
            lunarDay = savedInstanceState.getString(STATE_LUNAR_DAY) ?: ""
            lunarMonth = savedInstanceState.getString(STATE_LUNAR_MONTH) ?: ""
            lunarYear = savedInstanceState.getString(STATE_LUNAR_YEAR) ?: ""
            lunarLeap = savedInstanceState.getBoolean(STATE_LUNAR_LEAP)
        } else {
            select(dayFromIntent(intent) ?: todayJd)
            convSolarJd = todayJd
            lunarYear = LunarCalendar.jdToDate(todayJd).year.toString()
        }

        setContentView(buildRoot())
        styleSystemBars(dark)
        showTab(tab)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_TAB, tab)
        outState.putInt(STATE_SELECTED, selectedJd)
        outState.putInt(STATE_YEAR, viewYear)
        outState.putInt(STATE_MONTH, viewMonth)
        outState.putBoolean(STATE_TO_LUNAR, toLunar)
        outState.putInt(STATE_CONV_SOLAR, convSolarJd)
        outState.putString(STATE_LUNAR_DAY, lunarDay)
        outState.putString(STATE_LUNAR_MONTH, lunarMonth)
        outState.putString(STATE_LUNAR_YEAR, lunarYear)
        outState.putBoolean(STATE_LUNAR_LEAP, lunarLeap)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Đang mở app mà chạm thêm một ngày trên widget: chuyển tới ngày đó
        val jd = dayFromIntent(intent) ?: return
        openedFromWidget = true
        goTo(jd)
    }

    /**
     * Quay lại lịch đang chạy nền (bấm ô ngày, mở từ Personal Extension): luôn về tab Lịch ở hôm nay (user chốt 2026-11-18), kể cả
     * khi đã qua ngày mới. Android gọi onNewIntent trước onRestart, nên mở từ widget thì giữ ngày vừa chọn.
     */
    override fun onRestart() {
        super.onRestart()
        if (openedFromWidget) {
            openedFromWidget = false
            return
        }
        goTo(MonthGrid.todayJd())
    }

    /** Nút back: đang ở tab khác thì về tab Lịch trước, rồi mới thoát app */
    @Deprecated("Vẫn chạy khi chưa bật cử chỉ back dự đoán")
    override fun onBackPressed() {
        if (tab != TAB_CALENDAR) showTab(TAB_CALENDAR) else super.onBackPressed()
    }

    // ---------------------------------------------------------------------------------------------
    // Khung chung

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun rounded(fill: Int, radiusDp: Int, stroke: Int? = null, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radiusDp).toFloat()
            if (stroke != null) setStroke(dp(strokeDp), stroke)
        }

    private fun text(value: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
        text = value
        textSize = sizeSp
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    /** Thẻ nền surface có viền */
    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(c.surface, 16, c.line)
        setPadding(dp(16), dp(16), dp(16), dp(16))
    }

    /** Nút chữ cao ≥ 48dp (R-UI-03) */
    private fun button(label: String, filled: Boolean, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 15f
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(16), 0, dp(16), 0)
        if (filled) {
            setTextColor(c.bg)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(c.gold, 12)
        } else {
            setTextColor(c.gold)
            background = rounded(c.surface, 12, c.gold)
        }
        setOnClickListener { onClick() }
    }

    private fun vertical(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun matchWrap() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun topMargin(v: Int) = matchWrap().apply { topMargin = dp(v) }

    private fun buildRoot(): View {
        val header = text("Lịch âm", 18f, c.gold, bold = true).apply {
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            setPadding(dp(16), 0, dp(16), 0)
        }
        content = FrameLayout(this)
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(c.surface)
        }
        tabViews.clear()
        for ((index, label) in TAB_LABELS.withIndex()) {
            val t = text(label, 14f, c.muted).apply {
                gravity = Gravity.CENTER
                minHeight = dp(56)
                setOnClickListener { showTab(index) }
            }
            tabViews.add(t)
            nav.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        return vertical().apply {
            // Android 15 vẽ tràn dưới thanh trạng thái: chừa chỗ cho thanh hệ thống, nền cùng màu app
            fitsSystemWindows = true
            setBackgroundColor(c.bg)
            addView(header, matchWrap())
            addView(View(this@MainActivity).apply { setBackgroundColor(c.line) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
            addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(View(this@MainActivity).apply { setBackgroundColor(c.line) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
            addView(nav, matchWrap())
        }
    }

    /** Thanh trạng thái và thanh điều hướng cùng màu nền app; giao diện sáng thì biểu tượng tối */
    @Suppress("DEPRECATION")
    private fun styleSystemBars(dark: Boolean) {
        window.statusBarColor = c.bg
        window.navigationBarColor = c.bg
        if (dark) return
        if (Build.VERSION.SDK_INT >= 30) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(light, light)
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
    }

    private fun showTab(index: Int) {
        tab = index
        content.removeAllViews()
        val screen = when (index) {
            TAB_UTILITIES -> converterScreen()
            TAB_SETTINGS -> settingsScreen()
            else -> calendarScreen()
        }
        content.addView(screen, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        tabViews.forEachIndexed { i, t ->
            t.setTextColor(if (i == index) c.gold else c.muted)
            t.typeface = if (i == index) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun scroll(child: View): ScrollView = ScrollView(this).apply {
        isFillViewport = true
        addView(child, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    // ---------------------------------------------------------------------------------------------
    // Tab Lịch (CAL-UC01/BR-2, BR-4, BR-11, BR-12)

    /** Chọn một ngày và xem tháng chứa ngày đó */
    private fun select(jd: Int) {
        selectedJd = jd
        val s = LunarCalendar.jdToDate(jd)
        viewYear = s.year
        viewMonth = s.month
    }

    /** Mở tab Lịch ở một ngày (từ widget, "Xem trên lịch", "Hôm nay", quay lại app) */
    private fun goTo(jd: Int) {
        select(jd)
        if (tab == TAB_CALENDAR && ::titleView.isInitialized && titleView.isAttachedToWindow) refreshCalendar() else showTab(TAB_CALENDAR)
    }

    private fun shiftMonth(offset: Int) {
        val (y, m) = MonthGrid.shift(viewYear, viewMonth, offset)
        // Lịch âm chỉ đúng trong 1900–2100
        if (y < 1900 || y > 2100) return
        viewYear = y
        viewMonth = m
        refreshCalendar()
    }

    private fun calendarScreen(): View {
        val col = vertical().apply { setPadding(dp(16), dp(12), dp(16), dp(16)) }

        val navRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val prev = text("‹", 26f, c.gold).apply {
            gravity = Gravity.CENTER
            contentDescription = "Tháng trước"
            setOnClickListener { shiftMonth(-1) }
        }
        val next = text("›", 26f, c.gold).apply {
            gravity = Gravity.CENTER
            contentDescription = "Tháng sau"
            setOnClickListener { shiftMonth(1) }
        }
        titleView = text("", 18f, c.ink, bold = true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setOnClickListener { showMonthPicker() }
        }
        navRow.addView(prev, LinearLayout.LayoutParams(dp(48), dp(48)))
        navRow.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        navRow.addView(next, LinearLayout.LayoutParams(dp(48), dp(48)))
        col.addView(navRow, matchWrap())

        backToToday = text("Về hôm nay", 14f, c.gold).apply {
            gravity = Gravity.CENTER
            minHeight = dp(44)
            setPadding(dp(20), 0, dp(20), 0)
            background = rounded(c.bg, 22, c.line)
            setOnClickListener { goTo(MonthGrid.todayJd()) }
        }
        col.addView(backToToday, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(8)
        })

        val grid = SwipeLayout(this) { shiftMonth(it) }.apply { orientation = LinearLayout.VERTICAL }
        val weekRow = LinearLayout(this)
        MonthGrid.WEEKDAY_SHORT.forEachIndexed { i, w ->
            val color = when (i) {
                6 -> c.bad
                5 -> c.sat
                else -> c.muted
            }
            weekRow.addView(text(w, 12f, color, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(4))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        grid.addView(weekRow, matchWrap())
        cellViews.clear()
        cellDay.clear()
        cellLunar.clear()
        for (row in 0 until MonthGrid.CELLS / 7) {
            val rowView = LinearLayout(this)
            for (colIndex in 0 until 7) {
                val i = row * 7 + colIndex
                val day = text("", 16f, c.ink, bold = true).apply { gravity = Gravity.CENTER }
                val lunar = text("", 11f, c.muted).apply { gravity = Gravity.CENTER }
                val cell = vertical().apply {
                    gravity = Gravity.CENTER
                    minimumHeight = dp(50)
                    addView(day, matchWrap())
                    addView(lunar, matchWrap())
                    setOnClickListener {
                        selectedJd = cellJd[i]
                        refreshCalendar()
                    }
                }
                cellViews.add(cell)
                cellDay.add(day)
                cellLunar.add(lunar)
                rowView.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                })
            }
            grid.addView(rowView, matchWrap())
        }
        col.addView(grid, matchWrap())

        val detail = card()
        detailTitle = text("", 17f, c.ink, bold = true)
        detailLunar = text("", 15f, c.gold)
        detailHolidays = text("", 15f, c.bad, bold = true)
        detailCanChi = text("", 14f, c.ink)
        detailTiet = text("", 14f, c.ink)
        detail.addView(detailTitle)
        detail.addView(detailLunar, topMargin(4))
        detail.addView(detailHolidays, topMargin(4))
        detail.addView(detailCanChi, topMargin(12))
        detail.addView(detailTiet, topMargin(4))
        col.addView(detail, topMargin(16))

        refreshCalendar()
        return scroll(col)
    }

    /** Vẽ lại tiêu đề, 42 ô, nút "Về hôm nay" và chi tiết ngày đang chọn theo trạng thái hiện tại */
    private fun refreshCalendar() {
        val todayJd = MonthGrid.todayJd()
        val today = LunarCalendar.jdToDate(todayJd)
        titleView.text = "Tháng $viewMonth · $viewYear ▾"
        titleView.contentDescription = "Chọn tháng, năm (đang xem tháng $viewMonth năm $viewYear)"
        backToToday.visibility =
            if (selectedJd != todayJd || viewYear != today.year || viewMonth != today.month) View.VISIBLE else View.GONE

        val cells = MonthGrid.build(viewYear, viewMonth)
        for (i in cells.indices) {
            val cell = cells[i]
            cellJd[i] = cell.jd
            val isToday = cell.jd == todayJd
            val hasHoliday = cell.holidays.isNotEmpty()
            // Hôm nay nổi nhất (nền vàng đặc); ngày nghỉ lễ nền đỏ nhạt; ngày đang chọn có viền
            val fill = when {
                isToday -> c.gold
                cell.isOff -> (c.bad and 0x00FFFFFF) or (0x26 shl 24)
                else -> 0x00000000
            }
            cellViews[i].background = rounded(fill, 10, if (cell.jd == selectedJd) c.ink else null, 2)
            cellViews[i].alpha = if (cell.inMonth) 1f else 0.35f
            cellDay[i].text = cell.solar.day.toString()
            cellDay[i].setTextColor(
                when {
                    isToday -> c.bg
                    cell.isOff || cell.isSunday -> c.bad
                    hasHoliday -> c.gold
                    cell.isSaturday -> c.sat
                    else -> c.ink
                },
            )
            // Mùng 1 và rằm: ngày âm đỏ đậm để thấy ngay ngày cúng
            val lunarFirst = cell.lunar.day == 1 || cell.lunar.day == 15
            cellLunar[i].text = MonthGrid.lunarLabel(cell.lunar)
            cellLunar[i].setTextColor(if (isToday) c.bg else if (lunarFirst) c.bad else c.muted)
            cellLunar[i].typeface = if (lunarFirst || isToday) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            val holidayName = if (hasHoliday) ", " + cell.holidays.joinToString(", ") { it.name } else ""
            cellViews[i].contentDescription = "${DayText.longDate(cell.jd)}, âm ${MonthGrid.lunarLabel(cell.lunar)}$holidayName"
        }

        val d = DayText.detail(selectedJd)
        detailTitle.text = d.title
        detailLunar.text = d.lunar
        detailHolidays.text = d.holidays ?: ""
        detailHolidays.visibility = if (d.holidays == null) View.GONE else View.VISIBLE
        detailCanChi.text = "Can chi: ${d.canChi}"
        detailTiet.text = "Tiết khí: ${d.tietKhi}"
    }

    /** Chọn nhanh tháng/năm (CAL-UC01/BR-12): năm 1900–2100 dạng bánh xe, 12 ô tháng, nút "Hôm nay" */
    private fun showMonthPicker() {
        var year = viewYear
        var dialog: AlertDialog? = null
        val box = vertical().apply { setPadding(dp(20), dp(8), dp(20), dp(8)) }
        val picker = NumberPicker(this).apply {
            minValue = 1900
            maxValue = 2100
            value = viewYear
            wrapSelectorWheel = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }
        box.addView(picker, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        val monthButtons = ArrayList<TextView>()
        fun paintMonths() {
            monthButtons.forEachIndexed { i, b ->
                val current = i + 1 == viewMonth && year == viewYear
                b.setTextColor(if (current) c.bg else c.ink)
                b.background = rounded(if (current) c.gold else c.surface2, 12)
            }
        }
        picker.setOnValueChangedListener { _, _, v ->
            year = v
            paintMonths()
        }
        for (row in 0 until 3) {
            val rowView = LinearLayout(this)
            for (colIndex in 0 until 4) {
                val month = row * 4 + colIndex + 1
                val b = text("Th $month", 14f, c.ink).apply {
                    gravity = Gravity.CENTER
                    minHeight = dp(48)
                    setOnClickListener {
                        viewYear = year
                        viewMonth = month
                        dialog?.dismiss()
                        refreshCalendar()
                    }
                }
                monthButtons.add(b)
                rowView.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                })
            }
            box.addView(rowView, matchWrap())
        }
        paintMonths()
        val created = AlertDialog.Builder(this)
            .setTitle("Chọn tháng, năm")
            .setView(box)
            .setNeutralButton("Hôm nay") { _, _ -> goTo(MonthGrid.todayJd()) }
            .setNegativeButton("Đóng", null)
            .create()
        dialog = created
        created.show()
    }

    // ---------------------------------------------------------------------------------------------
    // Tab Tiện ích: đổi ngày âm ↔ dương (CAL-UC01/BR-5)

    private fun converterScreen(): View {
        val col = vertical().apply { setPadding(dp(16), dp(12), dp(16), dp(16)) }
        col.addView(text("Tiện ích", 18f, c.ink, bold = true), matchWrap())
        val box = card()

        val from = if (toLunar) "Dương" else "Âm"
        val to = if (toLunar) "Âm" else "Dương"
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(text("Đổi ngày", 16f, c.ink, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(text(from, 14f, c.ink, bold = true).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.WRAP_CONTENT))
        // Nút mũi tên hai chiều: đảo chiều đổi
        head.addView(text("⇄", 20f, c.gold).apply {
            gravity = Gravity.CENTER
            contentDescription = "Đảo chiều, đang đổi $from sang $to"
            background = rounded(c.surface, 24, c.gold)
            setOnClickListener {
                toLunar = !toLunar
                convResult = null
                showTab(TAB_UTILITIES)
            }
        }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { setMargins(dp(8), 0, dp(8), 0) })
        head.addView(text(to, 14f, c.ink, bold = true), LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(head, matchWrap())

        val inputRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        if (toLunar) {
            // Chọn ngày dương bằng lịch của Android, giới hạn 31/01/1900 – 31/12/2100
            val solar = LunarCalendar.jdToDate(convSolarJd)
            inputRow.addView(text(MonthGrid.solarText(solar), 16f, c.ink).apply {
                gravity = Gravity.CENTER_VERTICAL
                minHeight = dp(48)
                setPadding(dp(12), 0, dp(12), 0)
                background = rounded(c.surface, 12, c.line)
                contentDescription = "Ngày dương"
                setOnClickListener { pickSolarDate() }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        } else {
            inputRow.addView(numberInput("Ngày", lunarDay) { lunarDay = it }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            inputRow.addView(numberInput("Tháng", lunarMonth) { lunarMonth = it }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            inputRow.addView(numberInput("Năm", lunarYear) { lunarYear = it }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f))
        }
        inputRow.addView(button("Đổi", filled = true) { convert() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            leftMargin = dp(8)
        })
        box.addView(inputRow, topMargin(12))

        if (!toLunar) {
            box.addView(CheckBox(this).apply {
                text = "Tháng nhuận"
                textSize = 14f
                setTextColor(c.ink)
                buttonTintList = ColorStateList.valueOf(c.gold)
                minHeight = dp(48)
                isChecked = lunarLeap
                setOnCheckedChangeListener { _, checked -> lunarLeap = checked }
            }, topMargin(4))
        }

        val result = convResult
        if (result != null) {
            val resultRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            resultRow.addView(text(result.text, 15f, c.ink), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val date = result.date
            if (date != null) {
                resultRow.addView(text("Xem trên lịch", 14f, c.gold, bold = true).apply {
                    gravity = Gravity.CENTER
                    minHeight = dp(48)
                    setPadding(dp(8), 0, 0, 0)
                    paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
                    setOnClickListener { goTo(LunarCalendar.jdFromDate(date.day, date.month, date.year)) }
                })
            }
            box.addView(resultRow, topMargin(12))
        }

        col.addView(box, topMargin(12))
        return scroll(col)
    }

    private fun numberInput(hint: String, value: String, onChange: (String) -> Unit): EditText = EditText(this).apply {
        this.hint = hint
        setText(value)
        inputType = InputType.TYPE_CLASS_NUMBER
        textSize = 16f
        minHeight = dp(48)
        gravity = Gravity.CENTER
        setTextColor(c.ink)
        setHintTextColor(c.muted)
        contentDescription = "$hint âm"
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = onChange(s?.toString() ?: "")
        })
    }

    private fun pickSolarDate() {
        val s = LunarCalendar.jdToDate(convSolarJd)
        val dialog = DatePickerDialog(this, { _, y, m, d ->
            convSolarJd = LunarCalendar.jdFromDate(d, m + 1, y)
            convResult = null
            showTab(TAB_UTILITIES)
        }, s.year, s.month - 1, s.day)
        dialog.datePicker.minDate = millisOf(DateConvert.MIN)
        dialog.datePicker.maxDate = millisOf(DateConvert.MAX)
        dialog.show()
    }

    private fun millisOf(s: SolarDate): Long = Calendar.getInstance().apply {
        clear()
        set(s.year, s.month - 1, s.day)
    }.timeInMillis

    private fun convert() {
        convResult = if (toLunar) {
            DateConvert.toLunar(LunarCalendar.jdToDate(convSolarJd))
        } else {
            DateConvert.toSolar(lunarDay, lunarMonth, lunarYear, lunarLeap)
        }
        showTab(TAB_UTILITIES)
    }

    // ---------------------------------------------------------------------------------------------
    // Tab Cài đặt (CAL-UC02)

    private fun settingsScreen(): View {
        val col = vertical().apply { setPadding(dp(16), dp(12), dp(16), dp(16)) }
        col.addView(text("Cài đặt", 18f, c.ink, bold = true), matchWrap())

        val look = card()
        look.addView(text("Giao diện", 16f, c.ink, bold = true))
        look.addView(text("Áp cho cả widget lịch trên màn hình chính.", 12f, c.muted), topMargin(2))
        val current = AppTheme.mode(this)
        for ((mode, label, hint) in THEME_OPTIONS) {
            val selected = mode == current
            val option = vertical().apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(48)
                setPadding(dp(16), dp(8), dp(16), dp(8))
                background = rounded(if (selected) (c.gold and 0x00FFFFFF) or (0x26 shl 24) else c.surface, 12, if (selected) c.gold else c.line)
                addView(text(label, 15f, if (selected) c.gold else c.ink, bold = true))
                if (hint.isNotEmpty()) addView(text(hint, 12f, c.muted))
                setOnClickListener {
                    // Đổi là áp ngay cho app và widget (CAL-UC02/BR-1, BR-2); dựng lại màn hình với bảng màu mới
                    if (AppTheme.save(this@MainActivity, mode)) {
                        MonthWidgetProvider.renderAll(this@MainActivity)
                        DayWidgetProvider.renderAll(this@MainActivity)
                        recreate()
                    }
                }
            }
            look.addView(option, topMargin(8))
        }
        col.addView(look, topMargin(12))

        val widget = card()
        widget.addView(text("Widget màn hình chính", 16f, c.ink, bold = true))
        widget.addView(text("Lịch tháng 4x4, hoặc ô ngày 1x1 hiện thứ, ngày dương và ngày âm hôm nay. Chạy không cần mạng.", 12f, c.muted), topMargin(2))
        widget.addView(button(getString(R.string.lunar_pin_month), filled = false) { pinWidget(MonthWidgetProvider::class.java) }, topMargin(12))
        widget.addView(button(getString(R.string.lunar_pin_day), filled = false) { pinWidget(DayWidgetProvider::class.java) }, topMargin(8))
        if (DayWidgetProvider.canResizeTile) addTileSize(widget)
        col.addView(widget, topMargin(12))

        return scroll(col)
    }

    /** CAL-UC03/BR-6: thanh chỉnh cỡ ô ngày cho khớp icon trên máy; kéo là thấy ô trên màn hình chính đổi ngay */
    private fun addTileSize(widget: LinearLayout) {
        val current = DayWidgetProvider.tileSizeDp(this)
        val label = text("Cỡ ô ngày: $current dp", 14f, c.ink)
        widget.addView(label, topMargin(16))
        widget.addView(text("Chỉnh cho bằng icon app trên màn hình chính (icon ColorOS đổi theo cài đặt lưới).", 12f, c.muted), topMargin(2))
        val bar = SeekBar(this).apply {
            max = DayText.TILE_MAX_DP - DayText.TILE_MIN_DP
            progress = current - DayText.TILE_MIN_DP
            minimumHeight = dp(48)
            progressTintList = ColorStateList.valueOf(c.gold)
            thumbTintList = ColorStateList.valueOf(c.gold)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, value: Int, fromUser: Boolean) {
                    label.text = "Cỡ ô ngày: ${value + DayText.TILE_MIN_DP} dp"
                    if (fromUser) DayWidgetProvider.saveTileSize(this@MainActivity, value + DayText.TILE_MIN_DP)
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}

                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        widget.addView(bar, topMargin(4))
    }

    private fun pinWidget(provider: Class<*>) {
        val manager = getSystemService(AppWidgetManager::class.java)
        if (manager != null && manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(ComponentName(this, provider), null, null)
        } else {
            Toast.makeText(this, getString(R.string.lunar_pin_manual), Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        // Widget gửi kèm ngày được chạm
        const val EXTRA_YEAR = "year"
        const val EXTRA_MONTH = "month"
        const val EXTRA_DAY = "day"

        private const val TAB_CALENDAR = 0
        private const val TAB_UTILITIES = 1
        private const val TAB_SETTINGS = 2
        private val TAB_LABELS = listOf("Lịch", "Tiện ích", "Cài đặt")

        private val THEME_OPTIONS = listOf(
            Triple("light", "Sáng", ""),
            Triple("dark", "Tối", ""),
            Triple("system", "Theo hệ thống", "Đổi theo chế độ sáng/tối của điện thoại"),
        )

        private const val STATE_TAB = "tab"
        private const val STATE_SELECTED = "selected"
        private const val STATE_YEAR = "year"
        private const val STATE_MONTH = "month"
        private const val STATE_TO_LUNAR = "toLunar"
        private const val STATE_CONV_SOLAR = "convSolar"
        private const val STATE_LUNAR_DAY = "lunarDay"
        private const val STATE_LUNAR_MONTH = "lunarMonth"
        private const val STATE_LUNAR_YEAR = "lunarYear"
        private const val STATE_LUNAR_LEAP = "lunarLeap"

        /** Ngày được chạm trên widget (số ngày Julius); null khi mở app bình thường */
        private fun dayFromIntent(intent: Intent?): Int? {
            if (intent == null || !intent.hasExtra(EXTRA_DAY)) return null
            val y = intent.getIntExtra(EXTRA_YEAR, 0)
            val m = intent.getIntExtra(EXTRA_MONTH, 0)
            val d = intent.getIntExtra(EXTRA_DAY, 0)
            if (y !in 1900..2100 || m !in 1..12 || d !in 1..31) return null
            return LunarCalendar.jdFromDate(d, m, y)
        }
    }
}

/**
 * Lưới lịch nhận vuốt ngang để chuyển tháng (CAL-UC01/BR-11): vuốt sang trái là tháng sau. Chỉ tính
 * khi vuốt ngang rõ ràng (≥ 50dp, ngang nhiều hơn dọc 1,5 lần) để không lẫn với cuộn trang; khi đã
 * nhận ra vuốt ngang thì giữ cử chỉ, không để ô ngày nhận thành chạm hay trang cuộn dọc.
 */
private class SwipeLayout(ctx: Context, private val onSwipe: (Int) -> Unit) : LinearLayout(ctx) {
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private val minSwipe = 50 * ctx.resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var swiping = false

    private fun horizontal(dx: Float, dy: Float) = abs(dx) > abs(dy) * 1.5f

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                swiping = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - downX
                val dy = e.y - downY
                if (!swiping && abs(dx) > slop && horizontal(dx, dy)) {
                    swiping = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
        }
        return swiping
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
            }
            MotionEvent.ACTION_UP -> {
                val dx = e.x - downX
                val dy = e.y - downY
                swiping = false
                if (abs(dx) >= minSwipe && horizontal(dx, dy)) onSwipe(if (dx < 0) 1 else -1)
            }
            MotionEvent.ACTION_CANCEL -> swiping = false
        }
        return true
    }
}
