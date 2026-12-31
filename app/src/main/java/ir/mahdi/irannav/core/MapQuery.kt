package ir.mahdi.irannav.core

import kotlin.math.max

/** پرس‌وجوهای خالص روی نقشهٔ بارگذاری‌شده (تست‌پذیر با JUnit) */
object MapQuery {

    /**
     * نام نزدیک‌ترین خیابان نام‌دار به نقطه.
     * به خیابان‌های اصلی (بزرگراه/شريانی/اصلی) کمی امتیاز مثبت می‌دهیم تا «بن‌بست» و کوچه‌های فرعی روی نام خیابان اصلی را نگیرند.
     */
    fun nearestRoadName(map: IrnavMap?, lat: Double, lon: Double, maxDistanceM: Double = 60.0): String? {
        if (map == null) return null
        var bestName: String? = null
        var bestScore = maxDistanceM + 110.0
        val searchM = maxDistanceM + 110.0
        for (r in map.roads) {
            if (r.name.isBlank() || r.pts.size < 2) continue
            val penalty = when (r.cls) {
                RoadClass.FREEWAY, RoadClass.PRIMARY -> 0.0
                RoadClass.SECONDARY -> 8.0
                RoadClass.RESIDENTIAL -> 45.0
                else -> 95.0
            }
            val pts = r.pts
            val maxD = searchM - penalty
            for (i in 0 until pts.size - 1) {
                val a = pts[i]
                val b = pts[i + 1]
                if (lat < minOf(a.lat, b.lat) - 0.001 || lat > maxOf(a.lat, b.lat) + 0.001) continue
                if (lon < minOf(a.lon, b.lon) - 0.002 || lon > maxOf(a.lon, b.lon) + 0.002) continue
                val d = Geo.pointToSegmentDistanceMeters(lat, lon, a.lat, a.lon, b.lat, b.lon)
                if (d > maxD) continue
                val score = d + penalty
                if (score < bestScore) {
                    bestScore = score
                    bestName = r.name
                }
            }
        }
        return bestName
    }

    /** نزدیک‌ترین دوربین با محدودیت سرعت (برای نشان دایره‌ای قرمز سرعت‌سنج) */
    fun nearestSpeedLimit(map: IrnavMap?, lat: Double, lon: Double, maxDistanceM: Double = 2500.0, fallback: Int = 60): Int {
        if (map == null) return fallback
        var best = fallback
        var bestD = maxDistanceM
        for (c in map.cameras) {
            if (c.maxSpeedKmh <= 0) continue
            val d = Geo.distanceMeters(lat, lon, c.lat, c.lon)
            if (d < bestD) {
                bestD = d
                best = c.maxSpeedKmh
            }
        }
        return best
    }

    /** شعاع لازم برای پوشش کل bbox استان (متر) — فقط برای نمایش/تست */
    fun bboxRadiusMeters(b: BoundingBox): Double {
        val midLat = b.centerLat
        val h = (b.maxLat - b.minLat) * Geo.M_PER_DEG_LAT
        val w = (b.maxLon - b.minLon) * Geo.metersPerDegLon(midLat)
        return max(h, w) / 2.0
    }
}
