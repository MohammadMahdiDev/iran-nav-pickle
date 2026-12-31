package ir.mahdi.irannav.core

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * محافظ کرش فوق‌سبک و کاملاً آفلاین (بدون اینترنت، بدون کتابخانه، بدون سرویس) — همان الگوی car-launcher.
 *  • [install] ابتدای `MainActivity.onCreate` صدا زده می‌شود و `Thread.setDefaultUncaughtExceptionHandler` می‌نشاند.
 *  • استثنای کنترل‌نشده در `filesDir/last_crash.txt` نوشته می‌شود و رفتار قبلی سیستم ادامه پیدا می‌کند.
 *  • در اجرای بعدی دیالوگ «گزارش خطای قبلی» نشان داده می‌شود.
 */
object CrashLogger {

    @Volatile
    private var installed = false

    @Volatile
    private var dialogHandledThisProcess = false

    fun crashFile(context: Context): File = File(context.applicationContext.filesDir, CrashReport.FILE_NAME)

    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        try {
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    write(app, thread, throwable)
                } catch (_: Throwable) {
                }
                if (previous != null) {
                    previous.uncaughtException(thread, throwable)
                } else {
                    android.os.Process.killProcess(android.os.Process.myPid())
                    kotlin.system.exitProcess(10)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun write(context: Context, thread: Thread, throwable: Throwable) {
        val sw = StringWriter()
        val pw = PrintWriter(sw)
        throwable.printStackTrace(pw)
        pw.flush()

        val version = try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
        } catch (_: Throwable) {
            "?"
        }
        val model = (listOfNotNull(Build.MANUFACTURER, Build.MODEL).joinToString(" ")).trim()
        val text = CrashReport.format(
            versionName = version,
            sdkInt = Build.VERSION.SDK_INT,
            release = Build.VERSION.RELEASE ?: "?",
            model = model,
            threadName = thread.name ?: "?",
            timeMillis = System.currentTimeMillis(),
            trace = sw.toString()
        )

        val file = crashFile(context)
        val tmp = File(file.parentFile, file.name + ".tmp")
        try {
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(text, Charsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Throwable) {
            try {
                file.writeText(text, Charsets.UTF_8)
            } catch (_: Throwable) {
            }
        }
    }

    fun read(context: Context): String? = try {
        val file = crashFile(context)
        if (!file.isFile) null else file.readText(Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
    } catch (_: Throwable) {
        null
    }

    fun clear(context: Context) {
        try {
            crashFile(context).delete()
        } catch (_: Throwable) {
        }
    }

    fun takeReportForDialog(context: Context): String? {
        if (dialogHandledThisProcess) return null
        val text = read(context) ?: return null
        dialogHandledThisProcess = true
        return text
    }

    fun releaseDialogAttempt() {
        dialogHandledThisProcess = false
    }
}
