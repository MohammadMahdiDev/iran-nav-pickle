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
import ir.mahdi.irannav.core.SpeedDigits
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

    init {
        // v3.6.2: سایهٔ گرد زیر سرعت‌سنج (elevation از MainActivity)
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                val s = min(view.width, view.height); val l = (view.width - s) / 2; val t = (view.height - s) / 2
                val p = dp(3f).toInt()
                outline.setOval(l + p, t + p, l + s - p, t + s - p)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val cx = w / 2f
        val cy = h / 2f
        val pad = dp(3f)
        // v3.7.0: با تابلوی محدودیت سرعت، دایره کمی کوچک‌تر می‌شود تا تابلو گوشهٔ بالا-راست بنشیند
        val sign = limitKmh > 0 && hasFix
        val r = min(w, h) / 2f - pad - (if (sign) min(w, h) * 0.06f else 0f)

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
        strokePaint.strokeWidth = dp(7.5f)   // v3.6.2: کمان ضخیم‌تر
        strokePaint.color = Color.argb(40, Color.red(textColor), Color.green(textColor), Color.blue(textColor))
        canvas.drawArc(rect, start, 270f, false, strokePaint)

        // کمان پیشرفت
        val overLimit = limitKmh > 0 && speedKmh > limitKmh + 4
        val frac = (speedKmh / 170f).coerceIn(0f, 1f)
        if (frac > 0.005f) {
            // v3.6.2: گرادیان از رنگ روشن‌تر تأکید به خود تأکید
            val c1 = if (overLimit) danger else accent
            val light = Color.rgb((Color.red(c1) + 255) / 2, (Color.green(c1) + 255) / 2, (Color.blue(c1) + 255) / 2)
            strokePaint.shader = android.graphics.SweepGradient(cx, cy, intArrayOf(light, c1, c1, light),
                floatArrayOf(0f, 0.375f, 0.99f, 1f)).apply {
                    val m = android.graphics.Matrix(); m.setRotate(start - 90f, cx, cy); setLocalMatrix(m) }
            canvas.drawArc(rect, start, 270f * frac, false, strokePaint)
            strokePaint.shader = null
        }

        // کپشن بالا
        smallPaint.textSize = dp(9.2f)
        smallPaint.color = if (overLimit) danger else textDim
        val caption = when {
            !hasFix -> "در انتظار ماهواره"
            limitKmh > 0 && !sign -> "محدودیت ${PersianFormat.digits(limitKmh)}"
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

        // v3.7.0: تابلوی گرد محدودیت سرعت (سفید با حاشیهٔ قرمز، عدد تیره) در گوشهٔ بالا-راست
        if (sign) {
            val sr = min(w, h) * 0.2f
            val sx = w - sr - dp(1f)
            val sy = sr + dp(1f)
            fillPaint.color = Color.WHITE
            canvas.drawCircle(sx, sy, sr, fillPaint)
            strokePaint.shader = null
            strokePaint.color = Color.parseColor("#D32F2F")
            strokePaint.strokeWidth = sr * 0.2f
            canvas.drawCircle(sx, sy, sr - sr * 0.1f, strokePaint)
            val lt = PersianFormat.digits(limitKmh.coerceIn(0, 999))
            textPaint.color = Color.parseColor("#1A1A1A")
            textPaint.textSize = sr * (if (lt.length >= 3) 0.72f else 0.9f)
            drawSpeedDigits(canvas, lt, sx, sy)
        }
    }

    private val inkRect = android.graphics.Rect()
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    /**
     * ارقام سرعت یکی‌یکی و چپ‌به‌راست رسم می‌شوند تا مرکز عمودی «جوهر» روی مرکز دایره بنشیند.
     * v3.1: «۰» یک بیضیِ توخالیِ درشت (نه بیضیِ توپرِ ریز v3.0 که مثل نقطه دیده می‌شد) — هندسه در
     * [SpeedDigits] و تست‌شده در SpeedDigitsTest؛ tools/render_speed_digits.py همان را در CI رندر می‌کند.
     */
    private fun drawSpeedDigits(canvas: Canvas, text: String, cx: Float, cy: Float) {
        val size = textPaint.textSize
        textPaint.style = Paint.Style.FILL_AND_STROKE
        textPaint.strokeWidth = size * 0.018f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.getTextBounds("۸", 0, 1, inkRect)
        val inkH = inkRect.height().toFloat().coerceAtLeast(1f)
        val baseline = cy + inkH / 2f - inkRect.bottom
        val inkMidY = baseline + inkRect.top + inkH / 2f
        for (slot in SpeedDigits.layout(text, size, cx) { textPaint.measureText(it.toString()) }) {
            if (slot.isZero) {
                val r = SpeedDigits.ring(slot, size, inkMidY)
                ringPaint.color = textPaint.color
                ringPaint.strokeWidth = r.stroke
                canvas.drawOval(r.left, r.top, r.right, r.bottom, ringPaint)
            } else {
                canvas.drawText(slot.ch.toString(), slot.x, baseline, textPaint)
            }
        }
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.style = Paint.Style.FILL
    }
}
