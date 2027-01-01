package ir.mahdi.irannav.search

import org.json.JSONArray
import org.json.JSONObject

/** تاریخچهٔ جستجو (v3.3): آخرین ۱۵ مکان انتخاب‌شده، تازه‌ترین اول، بدون تکرار (نام + مختصات ~۱۰ متر). */
object SearchHistory {
    const val MAX = 15

    private fun key(h: PlaceHit) = h.title + "|" + Math.round(h.lat * 1e4) + "|" + Math.round(h.lon * 1e4)

    fun add(list: List<PlaceHit>, h: PlaceHit): List<PlaceHit> =
        (listOf(h.copy(distanceM = -1.0)) + list.filter { key(it) != key(h) }).take(MAX)

    fun encode(list: List<PlaceHit>): String {
        val a = JSONArray()
        for (h in list) a.put(JSONObject().put("name", h.name).put("nameFa", h.nameFa).put("nameEn", h.nameEn)
            .put("type", h.type).put("lat", h.lat).put("lon", h.lon).put("rank", h.rank))
        return a.toString()
    }

    fun decode(text: String?): List<PlaceHit> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching {
            val a = JSONArray(text)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                PlaceHit(o.optString("name"), o.optString("nameFa"), o.optString("nameEn"), o.optString("type"),
                    o.optDouble("lat"), o.optDouble("lon"), o.optInt("rank")).takeIf { !it.lat.isNaN() && !it.lon.isNaN() }
            }.take(MAX)
        }.getOrDefault(emptyList())
    }
}
