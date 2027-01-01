package ir.mahdi.irannav.route

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

enum class TravelMode { CAR, FOOT }

/** نقطهٔ چسبیده به نزدیک‌ترین قطعهٔ مجاز؛ [along] فاصله از سر from قطعه (متر). */
data class Snap(val seg: Int, val along: Double, val lat: Double, val lon: Double, val distM: Double)

/** یک تکهٔ پیوسته از مسیر روی یک قطعه (ممکن است بخشی از قطعه باشد). */
class Piece(val seg: Int, val nameIdx: Int, val lengthM: Double, val timeS: Double,
            val pts: DoubleArray, val roundabout: Boolean, val endNode: Int)

class RouteResult(
    val mode: TravelMode,
    val points: DoubleArray,          // [lat, lon, …]
    val distanceM: Double,
    val durationS: Double,
    val pieces: List<Piece>,
    val start: Snap,
    val end: Snap
)

/**
 * A* تک‌جهته روی [RoadGraph] با صف اولویت اولیه (LongArray) و آرایه‌های هم‌اندازهٔ گره‌ها
 * (برای ۱۳۰ هزار گره ≈ ۱٫۵ مگابایت) — بدون HashMap و بدون اشیای هر گره، مناسب armeabi-v7a.
 * هزینه زمان (ثانیه) است؛ هیوریستیک فاصلهٔ مستقیم ÷ بیشینهٔ سرعت (پس قابل‌قبول/admissible).
 */
class Router(val g: RoadGraph) {

    fun allowed(s: Int, mode: TravelMode) = if (mode == TravelMode.CAR) g.segCar(s) else g.segFoot(s)

    private fun speedMs(s: Int, mode: TravelMode) = if (mode == TravelMode.CAR) g.segSpeed(s) / 3.6 else FOOT_MS

    fun snap(lat: Double, lon: Double, mode: TravelMode, maxM: Double = 400.0): Snap? {
        if (g.segCount == 0) return null
        val cx = g.cellX(lon); val cy = g.cellY(lat)
        val kx = 111_320.0 * cos(Math.toRadians(lat)); val ky = 110_574.0
        var best: Snap? = null
        var seen = HashSet<Int>()
        for (r in 0..2) {
            for (y in cy - r..cy + r) for (x in cx - r..cx + r) {
                if (r > 0 && abs(y - cy) != r && abs(x - cx) != r) continue
                g.forEachSegInCell(x, y) { s ->
                    if (!seen.add(s) || !allowed(s, mode)) return@forEachSegInCell
                    val p = g.segPoints(s)
                    var along = 0.0
                    for (k in 0 until p.size / 2 - 1) {
                        val ax = (p[k * 2 + 1] - lon) * kx; val ay = (p[k * 2] - lat) * ky
                        val bx = (p[k * 2 + 3] - lon) * kx; val by = (p[k * 2 + 2] - lat) * ky
                        val dx = bx - ax; val dy = by - ay
                        val l2 = dx * dx + dy * dy
                        val t = if (l2 <= 1e-9) 0.0 else (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0)
                        val px = ax + t * dx; val py = ay + t * dy
                        val d = sqrt(px * px + py * py)
                        val segLen = sqrt(l2)
                        if (d <= maxM && (best == null || d < best!!.distM)) {
                            best = Snap(s, along + t * segLen, lat + py / ky, lon + px / kx, d)
                        }
                        along += segLen
                    }
                }
            }
            // یافته‌ای در حلقهٔ درونی‌تر از نزدیک‌ترین ممکن در حلقهٔ بعد نزدیک‌تر است → توقف
            val b = best
            if (b != null && b.distM < r * g.cellE6 / 1e6 * ky * 0.6) break
        }
        seen = HashSet()
        return best
    }

    /** طول واقعیِ هندسی (نه طول ذخیره‌شده) تا نسبت along/طول درست بماند */
    private fun geomLength(p: DoubleArray): Double {
        var L = 0.0
        for (k in 0 until p.size / 2 - 1) L += Geo2.dist(p[k * 2], p[k * 2 + 1], p[k * 2 + 2], p[k * 2 + 3])
        return L
    }

    fun route(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double, mode: TravelMode): RouteResult? {
        val a = snap(fromLat, fromLon, mode) ?: return null
        val z = snap(toLat, toLon, mode) ?: return null
        return route(a, z, mode)
    }

    /**
     * مسیر بهینه و تا [max]−۱ جایگزین با روش جریمه: قطعه‌های مسیرهای یافته‌شده ×۱٫۶ گران می‌شوند و
     * جست‌وجو تکرار می‌شود؛ جایگزین پذیرفته می‌شود اگر کمتر از ۶۵٪ طولش با مسیرهای قبلی مشترک باشد و
     * زمانش حداکثر ۱٫۵ برابر بهترین باشد.
     */
    fun alternatives(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double, mode: TravelMode, max: Int = 3): List<RouteResult> {
        val a = snap(fromLat, fromLon, mode) ?: return emptyList()
        val z = snap(toLat, toLon, mode) ?: return emptyList()
        val best = route(a, z, mode) ?: return emptyList()
        val out = arrayListOf(best)
        val pen = HashMap<Int, Float>()
        var last = best
        for (iter in 0 until max + 2) {
            if (out.size >= max) break
            for (pc in last.pieces) pen[pc.seg] = (pen[pc.seg] ?: 1f) * 1.6f
            val r = route(a, z, mode, pen) ?: break
            last = r
            if (r.durationS > best.durationS * 1.5) continue
            val segsR = r.pieces.associate { it.seg to it.lengthM }
            val ok = out.all { o ->
                val shared = o.pieces.sumOf { pc -> if (segsR.containsKey(pc.seg)) minOf(pc.lengthM, segsR[pc.seg]!!) else 0.0 }
                shared / r.distanceM.coerceAtLeast(1.0) < 0.65
            }
            if (ok) out += r
        }
        return out
    }

    fun route(a: Snap, z: Snap, mode: TravelMode, penalty: Map<Int, Float>? = null): RouteResult? {
        val n = g.nodeCount
        val car = mode == TravelMode.CAR
        val vmax = if (car) MAX_CAR_MS else FOOT_MS
        val gs = FloatArray(n) { Float.POSITIVE_INFINITY }
        val parent = IntArray(n) { -1 }       // شمارهٔ یال ورودی؛ START_FWD/START_BACK برای گره‌های اول
        val closed = BooleanArray(n)
        val heap = LongHeap()
        val tLat = z.lat; val tLon = z.lon

        val aLen = g.segLength(a.seg); val zLen = g.segLength(z.seg)
        val aRatio = ratio(a); val zRatio = ratio(z)
        val aAlong = aRatio * aLen; val zAlong = zRatio * zLen
        val va = speedMs(a.seg, mode); val vz = speedMs(z.seg, mode)
        val aFwd = true; val aBack = !car || !g.segOneway(a.seg)
        val zFwd = true; val zBack = !car || !g.segOneway(z.seg)
        // مقصد روی یک‌طرفهٔ خلاف جهت و نزدیک سرِ «to»: توقف در همان تقاطع (به‌جای دور زدن بلوک)
        val zStopAtTo = car && g.segOneway(z.seg) && zLen - zAlong <= STOP_NEAR_M

        fun h(node: Int) = (Geo2.dist(g.nodeLat(node), g.nodeLon(node), tLat, tLon) / vmax).toFloat()
        fun push(node: Int, cost: Float, par: Int) {
            if (cost < gs[node]) {
                gs[node] = cost; parent[node] = par
                heap.push(cost + h(node), node)
            }
        }
        if (aFwd) push(g.segTo(a.seg), ((aLen - aAlong) / va).toFloat(), START_FWD)
        if (aBack) push(g.segFrom(a.seg), (aAlong / va).toFloat(), START_BACK)

        // همان قطعه: مستقیم
        var bestCost = Double.POSITIVE_INFINITY
        var bestEnd = NONE
        if (a.seg == z.seg && ((zAlong >= aAlong && aFwd) || (zAlong < aAlong && aBack))) {
            bestCost = abs(zAlong - aAlong) / va; bestEnd = SAME_SEG
        }
        val goalFrom = g.segFrom(z.seg); val goalTo = g.segTo(z.seg)
        var settled = 0
        while (!heap.isEmpty()) {
            val f = heap.topKey(); val u = heap.pop()
            if (closed[u]) continue
            if (f >= bestCost) break
            closed[u] = true
            settled++
            if (settled > MAX_SETTLED) return null
            val gu = gs[u].toDouble()
            if (u == goalFrom && zFwd && gu + zAlong / vz < bestCost) { bestCost = gu + zAlong / vz; bestEnd = END_VIA_FROM }
            if (u == goalTo && zBack && gu + (zLen - zAlong) / vz < bestCost) { bestCost = gu + (zLen - zAlong) / vz; bestEnd = END_VIA_TO }
            if (u == goalTo && zStopAtTo && gu + STOP_PENALTY_S < bestCost) { bestCost = gu + STOP_PENALTY_S; bestEnd = END_AT_TO }
            for (e in g.adjStart(u) until g.adjEnd(u)) {
                val p = g.adjPacked(e)
                if (car && p and RoadGraph.PACK_CAR == 0) continue
                if (!car && p and RoadGraph.PACK_FOOT == 0) continue
                val s = p and RoadGraph.PACK_SEG
                val v = g.adjTarget(e)
                if (closed[v]) continue
                var c = g.segLength(s) / speedMs(s, mode) + (if (car) NODE_PENALTY_S else 0.0)
                if (penalty != null) penalty[s]?.let { c *= it }
                push(v, (gu + c).toFloat(), e)
            }
        }
        if (bestEnd == NONE) return null
        return build(a, z, mode, bestEnd, parent, aAlong, zAlong, aLen, zLen, bestCost)
    }

    private fun ratio(s: Snap): Double {
        val L = geomLength(g.segPoints(s.seg))
        return if (L <= 0.0) 0.0 else (s.along / L).coerceIn(0.0, 1.0)
    }

    private fun build(a: Snap, z: Snap, mode: TravelMode, end: Int, parent: IntArray,
                      aAlong: Double, zAlong: Double, aLen: Double, zLen: Double, cost: Double): RouteResult {
        val pieces = ArrayList<Piece>()
        fun piece(s: Int, fromD: Double, toD: Double, endNode: Int) {
            val full = g.segPoints(s)
            val L = g.segLength(s)
            val pts = Geo2.slice(full, fromD / L.coerceAtLeast(1e-6), toD / L.coerceAtLeast(1e-6))
            val len = abs(toD - fromD)
            pieces += Piece(s, g.segName(s), len, len / speedMs(s, mode), pts, g.segRoundabout(s), endNode)
        }
        if (end == SAME_SEG) {
            piece(a.seg, aAlong, zAlong, -1)
        } else {
            val endNode = if (end == END_VIA_FROM) g.segFrom(z.seg) else g.segTo(z.seg)   // VIA_TO و AT_TO
            val chain = ArrayList<Int>()     // یال‌ها از انتها به ابتدا
            var v = endNode
            var first = parent[v]
            while (first >= 0) {
                chain += first
                val p = g.adjPacked(first)
                val s = p and RoadGraph.PACK_SEG
                v = if (p and RoadGraph.PACK_REV != 0) g.segTo(s) else g.segFrom(s)
                first = parent[v]
            }
            // تکهٔ آغاز
            if (first == START_FWD) piece(a.seg, aAlong, aLen, g.segTo(a.seg)) else piece(a.seg, aAlong, 0.0, g.segFrom(a.seg))
            for (k in chain.indices.reversed()) {
                val p = g.adjPacked(chain[k])
                val s = p and RoadGraph.PACK_SEG
                val L = g.segLength(s)
                if (p and RoadGraph.PACK_REV != 0) piece(s, L, 0.0, g.segFrom(s)) else piece(s, 0.0, L, g.segTo(s))
            }
            when (end) {
                END_VIA_FROM -> piece(z.seg, 0.0, zAlong, -1)
                END_VIA_TO -> piece(z.seg, zLen, zAlong, -1)
                else -> {}   // END_AT_TO: مسیر در تقاطعِ نزدیک مقصد تمام می‌شود
            }
        }
        val clean = pieces.filter { it.lengthM > 0.05 || pieces.size == 1 }
        val pts = ArrayList<Double>()
        for (pc in clean) {
            var k = 0
            while (k < pc.pts.size) {
                val la = pc.pts[k]; val lo = pc.pts[k + 1]
                val n = pts.size
                if (n < 2 || abs(pts[n - 2] - la) > 1e-7 || abs(pts[n - 1] - lo) > 1e-7) { pts += la; pts += lo }
                k += 2
            }
        }
        // زمان واقعی بدون جریمهٔ جایگزین‌ها: زمان تکه‌ها + تأخیر هر تقاطع (خودرو)
        val secs = clean.sumOf { it.timeS } + (if (mode == TravelMode.CAR) NODE_PENALTY_S * (clean.size - 1).coerceAtLeast(0) else 0.0)
        return RouteResult(mode, pts.toDoubleArray(), clean.sumOf { it.lengthM }, secs, clean, a, z)
    }

    companion object {
        const val FOOT_MS = 5.0 / 3.6
        const val MAX_CAR_MS = 125.0 / 3.6
        const val MAX_SETTLED = 2_500_000
        /** تأخیر متوسط هر تقاطع برای خودرو (چراغ، پیچ، ترافیک شهری) */
        const val NODE_PENALTY_S = 4.0
        const val STOP_NEAR_M = 60.0
        const val STOP_PENALTY_S = 20.0
        private const val START_FWD = -2
        private const val START_BACK = -3
        private const val NONE = 0
        private const val SAME_SEG = 1
        private const val END_VIA_FROM = 2
        private const val END_VIA_TO = 3
        private const val END_AT_TO = 4
    }
}

/** صف اولویت کمینهٔ اولیه: کلید float (مثبت) در ۳۲ بیت بالا، گره در ۳۲ بیت پایین. */
class LongHeap {
    private var a = LongArray(1024)
    private var n = 0
    fun isEmpty() = n == 0
    fun push(key: Float, v: Int) {
        if (n == a.size) a = a.copyOf(n * 2)
        var i = n++
        val x = (java.lang.Float.floatToRawIntBits(key.coerceAtLeast(0f)).toLong() shl 32) or (v.toLong() and 0xFFFFFFFFL)
        while (i > 0) {
            val p = (i - 1) ushr 1
            if (a[p] <= x) break
            a[i] = a[p]; i = p
        }
        a[i] = x
    }
    fun topKey(): Float = java.lang.Float.intBitsToFloat((a[0] ushr 32).toInt())
    fun pop(): Int {
        val top = a[0]
        val x = a[--n]
        var i = 0
        while (true) {
            var c = i * 2 + 1
            if (c >= n) break
            if (c + 1 < n && a[c + 1] < a[c]) c++
            if (a[c] >= x) break
            a[i] = a[c]; i = c
        }
        if (n > 0) a[i] = x
        return (top and 0xFFFFFFFFL).toInt()
    }
}

object Geo2 {
    fun dist(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val r = 6371008.8
        val p1 = Math.toRadians(aLat); val p2 = Math.toRadians(bLat)
        val dp = p2 - p1; val dl = Math.toRadians(bLon - aLon)
        val h = Math.sin(dp / 2).let { it * it } + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2).let { it * it }
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(h)))
    }

    fun bearing(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val p1 = Math.toRadians(aLat); val p2 = Math.toRadians(bLat); val dl = Math.toRadians(bLon - aLon)
        val y = Math.sin(dl) * Math.cos(p2)
        val x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl)
        return (Math.toDegrees(Math.atan2(y, x)) + 360.0) % 360.0
    }

    /** بخشی از چندخطی بین نسبت‌های طولی r0 و r1 (اگر r1<r0 برعکس برمی‌گرداند). */
    fun slice(p: DoubleArray, r0: Double, r1: Double): DoubleArray {
        val rev = r1 < r0
        val lo = Math.min(r0, r1).coerceIn(0.0, 1.0); val hi = Math.max(r0, r1).coerceIn(0.0, 1.0)
        val m = p.size / 2
        val cum = DoubleArray(m)
        for (k in 1 until m) cum[k] = cum[k - 1] + dist(p[k * 2 - 2], p[k * 2 - 1], p[k * 2], p[k * 2 + 1])
        val total = cum[m - 1]
        val out = ArrayList<Double>()
        fun at(d: Double) {
            var k = 1
            while (k < m - 1 && cum[k] < d) k++
            val seg = cum[k] - cum[k - 1]
            val t = if (seg <= 0) 0.0 else ((d - cum[k - 1]) / seg).coerceIn(0.0, 1.0)
            out += p[k * 2 - 2] + (p[k * 2] - p[k * 2 - 2]) * t
            out += p[k * 2 - 1] + (p[k * 2 + 1] - p[k * 2 - 1]) * t
        }
        val d0 = lo * total; val d1 = hi * total
        at(d0)
        for (k in 1 until m - 1) if (cum[k] > d0 && cum[k] < d1) { out += p[k * 2]; out += p[k * 2 + 1] }
        at(d1)
        val arr = out.toDoubleArray()
        if (!rev) return arr
        val r = DoubleArray(arr.size)
        for (k in 0 until arr.size / 2) { r[k * 2] = arr[arr.size - 2 - k * 2]; r[k * 2 + 1] = arr[arr.size - 1 - k * 2] }
        return r
    }
}
