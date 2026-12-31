package ir.mahdi.irannav.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoProjectionTest {

    @Test
    fun haversineAndBearing_basicDirections() {
        // یک درجه عرض ≈ ۱۱۰٫۵ کیلومتر
        val d = Geo.distanceMeters(35.0, 51.0, 36.0, 51.0)
        assertTrue("فاصلهٔ یک درجه عرض: $d", d in 110000.0..111500.0)
        assertEquals(0.0, Geo.bearingDegrees(35.0, 51.0, 36.0, 51.0), 1.0)
        assertEquals(90.0, Geo.bearingDegrees(35.0, 51.0, 35.0, 52.0), 1.0)
        assertEquals(180.0, Geo.bearingDegrees(35.0, 51.0, 34.0, 51.0), 1.0)
        assertEquals(270.0, Geo.bearingDegrees(35.0, 51.0, 35.0, 50.0), 1.0)
        assertEquals(0.0, Geo.distanceMeters(35.0, 51.0, 35.0, 51.0), 1e-6)
    }

    @Test
    fun angleDifference_andHeadingRotation() {
        assertEquals(10.0, Geo.angleDifference(5.0, 355.0), 1e-9)
        assertEquals(180.0, Geo.angleDifference(0.0, 180.0), 1e-9)
        assertEquals(90.0, Geo.angleDifference(0.0, 270.0), 1e-9)
        // selfرو به شمال: شرق = راست، شمال = جلو
        val (r1, f1) = Geo.rotateToHeading(100.0, 0.0, 0.0)
        assertEquals(100.0, r1, 1e-6); assertEquals(0.0, f1, 1e-6)
        // سر رو به شرق: شرق = جلو، شمال = چپ (راست منفی)
        val (r2, f2) = Geo.rotateToHeading(100.0, 0.0, 90.0)
        assertEquals(0.0, r2, 1e-6); assertEquals(100.0, f2, 1e-6)
        val (r3, f3) = Geo.rotateToHeading(0.0, 100.0, 90.0)
        assertEquals(-100.0, r3, 1e-6); assertEquals(0.0, f3, 1e-6)
    }

    @Test
    fun pointToSegmentDistance() {
        // نقطه ۳۰ متر شمال نقطهٔ میانی پاره‌خط شرقی-غربی
        val a = Geo.destination(35.0, 51.0, 270.0, 100.0)
        val b = Geo.destination(35.0, 51.0, 90.0, 100.0)
        val p = Geo.destination(35.0, 51.0, 0.0, 30.0)
        assertEquals(30.0, Geo.pointToSegmentDistanceMeters(p.lat, p.lon, a.lat, a.lon, b.lat, b.lon), 1.5)
        val far = Geo.destination(35.0, 51.0, 0.0, 500.0)
        assertEquals(500.0, Geo.pointToSegmentDistanceMeters(far.lat, far.lon, a.lat, a.lon, b.lat, b.lon), 15.0)
    }

    @Test
    fun perspectiveProjection_vehicleAtScreenAnchor_andFarObjectsShrink() {
        val W = 1024f; val H = 600f
        val proj = MapProjection(W, H, 42.0, 4.8, 30.0, vehicleScreenY = 345f, yc0 = 250f)
        val v = proj.project(0.0, 0.0)
        assertNotNull(v)
        assertEquals(W / 2f, v!!.x, 0.01f)
        assertEquals(345f, v.y, 0.01f)
        assertEquals(4.8f, v.scale, 0.05f)
        val ahead = proj.project(0.0, 40.0)
        assertNotNull(ahead)
        assertTrue("نقاط دورتر باید بالاتر و کوچک‌تر شوند", ahead!!.y < v.y && ahead.scale < v.scale)
        val behind = proj.project(0.0, -100.0)
        assertNull("پشت دوربین باید حذف شود", behind)
        assertTrue("افق باید بالای صفحه باشد", proj.horizonY < H * 0.2f)
        assertTrue(proj.horizonY >= -50f)
        // راست/چپ
        val right = proj.project(20.0, 20.0)!!
        val left = proj.project(-20.0, 20.0)!!
        assertTrue(right.x > W / 2f && left.x < W / 2f)
    }

    @Test
    fun mapQuery_prefersNamedMainStreetOverAlley_andFindsSpeedLimit() {
        val map = IrnavMap(
            1, "test", "تست", 35.69, 51.39, 35.71, 51.41,
            roads = listOf(
                Road(RoadClass.RESIDENTIAL, false, "بن بست ۲", listOf(GeoPoint(35.7000, 51.4000), GeoPoint(35.7000, 51.4004))),
                Road(RoadClass.PRIMARY, false, "خیابان ولیعصر", listOf(GeoPoint(35.6990, 51.4002), GeoPoint(35.7010, 51.4002)))
            ),
            areas = emptyList(), places = emptyList(),
            hazards = emptyList(),
            cameras = listOf(
                Camera(CameraKind.FIXED, 60, "", 35.7005, 51.4002),
                Camera(CameraKind.FIXED, 80, "", 35.7100, 51.4002)
            )
        )
        // نقطه روی بن‌بست نزدیک‌تر است، ولی خیابان اصلی نام نمایش را می‌گیرد
        assertEquals("خیابان ولیعصر", MapQuery.nearestRoadName(map, 35.7001, 51.3999))
        assertEquals(60, MapQuery.nearestSpeedLimit(map, 35.7000, 51.4002))
        assertEquals(60, MapQuery.nearestSpeedLimit(null, 35.7, 51.4))
        assertEquals(55, MapQuery.nearestSpeedLimit(null, 35.7, 51.4, fallback = 55))
        assertNull(MapQuery.nearestRoadName(
            map.copy(roads = listOf(Road(RoadClass.PRIMARY, false, "", listOf(GeoPoint(35.7, 51.4), GeoPoint(35.701, 51.4))))),
            35.7005, 51.4001
        ))
        assertNull(MapQuery.nearestRoadName(map, 35.0, 51.0))
        assertTrue(MapQuery.bboxRadiusMeters(BoundingBox(35.0, 51.0, 36.0, 51.0)) > 50000.0)
    }

    @Test
    fun persianFormat_digitsDistanceDurationBytes() {
        assertEquals("۱۲۳", PersianFormat.digits(123))
        assertEquals("۱۲٫۴", PersianFormat.decimal(12.4, 1))
        assertEquals("۴۵۰ متر", PersianFormat.distance(450.0))
        assertEquals("۲٫۴ کیلومتر", PersianFormat.distance(2400.0))
        assertEquals("۶ دقیقه", PersianFormat.duration(6))
        assertEquals("۱ ساعت و ۵ دقیقه", PersianFormat.duration(65))
        assertEquals("۸۶٫۰ مگابایت", PersianFormat.bytesLabel(86L * 1024 * 1024))
    }
}
