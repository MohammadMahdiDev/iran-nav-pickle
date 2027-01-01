package ir.mahdi.irannav.core

/**
 * چیدمان ارقام عدد سرعت (بدون وابستگی به Canvas تا در JUnit تست شود).
 *
 * v3.1: «۰» فارسی وزیرمتن یک حلقهٔ ریزِ پایین‌نشسته است و v3.0 آن را با بیضی «توپرِ» کوچک
 * عوض کرده بود که روی گوشی مثل یک نقطهٔ سفید دیده می‌شد. اکنون «۰» همیشه (تنها یا وسط عدد)
 * یک بیضیِ توخالی درشت با ضخامت خطِ برابر با ساقهٔ «۱» وزیرمتن بولد رسم می‌شود؛ ارتفاع ≈ ۷۵٪
 * ارتفاع جوهر «۸» و وسط عمودی آن روی وسط جوهر ارقام. همهٔ اندازه‌ها نسبت به textSize هستند.
 * ثابت‌ها را tools/render_speed_digits.py با regex از همین فایل می‌خواند (یک منبع حقیقت).
 */
object SpeedDigits {
    const val ZERO = '۰'
    const val ZERO_OUTER_W = 0.40f   // پهنای بیرونی بیضی / textSize
    const val ZERO_OUTER_H = 0.50f   // ارتفاع بیرونی بیضی / textSize (۸ ≈ 0.67)
    const val ZERO_STROKE = 0.11f    // ضخامت خط / textSize (ساقهٔ ۱ ≈ 0.12)
    const val ZERO_ADVANCE = 0.56f   // پیشروی افقی «۰» / textSize

    data class Slot(val ch: Char, val x: Float, val advance: Float) {
        val isZero get() = ch == ZERO
    }

    /** بیضیِ خطِ مرکزیِ حلقه (برای drawOval با Paint.Style.STROKE) */
    data class Ring(val left: Float, val top: Float, val right: Float, val bottom: Float, val stroke: Float)

    /** ارقام را چپ‌به‌راست و وسط‌چین حول cx می‌چیند؛ measure پیشروی هر رقمِ غیرصفر را می‌دهد. */
    fun layout(text: String, textSize: Float, cx: Float, measure: (Char) -> Float): List<Slot> {
        val adv = text.map { if (it == ZERO) ZERO_ADVANCE * textSize else measure(it) }
        var x = cx - adv.sum() / 2f
        return text.mapIndexed { i, ch -> Slot(ch, x, adv[i]).also { x += adv[i] } }
    }

    fun ring(slot: Slot, textSize: Float, inkMidY: Float): Ring {
        val s = ZERO_STROKE * textSize
        val w = ZERO_OUTER_W * textSize - s
        val h = ZERO_OUTER_H * textSize - s
        val cx = slot.x + slot.advance / 2f
        return Ring(cx - w / 2f, inkMidY - h / 2f, cx + w / 2f, inkMidY + h / 2f, s)
    }
}
