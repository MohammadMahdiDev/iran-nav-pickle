package ir.mahdi.irannav.core

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.roundToInt

/** کلاس راه (هم‌راستا با کلاس‌های رندرر) */
object RoadClass {
    const val FREEWAY = 1
    const val PRIMARY = 2
    const val SECONDARY = 3
    const val RESIDENTIAL = 4
    const val SERVICE = 5
}

object AreaKind {
    const val GREEN = 1
    const val WATER = 2
}

object HazardKind {
    const val BUMP = 1
    const val TABLE = 2
    const val CUSHION = 3
    const val CHICANE = 4
    const val OTHER = 5

    fun label(kind: Int): String = when (kind) {
        TABLE -> "دست‌انداز تخت"
        CUSHION -> "دست‌انداز لاستیکی"
        CHICANE -> "پیچ آرام‌کننده"
        OTHER -> "دست‌انداز"
        else -> "سرعت‌گیر"
    }

    fun fromOsm(tag: String): Int = when (tag.lowercase()) {
        "table" -> TABLE
        "cushion" -> CUSHION
        "chicane" -> CHICANE
        "bump", "hump" -> BUMP
        else -> OTHER
    }
}

object CameraKind {
    const val FIXED = 1
    const val AVERAGE = 2
    const val MOBILE = 3

    fun label(kind: Int): String = when (kind) {
        AVERAGE -> "دوربین سرعت میانگین"
        MOBILE -> "دوربین سرعت سیار"
        else -> "دوربین سرعت"
    }
}

data class Road(val cls: Int, val oneway: Boolean, val name: String, val pts: List<GeoPoint>)
data class Area(val kind: Int, val name: String, val pts: List<GeoPoint>)
data class Place(val name: String, val rank: Int, val lat: Double, val lon: Double)
data class Hazard(val kind: Int, val label: String, val lat: Double, val lon: Double)
data class Camera(val kind: Int, val maxSpeedKmh: Int, val name: String, val lat: Double, val lon: Double)

/** بستهٔ نقشهٔ آفلاین یک استان — فرمت برداری فشردهٔ `.irnav` (GZIP + باینری) */
data class IrnavMap(
    val version: Int,
    val provinceId: String,
    val name: String,
    val minLat: Double,
    val minLon: Double,
    val maxLat: Double,
    val maxLon: Double,
    val roads: List<Road>,
    val areas: List<Area>,
    val places: List<Place>,
    val hazards: List<Hazard>,
    val cameras: List<Camera>
) {
    val pointCount: Int get() = roads.sumOf { it.pts.size } + areas.sumOf { it.pts.size }
    fun contains(lat: Double, lon: Double): Boolean = lat in minLat..maxLat && lon in minLon..maxLon
    fun isEmpty(): Boolean = roads.isEmpty() && areas.isEmpty() && places.isEmpty() && hazards.isEmpty() && cameras.isEmpty()
}

/** خواندن/نوشتن فرمت `.irnav` — بدون وابستگی به Android تا در تست JVM کامل تست شود. */
object IrnavCodec {
    const val MAGIC = 0x49524E56 // "IRNV"
    const val VERSION = 1
    private const val MAX_POINTS = 5_000_000
    private const val MAX_ITEMS = 2_000_000
    private const val MAX_STRING = 4096

    fun write(map: IrnavMap, out: OutputStream) {
        val buffered = BufferedOutputStream(out, 1 shl 16)
        val gz = GZIPOutputStream(buffered, 1 shl 16)
        val d = DataOutputStream(gz)
        d.writeInt(MAGIC)
        d.writeInt(map.version)
        writeStr(d, map.provinceId)
        writeStr(d, map.name)
        d.writeDouble(map.minLat)
        d.writeDouble(map.minLon)
        d.writeDouble(map.maxLat)
        d.writeDouble(map.maxLon)
        d.writeInt(map.roads.size)
        d.writeInt(map.areas.size)
        d.writeInt(map.places.size)
        d.writeInt(map.hazards.size)
        d.writeInt(map.cameras.size)
        for (r in map.roads) {
            d.writeByte(r.cls)
            d.writeByte(if (r.oneway) 1 else 0)
            writeStr(d, r.name)
            writePoints(d, r.pts)
        }
        for (a in map.areas) {
            d.writeByte(a.kind)
            writeStr(d, a.name)
            writePoints(d, a.pts)
        }
        for (p in map.places) {
            writeStr(d, p.name)
            d.writeByte(p.rank)
            d.writeInt(degE6(p.lat))
            d.writeInt(degE6(p.lon))
        }
        for (h in map.hazards) {
            d.writeByte(h.kind)
            writeStr(d, h.label)
            d.writeInt(degE6(h.lat))
            d.writeInt(degE6(h.lon))
        }
        for (c in map.cameras) {
            d.writeByte(c.kind)
            d.writeShort(c.maxSpeedKmh.coerceIn(0, 300))
            writeStr(d, c.name)
            d.writeInt(degE6(c.lat))
            d.writeInt(degE6(c.lon))
        }
        d.flush()
        gz.finish()
        gz.flush()
        buffered.flush()
    }

    fun writeToFile(map: IrnavMap, file: File) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".writing")
        FileOutputStream(tmp).use { write(map, it) }
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    fun read(input: InputStream): IrnavMap {
        val gz = GZIPInputStream(BufferedInputStream(input, 1 shl 16), 1 shl 16)
        val d = DataInputStream(gz)
        val magic = d.readInt()
        require(magic == MAGIC) { "فایل بستهٔ نقشه معتبر نیست (امضای نادرست)" }
        val version = d.readInt()
        require(version in 1..VERSION) { "نسخهٔ بستهٔ نقشه پشتیبانی نمی‌شود: $version" }
        val provinceId = readStr(d)
        val name = readStr(d)
        val minLat = d.readDouble()
        val minLon = d.readDouble()
        val maxLat = d.readDouble()
        val maxLon = d.readDouble()
        val nRoads = checkCount(d.readInt())
        val nAreas = checkCount(d.readInt())
        val nPlaces = checkCount(d.readInt())
        val nHazards = checkCount(d.readInt())
        val nCameras = checkCount(d.readInt())
        val roads = ArrayList<Road>(nRoads)
        repeat(nRoads) {
            val cls = d.readUnsignedByte()
            val oneway = d.readUnsignedByte() != 0
            val rname = readStr(d)
            roads.add(Road(cls, oneway, rname, readPoints(d)))
        }
        val areas = ArrayList<Area>(nAreas)
        repeat(nAreas) {
            val kind = d.readUnsignedByte()
            val aname = readStr(d)
            areas.add(Area(kind, aname, readPoints(d)))
        }
        val places = ArrayList<Place>(nPlaces)
        repeat(nPlaces) {
            val pname = readStr(d)
            val rank = d.readUnsignedByte()
            places.add(Place(pname, rank, d.readInt() / 1e6, d.readInt() / 1e6))
        }
        val hazards = ArrayList<Hazard>(nHazards)
        repeat(nHazards) {
            val kind = d.readUnsignedByte()
            val label = readStr(d)
            hazards.add(Hazard(kind, label, d.readInt() / 1e6, d.readInt() / 1e6))
        }
        val cameras = ArrayList<Camera>(nCameras)
        repeat(nCameras) {
            val kind = d.readUnsignedByte()
            val maxSpeed = d.readUnsignedShort()
            val cname = readStr(d)
            cameras.add(Camera(kind, maxSpeed, cname, d.readInt() / 1e6, d.readInt() / 1e6))
        }
        return IrnavMap(
            version, provinceId, name, minLat, minLon, maxLat, maxLon,
            roads, areas, places, hazards, cameras
        )
    }

    fun readFile(file: File): IrnavMap = FileInputStream(file).use { read(it) }

    private fun checkCount(n: Int): Int {
        require(n in 0..MAX_ITEMS) { "تعداد رکوردهای بستهٔ نقشه نامعتبر است: $n" }
        return n
    }

    private fun degE6(v: Double): Int = (v * 1_000_000.0).roundToInt()

    private fun writeStr(d: DataOutputStream, s: String) {
        val b = s.toByteArray(Charsets.UTF_8)
        val n = b.size.coerceAtMost(MAX_STRING)
        d.writeShort(n)
        d.write(b, 0, n)
    }

    private fun readStr(d: DataInputStream): String {
        val n = d.readUnsignedShort()
        require(n <= MAX_STRING) { "طول رشتهٔ نامعتبر در بستهٔ نقشه" }
        val b = ByteArray(n)
        d.readFully(b)
        return String(b, Charsets.UTF_8)
    }

    private fun writePoints(d: DataOutputStream, pts: List<GeoPoint>) {
        d.writeInt(pts.size)
        var prevLat = 0
        var prevLon = 0
        for ((i, p) in pts.withIndex()) {
            val la = degE6(p.lat)
            val lo = degE6(p.lon)
            if (i == 0) {
                d.writeInt(la)
                d.writeInt(lo)
            } else {
                d.writeInt(la - prevLat)
                d.writeInt(lo - prevLon)
            }
            prevLat = la
            prevLon = lo
        }
    }

    private fun readPoints(d: DataInputStream): List<GeoPoint> {
        val n = d.readInt()
        require(n in 0..MAX_POINTS) { "تعداد نقاط مسیر نامعتبر است: $n" }
        val pts = ArrayList<GeoPoint>(n)
        var lat = 0
        var lon = 0
        for (i in 0 until n) {
            if (i == 0) {
                lat = d.readInt()
                lon = d.readInt()
            } else {
                lat += d.readInt()
                lon += d.readInt()
            }
            pts.add(GeoPoint(lat / 1e6, lon / 1e6))
        }
        return pts
    }
}
