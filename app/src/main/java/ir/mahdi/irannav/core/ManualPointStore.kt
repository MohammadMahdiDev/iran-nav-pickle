package ir.mahdi.irannav.core

import java.io.File

const val MANUAL_KIND_HAZARD = 1
const val MANUAL_KIND_CAMERA = 2

data class ManualPoint(
    val id: Long,
    val kind: Int,
    val lat: Double,
    val lon: Double,
    val createdAt: Long
)

/**
 * ذخیرهٔ محلی نقاط «ثبت سریع» (دست‌انداز/دوربین دستی) در filesDir/manual_points.json.
 * هیچ ارسالی به جایی ندارد. کاملاً با java.io تا در تست JVM آزمایش شود.
 */
class ManualPointStore(file: File) {
    private val file: File = file
    private val points = ArrayList<ManualPoint>()

    init { load() }

    fun load(): List<ManualPoint> {
        points.clear()
        try {
            if (file.isFile) {
                val root = Json.parse(file.readText(Charsets.UTF_8)).jsonObject()
                for (item in root["points"].jsonArray()) {
                    val o = item.jsonObject()
                    val id = o.long("id")
                    val kind = o.int("kind")
                    points.add(ManualPoint(id, kind, o.num("lat"), o.num("lon"), o.long("createdAt")))
                }
            }
        } catch (_: Throwable) {
            points.clear()
        }
        return all()
    }

    fun all(): List<ManualPoint> = points.sortedBy { it.id }

    fun add(kind: Int, lat: Double, lon: Double, nowMs: Long = System.currentTimeMillis()): ManualPoint {
        require(kind == MANUAL_KIND_HAZARD || kind == MANUAL_KIND_CAMERA) { "نوع نقطهٔ دستی نامعتبر است" }
        val id = (points.maxOfOrNull { it.id } ?: 0L) + 1L
        val p = ManualPoint(id, kind, lat, lon, nowMs)
        points.add(p)
        save()
        return p
    }

    fun remove(id: Long): Boolean {
        val removed = points.removeAll { it.id == id }
        if (removed) save()
        return removed
    }

    fun clear() {
        points.clear()
        save()
    }

    private fun save() {
        try {
            file.parentFile?.mkdirs()
            val json = buildString {
                append("{\"points\":[")
                for ((i, p) in all().withIndex()) {
                    if (i > 0) append(',')
                    append("{\"id\":").append(p.id)
                    append(",\"kind\":").append(p.kind)
                    append(",\"lat\":").append(p.lat)
                    append(",\"lon\":").append(p.lon)
                    append(",\"createdAt\":").append(p.createdAt)
                    append('}')
                }
                append("]}")
            }
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(json, Charsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Throwable) {
        }
    }
}
