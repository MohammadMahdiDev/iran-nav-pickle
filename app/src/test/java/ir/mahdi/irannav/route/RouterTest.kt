package ir.mahdi.irannav.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** گراف مصنوعی با همان قالب tools/build_graph.py (بدون هندسهٔ میانی). */
object GraphFixture {
    class Seg(val a: Int, val b: Int, val name: String, val oneway: Boolean = false, val roundabout: Boolean = false,
              val car: Boolean = true, val foot: Boolean = true, val speed: Int = 36)

    fun build(nodes: List<Pair<Double, Double>>, segs: List<Seg>): RoadGraph {
        val names = segs.map { it.name }.filter { it.isNotEmpty() }.distinct()
        val adj = Array(nodes.size) { ArrayList<IntArray>() }
        fun len(s: Seg) = Geo2.dist(nodes[s.a].first, nodes[s.a].second, nodes[s.b].first, nodes[s.b].second)
        segs.forEachIndexed { i, s ->
            val fwdCar = s.car; val backCar = s.car && !s.oneway
            if (fwdCar || s.foot) adj[s.a] += intArrayOf(s.b, i or (if (fwdCar) RoadGraph.PACK_CAR else 0) or (if (s.foot) RoadGraph.PACK_FOOT else 0))
            if (backCar || s.foot) adj[s.b] += intArrayOf(s.a, i or RoadGraph.PACK_REV or (if (backCar) RoadGraph.PACK_CAR else 0) or (if (s.foot) RoadGraph.PACK_FOOT else 0))
        }
        val a = adj.sumOf { it.size }
        val cell = 5000
        val minLat = (nodes.minOf { it.first } * 1e6).toInt() - 1
        val minLon = (nodes.minOf { it.second } * 1e6).toInt() - 1
        val gw = ((nodes.maxOf { it.second } * 1e6).toInt() - minLon) / cell + 1
        val gh = ((nodes.maxOf { it.first } * 1e6).toInt() - minLat) / cell + 1
        val cells = Array(gw * gh) { ArrayList<Int>() }
        segs.forEachIndexed { i, s ->
            val ys = listOf(nodes[s.a].first, nodes[s.b].first).map { ((it * 1e6).toInt() - minLat) / cell }
            val xs = listOf(nodes[s.a].second, nodes[s.b].second).map { ((it * 1e6).toInt() - minLon) / cell }
            for (y in ys.min()..ys.max()) for (x in xs.min()..xs.max()) cells[y * gw + x] += i
        }
        val ge = cells.sumOf { it.size }
        val nameBytes = names.map { it.toByteArray(Charsets.UTF_8) }
        val nb = nameBytes.sumOf { it.size }
        val size = 56 + nodes.size * 8 + (nodes.size + 1) * 4 + a * 8 + segs.size * 24 + (gw * gh + 1) * 4 + ge * 4 + (names.size + 1) * 4 + nb
        val b = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        b.put("IRNG".toByteArray())
        for (v in intArrayOf(1, nodes.size, segs.size, 0, a, names.size, nb, minLat, minLon, cell, gw, gh, ge)) b.putInt(v)
        nodes.forEach { b.putInt(Math.round(it.first * 1e6).toInt()); b.putInt(Math.round(it.second * 1e6).toInt()) }
        var off = 0
        b.putInt(0); adj.forEach { off += it.size; b.putInt(off) }
        adj.forEach { l -> l.forEach { b.putInt(it[0]); b.putInt(it[1]) } }
        segs.forEach { s ->
            b.putInt(s.a); b.putInt(s.b); b.putInt(Math.round(len(s) * 10).toInt())
            b.putInt(if (s.name.isEmpty()) -1 else names.indexOf(s.name)); b.putInt(0)
            b.putShort(0); b.put(s.speed.toByte())
            val cls = if (s.car) 6 else 10
            b.put(((if (s.car) 1 else 0) or (if (s.foot) 2 else 0) or (if (s.oneway) 4 else 0) or (if (s.roundabout) 8 else 0) or (cls shl 4)).toByte())
        }
        var go = 0
        b.putInt(0); cells.forEach { go += it.size; b.putInt(go) }
        cells.forEach { l -> l.forEach { b.putInt(it) } }
        var no = 0
        b.putInt(0); nameBytes.forEach { no += it.size; b.putInt(no) }
        nameBytes.forEach { b.put(it) }
        b.flip()
        return RoadGraph(b)
    }
}

class RouterTest {
    // شبکهٔ ۳×۲ (حدود ۱۰۰ متر بین گره‌ها):
    //  0 — 1 — 2      ردیف شمالی «خیابان الف» (1→2 یک‌طرفه به شرق)
    //  |   |   |
    //  3 — 4 — 5      ردیف جنوبی «خیابان ب»
    private val lat0 = 35.70; private val lon0 = 51.40; private val d = 0.0009
    private val nodes = listOf(
        lat0 + d to lon0, lat0 + d to lon0 + 0.0011, lat0 + d to lon0 + 0.0022,
        lat0 to lon0, lat0 to lon0 + 0.0011, lat0 to lon0 + 0.0022
    )
    private val segs = listOf(
        GraphFixture.Seg(0, 1, "خیابان الف"),
        GraphFixture.Seg(1, 2, "خیابان الف", oneway = true),
        GraphFixture.Seg(3, 4, "خیابان ب"),
        GraphFixture.Seg(4, 5, "خیابان ب"),
        GraphFixture.Seg(0, 3, "کوچه یک"),
        GraphFixture.Seg(1, 4, "کوچه دو"),
        GraphFixture.Seg(2, 5, "کوچه سه")
    )
    private val g = GraphFixture.build(nodes, segs)
    private val r = Router(g)

    @Test fun heapOrdersByKey() {
        val h = LongHeap()
        listOf(5f to 5, 1f to 1, 3f to 3, 0.5f to 0, 9f to 9).forEach { h.push(it.first, it.second) }
        val out = ArrayList<Int>()
        while (!h.isEmpty()) out += h.pop()
        assertEquals(listOf(0, 1, 3, 5, 9), out)
    }

    @Test fun onewayFollowedWithCar() {
        // از گره ۲ به گره ۱ با خودرو: یک‌طرفهٔ ۱→۲ اجازه نمی‌دهد؛ باید از جنوب دور بزند (≈ ۳۰۰ متر)
        val res = r.route(nodes[2].first, nodes[2].second, nodes[1].first, nodes[1].second, TravelMode.CAR)
        assertNotNull(res)
        assertTrue("car detour ${res!!.distanceM}", res.distanceM > 250)
        val foot = r.route(nodes[2].first, nodes[2].second, nodes[1].first, nodes[1].second, TravelMode.FOOT)
        assertNotNull(foot)
        assertTrue("foot direct ${foot!!.distanceM}", foot.distanceM < 120)
    }

    @Test fun forwardOnewayIsDirect() {
        val res = r.route(nodes[1].first, nodes[1].second, nodes[2].first, nodes[2].second, TravelMode.CAR)!!
        assertTrue(res.distanceM < 120)
    }

    @Test fun turnInstructionsInPersian() {
        // از ۰ به ۵ از راه ۰→۱→۲ ممنوع نیست: ۰→۱→۲→۵ یا ۰→۳→۴→۵ هم‌طول‌اند؛ هر دو یک پیچ دارند
        val res = r.route(nodes[0].first, nodes[0].second + 0.0002, nodes[5].first + 0.0002, nodes[5].second, TravelMode.CAR)!!
        val steps = Instructions.build(res.pieces, { g.name(it) }) { false }
        assertEquals(Maneuver.DEPART, steps.first().maneuver)
        assertEquals(Maneuver.ARRIVE, steps.last().maneuver)
        assertTrue(steps.any { it.maneuver == Maneuver.RIGHT || it.maneuver == Maneuver.LEFT })
        assertTrue(steps.all { it.text.isNotEmpty() })
    }

    @Test fun classifyAngles() {
        assertEquals(Maneuver.RIGHT, Instructions.classify(Instructions.turnAngle(0.0, 90.0)))
        assertEquals(Maneuver.LEFT, Instructions.classify(Instructions.turnAngle(0.0, 270.0)))
        assertEquals(Maneuver.STRAIGHT, Instructions.classify(Instructions.turnAngle(350.0, 5.0)))
        assertEquals(Maneuver.SLIGHT_RIGHT, Instructions.classify(30.0))
        assertEquals(Maneuver.UTURN, Instructions.classify(179.0))
        assertEquals("به راست بپیچید و وارد خیابان آزادی شوید", Step(Maneuver.RIGHT, "خیابان آزادی", 0.0, 0.0, 0.0, 0.0).text)
        assertEquals("۳۰۰ متر", Instructions.spokenDistance(310.0))
        assertEquals("۱٫۲ کیلومتر", Instructions.spokenDistance(1234.0))
    }

    @Test fun trackerDetectsOffRouteAndSpeaks() {
        val res = r.route(nodes[3].first, nodes[3].second, nodes[5].first, nodes[5].second, TravelMode.CAR)!!
        val steps = Instructions.build(res.pieces, { g.name(it) }) { false }
        val t = RouteTracker(res.points, steps)
        val u1 = t.onLocation(nodes[3].first, nodes[3].second + 0.0001)
        assertTrue(!u1.offRoute && u1.remainingM > 150)
        assertNotNull(u1.speak)   // «… متر دیگر، به مقصد رسیدید» یا دستور بعدی
        t.onLocation(nodes[3].first + 0.002, nodes[3].second)
        val off = t.onLocation(nodes[3].first + 0.002, nodes[3].second)
        assertTrue(off.offRoute)
        val arrive = RouteTracker(res.points, steps).onLocation(nodes[5].first, nodes[5].second - 0.0001)
        assertTrue(arrive.arrived)
    }

    @Test fun snapTooFarIsNull() {
        assertNull(r.snap(lat0 + 0.05, lon0, TravelMode.CAR))
    }

    /** گراف واقعی تهران که CI پیش از Gradle می‌سازد (محلی نباشد، رد می‌شود). */
    @Test fun realTehranGraph() {
        val f = File("src/main/assets/maps/tehran.graph")
        assumeTrue(f.isFile)
        val tg = RoadGraph.open(f)
        val tr = Router(tg)
        // میدان انقلاب → میدان امام حسین (حدود ۵ کیلومتر در خیابان انقلاب)
        val t0 = System.nanoTime()
        val res = tr.route(35.7009, 51.3917, 35.7017, 51.4452, TravelMode.CAR)
        val ms = (System.nanoTime() - t0) / 1e6
        assertNotNull(res)
        println("tehran car route ${res!!.distanceM.toInt()} m, ${(res.durationS / 60).toInt()} min, $ms ms")
        assertTrue(res.distanceM in 4500.0..9000.0)
        val steps = Instructions.build(res.pieces, { tg.name(it) }) { tg.hasRoundaboutExit(it) }
        steps.forEach { println("  " + Instructions.spokenDistance(it.atM) + " | " + it.text) }
        assertTrue(steps.size >= 2)
        val walk = tr.route(35.7009, 51.3917, 35.7017, 51.4452, TravelMode.FOOT)
        assertNotNull(walk)
        // مسیرهای پیشنهادی: اصلی + جایگزین‌های متفاوت و نه خیلی کندتر
        val alts = tr.alternatives(35.7009, 51.3917, 35.7017, 51.4452, TravelMode.CAR)
        alts.forEach { println("  alt ${it.distanceM.toInt()} m ${(it.durationS / 60).toInt()} min") }
        assertTrue(alts.size >= 2)
        assertTrue(alts.all { it.durationS <= alts[0].durationS * 1.5 + 1 })
    }
}
