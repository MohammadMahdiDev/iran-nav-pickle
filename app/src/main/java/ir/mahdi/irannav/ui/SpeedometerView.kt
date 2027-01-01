package ir.mahdi.irannav.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import ir.mahdi.irannav.R
import ir.mahdi.irannav.core.PersianFormat
import kotlin.math.min

/**
 * سرعت‌سنج جمع‌وجور و لوکس: عدد درشتِ وزیرمتن با ارقام فارسی، کمان کهربایی،
 * و کپشن محدودیت سرعت. روی شیشهٔ تیرهٔ نیمه‌شفاف (هم‌رنگ تم) نشسته است.
 */
class SpeedometerView(context: Context) : View(context) {

    var speedKmh: Int = 0
        set(v) { field = v; invalidate() }
    var limitKmh: Int = 0
        set(v) { field = v; invalidate() }
    var hasFix: Boolean = false
        set(v) { field = v; invalidate() }

    var accent: Int = Color.parseColor("#F2AE52")
    var danger: Int = Color.parseColor("#E05A5A")
    var glass: Int = Color.parseColor("#E61B1828")
    var glassBorder: Int = Color.parseColor("#33FFFFFF")
    var textColor: Int = Color.parseColor("#F5EFE6")
    var textDim: Int = Color.parseColor("#B9B0C9")

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.vazirmatn_bold)
        textAlign = Paint.Align.CENTER
    }
    private val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.vazirmatn_regular)
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val cx = w / 2f
        val cy = h / 2f
        val pad = dp(3f)
        val r = min(w, h) / 2f - pad

        // شیشهٔ دایره‌ای
        fillPaint.color = glass
        canvas.drawCircle(cx, cy, r, fillPaint)
        strokePaint.color = glassBorder
        strokePaint.strokeWidth = dp(1f)
        canvas.drawCircle(cx, cy, r, strokePaint)

        // قوس‌ها
        val arcRadius = r - dp(13f)
        rect.set(cx - arcRadius, cy - arcRadius, cx + arcRadius, cy + arcRadius)
        val start = 135f

        // خط‌های درجه
        strokePaint.color = Color.argb(46, Color.red(textColor), Color.green(textColor), Color.blue(textColor))
        strokePaint.strokeWidth = dp(1.4f)
        strokePaint.strokeCap = Paint.Cap.ROUND
        for (i in 0..10) {
            val a = Math.toRadians((start + i * 27f).toDouble())
            val r1 = arcRadius - dp(8.5f)
            val r2 = arcRadius - dp(4.0f)
            canvas.drawLine(
                cx + (r1 * Math.cos(a)).toFloat(), cy + (r1 * Math.sin(a)).toFloat(),
                cx + (r2 * Math.cos(a)).toFloat(), cy + (r2 * Math.sin(a)).toFloat(), strokePaint
            )
        }

        // مسیر خاکستری کمان
        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.strokeWidth = dp(5.2f)
        strokePaint.color = Color.argb(52, Color.red(accent), Color.green(accent), Color.blue(accent))
        canvas.drawArc(rect, start, 270f, false, strokePaint)

        // کمان پیشرفت
        val overLimit = limitKmh > 0 && speedKmh > limitKmh + 4
        val frac = (speedKmh / 170f).coerceIn(0f, 1f)
        if (frac > 0.005f) {
            strokePaint.color = if (overLimit) danger else accent
            canvas.drawArc(rect, start, 270f * frac, false, strokePaint)
        }

        // کپشن بالا
        smallPaint.textSize = dp(9.2f)
        smallPaint.color = if (overLimit) danger else textDim
        val caption = when {
            !hasFix -> "در انتظار ماهواره"
            limitKmh > 0 -> "محدودیت ${PersianFormat.digits(limitKmh)}"
            else -> "سرعت"
        }
        canvas.drawText(caption, cx, cy - r * 0.30f, smallPaint)

        // عدد سرعت (با اندازهٔ خودتنظیم برای ۱ تا ۳ رقم)
        val speedText = PersianFormat.digits(speedKmh.coerceIn(0, 999))
        textPaint.color = if (overLimit) danger else textColor
        var size = dp(40f)
        textPaint.textSize = size
        val maxWidth = r * 1.24f
        var tw = textPaint.measureText(speedText)
        if (tw > maxWidth) {
            size = size * maxWidth / tw
            textPaint.textSize = size
            tw = textPaint.measureText(speedText)
        }
        drawSpeedDigits(canvas, speedText, cx, cy)

        // واحد
        smallPaint.textSize = dp(9.6f)
        smallPaint.color = textDim
        canvas.drawText("کیلومتر بر ساعت", cx, cy + r * 0.42f, smallPaint)

        // برچسب سرعت روی کمان (نوک)
        if (frac > 0.005f) {
            val a = Math.toRadians((start + 270f * frac).toDouble())
            val px = cx + (arcRadius * Math.cos(a)).toFloat()
            val py = cy + (arcRadius * Math.sin(a)).toFloat()
            fillPaint.color = if (overLimit) danger else accent
            canvas.drawCircle(px, py, dp(3.4f), fillPaint)
        }
    }

    private val inkRect = android.graphics.Rect()

    /**
     * v3: ارقام سرعت یکی‌یکی و چپ‌به‌راست رسم می‌شوند تا مرکز عمودی «جوهر» (نه fontMetrics)
     * روی مرکز دایره بنشیند. «۰» فارسی در وزیرمتن یک نقطهٔ ریز و توخالی است که در مانیتور خودرو
     * دیده نمی‌شد؛ به‌جایش یک بیضی توپرِ درشت به پهنای ≈ نصف رقم و در ارتفاع میانهٔ ارقام رسم می‌شود.
     * FILL_AND_STROKE با ضخامت کم، ارقام را کاملاً توپر و خوانا می‌کند.
     */
    private fun drawSpeedDigits(canvas: Canvas, text: String, cx: Float, cy: Float) {
        textPaint.style = Paint.Style.FILL_AND_STROKE
        textPaint.strokeWidth = textPaint.textSize * 0.018f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.getTextBounds("۸", 0, 1, inkRect)
        val inkH = inkRect.height().toFloat().coerceAtLeast(1f)
        val refAdv = textPaint.measureText("۸")
        val baseline = cy + inkH / 2f - inkRect.bottom
        val inkMidY = baseline + inkRect.top + inkH / 2f
        val advances = text.map { if (it == '۰') refAdv * 0.92f else textPaint.measureText(it.toString()) }
        var x = cx - advances.sum() / 2f
        for ((i, ch) in text.withIndex()) {
            val adv = advances[i]
            if (ch == '۰') {
                val w = refAdv * 0.46f
                val h = inkH * 0.56f
                fillPaint.color = textPaint.color
                canvas.drawOval(x + (adv - w) / 2f, inkMidY - h / 2f, x + (adv + w) / 2f, inkMidY + h / 2f, fillPaint)
            } else {
                canvas.drawText(ch.toString(), x, baseline, textPaint)
            }
            x += adv
        }
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.style = Paint.Style.FILL
    }
}
