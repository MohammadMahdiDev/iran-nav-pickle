package ir.mahdi.irannav.core

enum class DisplayMode { AUTO, CAR, PHONE }
enum class LayoutKind { CAR, PHONE }

data class LayoutSpec(
    val kind: LayoutKind,
    val gaugeSizeDp: Int,
    val controlButtonDp: Int,
    val zoomButtonDp: Int,
    val marginDp: Int,
    val gapDp: Int,
    val topChipHeightDp: Int,
    val bottomBarHeightDp: Int,
    val bigTouchTargets: Boolean,
    val showRightControlColumn: Boolean,
    val dockText: Boolean,
    val mapPitchDeg: Double
)

/**
 * تشخیص حالت خودرو/گوشی از یک APK واحد + اندازه‌های چیدمان.
 * خودرو: صفحهٔ پهن افقی (مثل مانیتور ۱۰۲۴×۶۰۰) با دکمه‌های درشت. گوشی: عمودی و مناسب یک‌دست.
 */
object LayoutMode {

    fun resolve(displayMode: DisplayMode, widthDp: Int, heightDp: Int): LayoutKind {
        return when (displayMode) {
            DisplayMode.CAR -> LayoutKind.CAR
            DisplayMode.PHONE -> LayoutKind.PHONE
            DisplayMode.AUTO -> {
                // خودرو: صفحهٔ افقی پهن با نسبت متعارف (مثل ۱۰۲۴×۶۰۰ یا ۶۸۳×۴۰۰dp).
                // گوشی عمودی و گوشی افقی خیلی کشیده (۲۱:۹) حالت گوشی می‌مانند.
                val aspect = if (heightDp > 0) widthDp.toDouble() / heightDp else 0.0
                if (widthDp >= 600 && heightDp >= 360 && widthDp > heightDp && aspect <= 2.0) LayoutKind.CAR
                else LayoutKind.PHONE
            }
        }
    }

    fun parseMode(raw: String?): DisplayMode = when (raw) {
        "car" -> DisplayMode.CAR
        "phone" -> DisplayMode.PHONE
        else -> DisplayMode.AUTO
    }

    fun modeKey(mode: DisplayMode): String = when (mode) {
        DisplayMode.CAR -> "car"
        DisplayMode.PHONE -> "phone"
        DisplayMode.AUTO -> "auto"
    }

    fun spec(kind: LayoutKind): LayoutSpec = when (kind) {
        LayoutKind.CAR -> LayoutSpec(
            kind = LayoutKind.CAR,
            gaugeSizeDp = 148,
            controlButtonDp = 56,
            zoomButtonDp = 56,
            marginDp = 18,
            gapDp = 12,
            topChipHeightDp = 42,
            bottomBarHeightDp = 66,
            bigTouchTargets = true,
            showRightControlColumn = true,
            dockText = true,
            mapPitchDeg = 40.0
        )
        LayoutKind.PHONE -> LayoutSpec(
            kind = LayoutKind.PHONE,
            gaugeSizeDp = 112,
            controlButtonDp = 46,
            zoomButtonDp = 44,
            marginDp = 12,
            gapDp = 8,
            topChipHeightDp = 36,
            bottomBarHeightDp = 58,
            bigTouchTargets = false,
            showRightControlColumn = true,
            dockText = false,
            mapPitchDeg = 36.0
        )
    }

    fun resolveSpec(displayMode: DisplayMode, widthDp: Int, heightDp: Int): LayoutSpec =
        spec(resolve(displayMode, widthDp, heightDp))
}
