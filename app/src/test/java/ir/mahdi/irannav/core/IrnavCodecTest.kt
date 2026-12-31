package ir.mahdi.irannav.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

class IrnavCodecTest {

    private fun sampleMap() = IrnavMap(
        version = 1,
        provinceId = "tehran",
        name = "تهران",
        minLat = 35.5, minLon = 51.0, maxLat = 35.9, maxLon = 51.6,
        roads = listOf(
            Road(RoadClass.PRIMARY, true, "خیابان ولیعصر", listOf(GeoPoint(35.70, 51.40), GeoPoint(35.71, 51.401), GeoPoint(35.72, 51.402))),
            Road(RoadClass.RESIDENTIAL, false, "", listOf(GeoPoint(35.7001, 51.4001), GeoPoint(35.7002, 51.4002)))
        ),
        areas = listOf(
            Area(AreaKind.GREEN, "پارک دانشجو", listOf(GeoPoint(35.701, 51.401), GeoPoint(35.702, 51.401), GeoPoint(35.702, 51.402), GeoPoint(35.701, 51.401))),
            Area(AreaKind.WATER, "", listOf(GeoPoint(35.70, 51.41), GeoPoint(35.701, 51.41), GeoPoint(35.701, 51.411), GeoPoint(35.70, 51.41)))
        ),
        places = listOf(Place("تهران", 1, 35.6892, 51.3890), Place("تجریش", 2, 35.80, 51.43)),
        hazards = listOf(Hazard(HazardKind.BUMP, "سرعت‌گیر", 35.705, 51.405), Hazard(HazardKind.TABLE, "", 35.706, 51.406)),
        cameras = listOf(Camera(CameraKind.FIXED, 60, "", 35.707, 51.407), Camera(CameraKind.AVERAGE, 80, "دوربین آزادراه", 35.708, 51.408))
    )

    @Test
    fun roundTrip_preservesEveryLayerAndPersianText() {
        val original = sampleMap()
        val out = ByteArrayOutputStream()
        IrnavCodec.write(original, out)
        val back = IrnavCodec.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals(original.copy(version = back.version), back)
        assertEquals("خیابان ولیعصر", back.roads[0].name)
        assertEquals(RoadClass.PRIMARY, back.roads[0].cls)
        assertTrue(back.roads[0].oneway)
        assertFalse(back.roads[1].oneway)
        assertEquals(2, back.areas.size)
        assertEquals(AreaKind.WATER, back.areas[1].kind)
        assertEquals("پارک دانشجو", back.areas[0].name)
        assertEquals(60, back.cameras[0].maxSpeedKmh)
        assertEquals(CameraKind.AVERAGE, back.cameras[1].kind)
        assertEquals("دوربین آزادراه", back.cameras[1].name)
        assertEquals(HazardKind.TABLE, back.hazards[1].kind)
        assertEquals(35.708, back.cameras[1].lat, 1e-6)
        assertEquals(51.408, back.cameras[1].lon, 1e-6)
        assertFalse(back.isEmpty())
    }

    @Test
    fun fileRoundTrip_andHeaderBounds() {
        val f = File.createTempFile("irnav-test", ".irnav")
        try {
            IrnavCodec.writeToFile(sampleMap(), f)
            val m = IrnavCodec.readFile(f)
            assertEquals("tehran", m.provinceId)
            assertTrue(m.contains(35.7, 51.4))
            assertFalse(m.contains(30.0, 51.4))
            assertTrue(m.pointCount >= 10)
        } finally {
            f.delete()
        }
    }

    @Test
    fun corruptedStream_isRejectedWithPersianMessage() {
        val junk = ByteArrayOutputStream().apply {
            java.util.zip.GZIPOutputStream(this).use { it.write("not-irnav".toByteArray()) }
        }.toByteArray()
        var msg = ""
        try {
            IrnavCodec.read(ByteArrayInputStream(junk))
        } catch (e: IllegalArgumentException) {
            msg = e.message ?: ""
        }
        assertTrue("پیام باید فارسی باشد: $msg", msg.contains("معتبر"))
    }

    @Test
    fun realSamplePackage_parsesAndHasSafetyLayers() {
        val f = File("../app/src/main/assets/sample-tehran.irnav").let { if (it.isFile) it else File("src/main/assets/sample-tehran.irnav") }
        assertTrue("بستهٔ نمونه باید در assets باشد", f.isFile)
        val m = IrnavCodec.readFile(f)
        assertEquals("sample-tehran", m.provinceId)
        assertTrue(m.roads.isNotEmpty())
        assertTrue(m.areas.isNotEmpty())
        assertTrue("دست‌انداز باید در بستهٔ نمونه باشد", m.hazards.isNotEmpty())
        assertTrue("دوربین سرعت باید در بستهٔ نمونه باشد", m.cameras.isNotEmpty())
        assertTrue(m.roads.any { it.name.contains("ولی") || it.name.contains("کارگر") || it.name.contains("آزادی") })
    }
}
