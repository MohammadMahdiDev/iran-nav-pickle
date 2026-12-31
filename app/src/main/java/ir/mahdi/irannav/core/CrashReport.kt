package ir.mahdi.irannav.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * قالب متن «گزارش خطای آفلاین» — بدون هیچ وابستگی به Android تا در تست‌های JUnit هم قابل بررسی باشد.
 * وقتی استثنای کنترل‌نشده‌ای رخ دهد، متن stack trace با سرصفحهٔ کوتاه فارسی در
 * `filesDir/last_crash.txt` نوشته می‌شود و در اجرای بعدی در دیالوگ ساده دیده می‌شود.
 * هیچ چیزی به هیچ جایی ارسال نمی‌شود.
 */
object CrashReport {
    const val FILE_NAME = "last_crash.txt"
    const val MAX_CHARS = 6000

    fun format(
        versionName: String,
        sdkInt: Int,
        release: String,
        model: String,
        threadName: String,
        timeMillis: Long,
        trace: String
    ): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timeMillis))
        val body = buildString {
            append("گزارش خطای مسیریاب آفلاین ایران\n")
            append("نسخه: ").append(versionName.ifBlank { "?" }).append('\n')
            append("زمان: ").append(stamp).append('\n')
            append("دستگاه: ").append(model.ifBlank { "?" })
                .append(" — اندروید ").append(release.ifBlank { "?" })
                .append(" (API ").append(sdkInt).append(")\n")
            append("رشته: ").append(threadName.ifBlank { "?" }).append('\n')
            append("---- stack trace ----\n")
            append(trace.trimEnd())
        }
        return fit(body)
    }

    fun fit(text: String): String =
        if (text.length <= MAX_CHARS) text else text.substring(0, MAX_CHARS) + "\n… (ادامه بریده شد)"
}
