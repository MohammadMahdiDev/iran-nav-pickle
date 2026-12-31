package ir.mahdi.irannav.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HazardAlertTest {
    private val lat = 35.7000
    private val lon = 51.4000

    private fun north(meters: Double): GeoPoint = Geo.destination(lat, lon, 0.0, meters)
    private fun south(meters: Double): GeoPoint = Geo.destination(lat, lon, 180.0, meters)

    @Test
    fun hazardAheadWithinRange_isWarnedWithPersianPillText() {
        val p = north(90.0)
        val warnings = HazardAlert.evaluate(
            lat, lon, headingDeg = 0.0, speedKmh = 40.0,
            hazards = listOf(Hazard(HazardKind.BUMP, "", p.lat, p.lon)),
            cameras = emptyList(), manualPoints = emptyList()
        )
        assertEquals(1, warnings.size)
        val w = warnings[0]
        assertEquals("hazard", w.source)
        assertEquals(90.0, w.distanceM, 4.0)
        assertTrue(HazardAlert.text(w).contains("متری"))
        assertTrue(HazardAlert.text(w).contains("سرعت‌گیر"))
        assertTrue(HazardAlert.pillText(w).startsWith("دست‌انداز | "))
        assertTrue(HazardAlert.pillText(w).endsWith("متر"))
        assertFalse(HazardAlert.isCamera(w))
    }

    @Test
    fun hazardBehindIsIgnored_whenMovingWithHeading_butShownWhenStopped() {
        val p = south(80.0)
        val moving = HazardAlert.evaluate(
            lat, lon, headingDeg = 0.0, speedKmh = 30.0,
            hazards = listOf(Hazard(HazardKind.BUMP, "", p.lat, p.lon)),
            cameras = emptyList(), manualPoints = emptyList()
        )
        assertTrue("پشت سر نباید هنگام حرکت هشدار بدهد", moving.isEmpty())
        val stopped = HazardAlert.evaluate(
            lat, lon, headingDeg = 0.0, speedKmh = 0.0,
            hazards = listOf(Hazard(HazardKind.BUMP, "", p.lat, p.lon)),
            cameras = emptyList(), manualPoints = emptyList()
        )
        assertEquals(1, stopped.size)
        val noHeading = HazardAlert.evaluate(
            lat, lon, headingDeg = null, speedKmh = 30.0,
            hazards = listOf(Hazard(HazardKind.BUMP, "", p.lat, p.lon)),
            cameras = emptyList(), manualPoints = emptyList()
        )
        assertEquals(1, noHeading.size)
    }

    @Test
    fun thresholdsAndSortingNearestFirst() {
        val near = north(50.0)
        val far = north(300.0)
        val cameraPos = north(320.0)
        val warnings = HazardAlert.evaluate(
            lat, lon, headingDeg = 0.0, speedKmh = 50.0,
            hazards = listOf(
                Hazard(HazardKind.TABLE, "", far.lat, far.lon), // ۳۰۰ متر > ۲۲۰ → بیرون
                Hazard(HazardKind.BUMP, "", near.lat, near.lon)
            ),
            cameras = listOf(Camera(CameraKind.FIXED, 60, "", cameraPos.lat, cameraPos.lon)),
            manualPoints = emptyList()
        )
        assertEquals(2, warnings.size)
        assertEquals("hazard", warnings[0].source)
        assertTrue(warnings[0].distanceM < warnings[1].distanceM)
        assertEquals("camera", warnings[1].source)
        val camText = HazardAlert.pillText(warnings[1])
        assertTrue("متن قرص دوربین باید محدودیت ۶۰ را نشان دهد: $camText", camText.startsWith("دوربین ۶۰ | "))
        assertTrue(HazardAlert.isCamera(warnings[1]))
        assertTrue(HazardAlert.text(warnings[1]).contains("محدودیت ۶۰"))
    }

    @Test
    fun cameraBeyond500mIsIgnored_andManualPointsAreIncluded() {
        val p = north(600.0)
        val none = HazardAlert.evaluate(lat, lon, 0.0, 40.0, emptyList(), listOf(Camera(CameraKind.FIXED, 80, "", p.lat, p.lon)), emptyList())
        assertTrue(none.isEmpty())
        val mh = north(110.0)
        val mc = north(260.0)
        val manual = listOf(
            ManualPoint(1, MANUAL_KIND_HAZARD, mh.lat, mh.lon, 1000L),
            ManualPoint(2, MANUAL_KIND_CAMERA, mc.lat, mc.lon, 2000L)
        )
        val warnings = HazardAlert.evaluate(lat, lon, 0.0, 40.0, emptyList(), emptyList(), manual)
        assertEquals(2, warnings.size)
        assertTrue(warnings.all { it.source == "manual" })
        assertTrue(warnings[0].title.contains("ثبت دستی"))
        assertTrue(warnings[0].distanceM < warnings[1].distanceM)
        assertTrue(warnings[1].title.contains("دوربین"))
    }

    @Test
    fun atMostThreeWarnings() {
        val hazards = (1..6).map { Hazard(HazardKind.BUMP, "", north(it * 10.0).lat, north(it * 10.0).lon) }
        val w = HazardAlert.evaluate(lat, lon, 0.0, 30.0, hazards, emptyList(), emptyList())
        assertEquals(HazardAlert.MAX_WARNINGS, w.size)
    }
}
