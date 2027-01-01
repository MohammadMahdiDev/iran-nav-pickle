package ir.mahdi.irannav.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import ir.mahdi.irannav.R
import ir.mahdi.irannav.core.PersianFormat
import ir.mahdi.irannav.search.PlaceHit
import ir.mahdi.irannav.search.SearchIndex
import ir.mahdi.irannav.search.SearchRank
import ir.mahdi.irannav.theme.MapTheme
import java.util.concurrent.Executors

/** صفحهٔ جستجوی آفلاین (تمام‌صفحه روی نقشه): کادر متن + فهرست نتایج با نوع و فاصله. */
@SuppressLint("ViewConstructor")
class SearchPanel(
    context: Context,
    private val theme: MapTheme,
    private val index: SearchIndex,
    private val font: Typeface?,
    private val fontBold: Typeface?,
    private val here: () -> Pair<Double, Double>?,
    private val onPick: (PlaceHit) -> Unit,
    private val onClose: () -> Unit,
    /** v3.3: تاریخچهٔ جستجو (وقتی کادر خالی است نمایش داده می‌شود) */
    private var history: List<PlaceHit> = emptyList(),
    private val onClearHistory: () -> Unit = {},
    hint: String = "جستجوی مکان، خیابان، محله…"
) : FrameLayout(context) {
    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var generation = 0
    private val results = ArrayList<PlaceHit>()
    private val input = EditText(context)
    private val status = TextView(context)
    private val adapter = Adapter()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun c(hex: String) = Color.parseColor(hex)

    init {
        // v3.6.0: صفحهٔ جستجوی تازه — زمینهٔ تم، نوار جستجوی شناور با سایه، فهرست نتایج روی کارت
        setBackgroundColor(c(theme.background))
        isClickable = true
        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        col.layoutDirection = View.LAYOUT_DIRECTION_RTL
        col.setPadding(dp(14), dp(14), dp(14), dp(8))
        val head = TextView(context)
        head.text = "جستجو"
        head.textSize = 24f
        head.typeface = fontBold
        head.setTextColor(c(theme.uiText))
        head.setPadding(dp(6), dp(4), dp(6), dp(10))
        col.addView(head)

        val bar = LinearLayout(context)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.background = GradientDrawable().apply {
            cornerRadius = dp(28).toFloat(); setColor(c(theme.card)); setStroke(dp(1), c(theme.divider))
        }
        bar.elevation = dp(6).toFloat()
        bar.setPadding(dp(14), 0, dp(4), 0)
        val glass = ImageView(context)
        glass.setImageResource(R.drawable.ic_search)
        glass.setColorFilter(c(theme.accent))
        bar.addView(glass, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(8) })
        input.hint = hint
        input.setHintTextColor(c(theme.uiTextDim))
        input.setTextColor(c(theme.uiText))
        input.textSize = 16f
        input.typeface = font
        input.background = null
        input.isSingleLine = true
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH
        input.textDirection = View.TEXT_DIRECTION_RTL
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}
            override fun afterTextChanged(s: Editable?) = schedule(s?.toString() ?: "")
        })
        input.setOnEditorActionListener { _, _, _ -> runQuery(input.text.toString()); true }
        bar.addView(input, LinearLayout.LayoutParams(0, dp(52), 1f))
        val close = TextView(context)
        close.text = "✕"
        close.textSize = 18f
        close.setTextColor(c(theme.uiText))
        close.gravity = Gravity.CENTER
        close.contentDescription = "بستن جستجو"
        close.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c(theme.glass)) }
        close.setOnClickListener { dismiss() }
        bar.addView(close, LinearLayout.LayoutParams(dp(48), dp(48)))
        col.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)))

        status.setTextColor(c(theme.accent))
        status.textSize = 13f
        status.typeface = fontBold
        status.setPadding(dp(8), dp(16), dp(8), dp(8))
        status.text = "نام مکان را بنویسید (آفلاین، از نقشه‌های نصب‌شده)"
        col.addView(status)
        status.setOnLongClickListener {
            if (input.text.isBlank() && history.isNotEmpty()) {
                history = emptyList(); onClearHistory(); showHistory()
            }
            true
        }

        val list = ListView(context)
        list.adapter = adapter
        list.divider = GradientDrawable().apply { setColor(c(theme.divider)) }
        list.dividerHeight = 1
        list.setOnItemClickListener { _, _, pos, _ -> results.getOrNull(pos)?.let { hideKeyboard(); onPick(it) } }
        // v3.6.0: فهرست روی کارت گوشه‌گرد با سایه
        val listCard = FrameLayout(context)
        listCard.background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(c(theme.card)); setStroke(dp(1), c(theme.divider)) }
        listCard.elevation = dp(3).toFloat()
        listCard.clipToOutline = true
        listCard.setPadding(0, dp(4), 0, dp(4))
        listCard.addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        col.addView(listCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { bottomMargin = dp(6) })
        addView(col, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        showHistory()
    }

    private fun showHistory() {
        results.clear()
        val loc = here()
        for (h in history) results += h.copy(distanceM = if (loc != null)
            ir.mahdi.irannav.core.Geo.distanceMeters(loc.first, loc.second, h.lat, h.lon) else -1.0)
        adapter.notifyDataSetChanged()
        status.text = if (history.isEmpty()) "نام مکان را بنویسید (آفلاین، از نقشه‌های نصب‌شده)"
        else "جستجوهای اخیر (برای پاک کردن، اینجا را نگه دارید)"
    }

    fun focus() {
        input.requestFocus()
        post { (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(input, 0) }
    }

    private fun hideKeyboard() {
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0)
    }

    fun dismiss() {
        hideKeyboard()
        generation++
        worker.shutdownNow()
        onClose()
    }

    private val pending = Runnable { runQuery(input.text.toString()) }
    private fun schedule(q: String) {
        ui.removeCallbacks(pending)
        if (q.isBlank()) { generation++; showHistory(); return }
        ui.postDelayed(pending, 260)
    }

    private fun runQuery(q: String) {
        val gen = ++generation
        val loc = here()
        status.text = "در حال جستجو…"
        if (worker.isShutdown) return
        worker.execute {
            val out = runCatching { index.search(q, loc?.first, loc?.second) }.getOrDefault(emptyList())
            ui.post {
                if (gen != generation) return@post
                results.clear(); results.addAll(out); adapter.notifyDataSetChanged()
                status.text = if (out.isEmpty()) "چیزی پیدا نشد. استان موردنظر را از «نقشه‌های آفلاین» دانلود کنید."
                else "${PersianFormat.digits(out.size)} نتیجه"
            }
        }
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = results.size
        override fun getItem(p: Int) = results[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convert: View?, parent: ViewGroup?): View {
            // v3.6.0: ردیف تازه — نشان گرد نوع مکان، نام و نوع، فاصله در انتها؛ حداقل ارتفاع ۶۴dp
            val row = (convert as? LinearLayout) ?: LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                minimumHeight = dp(64)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                addView(TextView(context).apply {
                    gravity = Gravity.CENTER; textSize = 16f; typeface = fontBold; setTextColor(c(theme.accent))
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c(theme.accentSoft)) }
                }, LinearLayout.LayoutParams(dp(40), dp(40)))
                val txt = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                txt.addView(TextView(context).apply { textSize = 16f; typeface = fontBold; setTextColor(c(theme.uiText)); textDirection = View.TEXT_DIRECTION_RTL; maxLines = 1 })
                txt.addView(TextView(context).apply { textSize = 12.5f; typeface = font; setTextColor(c(theme.uiTextDim)); textDirection = View.TEXT_DIRECTION_RTL; maxLines = 1 })
                addView(txt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12); marginEnd = dp(8) })
                addView(TextView(context).apply { textSize = 12.5f; typeface = fontBold; setTextColor(c(theme.uiTextDim)) })
            }
            val h = results[p]
            val typeFa = SearchRank.typeFa(h.type)
            (row.getChildAt(0) as TextView).text = typeFa.trim().take(1).ifEmpty { "•" }
            val txt = row.getChildAt(1) as LinearLayout
            (txt.getChildAt(0) as TextView).text = h.title
            val sub = StringBuilder(typeFa)
            if (h.nameEn.isNotEmpty() && h.nameEn != h.title) sub.append(" · ").append(h.nameEn)
            (txt.getChildAt(1) as TextView).text = sub
            (row.getChildAt(2) as TextView).text = if (h.distanceM >= 0) PersianFormat.distance(h.distanceM) else ""
            row.contentDescription = h.title + "، " + typeFa + if (h.distanceM >= 0) "، " + PersianFormat.distance(h.distanceM) else ""
            return row
        }
    }
}
