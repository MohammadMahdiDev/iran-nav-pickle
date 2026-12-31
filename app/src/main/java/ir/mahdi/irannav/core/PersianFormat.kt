package ir.mahdi.irannav.core

import java.util.Locale

/** تبدیل ارقام و قالب‌بندی فارسی — بدون وابستگی به Android (تست‌پذیر با JUnit). */
object PersianFormat {
    private val FA_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    private const val DECIMAL_SEP = '٫' // U+066B
    private const val THOUSANDS_SEP = '٬' // U+066C

    fun digits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(
                when {
                    ch in '0'..'9' -> FA_DIGITS[ch - '0']
                    ch in '\u0660'..'\u0669' -> FA_DIGITS[ch - '\u0660']
                    ch in '\u06F0'..'\u06F9' -> FA_DIGITS[ch - '\u06F0']
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    fun digits(value: Int): String = digits(value.toString())
    fun digits(value: Long): String = digits(value.toString())

    /** عدد اعشاری با جداکنندهٔ اعشار فارسی، مثل ۱۲٫۴ */
    fun decimal(value: Double, places: Int = 1): String {
        val safe = if (value.isNaN() || value.isInfinite() || value < 0) 0.0 else value
        val s = String.format(Locale.US, "%.${places.coerceIn(0, 3)}f", safe)
        return digits(s.replace('.', DECIMAL_SEP))
    }

    /** عدد صحیح با جداکنندهٔ هزارگان فارسی، مثل ۱٬۲۳۴ */
    fun grouped(value: Long): String {
        val neg = value < 0
        val raw = Math.abs(value).toString()
        val sb = StringBuilder()
        for ((i, ch) in raw.withIndex()) {
            if (i > 0 && (raw.length - i) % 3 == 0) sb.append(THOUSANDS_SEP)
            sb.append(ch)
        }
        return (if (neg) "-" else "") + digits(sb.toString())
    }

    /** ساعت با ارقام فارسی؛ ۲۴ ساعته */
    fun clock(hour: Int, minute: Int): String {
        val h = ((hour % 24) + 24) % 24
        val m = ((minute % 60) + 60) % 60
        return digits(String.format(Locale.US, "%02d:%02d", h, m))
    }

    /** سرعت گرد شده به عدد صحیح */
    fun speedKmh(value: Double): String = digits(Math.round(value.coerceIn(0.0, 999.0)))

    /** مسافت با واحد مناسب فارسی: «۴۵۰ متر» یا «۲٫۴ کیلومتر» */
    fun distance(meters: Double): String {
        val m = if (meters.isNaN() || meters < 0) 0.0 else meters
        return if (m < 1000.0) {
            digits(Math.round(m.coerceAtLeast(0.0))) + " متر"
        } else {
            decimal(m / 1000.0, 1) + " کیلومتر"
        }
    }

    /** زمان به دقیقه: «۶ دقیقه» یا «۱ ساعت و ۵ دقیقه» */
    fun duration(minutes: Int): String {
        val m = minutes.coerceAtLeast(0)
        if (m < 60) return digits(m) + " دقیقه"
        val h = m / 60
        val rem = m % 60
        return if (rem == 0) digits(h) + " ساعت" else digits(h) + " ساعت و " + digits(rem) + " دقیقه"
    }

    /** حجم فایل: مگابایت یا کیلوبایت */
    fun bytesLabel(bytes: Long): String {
        val b = bytes.coerceAtLeast(0)
        return if (b < 1024L * 1024L) {
            digits(Math.round(b / 1024.0)) + " کیلوبایت"
        } else {
            decimal(b / (1024.0 * 1024.0), 1) + " مگابایت"
        }
    }
}
