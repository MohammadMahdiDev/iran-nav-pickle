package ir.mahdi.irannav.search

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import ir.mahdi.irannav.core.PersianText
import ir.mahdi.irannav.offline.ProvinceStore
import java.io.File

/**
 * جستجوی آفلاین در نمایه‌های SQLite FTS4: تهرانِ داخل APK (`assets/maps/tehran-search.sqlite`) و
 * `<id>.search.sqlite` هر استانِ دانلودشده. فقط‌خواندنی، هر پرس‌وجو حداکثر ۱۵۰ ردیف از هر فایل (مناسب رم ۲ گیگ).
 */
class SearchIndex(private val context: Context) {
    private val dbs = LinkedHashMap<String, SQLiteDatabase>()

    private fun bundledFile(): File? {
        val out = File(context.filesDir, "mapdata/tehran-search.sqlite")
        val marker = File(context.filesDir, "mapdata/tehran-search.ver")
        val ver = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString() }.getOrDefault("0")
        if (out.isFile && marker.isFile && marker.readText() == ver) return out
        return try {
            out.parentFile?.mkdirs()
            val tmp = File(out.path + ".tmp")
            context.assets.open("maps/tehran-search.sqlite").use { i -> tmp.outputStream().use { i.copyTo(it) } }
            synchronized(dbs) { dbs.remove(out.path)?.close() }
            tmp.renameTo(out); marker.writeText(ver); out
        } catch (_: Exception) { null }
    }

    private fun files(): List<File> {
        val list = ArrayList<File>()
        bundledFile()?.let { list += it }
        ProvinceStore.dir.listFiles { f -> f.name.endsWith(".search.sqlite") }?.let { list += it.sortedBy { f -> f.name } }
        return list
    }

    private fun open(f: File): SQLiteDatabase? = synchronized(dbs) {
        dbs[f.path]?.takeIf { it.isOpen } ?: runCatching {
            SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
        }.getOrNull()?.also { dbs[f.path] = it }
    }

    /** روی نخ پس‌زمینه صدا بزنید. */
    fun search(query: String, lat: Double?, lon: Double?): List<PlaceHit> {
        val match = PersianText.ftsQuery(query) ?: return emptyList()
        val hits = ArrayList<PlaceHit>()
        for (f in files()) {
            val db = open(f) ?: continue
            runCatching {
                db.rawQuery(
                    "SELECT p.name, p.name_fa, p.name_en, p.type, p.lat, p.lon, p.rank FROM place_fts f " +
                        "JOIN place p ON p.id = f.docid WHERE f.norm MATCH ? ORDER BY p.rank DESC LIMIT 150",
                    arrayOf(match)
                ).use { c ->
                    while (c.moveToNext()) hits += PlaceHit(
                        c.getString(0) ?: "", c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "",
                        c.getDouble(4), c.getDouble(5), c.getInt(6)
                    )
                }
            }
        }
        return SearchRank.sort(hits, query, lat, lon)
    }

    fun close() = synchronized(dbs) { dbs.values.forEach { runCatching { it.close() } }; dbs.clear() }
}
