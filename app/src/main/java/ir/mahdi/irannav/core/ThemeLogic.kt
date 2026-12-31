package ir.mahdi.irannav.core

enum class ThemeMode { AUTO, NIGHT, DAY }
enum class ThemeKind { NIGHT, DAY }

/** پالت رنگی «طراحی هارک» — شب: زمین سرمه‌ای-مشکی + طلایی-مسی #EAB58E / روز: شنی-کرم بدون خیرگی */
data class ThemePalette(
    val kind: ThemeKind,
    val bgTop: Int,
    val bgBottom: Int,
    val cardFill: Int,
    val cardBorder: Int,
    val cardPressed: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textTertiary: Int,
    val accent: Int,
    val accentDeep: Int,
    val accentInk: Int,
    val divider: Int,
    val track: Int,
    val ok: Int,
    val danger: Int,
    val scrim: Int,
    val panelSolid: Int,
    // نقشه
    val groundTop: Int,
    val groundBottom: Int,
    val roadFreewayFill: Int,
    val roadFreewayCasing: Int,
    val roadPrimaryFill: Int,
    val roadPrimaryCasing: Int,
    val roadSecondaryFill: Int,
    val roadSecondaryCasing: Int,
    val roadLocalFill: Int,
    val roadLocalCasing: Int,
    val roadCenterLine: Int,
    val parkFill: Int,
    val parkStroke: Int,
    val waterFill: Int,
    val labelPrimary: Int,
    val labelSecondary: Int,
    val labelMinor: Int,
    val labelHalo: Int,
    val routeCore: Int,
    val routeGlow: Int,
    val routeCasing: Int,
    val vehicleLight: Int,
    val vehicleDark: Int,
    val vehicleRim: Int,
    // عناصر هارک
    val cameraRed: Int,
    val hazardAmber: Int,
    val quickLight: Int,
    val quickDark: Int,
    val quickInk: Int,
    val buttonFill: Int,
    val buttonBorder: Int,
    val gaugeFill: Int,
    val badgeText: Int
)

object ThemeLogic {
    const val DAY_START_MINUTES = 6 * 60 + 30
    const val DAY_END_MINUTES = 18 * 60 + 30

    fun parseMode(raw: String?): ThemeMode = when (raw) {
        "day" -> ThemeMode.DAY
        "night" -> ThemeMode.NIGHT
        else -> ThemeMode.AUTO
    }

    fun modeKey(mode: ThemeMode): String = when (mode) {
        ThemeMode.DAY -> "day"
        ThemeMode.NIGHT -> "night"
        ThemeMode.AUTO -> "auto"
    }

    fun isDayTime(hour: Int, minute: Int): Boolean {
        val m = ((hour % 24) + 24) % 24 * 60 + ((minute % 60) + 60) % 60
        return m in DAY_START_MINUTES until DAY_END_MINUTES
    }

    fun resolve(mode: ThemeMode, hour: Int, minute: Int): ThemeKind = when (mode) {
        ThemeMode.DAY -> ThemeKind.DAY
        ThemeMode.NIGHT -> ThemeKind.NIGHT
        ThemeMode.AUTO -> if (isDayTime(hour, minute)) ThemeKind.DAY else ThemeKind.NIGHT
    }

    val NIGHT = ThemePalette(
        kind = ThemeKind.NIGHT,
        bgTop = 0xFF0A0E15.toInt(), bgBottom = 0xFF070A10.toInt(),
        cardFill = 0xD914171D.toInt(), cardBorder = 0x33F6D9C2, cardPressed = 0xFF20242C.toInt(),
        textPrimary = 0xFFF4F0EA.toInt(), textSecondary = 0xFFA9A59D.toInt(), textTertiary = 0xFF7E786F.toInt(),
        accent = 0xFFEAB58E.toInt(), accentDeep = 0xFFC98A56.toInt(), accentInk = 0xFF1B120B.toInt(),
        divider = 0x1FFFFFFF, track = 0x24FFFFFF,
        ok = 0xFF7FD9A8.toInt(), danger = 0xFFE9A08C.toInt(), scrim = 0xA8000000.toInt(),
        panelSolid = 0xF214161B.toInt(),
        groundTop = 0xFF1A2029.toInt(), groundBottom = 0xFF0B0E14.toInt(),
        roadFreewayFill = 0xFF5E6675.toInt(), roadFreewayCasing = 0xFF0E1219.toInt(),
        roadPrimaryFill = 0xFF555D6B.toInt(), roadPrimaryCasing = 0xFF0E1219.toInt(),
        roadSecondaryFill = 0xFF4C5462.toInt(), roadSecondaryCasing = 0xFF0D1118.toInt(),
        roadLocalFill = 0xFF414855.toInt(), roadLocalCasing = 0xFF0C1016.toInt(),
        roadCenterLine = 0xFF8E96A4.toInt(),
        parkFill = 0xFF123B2B.toInt(), parkStroke = 0xFF1E5C44.toInt(), waterFill = 0xFF0E3140.toInt(),
        labelPrimary = 0xFFF4F0EA.toInt(), labelSecondary = 0xFFD9D5CE.toInt(),
        labelMinor = 0xFFB9B5AE.toInt(), labelHalo = 0xFF0B0E14.toInt(),
        routeCore = 0xFFFFB866.toInt(), routeGlow = 0xFFF19A45.toInt(), routeCasing = 0xFF3A2A1A.toInt(),
        vehicleLight = 0xFFFFE7CC.toInt(), vehicleDark = 0xFFD08E5C.toInt(), vehicleRim = 0xFFFFF9F2.toInt(),
        cameraRed = 0xFFD9483B.toInt(), hazardAmber = 0xFFF0B24A.toInt(),
        quickLight = 0xFFF2C9A2.toInt(), quickDark = 0xFFC98A56.toInt(), quickInk = 0xFF1B120B.toInt(),
        buttonFill = 0xE614171D.toInt(), buttonBorder = 0x2EF6D9C2, gaugeFill = 0xFF0E1117.toInt(),
        badgeText = 0xFFFFFFFF.toInt()
    )

    val DAY = ThemePalette(
        kind = ThemeKind.DAY,
        bgTop = 0xFFF4EFE8.toInt(), bgBottom = 0xFFE6DCD0.toInt(),
        cardFill = 0xE6FFFDFA.toInt(), cardBorder = 0x331A1410, cardPressed = 0xF2FFFFFF.toInt(),
        textPrimary = 0xFF211A14.toInt(), textSecondary = 0xFF5D5143.toInt(), textTertiary = 0xFF8B7F70.toInt(),
        accent = 0xFFA86440.toInt(), accentDeep = 0xFF8A4E2C.toInt(), accentInk = 0xFFFFFFFF.toInt(),
        divider = 0x1F1A1410, track = 0x1F1E1913,
        ok = 0xFF2F8F63.toInt(), danger = 0xFFB4472E.toInt(), scrim = 0x99000000.toInt(),
        panelSolid = 0xFAFBF8F2.toInt(),
        groundTop = 0xFFEFE6D8.toInt(), groundBottom = 0xFFDCCEB9.toInt(),
        roadFreewayFill = 0xFFFFFBF3.toInt(), roadFreewayCasing = 0xFFB79C77.toInt(),
        roadPrimaryFill = 0xFFFFFDF8.toInt(), roadPrimaryCasing = 0xFFC6B18F.toInt(),
        roadSecondaryFill = 0xFFFBF7EF.toInt(), roadSecondaryCasing = 0xFFC9B695.toInt(),
        roadLocalFill = 0xFFFFFDF8.toInt(), roadLocalCasing = 0xFFCFBE9F.toInt(),
        roadCenterLine = 0xFFB7A587.toInt(),
        parkFill = 0xFFCDE0B4.toInt(), parkStroke = 0xFF9FBE86.toInt(), waterFill = 0xFFA9CBDB.toInt(),
        labelPrimary = 0xFF241A11.toInt(), labelSecondary = 0xFF35291C.toInt(),
        labelMinor = 0xFF544434.toInt(), labelHalo = 0xFFFBF6ED.toInt(),
        routeCore = 0xFFE39A55.toInt(), routeGlow = 0xFFC0763A.toInt(), routeCasing = 0xFFFFFFFF.toInt(),
        vehicleLight = 0xFFC17045.toInt(), vehicleDark = 0xFF8F4F2C.toInt(), vehicleRim = 0xFFFFFFFF.toInt(),
        cameraRed = 0xFFC8402F.toInt(), hazardAmber = 0xFFD9942B.toInt(),
        quickLight = 0xFFB97A4B.toInt(), quickDark = 0xFF8E5A31.toInt(), quickInk = 0xFFFFFFFF.toInt(),
        buttonFill = 0xE6FFFDFA.toInt(), buttonBorder = 0x261A1410, gaugeFill = 0xFFF9F4EA.toInt(),
        badgeText = 0xFFFFFFFF.toInt()
    )

    fun palette(kind: ThemeKind): ThemePalette = if (kind == ThemeKind.DAY) DAY else NIGHT
}
