package ir.mahdi.irannav.ui

import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import ir.mahdi.irannav.MainActivity
import ir.mahdi.irannav.R
import ir.mahdi.irannav.core.CrashLogger
import ir.mahdi.irannav.core.LayoutKind
import ir.mahdi.irannav.core.LayoutMode
import ir.mahdi.irannav.core.PersianFormat
import ir.mahdi.irannav.core.ThemeLogic
import ir.mahdi.irannav.core.ThemeMode
import ir.mahdi.irannav.core.ThemePalette

class SettingsPanel(private val host: MainActivity) {
    private val ctx: Context = host
    private val p: ThemePalette = host.palette
    private val car = host.layoutKind == LayoutKind.CAR

    fun build(): View {
        val rootView = FrameLayout(ctx).apply {
            setBackgroundColor(withAlpha(p.bgTop, 0xF7))
            isClickable = true
        }
        val margin = if (car) 22f else 12f
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                setMargins(UiKit.dp(ctx, margin), UiKit.dp(ctx, margin), UiKit.dp(ctx, margin), UiKit.dp(ctx, margin))
            }
        }

        // هدر
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = FrameLayout(ctx).apply {
            background = UiKit.circle(ctx, p.cardFill, p.cardBorder, 1f)
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(ctx, if (car) 44f else 40f), UiKit.dp(ctx, if (car) 44f else 40f)).apply {
                marginEnd = UiKit.dp(ctx, 12f)
            }
            setOnClickListener { host.closePanel() }
        }
        back.addView(IconView(ctx).apply { iconName = "back"; iconColor = p.textPrimary; strokeDp = 2f },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                val pad = UiKit.dp(ctx, if (car) 10f else 9f); setMargins(pad, pad, pad, pad)
            })
        header.addView(back)
        val titleCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(UiKit.text(ctx, "تنظیمات", if (car) 23f else 18f, p.textPrimary, true))
        titleCol.addView(UiKit.text(ctx, "هماهنگ با لانچر خودرو پیکل · نسخهٔ ۱٫۰٫۰", if (car) 12f else 10.5f, p.textSecondary, false))
        titleCol.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        header.addView(titleCol)
        val close = FrameLayout(ctx).apply {
            background = UiKit.circle(ctx, p.cardFill, p.cardBorder, 1f)
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(ctx, if (car) 44f else 40f), UiKit.dp(ctx, if (car) 44f else 40f))
            setOnClickListener { host.closePanel() }
        }
        close.addView(IconView(ctx).apply { iconName = "x"; iconColor = p.textPrimary; strokeDp = 2f },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                val pad = UiKit.dp(ctx, if (car) 12f else 11f); setMargins(pad, pad, pad, pad)
            })
        header.addView(close)
        col.addView(header)

        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = UiKit.dp(ctx, 12f)
            }
        }
        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, UiKit.dp(ctx, 6f), UiKit.dp(ctx, 12f))
        }
        scroll.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(scroll)

        // --- حالت نمایش
        val curDisplay = host.prefs.getString("display_mode", "auto") ?: "auto"
        content.addView(sectionCard {
            it.addView(sectionTitle("حالت نمایش"))
            it.addView(segmented(
                listOf("auto" to "خودکار", "car" to "خودرو", "phone" to "گوشی"),
                curDisplay
            ) { key -> host.applyDisplayPref("display_mode", key) })
            it.addView(note("خودکار: صفحهٔ افقی پهن (مثل ۱۰۲۴×۶۰۰ خودرو) → حالت خودرو با دکمه‌های درشت؛ گوشی عمودی → حالت گوشی."))
        })

        // --- تم
        val curTheme = host.prefs.getString("theme_mode", "auto") ?: "auto"
        content.addView(sectionCard {
            it.addView(sectionTitle("تم"))
            it.addView(segmented(
                listOf("auto" to "خودکار", "night" to "شب", "day" to "روز"),
                curTheme
            ) { key -> host.applyDisplayPref("theme_mode", key) })
            it.addView(note("شب: ابسیدین تیره + طلایی-مسی ‎#EAB58E‎ · روز: شنی-کرم بدون خیرگی. خودکار: ۰۶:۳۰ تا ۱۸:۳۰ روز."))
        })

        // --- حالت نمایشی بدون GPS
        content.addView(sectionCard {
            it.addView(sectionTitle("حالت نمایشی بدون GPS"))
            val cb = CheckBox(ctx).apply {
                text = "استفاده از مرکز استان برای نمایش نقشه (بدون موقعیت زنده)"
                setTextColor(p.textPrimary)
                textSize = if (car) 13.5f else 12.5f
                typeface = UiKit.typeface(ctx, false)
                isChecked = host.demoMode
                buttonTintList = ColorStateList.valueOf(p.accent)
                setOnCheckedChangeListener { _, checked -> host.applyDemoMode(checked) }
            }
            it.addView(cb)
            it.addView(note("برای آزمایش نقشه در جایی که آنتن GPS نیست. در حالت عادی، موقعیت واقعی گوشی/خودرو استفاده می‌شود."))
        })

        // --- فهرست استان‌ها
        content.addView(sectionCard {
            it.addView(sectionTitle("فهرست استان‌ها"))
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val btn = actionPill("به‌روزرسانی فهرست از گیت‌هاب", "refresh") {
                Toast.makeText(ctx, "در حال دریافت فهرست…", Toast.LENGTH_SHORT).show()
                host.refreshCatalogFromNetwork { err ->
                    Toast.makeText(ctx, err ?: "فهرست استان‌ها به‌روز شد", Toast.LENGTH_SHORT).show()
                }
            }
            row.addView(btn)
            it.addView(row)
            it.addView(note("۳۱ استان · ${PersianFormat.digits(host.catalog.size)} رکورد در فهرست فعلی · فهرست در حافظهٔ داخلی کش می‌شود."))
        })

        // --- نقاط دستی
        content.addView(sectionCard {
            val count = host.manualStore.all().size
            it.addView(sectionTitle("نقاط ثبت‌شدهٔ دستی"))
            it.addView(note("${PersianFormat.digits(count)} نقطه (دست‌انداز/دوربین) روی همین دستگاه ذخیره شده است؛ هیچ ارسالی به اینترنت ندارد."))
            it.addView(actionPill("مدیریت و حذف نقاط ثبت‌شده", "record") { host.showQuickRecordDialog() })
        })

        // --- گزارش خطا
        content.addView(sectionCard {
            it.addView(sectionTitle("گزارش خطای آفلاین"))
            val report = CrashLogger.read(ctx)
            if (report == null) {
                it.addView(note("گزارش خطایی ذخیره نشده است."))
            } else {
                it.addView(note(report.take(180).replace("\n", " ") + "…"))
                it.addView(actionPill("پاک کردن گزارش خطا", "trash") {
                    CrashLogger.clear(ctx)
                    Toast.makeText(ctx, "گزارش خطا پاک شد", Toast.LENGTH_SHORT).show()
                    host.showSettingsPanel()
                })
            }
        })

        // --- درباره
        content.addView(sectionCard {
            it.addView(sectionTitle("درباره"))
            it.addView(note("مسیریاب آفلاین ایران · نسخهٔ ۱٫۰٫۰\nنقشهٔ برداری ۲٫۵ بعدی · سرعت‌سنج GPS · دست‌انداز و دوربین سرعت\nداده‌های نقشه: اوپن‌استریت‌مپ (© سازندگان OSM)\nکاملاً آفلاین؛ اینترنت فقط برای دریافت فهرست و دانلود بستهٔ استان‌ها از گیت‌هاب.\nمسیریابی نوبت‌به‌نوبت در فاز ۲ اضافه می‌شود."))
        })

        rootView.addView(col)
        return rootView
    }

    private fun sectionCard(content: (LinearLayout) -> Unit): View {
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.rounded(ctx, p.cardFill, p.cardBorder, 1f, 18f)
            setPadding(UiKit.dp(ctx, 16f), UiKit.dp(ctx, 12f), UiKit.dp(ctx, 16f), UiKit.dp(ctx, 12f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(ctx, 10f)
            }
        }
        content(card)
        return card
    }

    private fun sectionTitle(text: String): TextView = UiKit.text(ctx, text, if (car) 15.5f else 14.5f, p.textPrimary, true).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = UiKit.dp(ctx, 6f)
        }
    }

    private fun note(text: String): TextView = UiKit.text(ctx, text, if (car) 11.5f else 10.5f, p.textSecondary, false).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = UiKit.dp(ctx, 6f)
        }
        setLineSpacing(UiKit.dp(ctx, 2f).toFloat(), 1f)
    }

    private fun segmented(options: List<Pair<String, String>>, current: String, onPick: (String) -> Unit): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        for ((key, label) in options) {
            val selected = key == current
            val tv = UiKit.text(ctx, label, if (car) 13.5f else 12.5f, if (selected) p.accentInk else p.textPrimary, selected, Gravity.CENTER).apply {
                background = UiKit.circle(ctx, if (selected) p.accent else withAlpha(p.textPrimary, 8), if (selected) p.accent else p.cardBorder, 1f)
                setPadding(UiKit.dp(ctx, if (car) 22f else 16f), UiKit.dp(ctx, if (car) 10f else 8f), UiKit.dp(ctx, if (car) 22f else 16f), UiKit.dp(ctx, if (car) 10f else 8f))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = UiKit.dp(ctx, 8f)
                }
                setOnClickListener { if (!selected) onPick(key) }
            }
            row.addView(tv)
        }
        return row
    }

    private fun actionPill(text: String, icon: String, onClick: () -> Unit): View {
        val pill = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiKit.circle(ctx, withAlpha(p.accent, 24), p.accent, 1.2f)
            setPadding(UiKit.dp(ctx, 12f), UiKit.dp(ctx, 8f), UiKit.dp(ctx, 16f), UiKit.dp(ctx, 8f))
            isClickable = true
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(ctx, 6f)
            }
        }
        pill.addView(IconView(ctx).apply {
            iconName = icon; iconColor = p.accent; strokeDp = 1.9f
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(ctx, 18f), UiKit.dp(ctx, 18f)).apply { marginEnd = UiKit.dp(ctx, 7f) }
        })
        pill.addView(UiKit.text(ctx, text, if (car) 13f else 12f, p.accent, true))
        return pill
    }

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)
}
