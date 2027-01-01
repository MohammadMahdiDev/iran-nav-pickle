package ir.mahdi.irannav.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import ir.mahdi.irannav.route.Maneuver

/**
 * v3.6.0: آیکن بزرگ مانور بنر ناوبری، کاملاً با Canvas (بدون تصویر). پیکان سفید/رنگ [fg] روی زمینهٔ گرد [bg].
 * پیچ‌ها با یک خط خمیده و سرپیکان؛ میدان با دایره و شمارهٔ خروجی؛ مقصد با پرچم/نقطه.
 * (رانندگی از راست؛ «راست» در تصویر سمت راست است و به RTL وابسته نیست.)
 */
class ManeuverIconView(context: Context) : View(context) {
    var maneuver: Maneuver = Maneuver.STRAIGHT
        set(v) { if (field != v) { field = v; invalidate() } }
    var exit: Int = 0
        set(v) { if (field != v) { field = v; invalidate() } }
    var fg: Int = 0xFFFFFFFF.toInt()
        set(v) { field = v; invalidate() }
    var bg: Int = 0xFF1F6FEB.toInt()
        set(v) { field = v; invalidate() }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val path = Path()

    fun set(m: Maneuver, exitNo: Int) { maneuver = m; exit = exitNo }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val s = minOf(w, h)
        val r = s * 0.24f
        fill.color = bg
        c.drawRoundRect(RectF(0f, 0f, w, h), r, r, fill)
        val cx = w / 2f; val cy = h / 2f
        val u = s / 100f
        stroke.color = fg; stroke.strokeWidth = 9f * u
        fill.color = fg
        when (maneuver) {
            Maneuver.STRAIGHT, Maneuver.DEPART -> arrow(c, cx, cy + 30 * u, cx, cy - 18 * u, u)
            Maneuver.RIGHT, Maneuver.LEFT -> turn(c, cx, cy, u, if (maneuver == Maneuver.RIGHT) 1f else -1f, 90f)
            Maneuver.SLIGHT_RIGHT, Maneuver.SLIGHT_LEFT -> turn(c, cx, cy, u, if (maneuver == Maneuver.SLIGHT_RIGHT) 1f else -1f, 45f)
            Maneuver.SHARP_RIGHT, Maneuver.SHARP_LEFT -> turn(c, cx, cy, u, if (maneuver == Maneuver.SHARP_RIGHT) 1f else -1f, 135f)
            Maneuver.UTURN -> uturn(c, cx, cy, u)
            Maneuver.ROUNDABOUT -> roundabout(c, cx, cy, u)
            Maneuver.ARRIVE -> arrive(c, cx, cy, u)
        }
    }

    /** خط از (x0,y0) به (x1,y1) و سرپیکان در انتها، رو به زاویهٔ خط */
    private fun arrow(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, u: Float) {
        c.drawLine(x0, y0, x1, y1, stroke)
        head(c, x1, y1, Math.atan2((y1 - y0).toDouble(), (x1 - x0).toDouble()), u)
    }

    private fun head(c: Canvas, x: Float, y: Float, ang: Double, u: Float) {
        val len = 20f * u; val half = 15f * u
        val bx = x - Math.cos(ang).toFloat() * len * 0.2f
        val by = y - Math.sin(ang).toFloat() * len * 0.2f
        val tipX = x + Math.cos(ang).toFloat() * len * 0.8f
        val tipY = y + Math.sin(ang).toFloat() * len * 0.8f
        val nx = -Math.sin(ang).toFloat(); val ny = Math.cos(ang).toFloat()
        path.reset()
        path.moveTo(tipX, tipY)
        path.lineTo(bx + nx * half, by + ny * half)
        path.lineTo(bx - nx * half, by - ny * half)
        path.close()
        c.drawPath(path, fill)
    }

    /** ساقه از پایین بالا می‌آید و با زاویهٔ [deg] به سمت [dir] (۱ راست، ۱- چپ) می‌پیچد */
    private fun turn(c: Canvas, cx: Float, cy: Float, u: Float, dir: Float, deg: Float) {
        val sx = cx - dir * 10 * u
        val baseY = cy + 32 * u
        val kneeY = cy + 2 * u
        path.reset()
        path.moveTo(sx, baseY)
        path.lineTo(sx, kneeY)
        val rad = Math.toRadians(deg.toDouble())
        // جهت خروج: از بالا (‎-y) به اندازهٔ deg به سمت dir
        val ex = Math.sin(rad).toFloat() * dir
        val ey = -Math.cos(rad).toFloat()
        val L = 28f * u
        val ctrlX = sx; val ctrlY = kneeY - 10 * u
        val endX = sx + ex * L; val endY = kneeY - 4 * u + ey * L * 0.9f
        path.quadTo(ctrlX, ctrlY, endX, endY)
        c.drawPath(path, stroke)
        head(c, endX, endY, Math.atan2(ey.toDouble(), ex.toDouble()), u)
    }

    private fun uturn(c: Canvas, cx: Float, cy: Float, u: Float) {
        // دور برگردان از چپ (رانندگی از راست): بالا می‌رود، به چپ برمی‌گردد و پایین می‌آید
        val right = cx + 12 * u; val left = cx - 14 * u
        path.reset()
        path.moveTo(right, cy + 32 * u)
        path.lineTo(right, cy - 6 * u)
        path.arcTo(RectF(left, cy - 6 * u - (right - left) / 2f, right, cy - 6 * u + (right - left) / 2f), 0f, -180f, false)
        path.lineTo(left, cy + 14 * u)
        c.drawPath(path, stroke)
        head(c, left, cy + 14 * u, Math.PI / 2, u)
    }

    private fun roundabout(c: Canvas, cx: Float, cy: Float, u: Float) {
        val rr = 17f * u
        val ccy = cy - 4 * u
        c.drawCircle(cx, ccy, rr, stroke)
        c.drawLine(cx, cy + 34 * u, cx, ccy + rr, stroke)
        // خروجی: شماره وسط دایره
        text.color = fg
        text.textSize = 20f * u
        val n = if (exit in 1..9) toFa(exit) else ""
        if (n.isNotEmpty()) c.drawText(n, cx, ccy + 7 * u, text)
        // پیکان کوچک خروج بالا-راست
        val ax = cx + rr * 0.72f; val ay = ccy - rr * 0.72f
        c.drawLine(ax, ay, ax + 14 * u, ay - 14 * u, stroke)
        head(c, ax + 14 * u, ay - 14 * u, -Math.PI / 4, u * 0.8f)
    }

    private fun arrive(c: Canvas, cx: Float, cy: Float, u: Float) {
        // نشانگر مقصد: قطره با نقطهٔ توخالی
        val top = cy - 30 * u
        path.reset()
        path.moveTo(cx, cy + 32 * u)
        path.cubicTo(cx - 34 * u, cy - 2 * u, cx - 22 * u, top, cx, top)
        path.cubicTo(cx + 22 * u, top, cx + 34 * u, cy - 2 * u, cx, cy + 32 * u)
        path.close()
        c.drawPath(path, fill)
        fill.color = bg
        c.drawCircle(cx, cy - 8 * u, 9 * u, fill)
        fill.color = fg
    }

    private fun toFa(n: Int): String = n.toString().map { if (it in '0'..'9') ('۰' + (it - '0')) else it }.joinToString("")
}
