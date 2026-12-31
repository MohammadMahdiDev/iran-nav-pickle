package ir.mahdi.irannav.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import ir.mahdi.irannav.core.PersianFormat
import ir.mahdi.irannav.core.SpeedGauge
import ir.mahdi.irannav.core.ThemePalette
import ir.mahdi.irannav.core.ThemeLogic

/**
 * سرعت‌سنج فوق‌نرم: همان هندسهٔ مرکزچین اثبات‌شدهٔ SpeedGauge (۱۶۴×۱۶۶) از car-launcher
 * که برای همهٔ اعداد ۰..۲۴۰ حاشیهٔ امن داخل دایره را تضمین می‌کند.
 */
class SpeedGaugeView(ctx: Context) : View(ctx) {

    var palette: ThemePalette = ThemeLogic.NIGHT
        set(value) { field = value; invalidate() }

    var speedKmh: Double = 0.0
        set(value) { field = value.coerceIn(0.0, SpeedGauge.MAX_KMH.toDouble()); invalidate() }

    var statusText: String = ""
        set(value) { field = value; invalidate() }

    private val density = ctx.resources.displayMetrics.density
    private val bold: Typeface = UiKit.typeface(ctx, true)
    private val regular: Typeface = UiKit.typeface(ctx, false)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 1f || h <= 1f) return
        val p = palette
        val s = Math.min(w / SpeedGauge.DESIGN_W, h / SpeedGauge.DESIGN_H)
        canvas.save()
        canvas.translate((w - SpeedGauge.DESIGN_W * s) / 2f, (h - SpeedGauge.DESIGN_H * s) / 2f)
        canvas.scale(s, s)

        val cx = SpeedGauge.CX
        val cy = SpeedGauge.CY
        val r = SpeedGauge.RADIUS
        val ringR = 79f

        // بدنهٔ شیشه‌ای دایره‌ای
        fillPaint.shader = LinearGradient(cx, cy - ringR, cx, cy + ringR, p.cardPressed, p.panelSolid, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, ringR, fillPaint)
        fillPaint.shader = null
        strokePaint.color = p.cardBorder
        strokePaint.strokeWidth = 1.4f
        canvas.drawCircle(cx, cy, ringR, strokePaint)

        // درجه‌ها
        val a0 = 135f
        val a1 = 405f
        for (v in 0..SpeedGauge.MAX_KMH step 20) {
            val a = Math.toRadians((a0 + (a1 - a0) * v / SpeedGauge.MAX_KMH).toDouble())
            val major = v % 60 == 0
            val rOut = r - 8f
            val rIn = rOut - (if (major) 6.5f else 4.0f)
            strokePaint.color = withAlpha(p.textSecondary, if (major) 140 else 70)
            strokePaint.strokeWidth = if (major) 1.5f else 0.9f
            canvas.drawLine(
                cx + rOut * Math.cos(a).toFloat(), cy + rOut * Math.sin(a).toFloat(),
                cx + rIn * Math.cos(a).toFloat(), cy + rIn * Math.sin(a).toFloat(), strokePaint
            )
        }

        // کمان زمینه
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        strokePaint.color = p.track
        strokePaint.strokeWidth = SpeedGauge.TRACK_STROKE
        canvas.drawArc(rect, a0, a1 - a0, false, strokePaint)

        // کمان پیشرفت
        val frac = (speedKmh / SpeedGauge.MAX_KMH).toFloat().coerceIn(0f, 1f)
        val sweep = (a1 - a0) * frac
        if (sweep > 0.5f) {
            strokePaint.color = withAlpha(p.accent, 90)
            strokePaint.strokeWidth = SpeedGauge.ARC_STROKE + 4f
            canvas.drawArc(rect, a0, sweep, false, strokePaint)
            strokePaint.color = p.accent
            strokePaint.strokeWidth = SpeedGauge.ARC_STROKE
            canvas.drawArc(rect, a0, sweep, false, strokePaint)
            // هالهٔ نوک کمان
            val tipA = Math.toRadians((a0 + sweep).toDouble())
            val tx = cx + r * Math.cos(tipA).toFloat()
            val ty = cy + r * Math.sin(tipA).toFloat()
            fillPaint.color = withAlpha(p.accent, 80)
            canvas.drawCircle(tx, ty, SpeedGauge.TIP_HALO_RADIUS, fillPaint)
            fillPaint.color = 0xFFFFF1DE.toInt()
            canvas.drawCircle(tx, ty, SpeedGauge.TIP_CORE_RADIUS, fillPaint)
        }

        // عدد سرعت با هندسهٔ مرکزچین SpeedGauge
        val text = PersianFormat.speedKmh(speedKmh)
        textPaint.typeface = bold
        val base = SpeedGauge.baseNumSize(text.length)
        textPaint.textSize = base
        val measured = textPaint.measureText(text)
        val size = SpeedGauge.fitNumSize(base, measured)
        textPaint.textSize = size
        textPaint.color = p.textPrimary
        canvas.drawText(text, cx, SpeedGauge.baselineFor(cy, size), textPaint)

        // واحد
        textPaint.typeface = regular
        textPaint.textSize = 9.6f
        textPaint.color = p.textSecondary
        canvas.drawText("کیلومتر بر ساعت", cx, SpeedGauge.UNIT_CY + 3f, textPaint)

        // وضعیت کوچک (قفل ماهواره / بدون GPS)
        if (statusText.isNotEmpty()) {
            textPaint.textSize = 8.8f
            textPaint.color = if (statusText.contains("قفل") || statusText.contains("ماهواره")) p.ok else p.accent
            canvas.drawText(statusText, cx, SpeedGauge.STATUS_CY + 2f, textPaint)
        }
        canvas.restore()
    }

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)
}
