package ir.mahdi.irannav.core

import kotlin.math.abs

data class BoundingBox(val minLat: Double, val minLon: Double, val maxLat: Double, val maxLon: Double) {
    fun contains(lat: Double, lon: Double): Boolean =
        lat >= minLat && lat <= maxLat && lon >= minLon && lon <= maxLon

    val centerLat: Double get() = (minLat + maxLat) / 2.0
    val centerLon: Double get() = (minLon + maxLon) / 2.0
    val areaDeg2: Double get() = (maxLat - minLat) * (maxLon - minLon)
}

data class ProvinceInfo(
    val id: String,
    val nameFa: String,
    val nameEn: String,
    val bbox: BoundingBox,
    val sizeBytes: Long = 0,
    val sha256: String = "",
    val url: String = "",
    val fileName: String = "",
    val roadCount: Int = 0,
    val hazardCount: Int = 0,
    val cameraCount: Int = 0
)

data class ManifestInfo(
    val version: Int,
    val updatedAt: String,
    val baseUrl: String,
    val provinces: List<ProvinceInfo>
)

object ProvinceCatalog {
    const val OWNER = "MohammadMahdiDev"
    const val REPO = "iran-nav-pickle"
    const val RELEASE_TAG = "provinces-v1"
    const val RAW_BASE = "https://raw.githubusercontent.com/$OWNER/$REPO/main/data"
    const val MANIFEST_URL = "$RAW_BASE/manifest.json"
    const val PROVINCES_URL = "$RAW_BASE/provinces.json"
    const val RELEASE_BASE = "https://github.com/$OWNER/$REPO/releases/download/$RELEASE_TAG"
    const val EXPECTED_PROVINCE_COUNT = 31

    private val SHA_RE = Regex("^[0-9a-fA-F]{64}$")
    private val ID_RE = Regex("^[a-z0-9-]+$")

    fun parseProvinces(jsonText: String): List<ProvinceInfo> {
        val root = Json.parse(jsonText)
        val list = when (root) {
            is List<*> -> root
            is Map<*, *> -> (root as Map<String, Any?>)["provinces"].jsonArray()
            else -> throw Json.ParseException("ساختار provinces.json نامعتبر است")
        }
        return list.map { parseProvince(it.jsonObject()) }
    }

    fun parseManifest(jsonText: String): ManifestInfo {
        val root = Json.parse(jsonText).jsonObject()
        val list = root["provinces"].jsonArray().map { parseProvince(it.jsonObject()) }
        return ManifestInfo(
            version = root.int("version"),
            updatedAt = root.str("updatedAt"),
            baseUrl = root.str("baseUrl"),
            provinces = list
        )
    }

    private fun parseProvince(o: Map<String, Any?>): ProvinceInfo {
        val id = o.str("id")
        require(id.isNotBlank()) { "شناسهٔ استان خالی است" }
        val bboxObj = o["bbox"].jsonObject()
        val bbox = if (bboxObj.isNotEmpty()) {
            BoundingBox(
                bboxObj.num("minLat"), bboxObj.num("minLon"),
                bboxObj.num("maxLat"), bboxObj.num("maxLon")
            )
        } else {
            val arr = o["bbox"].jsonArray().map { (it as Number).toDouble() }
            require(arr.size == 4) { "bbox استان $id باید ۴ عدد باشد" }
            BoundingBox(arr[1], arr[0], arr[3], arr[2])
        }
        val features = o["features"].jsonObject()
        return ProvinceInfo(
            id = id,
            nameFa = o.str("nameFa"),
            nameEn = o.str("nameEn"),
            bbox = bbox,
            sizeBytes = o.long("sizeBytes"),
            sha256 = o.str("sha256"),
            url = o.str("url"),
            fileName = o.str("fileName").ifBlank { "$id.irnav" },
            roadCount = o.int("roadCount").takeIf { it > 0 } ?: features.int("roads"),
            hazardCount = o.int("hazardCount").takeIf { it > 0 } ?: features.int("hazards"),
            cameraCount = o.int("cameraCount").takeIf { it > 0 } ?: features.int("cameras")
        )
    }

    /** بررسی سلامت کاتالوگ؛ فهرست خطاهای فارسی (خالی = سالم) */
    fun validate(provinces: List<ProvinceInfo>): List<String> {
        val errors = ArrayList<String>()
        if (provinces.size != EXPECTED_PROVINCE_COUNT) {
            errors.add("تعداد استان‌ها باید ${PersianFormat.digits(EXPECTED_PROVINCE_COUNT)} باشد، نه ${PersianFormat.digits(provinces.size)}")
        }
        val ids = HashSet<String>()
        for (p in provinces) {
            if (!ID_RE.matches(p.id)) errors.add("شناسهٔ نامعتبر: ${p.id}")
            if (!ids.add(p.id)) errors.add("شناسهٔ تکراری: ${p.id}")
            if (p.nameFa.isBlank()) errors.add("نام فارسی خالی برای ${p.id}")
            if (p.nameEn.isBlank()) errors.add("نام انگلیسی خالی برای ${p.id}")
            val b = p.bbox
            if (b.minLat < 24.0 || b.maxLat > 41.0 || b.minLon < 43.0 || b.maxLon > 64.5) {
                errors.add("bbox خارج از محدودهٔ ایران برای ${p.id}")
            }
            if (b.minLat >= b.maxLat || b.minLon >= b.maxLon) errors.add("bbox وارونه برای ${p.id}")
            if (p.sha256.isNotEmpty() && !SHA_RE.matches(p.sha256)) errors.add("SHA-256 نامعتبر برای ${p.id}")
        }
        return errors
    }

    /**
     * استانی که نقطه در bbox آن است؛ چون bboxها مستطیلی‌اند و روی هم می‌افتند،
     * از بین نامزدها نزدیک‌ترین مرکز bbox به نقطه انتخاب می‌شود (مثلاً شیراز در bbox بوشهر هم هست).
     */
    fun findByLocation(provinces: List<ProvinceInfo>, lat: Double, lon: Double): ProvinceInfo? {
        return provinces.filter { it.bbox.contains(lat, lon) }.minByOrNull { p ->
            Geo.distanceMeters(lat, lon, p.bbox.centerLat, p.bbox.centerLon)
        }
    }

    /** نزدیک‌ترین استان بر اساس فاصلهٔ مرکز bbox (وقتی نقطه در هیچ bbox نیست) */
    fun nearest(provinces: List<ProvinceInfo>, lat: Double, lon: Double): ProvinceInfo? {
        return provinces.minByOrNull { p ->
            Geo.distanceMeters(lat, lon, p.bbox.centerLat, p.bbox.centerLon)
        }
    }

    /** ساخت آدرس دانلود اگر در رکورد نیامده باشد */
    fun downloadUrl(p: ProvinceInfo, baseUrl: String = RELEASE_BASE): String =
        p.url.ifBlank { "${baseUrl.trimEnd('/')}/${p.fileName.ifBlank { p.id + ".irnav" }}" }
}
