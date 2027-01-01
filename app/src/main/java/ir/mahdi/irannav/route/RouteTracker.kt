package ir.mahdi.irannav.route

import kotlin.math.cos
import kotlin.math.sqrt

/**
 * پیگیری پیشرفت روی مسیر: نزدیک‌ترین نقطهٔ خط مسیر، فاصله تا مانور بعدی، خروج از مسیر
 * (بیش از [offRouteM] متر در [offRouteFixes] موقعیت پیاپی) و اعلان صوتی ساخت‌یافتهٔ ([SpeechCue]) هر مانور در آستانه‌ها.
 */
class RouteTracker(
    val points: DoubleArray,
    val steps: List<Step>,
    private val offRouteM: Double = 40.0,
    private val offRouteFixes: Int = 2,
    destLat: Double = Double.NaN,
    destLon: Double = Double.NaN
) {
    private val m = points.size / 2
    val cum = DoubleArray(m)
    val totalM: Double

    init {
        for (k in 1 until m) cum[k] = cum[k - 1] + Geo2.dist(points[k * 2 - 2], points[k * 2 - 1], points[k * 2], points[k * 2 + 1])
        totalM = if (m > 0) cum[m - 1] else 0.0
    }

    /** v3.5: سمت مقصد نسبت به جهت آخرین قطعهٔ مسیر (+1 راست، -1 چپ، 0 نامعلوم یا روی خود مسیر) */
    val destSide: Int = run {
        if (m < 2 || destLat.isNaN() || destLon.isNaN()) return@run 0
        val la = points[(m - 1) * 2]; val lo = points[(m - 1) * 2 + 1]
        if (Geo2.dist(la, lo, destLat, destLon) < 8.0) return@run 0
        val kx = cos(Math.toRadians(la))
        val ax = (lo - points[(m - 2) * 2 + 1]) * kx; val ay = la - points[(m - 2) * 2]
        val bx = (destLon - lo) * kx; val by = destLat - la
        val cross = ax * by - ay * bx          // مثبت = چپ (شرق=x، شمال=y)
        if (cross > 0) -1 else if (cross < 0) 1 else 0
    }

    var alongM = 0.0; private set
    var offDistanceM = 0.0; private set
    private var lastIdx = 0
    private var offCount = 0
    private val spokenStage = HashMap<Int, Int>()

    class Update(val nextStepIndex: Int, val distanceToNextM: Double, val remainingM: Double,
                 val offRoute: Boolean, val arrived: Boolean, val cue: SpeechCue?) {
        /** متن کامل برای TTS (سازگاری با نسخه‌های قبل) */
        val speak: String? get() = cue?.text
    }

    private fun project(lat: Double, lon: Double, from: Int, to: Int): Pair<Double, Double> {
        val kx = 111_320.0 * cos(Math.toRadians(lat)); val ky = 110_574.0
        var bestD = Double.MAX_VALUE; var bestAlong = 0.0; var bestK = from
        for (k in from until to) {
            val ax = (points[k * 2 + 1] - lon) * kx; val ay = (points[k * 2] - lat) * ky
            val bx = (points[k * 2 + 3] - lon) * kx; val by = (points[k * 2 + 2] - lat) * ky
            val dx = bx - ax; val dy = by - ay
            val l2 = dx * dx + dy * dy
            val t = if (l2 <= 1e-9) 0.0 else (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0)
            val px = ax + t * dx; val py = ay + t * dy
            val d = sqrt(px * px + py * py)
            if (d < bestD) { bestD = d; bestAlong = cum[k] + t * (cum[k + 1] - cum[k]); bestK = k }
        }
        lastIdx = bestK
        return bestD to bestAlong
    }

    /** [accuracyM] دقت GPS؛ آستانهٔ خروج = max(offRouteM, 1.5 × دقت) تا در تونل/برج‌ها بازمسیریابی کاذب نشود. */
    fun onLocation(lat: Double, lon: Double, accuracyM: Double = 0.0): Update {
        val limit = maxOf(offRouteM, accuracyM * 1.5)
        if (m < 2) return Update(steps.size - 1, 0.0, 0.0, false, true, null)
        // پنجرهٔ جلو‌رو از آخرین نقطه (سریع)، وگرنه کل خط
        var (d, along) = project(lat, lon, maxOf(0, lastIdx - 2), minOf(m - 1, lastIdx + 60))
        if (d > limit) {
            val (d2, a2) = project(lat, lon, 0, m - 1)
            d = d2; along = a2
        }
        offDistanceM = d
        alongM = along
        offCount = if (d > limit) offCount + 1 else 0
        val off = offCount >= offRouteFixes
        val remaining = (totalM - along).coerceAtLeast(0.0)
        val arrived = remaining < 25.0 && d < limit
        var next = steps.indexOfFirst { it.atM > along + 3.0 && it.maneuver != Maneuver.DEPART }
        if (next < 0) next = steps.size - 1
        val toNext = (steps[next].atM - along).coerceAtLeast(0.0)
        var cue: SpeechCue? = null
        if (!off && next >= 0) {
            val stage = when {
                toNext <= 40 -> 3
                toNext <= 200 -> 2
                toNext <= 600 -> 1
                else -> 0
            }
            val prev = spokenStage[next] ?: 0
            if (stage > prev) {
                spokenStage[next] = stage
                val s = steps[next]
                cue = when {
                    s.maneuver == Maneuver.ARRIVE && stage == 3 -> null   // «رسیدید» را MainActivity یک بار می‌گوید
                    stage == 3 -> SpeechCue.maneuver(s, null, destSide)
                    else -> SpeechCue.maneuver(s, toNext, destSide)
                }
            }
        }
        return Update(next, toNext, remaining, off, arrived, cue)
    }
}
