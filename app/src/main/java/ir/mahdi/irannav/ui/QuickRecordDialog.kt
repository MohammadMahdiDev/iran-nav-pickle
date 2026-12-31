package ir.mahdi.irannav.ui

import android.app.AlertDialog
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import ir.mahdi.irannav.MainActivity
import ir.mahdi.irannav.R
import ir.mahdi.irannav.core.HazardKind
import ir.mahdi.irannav.core.MANUAL_KIND_CAMERA
import ir.mahdi.irannav.core.MANUAL_KIND_HAZARD
import ir.mahdi.irannav.core.ManualPoint
import ir.mahdi.irannav.core.PersianFormat
import ir.mahdi.irannav.core.ThemePalette

/** دیالوگ «ثبت سریع»: ثبت آفلاین دست‌انداز/دوربین در موقعیت فعلی + فهرست و حذف نقاط دستی */
class QuickRecordDialog(private val host: MainActivity) {
    private val ctx: Context = host
    private val p: ThemePalette = host.palette
    private var listContainer: LinearLayout? = null
    private var countLabel: TextView? = null
    private var dialog: AlertDialog? = null

    fun show() {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(ctx, 20f), UiKit.dp(ctx, 18f), UiKit.dp(ctx, 20f), UiKit.dp(ctx, 10f))
        }
        root.addView(UiKit.text(ctx, "ثبت سریع در موقعیت فعلی", 18f, p.textPrimary, true))
        val posLabel = if (host.hasGpsFix) "موقعیت GPS" else "مرکز نقشه (GPS در دسترس نیست)"
        val latLon = PersianFormat.decimal(host.posLat, 4) + "، " + PersianFormat.decimal(host.posLon, 4)
        root.addView(UiKit.text(ctx, "$posLabel: $latLon", 12.5f, p.accent, true).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(ctx, 6f)
            }
        })
        root.addView(UiKit.text(ctx, "فقط روی همین دستگاه ذخیره می‌شود؛ هیچ داده‌ای به اینترنت فرستاده نمی‌شود.", 11f, p.textSecondary, false).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(ctx, 4f)
            }
        })

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(ctx, 14f)
            }
        }
        btnRow.addView(recordButton("bump", "ثبت دست‌انداز", MANUAL_KIND_HAZARD).also {
            (it.layoutParams as LinearLayout.LayoutParams).weight = 1f
            (it.layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 8f)
        })
        btnRow.addView(recordButton("camera", "ثبت دوربین سرعت", MANUAL_KIND_CAMERA).also {
            (it.layoutParams as LinearLayout.LayoutParams).weight = 1f
        })
        root.addView(btnRow)

        root.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                setMargins(0, UiKit.dp(ctx, 14f), 0, UiKit.dp(ctx, 8f))
            }
            setBackgroundColor(p.divider)
        })
        countLabel = UiKit.text(ctx, "", 13f, p.textPrimary, true)
        root.addView(countLabel)

        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(ctx, 170f)).apply {
                topMargin = UiKit.dp(ctx, 6f)
            }
        }
        val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        listContainer = list
        root.addView(scroll)
        rebuildList()

        val d = AlertDialog.Builder(ctx, R.style.IranNavDialog)
            .setView(root)
            .setNegativeButton("بستن", null)
            .create()
        dialog = d
        d.show()
    }

    private fun recordButton(icon: String, label: String, kind: Int): View {
        val btn = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = UiKit.circle(ctx, withAlpha(p.accent, 26), p.accent, 1.3f)
            setPadding(UiKit.dp(ctx, 10f), UiKit.dp(ctx, 11f), UiKit.dp(ctx, 10f), UiKit.dp(ctx, 11f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            isClickable = true
            setOnClickListener { record(kind) }
        }
        btn.addView(IconView(ctx).apply {
            iconName = icon; iconColor = p.accent; strokeDp = 1.9f
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(ctx, 20f), UiKit.dp(ctx, 20f)).apply { marginEnd = UiKit.dp(ctx, 6f) }
        })
        btn.addView(UiKit.text(ctx, label, 13f, p.accent, true))
        return btn
    }

    private fun record(kind: Int) {
        try {
            host.manualStore.add(kind, host.posLat, host.posLon)
            host.refreshManualPoints()
            val name = if (kind == MANUAL_KIND_CAMERA) "دوربین سرعت" else "دست‌انداز"
            Toast.makeText(ctx, "$name ثبت شد (آفلاین)", Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
            Toast.makeText(ctx, "ثبت نقطه ناموفق بود", Toast.LENGTH_SHORT).show()
        }
        rebuildList()
    }

    private fun rebuildList() {
        val list = listContainer ?: return
        list.removeAllViews()
        val points = host.manualStore.all()
        countLabel?.text = "نقاط ثبت‌شدهٔ دستی (${PersianFormat.digits(points.size)})"
        if (points.isEmpty()) {
            list.addView(UiKit.text(ctx, "هنوز نقطه‌ای ثبت نشده است", 12f, p.textTertiary, false).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(ctx, 42f))
                gravity = Gravity.CENTER
            })
            return
        }
        for (pt in points.sortedByDescending { it.createdAt }) {
            list.addView(pointRow(pt))
        }
    }

    private fun pointRow(pt: ManualPoint): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiKit.rounded(ctx, withAlpha(p.textPrimary, 6), p.cardBorder, 1f, 14f)
            setPadding(UiKit.dp(ctx, 12f), UiKit.dp(ctx, 8f), UiKit.dp(ctx, 8f), UiKit.dp(ctx, 8f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(ctx, 6f)
            }
        }
        val camera = pt.kind == MANUAL_KIND_CAMERA
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val name = if (camera) "دوربین سرعت (ثبت دستی)" else HazardKind.label(HazardKind.OTHER) + " (ثبت دستی)"
        col.addView(UiKit.text(ctx, name, 12.5f, p.textPrimary, true))
        col.addView(UiKit.text(ctx, PersianFormat.decimal(pt.lat, 4) + "، " + PersianFormat.decimal(pt.lon, 4), 10.5f, p.textSecondary, false))
        row.addView(col)
        val size = UiKit.dp(ctx, 32f)
        val del = FrameLayout(ctx).apply {
            background = UiKit.circle(ctx, withAlpha(p.danger, 24), withAlpha(p.danger, 110), 1f)
            layoutParams = LinearLayout.LayoutParams(size, size)
            setOnClickListener {
                if (host.manualStore.remove(pt.id)) {
                    host.refreshManualPoints()
                    Toast.makeText(ctx, "نقطه حذف شد", Toast.LENGTH_SHORT).show()
                    rebuildList()
                }
            }
        }
        del.addView(IconView(ctx).apply { iconName = "trash"; iconColor = p.danger; strokeDp = 1.8f },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                val pad = UiKit.dp(ctx, 8f); setMargins(pad, pad, pad, pad)
            })
        row.addView(del)
        return row
    }

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)
}
