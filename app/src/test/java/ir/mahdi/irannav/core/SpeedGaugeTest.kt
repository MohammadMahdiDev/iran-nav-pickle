package ir.mahdi.irannav.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * تست‌های هندسهٔ سرعت‌سنج ۲٫۲٫۰: عدد سرعت (۱ تا ۳ رقم، ۰ تا ۲۴۰) باید همیشه با حاشیهٔ واضح
 * داخل کمان بنشیند و هیچ‌وقت بیرون نزند.
 */
class SpeedGaugeTest {

    /** عرض هر رقم فارسی Vazirmatn Bold نسبت به اندازهٔ فونت (از روی جدول advance فونت) */
    private val digitAdvance = mapOf(
        '۰' to 0.442f, '۱' to 0.309f, '۲' to 0.543f, '۳' to 0.679f, '۴' to 0.591f,
        '۵' to 0.610f, '۶' to 0.507f, '۷' to 0.609f, '۸' to 0.609f, '۹' to 0.499f
    )

    private fun widthAt(text: String, size: Float): Float =
        text.sumOf { (digitAdvance[it] ?: 0.6f).toDouble() }.toFloat() * size

    private fun fitted(text: String): Pair<Float, Float> {
        val base = SpeedGauge.baseNumSize(text.length)
        val size = SpeedGauge.fitNumSize(base, widthAt(text, base))
        return size to widthAt(text, size)
    }

    @Test
    fun gaugeStaysInsideDesignBox_withoutClippingHalo() {
        assertTrue(SpeedGauge.fitsInsideDesign())
        assertTrue(SpeedGauge.CX - SpeedGauge.OUTER_EXTENT >= 0f)
        assertTrue(SpeedGauge.CX + SpeedGauge.OUTER_EXTENT <= SpeedGauge.DESIGN_W)
        assertTrue(SpeedGauge.CY - SpeedGauge.OUTER_EXTENT >= 0f)
        // شعاع تازه از ۶۲ بزرگ‌تر شده تا قطر داخلی برای عدد بازتر شود
        assertTrue(SpeedGauge.RADIUS > 62f)
        assertTrue(SpeedGauge.INNER_RADIUS > 62f)
    }

    @Test
    fun everySpeed0to240_fitsInsideRingWithClearance() {
        var minClearance = Float.MAX_VALUE
        var worst = ""
        for (kmh in 0..SpeedGauge.MAX_KMH) {
            val text = PersianFormat.digits(kmh)
            assertTrue("حداکثر ۳ رقم", text.length <= 3)
            val (size, width) = fitted(text)
            val clearance = SpeedGauge.clearance(width, size)
            if (clearance < minClearance) {
                minClearance = clearance
                worst = "$text (size=$size, width=$width)"
            }
            assertTrue("عدد $text با فاصلهٔ $clearance از کمان رد شد ($worst)", clearance >= SpeedGauge.MIN_CLEARANCE)
            // لبهٔ داخلی کمان واقعاً نزدیک‌تر از خود کمان است
            assertTrue(clearance < SpeedGauge.INNER_RADIUS)
        }
        println("کمترین حاشیه: $minClearance برای $worst")
    }

    @Test
    fun twoDigitNumber_is62px_andThreeDigitIs46px() {
        // دو رقم «۷۸» (مثل ماکاپ): ۶۲px و بدون کوچک‌شدن
        val (s78, w78) = fitted("۷۸")
        assertEquals(62f, s78, 0.01f)
        assertTrue(w78 <= SpeedGauge.NUM_MAX_WIDTH)
        // سه رقم: همیشه ۴۶px یا کمتر
        for (text in listOf("۱۰۰", "۱۸۰", "۲۰۰", "۲۳۸", "۲۴۰")) {
            val (s3, w3) = fitted(text)
            assertTrue("$text باید ≤ ۴۶ باشد", s3 <= 46.01f)
            assertTrue(w3 <= SpeedGauge.NUM_MAX_WIDTH + 0.01f)
        }
        // عدد ۱۲۰ (سه رقم) باید از حاشیهٔ امن برخوردار باشد
        val (s180, w180) = fitted("۱۸۰")
        assertTrue(SpeedGauge.clearance(w180, s180) >= 16f)
    }

    @Test
    fun fitNumSize_shrinksOnlyWhenWiderThanLimit() {
        assertEquals(62f, SpeedGauge.fitNumSize(62f, 70f), 0.001f)
        assertEquals(62f, SpeedGauge.fitNumSize(62f, SpeedGauge.NUM_MAX_WIDTH), 0.001f)
        assertEquals(
            62f * SpeedGauge.NUM_MAX_WIDTH / 124f,
            SpeedGauge.fitNumSize(62f, 124f),
            0.001f
        )
        // عرض نامعتبر (صفر یا منفی) اندازه را خراب نمی‌کند
        assertEquals(46f, SpeedGauge.fitNumSize(46f, 0f), 0.001f)
        assertEquals(46f, SpeedGauge.fitNumSize(46f, -5f), 0.001f)
    }

    @Test
    fun baseline_centersInkVerticallyOnCircleCenter() {
        for (size in listOf(62f, 46f, 40f)) {
            val baseline = SpeedGauge.baselineFor(SpeedGauge.CY, size)
            val top = baseline - SpeedGauge.INK_TOP_RATIO * size
            val bottom = baseline + SpeedGauge.INK_BOTTOM_RATIO * size
            val topGap = SpeedGauge.CY - top     // فاصلهٔ لبهٔ بالا از مرکز
            val bottomGap = bottom - SpeedGauge.CY // فاصلهٔ لبهٔ پایین از مرکز
            assertTrue("عدد ${size}px عمودی وسط نیست", abs(topGap - bottomGap) < 0.01f)
            assertTrue(topGap > 0f && bottomGap > 0f)
            // جوهر عدد کامل داخل لبهٔ داخلی کمان است (بالا و پایین)
            assertTrue(top - (SpeedGauge.CY - SpeedGauge.INNER_RADIUS) >= SpeedGauge.MIN_CLEARANCE)
            assertTrue((SpeedGauge.CY + SpeedGauge.INNER_RADIUS) - bottom >= SpeedGauge.MIN_CLEARANCE)
        }
    }

    @Test
    fun labelsSitInBottomGap_belowNumber() {
        val numBottom = SpeedGauge.CY + SpeedGauge.inkHalfHeight(SpeedGauge.NUM_SIZE_2)
        assertTrue(SpeedGauge.UNIT_CY > numBottom + 10f)
        assertTrue(SpeedGauge.STATUS_CY > SpeedGauge.UNIT_CY + 12f)
        assertTrue(SpeedGauge.STATUS_CY + 8f <= SpeedGauge.DESIGN_H)
        // دهانهٔ باز پایین کمان بالاتر از برچسب واحد تمام می‌شود
        val arcEndY = SpeedGauge.CY + SpeedGauge.RADIUS * kotlin.math.sin(Math.toRadians(32.0)).toFloat()
        assertTrue(arcEndY < SpeedGauge.UNIT_CY)
        assertFalse(SpeedGauge.UNIT_CY > SpeedGauge.DESIGN_H)
    }
}
