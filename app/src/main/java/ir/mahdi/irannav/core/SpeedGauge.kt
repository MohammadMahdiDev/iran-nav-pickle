package ir.mahdi.irannav.core

import kotlin.math.hypot
import kotlin.math.max

/**
 * هندسهٔ خالص سرعت‌سنج ۱۶۴×۱۶۶ (نسخهٔ ۲٫۲٫۰) — هم SpeedClusterView روی Canvas از همین اعداد
 * استفاده می‌کند و هم تست‌های JUnit (SpeedGaugeTest) درستی حاشیهٔ عدد و کمان را بررسی می‌کنند.
 *
 * هدف نسخهٔ ۲٫۲٫۰: عدد سرعت (۱، ۲ یا ۳ رقم، تا ۲۴۰) دقیقاً وسط دایره بنشیند و از لبهٔ داخلی کمان
 * حداقل [MIN_CLEARANCE] پیکسل فاصله داشته باشد؛ هیچ‌وقت روی کمان نیفتد یا بیرون نزند.
 */
object SpeedGauge {
    const val MAX_KMH = 240
    const val DESIGN_W = 164f
    const val DESIGN_H = 166f
    const val CX = 82f
    const val CY = 80f

    /**
     * شعاع کمان: از ۶۲ به ۷۰ باز شد (قطر داخلی ۱۱۹ → ۱۳۵) تا فضای عدد بزرگ‌تر شود،
     * ولی دورترین تزئین (هالهٔ نوک ۸٫۵px = R+8.5 = 78.5) هنوز داخل ۱۶۴×۱۶۶ می‌ماند.
     */
    const val RADIUS = 70f
    const val ARC_STROKE = 5f
    const val TRACK_STROKE = 4f
    const val TICK_INNER = 3.6f
    const val TICK_OUTER = 7.4f
    const val TICK_STROKE = 1.8f
    const val TIP_HALO_RADIUS = 8.5f
    const val TIP_CORE_RADIUS = 3.4f
    const val GLOW_WIDTH = 12f

    /** لبهٔ داخلی کمان (نزدیک‌ترین نقطهٔ کمان ضخیم به عدد) = ۶۷٫۵ */
    const val INNER_RADIUS = RADIUS - ARC_STROKE / 2f

    /** اندازهٔ عدد: ۱–۲ رقم ۶۲px، ۳ رقم ۴۶px (هنگام عبور از ۹۹ به ۱۰۰ یک‌باره کوچک می‌شود، نه پیوسته) */
    const val NUM_SIZE_2 = 62f
    const val NUM_SIZE_3 = 46f
    const val NUM_MAX_WIDTH = 88f

    /** نسبت‌های جوهر ارقام فارسی Vazirmatn Bold نسبت به اندازهٔ فونت (بالای کرسی / پایین کرسی) */
    const val INK_TOP_RATIO = 0.669f
    const val INK_BOTTOM_RATIO = 0.026f

    /** جابه‌جایی خط کرسی از مرکز: جوهر عدد عمودی دقیقاً روی [CY] وسط‌چین می‌شود */
    const val BASELINE_SHIFT_RATIO = (INK_TOP_RATIO - INK_BOTTOM_RATIO) / 2f // ۰٫۳۲۱۵

    /** حداقل فاصلهٔ لازم بین جوهر عدد و لبهٔ داخلی کمان */
    const val MIN_CLEARANCE = 12f

    /** جایگاه عمودی (مرکز) برچسب‌های زیر عدد — داخل دهانهٔ باز پایین کمان */
    const val UNIT_CY = 126f
    const val STATUS_CY = 149f

    fun baseNumSize(digitCount: Int): Float = if (digitCount >= 3) NUM_SIZE_3 else NUM_SIZE_2

    /** اگر عدد از [NUM_MAX_WIDTH] پهن‌تر شد خودکار کوچک‌تر می‌شود */
    fun fitNumSize(baseSize: Float, measuredWidthAtBase: Float): Float {
        if (measuredWidthAtBase <= 0f || measuredWidthAtBase <= NUM_MAX_WIDTH) return baseSize
        return baseSize * NUM_MAX_WIDTH / measuredWidthAtBase
    }

    /** اندازهٔ نهایی عدد با توجه به تعداد ارقام و اندازه‌گیری واقعی عرض متن */
    fun numberSizeFor(text: String, measure: (Float) -> Float): Float {
        val base = baseNumSize(text.length)
        return fitNumSize(base, measure(base))
    }

    /** خط کرسی‌ای که جوهر عدد را عمودی دقیقاً روی مرکز [cy] می‌نشاند */
    fun baselineFor(cy: Float, size: Float): Float = cy + BASELINE_SHIFT_RATIO * size

    /** نیم‌ارتفاع جوهر عدد (از مرکز تا لبهٔ بالا/پایین) */
    fun inkHalfHeight(size: Float): Float = (INK_TOP_RATIO + INK_BOTTOM_RATIO) / 2f * size

    /** دورترین فاصلهٔ نقاط جوهر عدد (گوشه‌های کادر جوهر) از مرکز دایره */
    fun cornerDistance(measuredWidth: Float, size: Float): Float =
        hypot(measuredWidth / 2f, inkHalfHeight(size))

    /** فاصلهٔ آزاد بین جوهر عدد و لبهٔ داخلی کمان (باید ≥ [MIN_CLEARANCE] باشد) */
    fun clearance(measuredWidth: Float, size: Float): Float = INNER_RADIUS - cornerDistance(measuredWidth, size)

    /** دورترین تزئین بیرون کمان (هالهٔ نوک یا درجه‌ها، هرکدام بزرگ‌تر بود) */
    val OUTER_EXTENT: Float = max(RADIUS + TIP_HALO_RADIUS, RADIUS + TICK_OUTER + TICK_STROKE / 2f)

    /** آیا کل گرافیک (کمان، هالهٔ نوک و درجه‌ها) بدون برش داخل کادر ۱۶۴×۱۶۶ می‌ماند؟ */
    fun fitsInsideDesign(): Boolean =
        CX - OUTER_EXTENT >= 0f && CX + OUTER_EXTENT <= DESIGN_W &&
            CY - OUTER_EXTENT >= 0f && CY + OUTER_EXTENT <= DESIGN_H
}
