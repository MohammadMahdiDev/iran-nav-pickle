package ir.mahdi.irannav

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * نصب دارایی‌های نقشهٔ آفلاین (MBTiles نمونهٔ تهران + گلیف‌پک PBF وزیرمتن + اسپرایت‌شیت)
 * از APK به حافظهٔ داخلی برنامه، تا MapLibre Native بتواند مستقیماً با
 * `mbtiles://` / `file://` آن‌ها را بخواند.
 */
class MapAssets(private val context: Context) {

    data class MapInfo(
        val file: File,
        val minLon: Double,
        val minLat: Double,
        val maxLon: Double,
        val maxLat: Double,
        val centerLon: Double,
        val centerLat: Double,
        val minzoom: Int,
        val maxzoom: Int
    ) {
        val mbtilesUrl: String get() = "mbtiles://" + file.absolutePath
        val bounds: DoubleArray get() = doubleArrayOf(minLon, minLat, maxLon, maxLat)
    }

    val dataDir: File = File(context.filesDir, "mapdata")
    val mapsDir: File = File(dataDir, "maps")
    // v3: پوشهٔ تازه تا گلیف‌های وارونهٔ v2 (و هر کش احتمالی با همان URL) هرگز دوباره خوانده نشوند
    val glyphsDir: File = File(dataDir, "glyphs_v3")
    val spritesDir: File = File(dataDir, "sprites")

    val glyphsUrl: String get() = "file://" + File(glyphsDir, "{fontstack}/{range}.pbf").absolutePath
    val spriteUrl: String get() = "file://" + File(spritesDir, "sprite").absolutePath

    /** نصب/به‌روزرسانی دارایی‌ها در صورت نیاز و برگرداندن نقشهٔ فعال */
    fun ensureInstalled(): MapInfo {
        val marker = File(dataDir, ".assets_v2")
        // دارایی‌های داخلی بین ۲٫۰٫۰ و ۲٫۰٫۱ تغییری نکرده‌اند؛ بابراین نسخهٔ نشانگر ثابت مانده
        // تا به‌روزرسانی برنامه کپی مجدد ۱۰ مگابایت MBTiles را روی ترد اصلی تحمیل نکند.
        // v3.0.0: گلیف‌پک اصلاح‌شده (بدون وارونگی Y) و MBTiles گسترده‌تر → کپی دوباره لازم است.
        val wanted = "3.0.0"
        val fresh = marker.isFile && marker.readText().trim() == wanted &&
            File(mapsDir, "tehran-sample.mbtiles").isFile &&
            File(glyphsDir, "Vazirmatn-Regular/0-255.pbf").isFile &&
            File(spritesDir, "sprite.json").isFile &&
            File(spritesDir, "sprite.png").isFile
        if (!fresh) {
            dataDir.mkdirs()
            mapsDir.mkdirs()
            copyDir("maps", mapsDir)
            File(dataDir, "glyphs").deleteRecursively() // گلیف‌های وارونهٔ v2
            glyphsDir.deleteRecursively()
            copyDir("glyphs", glyphsDir)
            copyDir("sprites", spritesDir)
            marker.writeText(wanted)
        }
        val active = context.getSharedPreferences("irannav_v2", Context.MODE_PRIVATE)
            .getString("active_map", null)
        val candidates = listOfNotNull(
            active?.let { File(mapsDir, it) },
            File(mapsDir, "tehran-sample.mbtiles")
        ).filter { it.isFile }
        val file = candidates.firstOrNull() ?: File(mapsDir, "tehran-sample.mbtiles")
        return readInfo(file)
    }

    private fun copyDir(assetPath: String, dest: File) {
        val children = context.assets.list(assetPath) ?: return
        if (children.isEmpty()) {
            copyFile(assetPath, dest)
            return
        }
        dest.mkdirs()
        for (name in children) {
            copyDir("$assetPath/$name", File(dest, name))
        }
    }

    private fun copyFile(assetPath: String, dest: File) {
        dest.parentFile?.mkdirs()
        context.assets.open(assetPath).use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
    }

    private fun readInfo(file: File): MapInfo {
        var minLon = 51.32; var minLat = 35.68; var maxLon = 51.48; var maxLat = 35.77
        var cLon = 51.40; var cLat = 35.725
        var minz = 10; var maxz = 16
        try {
            val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            val md = HashMap<String, String>()
            db.rawQuery("SELECT name, value FROM metadata", null).use { c ->
                while (c.moveToNext()) md[c.getString(0)] = c.getString(1)
            }
            db.close()
            md["bounds"]?.split(",")?.mapNotNull { it.trim().toDoubleOrNull() }?.takeIf { it.size == 4 }?.let {
                minLon = it[0]; minLat = it[1]; maxLon = it[2]; maxLat = it[3]
            }
            md["center"]?.split(",")?.mapNotNull { it.trim().toDoubleOrNull() }?.takeIf { it.size >= 2 }?.let {
                cLon = it[0]; cLat = it[1]
            }
            md["minzoom"]?.toIntOrNull()?.let { minz = it }
            md["maxzoom"]?.toIntOrNull()?.let { maxz = it }
        } catch (_: Throwable) {
        }
        return MapInfo(file, minLon, minLat, maxLon, maxLat, cLon, cLat, minz, maxz)
    }
}
