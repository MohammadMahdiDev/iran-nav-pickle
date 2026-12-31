package ir.mahdi.irannav.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** ابزارهای ساخت رابط برنامه‌ای (بدون XML layout) با فونت وزیرمتن داخلی */
object UiKit {
    fun dp(ctx: Context, v: Float): Int = Math.round(v * ctx.resources.displayMetrics.density)
    fun dp(ctx: Context, v: Int): Int = Math.round(v * ctx.resources.displayMetrics.density)
    fun sp(ctx: Context, v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, ctx.resources.displayMetrics)

    fun typeface(ctx: Context, bold: Boolean): Typeface = try {
        ctx.resources.getFont(if (bold) ir.mahdi.irannav.R.font.vazirmatn_bold else ir.mahdi.irannav.R.font.vazirmatn_regular)
    } catch (_: Throwable) {
        if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    fun rounded(ctx: Context, fill: Int, stroke: Int, strokeDp: Float, radiusDp: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = dp(ctx, radiusDp).toFloat()
            if (Color.alpha(stroke) > 0) setStroke(Math.max(1, dp(ctx, strokeDp)), stroke)
        }
    }

    fun circle(ctx: Context, fill: Int, stroke: Int, strokeDp: Float): GradientDrawable =
        rounded(ctx, fill, stroke, strokeDp, 999f)

    fun text(ctx: Context, text: String, sizeSp: Float, color: Int, bold: Boolean = false, gravity: Int = Gravity.CENTER_VERTICAL): TextView {
        return TextView(ctx).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(color)
            typeface = typeface(ctx, bold)
            this.gravity = gravity
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
    }

    fun matchWrap(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
}

/** آیکن برداری که با IconDrawer رسم می‌شود */
class IconView(ctx: Context) : View(ctx) {
    var iconName: String = "map"
        set(value) { field = value; invalidate() }
    var iconColor: Int = Color.WHITE
        set(value) { field = value; invalidate() }
    var strokeDp: Float = 1.8f
        set(value) { field = value; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = Math.min(width, height).toFloat()
        IconDrawer.draw(canvas, iconName, width / 2f, height / 2f, size, iconColor, strokeDp)
    }
}
