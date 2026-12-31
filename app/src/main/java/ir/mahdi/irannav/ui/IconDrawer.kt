package ir.mahdi.irannav.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * آیکن‌های خطی ۲۴×۲۴ که مستقیماً با Canvas رسم می‌شوند (بدون فونت آیکن یا drawable اضافه).
 * همه آیکن‌ها هم‌سبک پیش‌نمایش‌های تأییدشده هستند.
 */
object IconDrawer {

    fun draw(canvas: Canvas, name: String, cx: Float, cy: Float, sizePx: Float, color: Int, strokeDp: Float = 1.8f) {
        val s = sizePx / 24f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = strokeDp * s
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fill = Paint(p).apply { style = Paint.Style.FILL }
        canvas.save()
        canvas.translate(cx - 12f * s, cy - 12f * s)
        canvas.scale(s, s)

        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = canvas.drawLine(x1, y1, x2, y2, p)
        fun path(build: (Path) -> Unit) {
            val pt = Path()
            build(pt)
            canvas.drawPath(pt, p)
        }
        fun circle(x: Float, y: Float, r: Float, filled: Boolean = false) =
            canvas.drawCircle(x, y, r, if (filled) fill else p)

        when (name) {
            "layers" -> {
                path { it.moveTo(12f, 3f); it.lineTo(3f, 7.8f); it.lineTo(12f, 12.6f); it.lineTo(21f, 7.8f); it.close() }
                path { it.moveTo(3f, 12.2f); it.lineTo(12f, 17f); it.lineTo(21f, 12.2f) }
                path { it.moveTo(3f, 16.4f); it.lineTo(12f, 21.2f); it.lineTo(21f, 16.4f) }
            }
            "locate" -> {
                circle(12f, 12f, 6.2f)
                line(12f, 2.5f, 12f, 5.5f); line(12f, 18.5f, 12f, 21.5f)
                line(2.5f, 12f, 5.5f, 12f); line(18.5f, 12f, 21.5f, 12f)
                circle(12f, 12f, 1.7f, true)
            }
            "plus" -> { line(12f, 5.5f, 12f, 18.5f); line(5.5f, 12f, 18.5f, 12f) }
            "minus" -> line(5.5f, 12f, 18.5f, 12f)
            "download" -> {
                line(12f, 4f, 12f, 14.5f)
                path { it.moveTo(7.8f, 10.4f); it.lineTo(12f, 14.6f); it.lineTo(16.2f, 10.4f) }
                line(5f, 19.5f, 19f, 19.5f)
            }
            "search" -> { circle(11f, 11f, 6.4f); line(15.8f, 15.8f, 20.5f, 20.5f) }
            "trash" -> {
                line(4.5f, 7f, 19.5f, 7f)
                path { it.moveTo(9.5f, 7f); it.lineTo(9.5f, 4.8f); it.lineTo(14.5f, 4.8f); it.lineTo(14.5f, 7f) }
                path { it.moveTo(6.8f, 7f); it.lineTo(7.7f, 19.2f); it.lineTo(16.3f, 19.2f); it.lineTo(17.2f, 7f) }
                line(10.2f, 10.8f, 10.2f, 16.2f); line(13.8f, 10.8f, 13.8f, 16.2f)
            }
            "refresh" -> {
                path { it.addArc(RectF(4.5f, 4.5f, 19.5f, 19.5f), -60f, 300f) }
                path { it.moveTo(19.5f, 4.5f); it.lineTo(19.5f, 8.5f); it.lineTo(15.5f, 8.5f) }
            }
            "check" -> path { it.moveTo(5f, 12.6f); it.lineTo(9.6f, 17.2f); it.lineTo(19f, 7.4f) }
            "x" -> { line(6.5f, 6.5f, 17.5f, 17.5f); line(17.5f, 6.5f, 6.5f, 17.5f) }
            "back" -> path { it.moveTo(14.5f, 5.5f); it.lineTo(8f, 12f); it.lineTo(14.5f, 18.5f) }
            "home" -> {
                path { it.moveTo(4f, 11.2f); it.lineTo(12f, 4f); it.lineTo(20f, 11.2f) }
                path { it.moveTo(6.2f, 9.8f); it.lineTo(6.2f, 19.5f); it.lineTo(17.8f, 19.5f); it.lineTo(17.8f, 9.8f) }
                path { it.moveTo(10f, 19.5f); it.lineTo(10f, 14.2f); it.lineTo(14f, 14.2f); it.lineTo(14f, 19.5f) }
            }
            "compass" -> {
                circle(12f, 12f, 8.5f)
                val pt = Path()
                pt.moveTo(15.5f, 8.5f); pt.lineTo(13.5f, 13.5f); pt.lineTo(8.5f, 15.5f); pt.lineTo(10.5f, 10.5f); pt.close()
                canvas.drawPath(pt, fill)
            }
            "map" -> {
                path { it.moveTo(9f, 4.5f); it.lineTo(3.5f, 6.6f); it.lineTo(3.5f, 19.6f); it.lineTo(9f, 17.4f); it.lineTo(15f, 19.5f); it.lineTo(20.5f, 17.4f); it.lineTo(20.5f, 4.4f); it.lineTo(15f, 6.6f); it.close() }
                line(9f, 4.5f, 9f, 17.4f); line(15f, 6.6f, 15f, 19.5f)
            }
            "settings" -> {
                circle(12f, 12f, 3.2f)
                circle(12f, 12f, 7.2f)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val x1 = 12f + 7.2f * Math.cos(a).toFloat()
                    val y1 = 12f + 7.2f * Math.sin(a).toFloat()
                    val x2 = 12f + 9.6f * Math.cos(a).toFloat()
                    val y2 = 12f + 9.6f * Math.sin(a).toFloat()
                    line(x1, y1, x2, y2)
                }
            }
            "record" -> {
                circle(12f, 12f, 8.2f)
                line(12f, 8f, 12f, 16f); line(8f, 12f, 16f, 12f)
            }
            "warning" -> {
                path { it.moveTo(12f, 3.5f); it.lineTo(21f, 19.5f); it.lineTo(3f, 19.5f); it.close() }
                line(12f, 9.5f, 12f, 14.5f); circle(12f, 17f, 0.9f, true)
            }
            "camera" -> {
                // دوربین سرعت: بدنه + عدسی + پایه
                path { it.addRoundRect(RectF(4f, 7f, 17.5f, 15f), 2.2f, 2.2f, Path.Direction.CW) }
                circle(10.2f, 11f, 2.5f)
                path { it.moveTo(17.5f, 9f); it.lineTo(20.5f, 7.5f); it.lineTo(20.5f, 13f); it.lineTo(17.5f, 12f) }
                line(10.5f, 15f, 10.5f, 19f); line(6f, 19f, 15f, 19f)
            }
            "bump" -> {
                // دست‌انداز: برآمدگی جاده + خودرو/مثلث هشدار
                path { it.moveTo(2.5f, 17.5f); it.lineTo(7.5f, 17.5f); it.quadTo(12f, 8.5f, 16.5f, 17.5f); it.lineTo(21.5f, 17.5f) }
                line(2.5f, 20f, 21.5f, 20f)
                path { it.moveTo(12f, 3.5f); it.lineTo(14.8f, 8.5f); it.lineTo(9.2f, 8.5f); it.close() }
            }
            "speed" -> {
                // کیلومترشمار ساده
                path { it.addArc(RectF(3.5f, 5f, 20.5f, 22f), 180f, 180f) }
                line(12f, 14f, 16.5f, 9f)
                circle(12f, 14f, 1.3f, true)
            }
            "pin" -> {
                path { it.moveTo(12f, 21.2f); it.cubicTo(12f, 21.2f, 18.2f, 15.5f, 18.2f, 10.5f); it.cubicTo(18.2f, 7f, 15.15f, 4.3f, 12f, 4.3f); it.cubicTo(8.85f, 4.3f, 5.8f, 7f, 5.8f, 10.5f); it.cubicTo(5.8f, 15.5f, 12f, 21.2f, 12f, 21.2f); it.close() }
                circle(12f, 10.3f, 2.1f)
            }
            "chevron" -> path { it.moveTo(6f, 15f); it.lineTo(12f, 9f); it.lineTo(18f, 15f) }
            "back_rtl" -> path { it.moveTo(9.5f, 5.5f); it.lineTo(16f, 12f); it.lineTo(9.5f, 18.5f) }
            "cube" -> {
                // مکعب ایزومتریک دکمهٔ «۲٫۵ بعدی»
                path { it.moveTo(12f, 2.8f); it.lineTo(20.5f, 7.4f); it.lineTo(20.5f, 16.6f); it.lineTo(12f, 21.2f); it.lineTo(3.5f, 16.6f); it.lineTo(3.5f, 7.4f); it.close() }
                path { it.moveTo(3.5f, 7.4f); it.lineTo(12f, 12f); it.lineTo(20.5f, 7.4f) }
                line(12f, 12f, 12f, 21.2f)
                path { it.moveTo(7.8f, 5.1f); it.lineTo(16.2f, 9.7f) }
            }
            "sat" -> {
                // ماهوارهٔ GPS
                circle(12f, 12f, 2.2f, true)
                path { it.addArc(RectF(7.5f, 7.5f, 16.5f, 16.5f), 200f, 80f) }
                path { it.addArc(RectF(7.5f, 7.5f, 16.5f, 16.5f), 20f, 80f) }
                path { it.addArc(RectF(4.8f, 4.8f, 19.2f, 19.2f), 195f, 90f) }
                path { it.addArc(RectF(4.8f, 4.8f, 19.2f, 19.2f), 15f, 90f) }
            }
            "clock" -> { circle(12f, 12f, 8.3f); path { it.moveTo(12f, 7.2f); it.lineTo(12f, 12.2f); it.lineTo(15.2f, 14.2f) } }
            "volume" -> {
                path { it.moveTo(4f, 9.5f); it.lineTo(7.5f, 9.5f); it.lineTo(12f, 5.5f); it.lineTo(12f, 18.5f); it.lineTo(7.5f, 14.5f); it.lineTo(4f, 14.5f); it.close() }
                path { it.addArc(RectF(8f, 8f, 19f, 16f), -50f, 100f) }
                path { it.addArc(RectF(7f, 5f, 23f, 19f), -48f, 96f) }
            }
            "turn_right" -> path { it.moveTo(8.2f, 20.5f); it.lineTo(8.2f, 12f); it.quadTo(8.2f, 7f, 13.2f, 7f); it.lineTo(19.5f, 7f) }
            "sun" -> {
                circle(12f, 12f, 4.2f)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val x1 = 12f + 7.2f * Math.cos(a).toFloat()
                    val y1 = 12f + 7.2f * Math.sin(a).toFloat()
                    val x2 = 12f + 9.4f * Math.cos(a).toFloat()
                    val y2 = 12f + 9.4f * Math.sin(a).toFloat()
                    line(x1, y1, x2, y2)
                }
            }
            "moon" -> path {
                it.addArc(RectF(3.5f, 3.5f, 20.5f, 20.5f), 60f, 250f)
                it.addArc(RectF(8.5f, 0f, 22f, 16f), 150f, -220f)
            }
            "emb_tower" -> {
                // برج میلاد (تهران)
                line(12f, 2.8f, 12f, 6.2f)
                path { it.moveTo(9.6f, 10.5f); it.lineTo(10.8f, 8.4f); it.lineTo(13.2f, 8.4f); it.lineTo(14.4f, 10.5f); it.lineTo(13.2f, 12.4f); it.lineTo(10.8f, 12.4f); it.close() }
                path { it.moveTo(10.8f, 12.4f); it.lineTo(9.6f, 20.5f); it.lineTo(14.4f, 20.5f); it.lineTo(13.2f, 12.4f) }
                line(7.5f, 20.5f, 16.5f, 20.5f)
                line(10.6f, 15.5f, 13.4f, 15.5f)
            }
            "emb_dome" -> {
                // گنبد نقش جهان (اصفهان)
                path { it.moveTo(5.5f, 12f); it.cubicTo(6.5f, 7.5f, 9.5f, 5.5f, 12f, 3.8f); it.cubicTo(14.5f, 5.5f, 17.5f, 7.5f, 18.5f, 12f); it.close() }
                line(4f, 12.2f, 20f, 12.2f)
                path { it.moveTo(7f, 12.2f); it.lineTo(7f, 20f); it.lineTo(17f, 20f); it.lineTo(17f, 12.2f) }
                path { it.moveTo(10f, 20f); it.lineTo(10f, 16.2f); it.quadTo(12f, 13.8f, 14f, 16.2f); it.lineTo(14f, 20f) }
                line(5.5f, 6.2f, 5.5f, 20f); line(18.5f, 6.2f, 18.5f, 20f)
            }
            "emb_column" -> {
                // ستون‌های تخت جمشید (فارس)
                line(4.5f, 6.5f, 19.5f, 6.5f)
                line(7f, 6.5f, 7f, 18.5f); line(12f, 6.5f, 12f, 18.5f); line(17f, 6.5f, 17f, 18.5f)
                path { it.moveTo(5.5f, 5f); it.lineTo(8.5f, 5f); it.lineTo(8.5f, 6.5f); it.lineTo(5.5f, 6.5f) }
                path { it.moveTo(10.5f, 4.5f); it.lineTo(13.5f, 4.5f); it.lineTo(13.5f, 6.5f); it.lineTo(10.5f, 6.5f) }
                path { it.moveTo(15.5f, 5f); it.lineTo(18.5f, 5f); it.lineTo(18.5f, 6.5f); it.lineTo(15.5f, 6.5f) }
                line(4.5f, 18.5f, 19.5f, 18.5f); line(3f, 20.5f, 21f, 20.5f)
            }
            "emb_shrine" -> {
                // حرم امام رضا (خراسان رضوی)
                line(5f, 4f, 5f, 20f); line(19f, 4f, 19f, 20f)
                path { it.moveTo(6.8f, 12f); it.cubicTo(7.5f, 7.8f, 10f, 6.2f, 12f, 5f); it.cubicTo(14f, 6.2f, 16.5f, 7.8f, 17.2f, 12f); it.close() }
                line(6.5f, 12.2f, 17.5f, 12.2f)
                path { it.moveTo(7.5f, 12.2f); it.lineTo(7.5f, 20f); it.lineTo(16.5f, 20f); it.lineTo(16.5f, 12.2f) }
                path { it.moveTo(10.5f, 20f); it.lineTo(10.5f, 16.5f); it.quadTo(12f, 14.5f, 13.5f, 16.5f); it.lineTo(13.5f, 20f) }
                circle(12f, 4.2f, 0.9f, true)
            }
            "emb_mountain" -> {
                // البرز (کوه)
                path { it.moveTo(2.5f, 20f); it.lineTo(8.5f, 8f); it.lineTo(12f, 13f); it.lineTo(15.5f, 6.5f); it.lineTo(21.5f, 20f); it.close() }
                path { it.moveTo(8.5f, 8f); it.lineTo(7.2f, 11.2f); it.lineTo(9.8f, 11.2f); it.close() }
                path { it.moveTo(15.5f, 6.5f); it.lineTo(14.2f, 10f); it.lineTo(16.8f, 10f); it.close() }
                line(12.5f, 20f, 12.5f, 22f)
            }
            "emb_wave" -> {
                // مازندران (دریا و خورشید)
                circle(16.5f, 6.5f, 2.4f)
                path { it.moveTo(2.5f, 14f); it.quadTo(5f, 11.5f, 7.5f, 14f); it.quadTo(10f, 16.5f, 12.5f, 14f); it.quadTo(15f, 11.5f, 17.5f, 14f); it.quadTo(19.5f, 16f, 21.5f, 14f) }
                path { it.moveTo(2.5f, 18.5f); it.quadTo(5f, 16f, 7.5f, 18.5f); it.quadTo(10f, 21f, 12.5f, 18.5f); it.quadTo(15f, 16f, 17.5f, 18.5f); it.quadTo(19.5f, 20.5f, 21.5f, 18.5f) }
            }
            "emb_palm" -> {
                // نخل خوزستان
                path { it.moveTo(12f, 21f); it.quadTo(11.2f, 15f, 12f, 10f) }
                path { it.moveTo(12f, 10f); it.quadTo(8f, 6.5f, 4.5f, 8.5f) }
                path { it.moveTo(12f, 10f); it.quadTo(16f, 6.5f, 19.5f, 8.5f) }
                path { it.moveTo(12f, 10f); it.quadTo(8.5f, 4f, 6f, 4.5f) }
                path { it.moveTo(12f, 10f); it.quadTo(15.5f, 4f, 18f, 4.5f) }
                path { it.moveTo(12f, 10f); it.quadTo(12f, 5.5f, 12f, 3.5f) }
                line(8f, 21f, 16f, 21f)
            }
            "emb_badgir" -> {
                // بادگیر یزد
                path { it.moveTo(7f, 20f); it.lineTo(7f, 8f); it.lineTo(17f, 8f); it.lineTo(17f, 20f); it.close() }
                line(7f, 12f, 17f, 12f)
                line(10f, 8f, 10f, 20f); line(14f, 8f, 14f, 20f)
                path { it.moveTo(5f, 8f); it.lineTo(9.5f, 8f); it.lineTo(9.5f, 5.5f); it.lineTo(7f, 5.5f); it.close() }
                path { it.moveTo(14.5f, 8f); it.lineTo(19f, 8f); it.lineTo(17f, 5.5f); it.lineTo(14.5f, 5.5f); it.close() }
                line(4f, 20f, 20f, 20f)
            }
            "emb_leaf" -> {
                // شالیزار گیلان
                path { it.moveTo(4f, 20f); it.quadTo(12f, 17f, 19f, 20f) }
                path { it.moveTo(12f, 19f); it.quadTo(8f, 10f, 5f, 6f); it.quadTo(12f, 7f, 12f, 19f) }
                path { it.moveTo(12f, 19f); it.quadTo(16f, 10f, 19f, 6f); it.quadTo(12f, 7f, 12f, 19f) }
                line(12f, 19f, 12f, 8f)
            }
            else -> circle(12f, 12f, 6f)
        }
        canvas.restore()
    }

    /** نشان وکتور استان‌های شاخص برای فهرست ۳۱ استان؛ بقیه آیکن نقشه می‌گیرند */
    fun emblemFor(provinceId: String): String = when (provinceId) {
        "tehran" -> "emb_tower"
        "isfahan" -> "emb_dome"
        "fars" -> "emb_column"
        "razavi-khorasan" -> "emb_shrine"
        "alborz" -> "emb_mountain"
        "mazandaran" -> "emb_wave"
        "khuzestan" -> "emb_palm"
        "yazd" -> "emb_badgir"
        "gilan" -> "emb_leaf"
        else -> "map"
    }
}
