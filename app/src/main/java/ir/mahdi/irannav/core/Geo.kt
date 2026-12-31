package ir.mahdi.irannav.core

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoPoint(val lat: Double, val lon: Double)

/** محاسبات جغرافیایی خالص (بدون Android) */
object Geo {
    const val EARTH_RADIUS_M = 6371000.0
    const val M_PER_DEG_LAT = 110540.0

    fun metersPerDegLon(lat: Double): Double = 111320.0 * cos(Math.toRadians(lat))

    /** فاصلهٔ هاورساین به متر */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dPhi = Math.toRadians(lat2 - lat1)
        val dLambda = Math.toRadians(lon2 - lon1)
        val a = sin(dPhi / 2) * sin(dPhi / 2) + cos(p1) * cos(p2) * sin(dLambda / 2) * sin(dLambda / 2)
        return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(a)))
    }

    /** جهت از نقطهٔ اول به دوم، درجهٔ ساعتگرد از شمال [۰،۳۶۰) */
    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lon2 - lon1)
        val y = sin(dLambda) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dLambda)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    /** اختلاف زاویه‌ای مطلق بین دو جهت، در بازهٔ [۰،۱۸۰] */
    fun angleDifference(a: Double, b: Double): Double {
        val d = abs(((a - b) % 360.0 + 360.0) % 360.0)
        return if (d > 180.0) 360.0 - d else d
    }

    /** تبدیل اختلاف درجه به متر محلی: (شرق، شمال) نسبت به مبدأ */
    fun toLocalMeters(originLat: Double, originLon: Double, lat: Double, lon: Double): Pair<Double, Double> {
        val east = (lon - originLon) * metersPerDegLon(originLat)
        val north = (lat - originLat) * M_PER_DEG_LAT
        return Pair(east, north)
    }

    /**
     * چرخش به دستگاه «جهت حرکت به بالا»:
     * [headingDeg] جهت خودرو ساعتگرد از شمال است. خروجی (راست، جلو) به متر.
     */
    fun rotateToHeading(east: Double, north: Double, headingDeg: Double): Pair<Double, Double> {
        val h = Math.toRadians(headingDeg)
        val right = east * cos(h) - north * sin(h)
        val forward = east * sin(h) + north * cos(h)
        return Pair(right, forward)
    }

    /** مختصات مقصد با فاصله و جهت داده‌شده (برای تست/نمایش) */
    fun destination(lat: Double, lon: Double, bearingDeg: Double, distanceM: Double): GeoPoint {
        val d = distanceM / EARTH_RADIUS_M
        val br = Math.toRadians(bearingDeg)
        val p1 = Math.toRadians(lat)
        val l1 = Math.toRadians(lon)
        val p2 = asin(sin(p1) * cos(d) + cos(p1) * sin(d) * cos(br))
        val l2 = l1 + atan2(sin(br) * sin(d) * cos(p1), cos(d) - sin(p1) * sin(p2))
        return GeoPoint(Math.toDegrees(p2), Math.toDegrees(l2))
    }

    /** فاصلهٔ نقطه از پاره‌خط (تقریب مسطح) — برای نزدیک‌ترین نقطه روی نقشه */
    fun pointToSegmentDistanceMeters(
        lat: Double, lon: Double,
        aLat: Double, aLon: Double, bLat: Double, bLon: Double
    ): Double {
        val (ax, ay) = toLocalMeters(lat, lon, aLat, aLon)
        val (bx, by) = toLocalMeters(lat, lon, bLat, bLon)
        val len2 = ax * ax + ay * ay
        val vx = bx - ax
        val vy = by - ay
        val vv = vx * vx + vy * vy
        val t = if (vv <= 1e-9) 0.0 else max(0.0, min(1.0, -(ax * vx + ay * vy) / vv))
        val px = ax + t * vx
        val py = ay + t * vy
        return sqrt(px * px + py * py)
    }
}
