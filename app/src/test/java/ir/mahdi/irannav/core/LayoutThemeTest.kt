package ir.mahdi.irannav.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutThemeTest {

    @Test
    fun autoMode_carHeadUnit1024x600_isCar_andHonorPhone_isPhone() {
        assertEquals(LayoutKind.CAR, LayoutMode.resolve(DisplayMode.AUTO, 1024, 600))
        assertEquals(LayoutKind.CAR, LayoutMode.resolve(DisplayMode.AUTO, 683, 400))
        assertEquals(LayoutKind.CAR, LayoutMode.resolve(DisplayMode.AUTO, 960, 540))
        assertEquals(LayoutKind.PHONE, LayoutMode.resolve(DisplayMode.AUTO, 390, 844))
        assertEquals(LayoutKind.PHONE, LayoutMode.resolve(DisplayMode.AUTO, 393, 877))
        // گوشی عمودی بزرگ (تبلت پرتره) نباید حالت خودرو بگیرد
        assertEquals(LayoutKind.PHONE, LayoutMode.resolve(DisplayMode.AUTO, 800, 1280))
        // گوشی افقی کوچک هم حالت خودرو نمی‌گیرد
        assertEquals(LayoutKind.PHONE, LayoutMode.resolve(DisplayMode.AUTO, 844, 390))
    }

    @Test
    fun manualOverride_alwaysWins() {
        assertEquals(LayoutKind.PHONE, LayoutMode.resolve(DisplayMode.PHONE, 1024, 600))
        assertEquals(LayoutKind.CAR, LayoutMode.resolve(DisplayMode.CAR, 390, 844))
        assertEquals(DisplayMode.AUTO, LayoutMode.parseMode(null))
        assertEquals(DisplayMode.AUTO, LayoutMode.parseMode("whatever"))
        assertEquals(DisplayMode.CAR, LayoutMode.parseMode("car"))
        assertEquals(DisplayMode.PHONE, LayoutMode.parseMode("phone"))
        assertEquals("car", LayoutMode.modeKey(DisplayMode.CAR))
    }

    @Test
    fun layoutSpec_carHasBigTouchTargets_phoneIsCompact() {
        val car = LayoutMode.spec(LayoutKind.CAR)
        val phone = LayoutMode.spec(LayoutKind.PHONE)
        assertTrue(car.bigTouchTargets)
        assertTrue(car.controlButtonDp >= 48)
        assertTrue(phone.controlButtonDp < car.controlButtonDp)
        assertTrue(car.gaugeSizeDp >= 140)
        assertTrue(phone.gaugeSizeDp < car.gaugeSizeDp)
        assertTrue(car.mapPitchDeg in 25.0..60.0)
        assertTrue(phone.mapPitchDeg in 25.0..60.0)
        assertEquals(LayoutKind.CAR, LayoutMode.resolveSpec(DisplayMode.AUTO, 1024, 600).kind)
        assertEquals(LayoutKind.PHONE, LayoutMode.resolveSpec(DisplayMode.AUTO, 390, 844).kind)
    }

    @Test
    fun themeAuto_before630IsNight_afterIsDay() {
        assertEquals(ThemeKind.NIGHT, ThemeLogic.resolve(ThemeMode.AUTO, 6, 29))
        assertEquals(ThemeKind.DAY, ThemeLogic.resolve(ThemeMode.AUTO, 6, 30))
        assertEquals(ThemeKind.DAY, ThemeLogic.resolve(ThemeMode.AUTO, 12, 0))
        assertEquals(ThemeKind.DAY, ThemeLogic.resolve(ThemeMode.AUTO, 18, 29))
        assertEquals(ThemeKind.NIGHT, ThemeLogic.resolve(ThemeMode.AUTO, 18, 30))
        assertEquals(ThemeKind.NIGHT, ThemeLogic.resolve(ThemeMode.AUTO, 0, 0))
        // انتخاب دستی بر ساعت غلبه دارد
        assertEquals(ThemeKind.DAY, ThemeLogic.resolve(ThemeMode.DAY, 2, 0))
        assertEquals(ThemeKind.NIGHT, ThemeLogic.resolve(ThemeMode.NIGHT, 12, 0))
    }

    @Test
    fun harkColors_matchObsidianGoldAndWarmOffWhiteNumbers() {
        val night = ThemeLogic.palette(ThemeKind.NIGHT)
        assertEquals(0xFFEAB58E.toInt(), night.accent)
        assertEquals(0xFFF4F0EA.toInt(), night.textPrimary)
        assertEquals(0xFFD9483B.toInt(), night.cameraRed)
        assertEquals(0xFFF0B24A.toInt(), night.hazardAmber)
        assertTrue(night.groundTop != night.groundBottom)
        assertTrue(night.roadFreewayFill != night.roadFreewayCasing)
        assertTrue(night.roadCenterLine != night.roadFreewayFill)
        val day = ThemeLogic.palette(ThemeKind.DAY)
        assertTrue(day.isLight())
        assertEquals(0xFFA86440.toInt(), day.accent)
        assertNotEquals(night.roadFreewayFill, day.roadFreewayFill)
        assertEquals(ThemeKind.DAY, ThemeLogic.palette(ThemeKind.DAY).kind)
    }

    private fun ThemePalette.isLight(): Boolean = kind == ThemeKind.DAY

    @Test
    fun crashReport_formatAndFit() {
        val longTrace = "x".repeat(9000)
        val text = CrashReport.format("1.0.0", 27, "8.1.0", "FYT UIS8141E", "main", 0L, longTrace)
        assertTrue(text.contains("مسیریاب آفلاین ایران"))
        assertTrue(text.contains("نسخه: 1.0.0"))
        assertTrue(text.contains("API 27"))
        assertTrue(text.length <= CrashReport.MAX_CHARS + 30)
        assertTrue(text.contains("بریده شد"))
        assertFalse(CrashReport.fit("short").contains("بریده"))
    }
}
