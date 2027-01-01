package ir.mahdi.irannav.core

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** یک استان در manifest ریلیز provinces-v2 (کاشی‌های برداری MBTiles). */
data class ProvinceEntry(
    val id: String,
    val nameFa: String,
    val nameEn: String,
    val minLon: Double, val minLat: Double, val maxLon: Double, val maxLat: Double,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val url: String,
    val minzoom: Int,
    val maxzoom: Int,
    /** نمایهٔ جستجوی آفلاین (اختیاری، از provinces-v3). */
    val searchUrl: String = "",
    val searchSha256: String = "",
    val searchSize: Long = 0,
    /** گراف مسیریابی آفلاین (اختیاری، v3.3). */
    val graphUrl: String = "",
    val graphSha256: String = "",
    val graphSize: Long = 0
)

data class ProvinceManifest(val version: Int, val tag: String, val provinces: List<ProvinceEntry>) {
    fun byId(id: String) = provinces.firstOrNull { it.id == id }
}

/** رکورد استانِ نصب‌شده (در installed.json) — bbox و زوم برای ساخت منبع MapLibre بدون باز کردن فایل. */
data class InstalledProvince(
    val id: String, val sha256: String, val sizeBytes: Long, val fileName: String,
    val minLon: Double, val minLat: Double, val maxLon: Double, val maxLat: Double,
    val minzoom: Int, val maxzoom: Int
)

object ProvinceManifestParser {
    private val SHA = Regex("^[0-9a-f]{64}$")
    private val ID = Regex("^[a-z0-9-]{2,40}$")

    /** ورودی‌های نامعتبر (بدون SHA درست، URL غیر https، اندازهٔ صفر) نادیده گرفته می‌شوند. */
    fun parse(text: String): ProvinceManifest {
        val root = Json.parse(text).jsonObject()
        val list = root["provinces"].jsonArray().mapNotNull { entry(it.jsonObject()) }
            .distinctBy { it.id }
        return ProvinceManifest(root.int("version"), root.str("tag"), list)
    }

    private fun searchField(o: Map<String, Any?>, k: String, group: String = "search"): String =
        ((o[group] as? Map<*, *>)?.get(k) as? String) ?: ""

    private fun entry(o: Map<String, Any?>): ProvinceEntry? {
        val id = o.str("id")
        val sha = o.str("sha256").lowercase()
        val url = o.str("url")
        val size = o.long("sizeBytes")
        val b = o["bbox"].jsonObject()
        if (!ID.matches(id) || !SHA.matches(sha) || !url.startsWith("https://") || size <= 0 || b.isEmpty()) return null
        val e = ProvinceEntry(
            id = id, nameFa = o.str("nameFa").ifEmpty { id }, nameEn = o.str("nameEn"),
            minLon = b.num("minLon"), minLat = b.num("minLat"), maxLon = b.num("maxLon"), maxLat = b.num("maxLat"),
            fileName = o.str("fileName").ifEmpty { "$id.mbtiles" }.substringAfterLast('/'),
            sizeBytes = size, sha256 = sha, url = url,
            minzoom = (o["minzoom"] as? Number)?.toInt() ?: 8,
            maxzoom = (o["maxzoom"] as? Number)?.toInt() ?: 15,
            searchUrl = searchField(o, "url").takeIf { it.startsWith("https://") } ?: "",
            searchSha256 = searchField(o, "sha256").lowercase().takeIf { SHA.matches(it) } ?: "",
            searchSize = (((o["search"] as? Map<*, *>)?.get("sizeBytes")) as? Number)?.toLong() ?: 0,
            graphUrl = searchField(o, "url", "graph").takeIf { it.startsWith("https://") } ?: "",
            graphSha256 = searchField(o, "sha256", "graph").lowercase().takeIf { SHA.matches(it) } ?: "",
            graphSize = (((o["graph"] as? Map<*, *>)?.get("sizeBytes")) as? Number)?.toLong() ?: 0
        )
        if (e.minLon >= e.maxLon || e.minLat >= e.maxLat) return null
        return e
    }
}

object Sha256 {
    fun hex(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun hex(file: File): String = file.inputStream().use { hex(it) }

    fun matches(file: File, expected: String): Boolean =
        file.isFile && hex(file).equals(expected.trim(), ignoreCase = true)
}

enum class ProvinceStatus { NOT_INSTALLED, DOWNLOADING, VERIFYING, INSTALLED, UPDATE_AVAILABLE, FAILED }

enum class ProvinceTab { ALL, INSTALLED, DOWNLOADING }

/** وضعیت در حال اجرای یک دانلود (از ProvinceDownloads). */
data class ActiveDownload(val id: String, val done: Long, val total: Long, val verifying: Boolean = false, val error: String? = null) {
    val fraction: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
}

object ProvinceLogic {
    fun status(entry: ProvinceEntry, installed: InstalledProvince?, active: ActiveDownload?): ProvinceStatus = when {
        active != null && active.error == null -> if (active.verifying) ProvinceStatus.VERIFYING else ProvinceStatus.DOWNLOADING
        active?.error != null -> ProvinceStatus.FAILED
        installed == null -> ProvinceStatus.NOT_INSTALLED
        !installed.sha256.equals(entry.sha256, ignoreCase = true) -> ProvinceStatus.UPDATE_AVAILABLE
        else -> ProvinceStatus.INSTALLED
    }

    fun inTab(tab: ProvinceTab, s: ProvinceStatus): Boolean = when (tab) {
        ProvinceTab.ALL -> true
        ProvinceTab.INSTALLED -> s == ProvinceStatus.INSTALLED || s == ProvinceStatus.UPDATE_AVAILABLE
        ProvinceTab.DOWNLOADING -> s == ProvinceStatus.DOWNLOADING || s == ProvinceStatus.VERIFYING
    }

    /** یکسان‌سازی ی/ک عربی، حذف نیم‌فاصله و اعراب برای جست‌وجوی فارسی. */
    fun normalize(s: String): String = s.lowercase()
        .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک').replace('ة', 'ه')
        .replace("\u200c", "").replace(" ", "").replace("-", "")
        .filterNot { it in '\u064B'..'\u0652' }

    fun matches(entry: ProvinceEntry, query: String): Boolean {
        val q = normalize(query.trim())
        if (q.isEmpty()) return true
        return normalize(entry.nameFa).contains(q) || normalize(entry.nameEn).contains(q) || normalize(entry.id).contains(q)
    }

    fun filter(
        manifest: ProvinceManifest, installed: Map<String, InstalledProvince>, active: Map<String, ActiveDownload>,
        tab: ProvinceTab, query: String
    ): List<ProvinceEntry> = manifest.provinces.filter {
        matches(it, query) && inTab(tab, status(it, installed[it.id], active[it.id]))
    }

    /** نصب‌شده‌هایی که دیگر در manifest نیستند هم روی نقشه می‌مانند (فقط حذفِ دستی). */
    fun installedRecord(e: ProvinceEntry) = InstalledProvince(
        e.id, e.sha256, e.sizeBytes, e.fileName, e.minLon, e.minLat, e.maxLon, e.maxLat, e.minzoom, e.maxzoom
    )

    fun encodeInstalled(list: Collection<InstalledProvince>): String = Json.stringify(list.sortedBy { it.id }.map {
        mapOf("id" to it.id, "sha256" to it.sha256, "sizeBytes" to it.sizeBytes, "fileName" to it.fileName,
            "minLon" to it.minLon, "minLat" to it.minLat, "maxLon" to it.maxLon, "maxLat" to it.maxLat,
            "minzoom" to it.minzoom, "maxzoom" to it.maxzoom)
    })

    fun decodeInstalled(text: String): Map<String, InstalledProvince> = try {
        Json.parse(text).jsonArray().map { it.jsonObject() }.filter { it.str("id").isNotEmpty() }.associate {
            it.str("id") to InstalledProvince(it.str("id"), it.str("sha256"), it.long("sizeBytes"), it.str("fileName"),
                it.num("minLon"), it.num("minLat"), it.num("maxLon"), it.num("maxLat"),
                it.int("minzoom").takeIf { z -> z > 0 } ?: 8, it.int("maxzoom").takeIf { z -> z > 0 } ?: 15)
        }
    } catch (_: Exception) { emptyMap() }

    /** شروع Range برای ادامهٔ دانلود: اگر part از فایل کامل بزرگ‌تر است، از صفر. */
    fun resumeOffset(partLength: Long, expectedSize: Long): Long =
        if (partLength in 1 until expectedSize) partLength else 0L

    fun formatSize(bytes: Long): String {
        val mb = bytes / 1_000_000.0
        val s = if (mb >= 1000) String.format(java.util.Locale.US, "%.2f گیگابایت", mb / 1000)
        else if (mb >= 10) String.format(java.util.Locale.US, "%.0f مگابایت", mb)
        else String.format(java.util.Locale.US, "%.1f مگابایت", mb)
        return PersianFormat.digits(s)
    }
}
