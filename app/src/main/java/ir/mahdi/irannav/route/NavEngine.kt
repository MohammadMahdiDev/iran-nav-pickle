package ir.mahdi.irannav.route

import android.content.Context
import ir.mahdi.irannav.offline.ProvinceStore
import java.io.File

/**
 * انتخاب گراف و اجرای مسیریابی: گراف تهرانِ داخل APK (`assets/maps/tehran.graph`) و `<id>.graph` هر
 * استانِ دانلودشده. گرافی انتخاب می‌شود که هر دو نقطه در شبکهٔ آن باشند (کوچک‌ترین اول). گراف‌ها map
 * می‌شوند و فقط مسیرِ باز نگه داشته می‌شود؛ همهٔ کار روی نخ پس‌زمینه صدا زده شود.
 */
class NavEngine(private val context: Context) {
    /** [via] نام طولانی‌ترین خیابانِ مسیر (برای تمایز جایگزین‌ها: «از انقلاب») */
    class Plan(val route: RouteResult, val steps: List<Step>, val graphName: String, val via: String)

    private fun viaName(g: RoadGraph, r: RouteResult): String {
        val byName = HashMap<Int, Double>()
        for (pc in r.pieces) if (pc.nameIdx >= 0) byName[pc.nameIdx] = (byName[pc.nameIdx] ?: 0.0) + pc.lengthM
        return byName.maxByOrNull { it.value }?.key?.let { g.name(it) } ?: ""
    }

    private val open = LinkedHashMap<String, RoadGraph>()

    private fun bundled(): File? {
        val out = File(context.filesDir, "mapdata/tehran.graph")
        val marker = File(context.filesDir, "mapdata/tehran.graph.ver")
        val ver = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString() }.getOrDefault("0")
        if (out.isFile && marker.isFile && marker.readText() == ver) return out
        return try {
            out.parentFile?.mkdirs()
            val tmp = File(out.path + ".tmp")
            context.assets.open("maps/tehran.graph").use { i -> tmp.outputStream().use { i.copyTo(it, 64 * 1024) } }
            synchronized(open) { open.remove(out.path) }
            out.delete(); tmp.renameTo(out); marker.writeText(ver); out
        } catch (_: Exception) { null }
    }

    fun graphFiles(): List<File> {
        val list = ArrayList<File>()
        bundled()?.let { list += it }
        ProvinceStore.dir.listFiles { f -> f.name.endsWith(".graph") }?.sortedBy { it.length() }?.let { list += it }
        return list
    }

    private fun graph(f: File): RoadGraph? = synchronized(open) {
        open[f.path] ?: runCatching { RoadGraph.open(f) }.getOrNull()?.also { open[f.path] = it }
    }

    fun hasAnyGraph() = graphFiles().isNotEmpty()

    /** null یعنی هیچ گرافی هر دو نقطه را ندارد؛ [Failure] علت را می‌گوید. */
    fun plan(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double, mode: TravelMode,
             alternatives: Boolean = true): Result<List<Plan>> {
        var covered = false
        for (f in graphFiles()) {
            val g = graph(f) ?: continue
            if (!g.contains(fromLat, fromLon) || !g.contains(toLat, toLon)) continue
            covered = true
            val router = Router(g)
            val rs = router.alternatives(fromLat, fromLon, toLat, toLon, mode, if (alternatives) 3 else 1)
            if (rs.isEmpty()) continue
            return Result.success(rs.map { r ->
                Plan(r, Instructions.build(r.pieces, { g.name(it) }) { node -> g.hasRoundaboutExit(node) }, f.nameWithoutExtension,
                    viaName(g, r))
            })
        }
        return Result.failure(Failure(if (covered) "مسیری بین این دو نقطه در دادهٔ آفلاین پیدا نشد"
            else "دادهٔ مسیریابی این محدوده نصب نیست؛ نقشهٔ استان را از «نقشه‌های آفلاین» دریافت کنید"))
    }

    class Failure(msg: String) : Exception(msg)
}
