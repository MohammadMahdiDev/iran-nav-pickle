package ir.mahdi.irannav.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.StatFs
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import ir.mahdi.irannav.MainActivity
import ir.mahdi.irannav.core.LayoutKind
import ir.mahdi.irannav.core.PersianFormat
import ir.mahdi.irannav.core.ProvinceInfo
import ir.mahdi.irannav.core.ProvinceStatus
import ir.mahdi.irannav.core.ThemePalette

/** نوار پیشرفت کوچک سفارشی (سازگار با API 27) */
class MiniProgressView(ctx: Context) : View(ctx) {
    var fraction: Float = 0f
        set(value) { field = value.coerceIn(0f, 1f); invalidate() }
    var trackColor: Int = 0x33FFFFFF
    var fillColor: Int = 0xFFEAB58E.toInt()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val r = h / 2f
        p.color = trackColor
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), h), r, r, p)
        if (fraction > 0f) {
            p.color = fillColor
            canvas.drawRoundRect(RectF(0f, 0f, Math.max(width * fraction, h), h), r, r, p)
        }
    }
}

/** مدیریت نقشه‌های آفلاین ۳۱ استان — چیدمان «طراحی هارک» (اسکرین‌شات ۴) */
class ProvincePanel(private val host: MainActivity) {
    private val ctx: Context = host
    private val p: ThemePalette = host.palette
    private val car = host.layoutKind == LayoutKind.CAR
    private var filterQuery = ""
    private var statusFilter = "all" // all | installed | downloading
    private var refreshing = false

    private var listContainer: LinearLayout? = null
    private var subtitleText: TextView? = null
    private var memoryText: TextView? = null
    private var memoryProgress: MiniProgressView? = null
    private var mapBytesText: TextView? = null
    private var filterRow: LinearLayout? = null

    private class CardHolder(
        val sub: TextView,
        val extra: TextView?,
        val progress: MiniProgressView?,
        val pct: TextView?
    )

    private val holders = HashMap<String, CardHolder>()

    fun build(): View {
        val rootView = FrameLayout(ctx).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(0xF50A0D13.toInt().let { if (p.kind == ir.mahdi.irannav.core.ThemeKind.DAY) 0xF6F4EFE8.toInt() else it })
            isClickable = true
        }
        val margin = if (car) 22 else 12
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                setMargins(UiKit.dp(ctx, margin), UiKit.dp(ctx, if (car) 16 else 12), UiKit.dp(ctx, margin), UiKit.dp(ctx, margin))
            }
        }

        // ---------------- هدر: بازگشت (راست) + عنوان + فیلترها (چپ)
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val back = FrameLayout(ctx).apply {
            background = UiKit.rounded(ctx, p.buttonFill, p.buttonBorder, 1f, 16f)
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(ctx, if (car) 48 else 42), UiKit.dp(ctx, if (car) 48 else 42)).apply {
                marginEnd = UiKit.dp(ctx, 14)
            }
            isClickable = true
            setOnClickListener { host.closePanel() }
        }
        back.addView(IconView(ctx).apply { iconName = "back_rtl"; iconColor = p.textPrimary; strokeDp = 2.0f },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                val pad = UiKit.dp(ctx, if (car) 13 else 11); setMargins(pad, pad, pad, pad)
            })
        header.addView(back)

        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.RIGHT
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(UiKit.text(ctx, "نقشه‌های آفلاین", if (car) 25f else 20f, p.textPrimary, true, Gravity.RIGHT))
        subtitleText = UiKit.text(ctx, "", if (car) 12.5f else 11f, p.textSecondary, false, Gravity.RIGHT).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(ctx, 3)
            }
        }
        titleCol.addView(subtitleText)
        header.addView(titleCol)

        filterRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        header.addView(filterRow)
        col.addView(header)

        // ---------------- جستجو (راست) + کارت حافظه (چپ)
        val searchRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(ctx, if (car) 14 else 10)
            }
        }
        val searchBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = UiKit.rounded(ctx, p.cardFill, p.cardBorder, 1f, 20f)
            setPadding(UiKit.dp(ctx, 14), UiKit.dp(ctx, 4), UiKit.dp(ctx, 14), UiKit.dp(ctx, 4))
            layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(ctx, if (car) 50 else 46), 1f).apply {
                marginEnd = UiKit.dp(ctx, 14)
            }
        }
        searchBox.addView(IconView(ctx).apply {
            iconName = "search"; iconColor = p.accent; strokeDp = 1.9f
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(ctx, 19), UiKit.dp(ctx, 19)).apply { marginEnd = UiKit.dp(ctx, 8) }
        })
        val searchEdit = EditText(ctx).apply {
            hint = "جستجوی استان…"
            setHintTextColor(p.textTertiary)
            setTextColor(p.textPrimary)
            textSize = if (car) 14f else 13f
            typeface = UiKit.typeface(ctx, false)
            background = null
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    filterQuery = s?.toString()?.trim() ?: ""
                    renderList()
                }
            })
        }
        searchBox.addView(searchEdit)
        searchRow.addView(searchBox)

        val memCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = UiKit.rounded(ctx, p.cardFill, p.cardBorder, 1f, 20f)
            setPadding(UiKit.dp(ctx, 14), UiKit.dp(ctx, 8), UiKit.dp(ctx, 14), UiKit.dp(ctx, 8))
            layoutParams = LinearLayout.LayoutParams(if (car) UiKit.dp(ctx, 350) else 0, UiKit.dp(ctx, if (car) 56 else 52)).apply {
                if (!car) weight = 1f
            }
        }
        val memCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        memoryText = UiKit.text(ctx, "", if (car) 12.5f else 11f, p.textPrimary, false, Gravity.RIGHT)
        memCol.addView(memoryText)
        memoryProgress = MiniProgressView(ctx).apply {
            trackColor = p.track
            fillColor = p.accent
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(ctx, 5)).apply {
                topMargin = UiKit.dp(ctx, 6)
            }
        }
        memCol.addView(memoryProgress)
        memCard.addView(memCol)
        mapBytesText = UiKit.text(ctx, "", if (car) 12f else 10.5f, p.accent, true, Gravity.CENTER).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = UiKit.dp(ctx, 10)
            }
        }
        memCard.addView(mapBytesText)
        if (car) {
            searchRow.addView(memCard)
        } else {
            // در گوشی کارت حافظه یک ردیف پایین‌تر
            col.addView(searchRow)
            val memWrap = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = UiKit.dp(ctx, 8)
                }
            }
            memCard.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(ctx, 52))
            memWrap.addView(memCard)
            col.addView(memWrap)
        }
        if (car) col.addView(searchRow)

        // ---------------- فهرست
        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = UiKit.dp(ctx, if (car) 12 else 8)
            }
            isVerticalScrollBarEnabled = true
        }
        val list = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, UiKit.dp(ctx, 6), UiKit.dp(ctx, 8))
        }
        scroll.addView(list, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        listContainer = list
        col.addView(scroll)

        val footer = UiKit.text(ctx, "دانلود از مخزن عمومی MohammadMahdiDev/iran-nav-pickle · بسته‌ها با SHA-256 بررسی می‌شوند", if (car) 10f else 9f, p.textTertiary, false, Gravity.CENTER).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(ctx, 3)
            }
        }
        col.addView(footer)

        rootView.addView(col)
        rebuildFilters()
        renderAll()
        return rootView
    }

    private fun rebuildFilters() {
        val row = filterRow ?: return
        row.removeAllViews()
        val opts = listOf(
            Triple("all", "همه", null),
            Triple("installed", "نصب‌شده", null),
            Triple("downloading", "در حال دانلود", null)
        )
        for ((key, label, _) in opts) {
            val selected = key == statusFilter
            val chip = UiKit.text(ctx, label, if (car) 13.5f else 12f, if (selected) p.accentInk else p.textSecondary, selected, Gravity.CENTER).apply {
                background = UiKit.circle(ctx, if (selected) p.accent else p.cardFill, if (selected) p.accent else p.cardBorder, 1f)
                setPadding(UiKit.dp(ctx, if (car) 18 else 13), UiKit.dp(ctx, if (car) 9 else 7), UiKit.dp(ctx, if (car) 18 else 13), UiKit.dp(ctx, if (car) 9 else 7))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = UiKit.dp(ctx, if (car) 8 else 6)
                }
                isClickable = true
                setOnClickListener {
                    if (statusFilter != key) {
                        statusFilter = key
                        rebuildFilters()
                        renderList()
                    }
                }
            }
            row.addView(chip)
        }
    }

    fun renderAll() {
        updateSummary()
        renderList()
    }

    private fun updateSummary() {
        val installed = host.catalog.count { host.provinceStore.isInstalled(it.id) }
        val downloading = host.downloading.size
        subtitleText?.text = buildString {
            append("${PersianFormat.digits(host.catalog.size)} استان ایران")
            append(" | ${PersianFormat.digits(installed)} نصب‌شده")
            if (downloading > 0) append(" | ${PersianFormat.digits(downloading)} در حال دانلود")
        }
        var total = 32L * 1024 * 1024 * 1024
        var avail = total * 2 / 3
        try {
            val sf = StatFs(host.filesDir.path)
            total = sf.totalBytes
            avail = sf.availableBytes
        } catch (_: Throwable) {
        }
        val used = (total - avail).coerceAtLeast(0)
        val gb = 1024.0 * 1024.0 * 1024.0
        memoryText?.text = if (total >= 1024L * 1024 * 1024) {
            "حافظه: ${PersianFormat.decimal(used / gb, 1)} از ${PersianFormat.decimal(total / gb, 0)} گیگابایت"
        } else {
            "حافظه: ${PersianFormat.bytesLabel(used)} از ${PersianFormat.bytesLabel(total)}"
        }
        memoryProgress?.fraction = if (total > 0) used.toFloat() / total.toFloat() else 0f
        mapBytesText?.text = "نقشه‌ها ${PersianFormat.bytesLabel(host.provinceStore.installedBytes())}"
    }

    private fun renderList() {
        val list = listContainer ?: return
        holders.clear()
        list.removeAllViews()
        val q = filterQuery.lowercase()
        val items = host.catalog.filter { pr ->
            val status = host.provinceStore.statusOf(pr, host.downloading.keys)
            val passStatus = when (statusFilter) {
                "installed" -> status == ProvinceStatus.INSTALLED
                "downloading" -> status == ProvinceStatus.DOWNLOADING
                else -> true
            }
            val passQuery = q.isEmpty() || pr.nameFa.contains(filterQuery) || pr.nameEn.lowercase().contains(q) || pr.id.contains(q)
            passStatus && passQuery
        }
        if (items.isEmpty()) {
            list.addView(UiKit.text(ctx, "استانی با این مشخصات پیدا نشد", 13f, p.textSecondary, false, Gravity.CENTER).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(ctx, 70))
            })
            return
        }
        val cols = if (car) 2 else 1
        var i = 0
        while (i < items.size) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = UiKit.dp(ctx, if (car) 12 else 8)
                }
            }
            for (c in 0 until cols) {
                val idx = i + c
                if (idx < items.size) {
                    val card = buildCard(items[idx])
                    row.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (c > 0) marginStart = UiKit.dp(ctx, if (car) 18 else 0)
                    })
                } else {
                    row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f).apply {
                        if (c > 0) marginStart = UiKit.dp(ctx, if (car) 18 else 0)
                    })
                }
            }
            list.addView(row)
            i += cols
        }
    }

    private fun buildCard(pr: ProvinceInfo): View {
        val status = host.provinceStore.statusOf(pr, host.downloading.keys)
        val dl = host.downloading[pr.id]
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = UiKit.rounded(
                ctx, p.cardFill,
                when (status) {
                    ProvinceStatus.DOWNLOADING -> withAlpha(p.accent, 140)
                    ProvinceStatus.INSTALLED -> withAlpha(p.accent, 55)
                    else -> p.cardBorder
                },
                1.1f, 20f
            )
            setPadding(UiKit.dp(ctx, if (car) 16 else 12), UiKit.dp(ctx, if (car) 13 else 10), UiKit.dp(ctx, if (car) 12 else 8), UiKit.dp(ctx, if (car) 13 else 10))
            minimumHeight = UiKit.dp(ctx, if (car) 82 else 76)
        }

        // اول در RTL = سمت راست: آیکن نقشه
        val iconTileSize = UiKit.dp(ctx, if (car) 50 else 44)
        val iconTile = FrameLayout(ctx).apply {
            background = UiKit.rounded(ctx, p.panelSolid, p.buttonBorder, 1f, 14f)
            layoutParams = LinearLayout.LayoutParams(iconTileSize, iconTileSize).apply {
                marginEnd = UiKit.dp(ctx, if (car) 12 else 9)
            }
        }
        iconTile.addView(IconView(ctx).apply {
            iconName = IconDrawer.emblemFor(pr.id); iconColor = if (p.kind == ir.mahdi.irannav.core.ThemeKind.NIGHT) p.accent else p.accentDeep; strokeDp = 1.8f
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            val pad = UiKit.dp(ctx, if (car) 12 else 10); setMargins(pad, pad, pad, pad)
        })
        card.addView(iconTile)

        val infoCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.RIGHT
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        infoCol.addView(UiKit.text(ctx, pr.nameFa, if (car) 18f else 16.5f, p.textPrimary, true, Gravity.RIGHT))
        val sub = UiKit.text(ctx, "", if (car) 12.5f else 11.5f, p.accent, false, Gravity.RIGHT).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(ctx, 3)
            }
        }
        infoCol.addView(sub)
        var extra: TextView? = null
        var progress: MiniProgressView? = null
        var pct: TextView? = null

        when (status) {
            ProvinceStatus.INSTALLED -> {
                val upToDate = pr.sizeBytes > 0 && host.provinceStore.mapFile(pr.id).length() == pr.sizeBytes
                sub.text = "نصب‌شده ✓ | ${PersianFormat.bytesLabel(pr.sizeBytes)}"
                extra = UiKit.text(ctx, if (upToDate) "به‌روز" else "به‌روزرسانی موجود", if (car) 11f else 10f, p.textTertiary, false, Gravity.RIGHT).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = UiKit.dp(ctx, 2)
                    }
                }
                infoCol.addView(extra)
            }
            ProvinceStatus.DOWNLOADING -> {
                val total = if (dl != null && dl.total > 0) dl.total else pr.sizeBytes
                val done = dl?.done ?: 0L
                val percent = if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 100) else 0
                sub.text = "در حال دانلود | ${PersianFormat.digits(percent)}٪ | ${PersianFormat.bytesLabel(done)} از ${PersianFormat.bytesLabel(total)}"
                pct = UiKit.text(ctx, "${PersianFormat.digits(percent)}٪", if (car) 12.5f else 11.5f, p.accent, true)
                val bar = MiniProgressView(ctx).apply {
                    fraction = percent / 100f
                    trackColor = p.track
                    fillColor = p.accent
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(ctx, 5)).apply {
                        topMargin = UiKit.dp(ctx, 7)
                    }
                }
                progress = bar
                infoCol.addView(bar)
            }
            else -> {
                sub.text = "قابل دانلود"
                sub.setTextColor(if (p.kind == ir.mahdi.irannav.core.ThemeKind.DAY) p.textSecondary else p.textSecondary)
                extra = UiKit.text(ctx, PersianFormat.bytesLabel(pr.sizeBytes), if (car) 11.5f else 10.5f, p.textTertiary, false, Gravity.RIGHT).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = UiKit.dp(ctx, 2)
                    }
                }
                infoCol.addView(extra)
            }
        }
        card.addView(infoCol)

        val actions = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        when (status) {
            ProvinceStatus.INSTALLED -> {
                actions.addView(outlineButton("به‌روزرسانی", "refresh", if (car) 13f else 11.5f) { host.startProvinceDownload(pr) })
                actions.addView(iconSquare("trash", p.textSecondary) { host.deleteProvince(pr) })
            }
            ProvinceStatus.DOWNLOADING -> {
                actions.addView(outlineButton("لغو", "x", if (car) 13f else 11.5f) { host.cancelProvinceDownload(pr.id) })
            }
            else -> {
                actions.addView(goldButton("دانلود", "download", if (car) 14f else 13f) { host.startProvinceDownload(pr) })
            }
        }
        if (pct != null && progress == null) { /* no-op */ }
        card.addView(actions)
        holders[pr.id] = CardHolder(sub, extra, progress, pct)
        return card
    }

    private fun outlinedPill(text: String, icon: String, textSize: Float, filled: Boolean): LinearLayout {
        val pill = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = if (filled) {
                GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(p.quickLight, p.quickDark)).apply {
                    cornerRadius = UiKit.dp(ctx, 13f).toFloat()
                }
            } else {
                UiKit.circle(ctx, p.buttonFill, p.accent, 1.1f)
            }
            setPadding(UiKit.dp(ctx, if (car) 14 else 10), 0, UiKit.dp(ctx, if (car) 14 else 10), 0)
            minimumHeight = UiKit.dp(ctx, if (car) 46 else 38)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(ctx, if (car) 46 else 38))
            isClickable = true
        }
        val color = if (filled) p.quickInk else p.textPrimary
        pill.addView(IconView(ctx).apply {
            iconName = icon; iconColor = if (filled) p.quickInk else p.textSecondary; strokeDp = 1.9f
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(ctx, if (car) 17 else 15), UiKit.dp(ctx, if (car) 17 else 15)).apply {
                marginEnd = UiKit.dp(ctx, 6)
            }
        })
        pill.addView(UiKit.text(ctx, text, textSize, color, true))
        return pill
    }

    private fun goldButton(text: String, icon: String, textSize: Float, onClick: () -> Unit): View {
        val pill = outlinedPill(text, icon, textSize, filled = true)
        pill.setOnClickListener { onClick() }
        return pill
    }

    private fun outlineButton(text: String, icon: String, textSize: Float, onClick: () -> Unit): View {
        val pill = outlinedPill(text, icon, textSize, filled = false)
        pill.setOnClickListener { onClick() }
        return pill
    }

    private fun iconSquare(icon: String, color: Int, onClick: () -> Unit): View {
        val size = UiKit.dp(ctx, if (car) 42 else 36)
        val f = FrameLayout(ctx).apply {
            background = UiKit.rounded(ctx, p.buttonFill, p.buttonBorder, 1f, 13f)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginStart = UiKit.dp(ctx, 8) }
            isClickable = true
            setOnClickListener { onClick() }
        }
        f.addView(IconView(ctx).apply { iconName = icon; iconColor = color; strokeDp = 1.8f },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                val pad = UiKit.dp(ctx, if (car) 11 else 9); setMargins(pad, pad, pad, pad)
            })
        return f
    }

    fun onProgress(id: String) {
        val dl = host.downloading[id] ?: return
        val pr = host.catalog.firstOrNull { it.id == id } ?: return
        val h = holders[id] ?: return
        val total = if (dl.total > 0) dl.total else pr.sizeBytes
        val percent = if (total > 0) ((dl.done * 100) / total).toInt().coerceIn(0, 100) else 0
        h.sub.text = "در حال دانلود | ${PersianFormat.digits(percent)}٪ | ${PersianFormat.bytesLabel(dl.done)} از ${PersianFormat.bytesLabel(total)}"
        h.pct?.text = "${PersianFormat.digits(percent)}٪"
        h.progress?.fraction = percent / 100f
        updateSummary()
    }

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)
}
