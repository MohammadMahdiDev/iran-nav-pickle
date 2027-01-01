package ir.mahdi.irannav.route

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * گراف دودویی `<id>.graph` ساخته‌شده با `tools/build_graph.py` (قالب در همان فایل).
 * فایل با FileChannel.map فقط‌خواندنی باز می‌شود، پس داده روی هیپ جاوا نمی‌آید (مناسب ۲ گیگ رم).
 * همهٔ خواندن‌ها مطلق (absolute get) هستند و از چند نخ امن‌اند.
 */
class RoadGraph(buffer: ByteBuffer) {
    private val b: ByteBuffer = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)

    val version: Int
    val nodeCount: Int
    val segCount: Int
    private val geomCount: Int
    private val adjCount: Int
    private val nameCount: Int
    val minLatE6: Int
    val minLonE6: Int
    val cellE6: Int
    val gridW: Int
    val gridH: Int

    private val nodesOff: Int
    private val adjOffOff: Int
    private val adjOff: Int
    private val segsOff: Int
    private val geomOff: Int
    private val gridOffOff: Int
    private val gridOff: Int
    private val nameOffOff: Int
    private val nameBlobOff: Int

    init {
        require(b.capacity() >= 56 && b.get(0) == 'I'.code.toByte() && b.get(1) == 'R'.code.toByte() &&
            b.get(2) == 'N'.code.toByte() && b.get(3) == 'G'.code.toByte()) { "not a road graph" }
        version = b.getInt(4)
        require(version == 1) { "graph version $version" }
        nodeCount = b.getInt(8); segCount = b.getInt(12); geomCount = b.getInt(16); adjCount = b.getInt(20)
        nameCount = b.getInt(24)
        val nameBytes = b.getInt(28)
        minLatE6 = b.getInt(32); minLonE6 = b.getInt(36); cellE6 = b.getInt(40)
        gridW = b.getInt(44); gridH = b.getInt(48)
        val gridE = b.getInt(52)
        nodesOff = 56
        adjOffOff = nodesOff + nodeCount * 8
        adjOff = adjOffOff + (nodeCount + 1) * 4
        segsOff = adjOff + adjCount * 8
        geomOff = segsOff + segCount * 24
        gridOffOff = geomOff + geomCount * 8
        gridOff = gridOffOff + (gridW * gridH + 1) * 4
        nameOffOff = gridOff + gridE * 4
        nameBlobOff = nameOffOff + (nameCount + 1) * 4
        require(nameBlobOff + nameBytes <= b.capacity()) { "truncated graph" }
    }

    fun nodeLat(i: Int) = b.getInt(nodesOff + i * 8) / 1e6
    fun nodeLon(i: Int) = b.getInt(nodesOff + i * 8 + 4) / 1e6

    fun adjStart(node: Int) = b.getInt(adjOffOff + node * 4)
    fun adjEnd(node: Int) = b.getInt(adjOffOff + node * 4 + 4)
    fun adjTarget(e: Int) = b.getInt(adjOff + e * 8)
    fun adjPacked(e: Int) = b.getInt(adjOff + e * 8 + 4)

    fun segFrom(s: Int) = b.getInt(segsOff + s * 24)
    fun segTo(s: Int) = b.getInt(segsOff + s * 24 + 4)
    fun segLength(s: Int) = b.getInt(segsOff + s * 24 + 8) / 10.0
    fun segName(s: Int) = b.getInt(segsOff + s * 24 + 12)
    private fun segGeomStart(s: Int) = b.getInt(segsOff + s * 24 + 16)
    fun segGeomCount(s: Int) = b.getShort(segsOff + s * 24 + 20).toInt() and 0xFFFF
    fun segSpeed(s: Int) = b.get(segsOff + s * 24 + 22).toInt() and 0xFF
    fun segFlags(s: Int) = b.get(segsOff + s * 24 + 23).toInt() and 0xFF
    fun segCar(s: Int) = segFlags(s) and 1 != 0
    fun segFoot(s: Int) = segFlags(s) and 2 != 0
    fun segOneway(s: Int) = segFlags(s) and 4 != 0
    fun segRoundabout(s: Int) = segFlags(s) and 8 != 0
    fun segClass(s: Int) = segFlags(s) ushr 4

    /** نقاط قطعه به ترتیب from→to: [lat0, lon0, lat1, lon1, …] */
    fun segPoints(s: Int): DoubleArray {
        val n = segGeomCount(s)
        val out = DoubleArray((n + 2) * 2)
        val f = segFrom(s); val t = segTo(s)
        out[0] = nodeLat(f); out[1] = nodeLon(f)
        val g0 = segGeomStart(s)
        for (k in 0 until n) {
            val p = geomOff + (g0 + k) * 8
            out[2 + k * 2] = b.getInt(p) / 1e6
            out[3 + k * 2] = b.getInt(p + 4) / 1e6
        }
        out[out.size - 2] = nodeLat(t); out[out.size - 1] = nodeLon(t)
        return out
    }

    fun name(idx: Int): String {
        if (idx < 0 || idx >= nameCount) return ""
        val a = b.getInt(nameOffOff + idx * 4)
        val z = b.getInt(nameOffOff + idx * 4 + 4)
        val bytes = ByteArray(z - a)
        for (k in bytes.indices) bytes[k] = b.get(nameBlobOff + a + k)
        return String(bytes, Charsets.UTF_8)
    }

    /** قطعه‌های خانهٔ (cx, cy) شبکهٔ مکانی */
    fun forEachSegInCell(cx: Int, cy: Int, f: (Int) -> Unit) {
        if (cx < 0 || cy < 0 || cx >= gridW || cy >= gridH) return
        val c = cy * gridW + cx
        val a = b.getInt(gridOffOff + c * 4)
        val z = b.getInt(gridOffOff + c * 4 + 4)
        for (k in a until z) f(b.getInt(gridOff + k * 4))
    }

    fun cellX(lon: Double) = Math.floorDiv(Math.round(lon * 1e6).toInt() - minLonE6, cellE6)
    fun cellY(lat: Double) = Math.floorDiv(Math.round(lat * 1e6).toInt() - minLatE6, cellE6)

    fun contains(lat: Double, lon: Double): Boolean {
        val x = cellX(lon); val y = cellY(lat)
        return x in 0 until gridW && y in 0 until gridH
    }

    /** آیا گره روی میدان یک خروجیِ خودرو به بیرون از میدان دارد؟ (شمارش خروجی‌های میدان) */
    fun hasRoundaboutExit(node: Int): Boolean {
        for (e in adjStart(node) until adjEnd(node)) {
            val p = adjPacked(e)
            if (p and PACK_CAR != 0 && !segRoundabout(p and PACK_SEG)) return true
        }
        return false
    }

    companion object {
        const val PACK_SEG = 0x1FFFFFFF
        const val PACK_REV = 1 shl 31
        const val PACK_CAR = 1 shl 30
        const val PACK_FOOT = 1 shl 29

        fun open(f: File): RoadGraph = RandomAccessFile(f, "r").use { raf ->
            RoadGraph(raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, raf.length()))
        }
    }
}
