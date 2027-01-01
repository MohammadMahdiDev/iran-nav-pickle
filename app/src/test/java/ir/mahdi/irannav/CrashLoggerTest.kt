package ir.mahdi.irannav

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CrashLoggerTest {

    @Test
    fun formatReportIncludesHeaderAndFullStackTrace() {
        val root = IllegalStateException("ریشهٔ خطا")
        val ex = RuntimeException("خطای آزمایشی", root)
        val report = CrashLogger.formatReport(
            throwable = ex,
            threadName = "main",
            versionLine = "2.0.1 (20001)",
            deviceLine = "HONOR X9b · Android 14 (API 34)",
            timeMs = 1_767_225_600_000L
        )
        assertTrue(report.contains("زمان:"))
        assertTrue(report.contains("نسخه: 2.0.1 (20001)"))
        assertTrue(report.contains("دستگاه: HONOR X9b · Android 14 (API 34)"))
        assertTrue(report.contains("ریس: main"))
        assertTrue(report.contains("java.lang.RuntimeException: خطای آزمایشی"))
        assertTrue(report.contains("Caused by: java.lang.IllegalStateException: ریشهٔ خطا"))
        assertTrue(report.contains("CrashLoggerTest"))
    }

    @Test
    fun manifestKeepsAccessNetworkStateForMapLibre() {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        )
        val manifestFile = candidates.firstOrNull { it.isFile }
        assertNotNull("AndroidManifest.xml پیدا نشد (cwd=${File(".").absolutePath})", manifestFile)
        val lines = manifestFile!!.readLines()

        // ریشهٔ کرش ۲٫۰٫۰: حذف ACCESS_NETWORK_STATE باعث SecurityException در
        // ConnectivityManager.getActiveNetworkInfo() هنگام MapView.initializeMap می‌شد.
        val removed = lines.any {
            it.contains("ACCESS_NETWORK_STATE") && it.contains("tools:node=\"remove\"")
        }
        assertFalse("ACCESS_NETWORK_STATE نباید با tools:node=remove حذف شود", removed)

        val declared = lines.any {
            it.contains("<uses-permission") &&
                it.contains("android.permission.ACCESS_NETWORK_STATE") &&
                !it.contains("tools:node=\"remove\"")
        }
        assertTrue("ACCESS_NETWORK_STATE باید در مانیفست اعلام شده باشد", declared)
    }
}
