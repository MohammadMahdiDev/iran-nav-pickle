package ir.mahdi.irannav.offline

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import ir.mahdi.irannav.R
import ir.mahdi.irannav.core.PersianFormat
import ir.mahdi.irannav.core.ProvinceEntry
import ir.mahdi.irannav.core.ProvinceLogic
import ir.mahdi.irannav.core.ProvinceStatus
import ir.mahdi.irannav.core.ProvinceTab
import ir.mahdi.irannav.theme.Themes

/** صفحهٔ «مدیریت نقشه‌های آفلاین ۳۱ استان»: جست‌وجو، زبانه‌ها، فضای مصرفی، دانلود/لغو/به‌روزرسانی/حذف. */
class OfflineMapsActivity : Activity(), ProvinceStore.Listener {

    private val theme by lazy { Themes.byId(getSharedPreferences("irannav_v2", MODE_PRIVATE).getString("theme_id", null)) }
    private fun c(hex: String) = Color.parseColor(hex)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val bold by lazy { resources.getFont(R.font.vazirmatn_bold) }

    private var tab = ProvinceTab.ALL
    private var query = ""
    private lateinit var storage: TextView
    private lateinit var list: LinearLayout
    private lateinit var empty: TextView
    private val tabViews = HashMap<ProvinceTab, TextView>()
    private val rows = LinkedHashMap<String, Row>()

    private class Row(val root: LinearLayout, val name: TextView, val info: TextView, val bar: ProgressBar,
                      val primary: TextView, val secondary: TextView)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProvinceStore.init(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(c(theme.uiSurface))
            fitsSystemWindows = true
            setPadding(dp(14), dp(10), dp(14), 0)
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "مدیریت نقشه‌های آفلاین ۳۱ استان"; textSize = 18f; typeface = bold; setTextColor(c(theme.uiText))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(chip("تازه‌سازی فهرست", false).apply { setOnClickListener { refresh(true) } })
        header.addView(chip("بازگشت", false).apply { setOnClickListener { finish() } },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6) })
        root.addView(header)

        storage = TextView(this).apply { textSize = 12f; setTextColor(c(theme.uiTextDim)); setPadding(0, dp(4), 0, dp(8)) }
        root.addView(storage)

        val search = EditText(this).apply {
            hint = "جست‌وجوی استان (مثلاً اصفهان)"
            textSize = 14f; setSingleLine(); setTextColor(c(theme.uiText)); setHintTextColor(c(theme.uiTextDim))
            background = bg(c(theme.glass), 14f, c(theme.glassBorder)); setPadding(dp(12), dp(8), dp(12), dp(8))
            textDirection = View.TEXT_DIRECTION_RTL
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
                override fun afterTextChanged(s: Editable?) { query = s?.toString() ?: ""; render() }
            })
        }
        root.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)))

        val tabs = LinearLayout(this).apply { setPadding(0, dp(8), 0, dp(6)) }
        for ((t, label) in listOf(ProvinceTab.ALL to "همه", ProvinceTab.INSTALLED to "نصب‌شده", ProvinceTab.DOWNLOADING to "در حال دانلود")) {
            val v = chip(label, t == tab).apply { setOnClickListener { tab = t; render() } }
            tabViews[t] = v
            tabs.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        }
        root.addView(tabs)

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(16)) }
        empty = TextView(this).apply { textSize = 13f; setTextColor(c(theme.uiTextDim)); gravity = Gravity.CENTER; setPadding(0, dp(24), 0, dp(24)) }
        list.addView(empty)
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        refresh(false)
    }

    override fun onStart() { super.onStart(); ProvinceStore.addListener(this); render() }
    override fun onStop() { ProvinceStore.removeListener(this); super.onStop() }
    override fun onProvincesChanged() = render()

    private fun refresh(userAsked: Boolean) {
        ProvinceStore.refreshManifest { err ->
            if (userAsked) Toast.makeText(this, if (err == null) "فهرست به‌روز شد" else "اتصال نشد؛ از فهرست ذخیره‌شده استفاده می‌شود", Toast.LENGTH_SHORT).show()
            render()
        }
    }

    private fun render() {
        if (!::list.isInitialized) return
        val m = ProvinceStore.manifest()
        val inst = ProvinceStore.installed()
        val act = ProvinceStore.activeDownloads()
        storage.text = "فضای مصرفی نقشه‌های استان: ${ProvinceLogic.formatSize(ProvinceStore.storageUsedBytes())} · " +
            "نصب‌شده: ${PersianFormat.digits(inst.size)} از ${PersianFormat.digits(m.provinces.size)} · فضای آزاد: ${ProvinceLogic.formatSize(ProvinceStore.freeBytes())}"
        for ((t, v) in tabViews) styleChip(v, t == tab)
        val visible = ProvinceLogic.filter(m, inst, act, tab, query).map { it.id }.toSet()
        for (e in m.provinces) {
            val row = rows.getOrPut(e.id) { makeRow().also { list.addView(it.root) } }
            row.root.visibility = if (e.id in visible) View.VISIBLE else View.GONE
            bind(row, e, ProvinceLogic.status(e, inst[e.id], act[e.id]))
        }
        empty.visibility = if (visible.isEmpty()) View.VISIBLE else View.GONE
        empty.text = if (m.provinces.isEmpty()) "فهرست استان‌ها در دسترس نیست؛ به اینترنت وصل شو و «تازه‌سازی فهرست» را بزن." else "موردی نیست."
    }

    private fun bind(r: Row, e: ProvinceEntry, s: ProvinceStatus) {
        val a = ProvinceStore.activeDownloads()[e.id]
        r.name.text = e.nameFa
        val size = ProvinceLogic.formatSize(e.sizeBytes)
        r.info.text = when (s) {
            ProvinceStatus.NOT_INSTALLED -> "$size · نصب نشده"
            ProvinceStatus.DOWNLOADING -> "در حال دانلود ${PersianFormat.digits(((a?.fraction ?: 0f) * 100).toInt())}٪ · ${ProvinceLogic.formatSize(a?.done ?: 0)} از $size"
            ProvinceStatus.VERIFYING -> "بررسی SHA-256…"
            ProvinceStatus.INSTALLED -> "$size · نصب‌شده و آفلاین روی نقشه ✓"
            ProvinceStatus.UPDATE_AVAILABLE -> "$size · نسخهٔ تازه موجود است"
            ProvinceStatus.FAILED -> "خطا: ${a?.error ?: ""}"
        }
        r.info.setTextColor(c(if (s == ProvinceStatus.FAILED) theme.danger else theme.uiTextDim))
        r.bar.visibility = if (s == ProvinceStatus.DOWNLOADING || s == ProvinceStatus.VERIFYING) View.VISIBLE else View.GONE
        r.bar.isIndeterminate = s == ProvinceStatus.VERIFYING
        r.bar.progress = ((a?.fraction ?: 0f) * 1000).toInt()
        fun btn(v: TextView, label: String?, accent: Boolean, action: () -> Unit) {
            v.visibility = if (label == null) View.GONE else View.VISIBLE
            if (label != null) { v.text = label; styleChip(v, accent); v.setOnClickListener { action() } }
        }
        when (s) {
            ProvinceStatus.NOT_INSTALLED -> { btn(r.primary, "دانلود", true) { ProvinceStore.start(e) }; btn(r.secondary, null, false) {} }
            ProvinceStatus.DOWNLOADING, ProvinceStatus.VERIFYING -> { btn(r.primary, "لغو", false) { ProvinceStore.cancel(e.id) }; btn(r.secondary, null, false) {} }
            ProvinceStatus.INSTALLED -> { btn(r.primary, "حذف", false) { confirmDelete(e) }; btn(r.secondary, null, false) {} }
            ProvinceStatus.UPDATE_AVAILABLE -> { btn(r.primary, "به‌روزرسانی", true) { ProvinceStore.start(e) }; btn(r.secondary, "حذف", false) { confirmDelete(e) } }
            ProvinceStatus.FAILED -> { btn(r.primary, "تلاش دوباره", true) { ProvinceStore.clearError(e.id); ProvinceStore.start(e) }; btn(r.secondary, "بستن", false) { ProvinceStore.clearError(e.id) } }
        }
    }

    private fun confirmDelete(e: ProvinceEntry) {
        AlertDialog.Builder(this, R.style.IranNavDialog)
            .setTitle("حذف نقشهٔ ${e.nameFa}؟")
            .setMessage("فایل آفلاین این استان از حافظه پاک می‌شود.")
            .setPositiveButton("حذف") { _, _ -> ProvinceStore.delete(e.id) }
            .setNegativeButton("انصراف", null).show()
    }

    private fun makeRow(): Row {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg(c(theme.glass), 16f, c(theme.glassBorder)); setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val name = TextView(this).apply { textSize = 15f; typeface = bold; setTextColor(c(theme.uiText)) }
        val info = TextView(this).apply { textSize = 11.5f; setTextColor(c(theme.uiTextDim)) }
        col.addView(name); col.addView(info)
        top.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val secondary = chip("", false)
        val primary = chip("", true)
        top.addView(secondary, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        top.addView(primary)
        root.addView(top)
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)).apply { topMargin = dp(6) })
        return Row(root, name, info, bar, primary, secondary)
    }

    private fun chip(label: String, on: Boolean) = TextView(this).apply {
        text = label; textSize = 13f; typeface = bold; gravity = Gravity.CENTER
        setPadding(dp(12), dp(7), dp(12), dp(7)); minHeight = dp(36)
        styleChip(this, on)
    }

    private fun styleChip(v: TextView, on: Boolean) {
        v.background = bg(if (on) c(theme.accent) else c(theme.glass), 18f, c(theme.glassBorder))
        v.setTextColor(if (on) c("#1A1622") else c(theme.uiText))
    }

    private fun bg(color: Int, r: Float, stroke: Int) = GradientDrawable().apply {
        cornerRadius = r * resources.displayMetrics.density; setColor(color); setStroke(dp(1).coerceAtLeast(1), stroke)
    }
}
