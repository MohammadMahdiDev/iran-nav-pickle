package ir.mahdi.irannav

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.os.Process
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * ثبت آفلاین خطاهای مدیریت‌نشده (uncaught) در `filesDir/last_crash.txt` و
 * نمایش گزارش در اجرای بعدی، پیش از هر راه‌اندازی سنگین MapLibre.
 */
object CrashLogger {

    const val CRASH_FILE = "last_crash.txt"
    private const val VIEWED_FILE = "last_crash_viewed.txt"

    fun crashFile(context: Context): File = File(context.filesDir, CRASH_FILE)

    const val NONFATAL_FILE = "nonfatal.log"

    /** v3.5: خطای غیرکشنده (مثل شکست پخش کلیپ صوتی) در `filesDir/nonfatal.log` (حداکثر ~۶۴KB، قدیمی‌ها دور ریخته می‌شوند). */
    @Synchronized
    fun logNonFatal(context: Context, tag: String, t: Throwable) {
        try {
            val f = File(context.filesDir, NONFATAL_FILE)
            if (f.isFile && f.length() > 64 * 1024) f.writeText(f.readText().takeLast(32 * 1024))
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            f.appendText("$ts [$tag] ${t.javaClass.simpleName}: ${t.message}\n")
        } catch (_: Throwable) {
        }
    }

    /** نصب هندلر سراسری. خطا را می‌نویسد و سپس به هندلر پیش‌فرض سیستم می‌سپارد. */
    @Synchronized
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is CrashHandler) return
        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(app, previous))
    }

    private class CrashHandler(
        private val app: Context,
        private val previous: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            try {
                val report = formatReport(
                    throwable = throwable,
                    threadName = thread.name,
                    versionLine = versionLine(app),
                    deviceLine = deviceLine(),
                    timeMs = System.currentTimeMillis()
                )
                val f = crashFile(app)
                f.parentFile?.mkdirs()
                f.writeText(report)
            } catch (_: Throwable) {
                // خودِ ثبت خطا هرگز نباید جلوی هندلر پیش‌فرض را بگیرد
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    /** متن گزارش خطای قبلی را برمی‌گرداند و فایل را به‌عنوان «نمایش‌داده‌شده» کنار می‌گذارد. */
    fun consumePreviousCrash(context: Context): String? {
        return try {
            val f = crashFile(context)
            if (!f.isFile) return null
            val text = f.readText()
            try {
                File(context.filesDir, VIEWED_FILE).writeText(text)
                f.delete()
            } catch (_: Throwable) {
            }
            text.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * ساخت متن گزارش. خالص و تست‌پذیر (بدون وابستگی به Context/Build).
     */
    fun formatReport(
        throwable: Throwable,
        threadName: String,
        versionLine: String,
        deviceLine: String,
        timeMs: Long
    ): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timeMs))
        return buildString {
            append("زمان: ").append(ts).append('\n')
            append("نسخه: ").append(versionLine).append('\n')
            append("دستگاه: ").append(deviceLine).append('\n')
            append("ریس: ").append(threadName).append('\n')
            append("---- stack trace ----\n")
            append(sw.toString())
        }
    }

    private fun versionLine(context: Context): String = try {
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        val name = pi.versionName ?: "?"
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pi.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pi.versionCode.toLong()
        }
        "$name ($code)"
    } catch (_: Throwable) {
        "?"
    }

    private fun deviceLine(): String =
        "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    /** دیالوگ ساده و قابل‌کپی «گزارش خطای قبلی». هر خطایی در نمایش آن بی‌صدا نادیده گرفته می‌شود. */
    fun showPreviousCrashDialog(context: Context, report: String) {
        try {
            val density = context.resources.displayMetrics.density
            val pad = (14 * density).toInt()
            val tv = TextView(context)
            tv.text = report
            tv.setTextIsSelectable(true)
            tv.typeface = Typeface.MONOSPACE
            tv.textSize = 11.5f
            tv.setPadding(pad, pad, pad, pad)

            val scroll = ScrollView(context)
            scroll.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (300 * density).toInt()
            )
            scroll.addView(
                tv,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )

            val dlg = AlertDialog.Builder(context, R.style.IranNavDialog)
                .setTitle("گزارش خطای قبلی")
                .setView(scroll)
                .setPositiveButton("بستن", null)
                .setNeutralButton("کپی", null)
                .create()
            dlg.setOnShowListener {
                dlg.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener {
                    try {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("iran-nav crash", report))
                        Toast.makeText(context, "گزارش خطا کپی شد", Toast.LENGTH_SHORT).show()
                    } catch (_: Throwable) {
                    }
                }
            }
            dlg.show()
        } catch (_: Throwable) {
        }
    }
}
