package ir.mahdi.irannav.core

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * دانلود جریانی بستهٔ استان از گیت‌هاب (فقط برای دریافت manifest و بسته‌های استان).
 * هیچ اطلاعات مکانی ارسال نمی‌شود؛ فقط درخواست GET ساده به آدرس‌های ثابت مخزن.
 */
object ProvinceDownloader {
    private const val UA = "IranNav/1.0 (Android; offline-map-downloader)"
    private const val MAX_REDIRECTS = 6

    class CancelledException : Exception("دانلود لغو شد")

    private fun open(url: String, connectTimeoutMs: Int = 15000, readTimeoutMs: Int = 25000): HttpURLConnection {
        var current = url
        for (i in 0 until MAX_REDIRECTS) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "*/*")
            }
            val code = conn.responseCode
            if (code in intArrayOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw java.io.IOException("ریدایرکت بدون مقصد")
                current = if (loc.startsWith("http://") || loc.startsWith("https://")) {
                    loc
                } else {
                    val base = URL(current)
                    URL(base.protocol, base.host, base.port, loc).toString()
                }
                continue
            }
            if (code != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                throw java.io.IOException("پاسخ سرور: $code")
            }
            return conn
        }
        throw java.io.IOException("تعداد ریدایرکت‌ها بیش از حد مجاز")
    }

    /** دریافت متن (manifest.json) با محدودیت حجم ۴ مگابایت */
    fun fetchText(url: String, maxBytes: Int = 4 * 1024 * 1024): String {
        val conn = open(url)
        try {
            conn.inputStream.use { ins ->
                val buf = ByteArray(16 * 1024)
                val out = java.io.ByteArrayOutputStream()
                while (true) {
                    val n = ins.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) throw java.io.IOException("حجم فهرست بیش از حد مجاز است")
                }
                return String(out.toByteArray(), Charsets.UTF_8)
            }
        } finally {
            conn.disconnect()
        }
    }

    /** دانلود جریانی به فایل موقت با گزارش پیشرفت؛ خروجی: تعداد بایت‌های نوشته‌شده */
    fun downloadToFile(
        url: String,
        dest: File,
        expectedBytes: Long = 0L,
        onProgress: (done: Long, total: Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): Long {
        dest.parentFile?.mkdirs()
        val conn = open(url, readTimeoutMs = 30000)
        try {
            val total = if (expectedBytes > 0) expectedBytes else conn.contentLengthLong.takeIf { it > 0 } ?: -1L
            var done = 0L
            var lastReport = 0L
            conn.inputStream.use { ins ->
                FileOutputStream(dest).use { fos ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (isCancelled()) throw CancelledException()
                        val n = ins.read(buf)
                        if (n < 0) break
                        fos.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 150) {
                            lastReport = now
                            onProgress(done, total)
                        }
                    }
                    fos.flush()
                }
            }
            onProgress(done, total)
            return done
        } catch (e: Throwable) {
            try { dest.delete() } catch (_: Throwable) {}
            throw e
        } finally {
            conn.disconnect()
        }
    }
}
