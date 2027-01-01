package ir.mahdi.irannav.search

import ir.mahdi.irannav.core.Geo
import ir.mahdi.irannav.core.PersianText

data class PlaceHit(
    val name: String, val nameFa: String, val nameEn: String, val type: String,
    val lat: Double, val lon: Double, val rank: Int, var distanceM: Double = -1.0
) {
    val title: String get() = nameFa.ifEmpty { name }
}

/** مرتب‌سازی خالص و تست‌پذیر نتایج: تطابق کامل ← شروع نام ← اهمیت نوع ← فاصله. */
object SearchRank {
    fun score(hit: PlaceHit, normQuery: String): Double {
        val names = listOf(hit.name, hit.nameFa, hit.nameEn).filter { it.isNotEmpty() }.map { PersianText.normalize(it) }
        var s = hit.rank.toDouble()
        if (names.any { it == normQuery }) s += 200
        else if (names.any { it.startsWith(normQuery) }) s += 120
        else if (names.any { n -> n.split(' ').any { it.startsWith(normQuery) } }) s += 40
        if (hit.distanceM >= 0) s -= 18.0 * kotlin.math.log10(1.0 + hit.distanceM / 200.0) // ۲۰۰م ≈ ۵، ۲۰کم ≈ ۳۶
        return s
    }

    fun sort(hits: List<PlaceHit>, query: String, lat: Double?, lon: Double?, limit: Int = 60): List<PlaceHit> {
        val nq = PersianText.normalize(query)
        if (lat != null && lon != null) hits.forEach { it.distanceM = Geo.distanceMeters(lat, lon, it.lat, it.lon) }
        // یک مکان در دو منبع (تهرانِ داخلی + استان تهران) فقط یک‌بار
        val dedup = LinkedHashMap<String, PlaceHit>()
        for (h in hits) dedup.putIfAbsent("${h.title}|${h.type}|${"%.3f".format(java.util.Locale.US, h.lat)}|${"%.3f".format(java.util.Locale.US, h.lon)}", h)
        return dedup.values.sortedByDescending { score(it, nq) }.take(limit)
    }

    private val TYPE_FA = mapOf(
        "city" to "شهر", "town" to "شهر", "village" to "روستا", "suburb" to "محله", "borough" to "منطقه",
        "quarter" to "محله", "neighbourhood" to "محله", "hamlet" to "آبادی",
        "motorway" to "آزادراه", "trunk" to "بزرگراه", "primary" to "خیابان اصلی", "secondary" to "خیابان",
        "tertiary" to "خیابان", "residential" to "کوچه/خیابان", "unclassified" to "راه", "living_street" to "کوچه",
        "pedestrian" to "پیاده‌راه", "service" to "راه دسترسی",
        "hospital" to "بیمارستان", "clinic" to "درمانگاه", "pharmacy" to "داروخانه", "university" to "دانشگاه",
        "school" to "مدرسه", "mosque" to "مسجد", "place_of_worship" to "مکان مذهبی", "fuel" to "پمپ بنزین",
        "bank" to "بانک", "restaurant" to "رستوران", "cafe" to "کافه", "hotel" to "هتل", "museum" to "موزه",
        "park" to "پارک", "mall" to "مرکز خرید", "supermarket" to "فروشگاه", "marketplace" to "بازار",
        "station" to "ایستگاه", "aerodrome" to "فرودگاه", "cinema" to "سینما", "attraction" to "دیدنی",
        "parking" to "پارکینگ", "police" to "پلیس", "bakery" to "نانوایی"
    )

    fun typeFa(type: String): String = TYPE_FA[type] ?: "مکان"
}
