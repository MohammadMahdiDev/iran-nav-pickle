package ir.mahdi.irannav.theme

import org.json.JSONArray
import org.json.JSONObject

/**
 * سازندهٔ استایل کامل MapLibre (نسخهٔ ۸) برای تم داده‌شده:
 *   - پس‌زمینه، پهنه‌های شهری، پارک‌ها، آب
 *   - ساختمان‌های سه‌بعدی fill-extrusion با گرادیان ارتفاع
 *   - شبکهٔ راه دوپاسه (casing + fill) با line-cap/line-join گرد و بدون خط‌چین روی کوچه‌ها
 *   - خط گرم کهربایی روی بزرگراه‌ها
 *   - برچسب‌های فارسی راست‌به‌چپ با symbol-placement: line و جلوگیری خودکار از روی‌هم‌افتادگی
 *   - آیکن‌های وکتور دوربین سرعت، دست‌انداز، نقاط شاخص و نقاط ثبت‌شدهٔ کاربر
 */
object StyleBuilder {

    const val FONT_REGULAR = "Vazirmatn-Regular"
    const val FONT_BOLD = "Vazirmatn-Bold"

    private fun ja(vararg items: Any?): JSONArray {
        val a = JSONArray()
        for (i in items) a.put(i)
        return a
    }

    private fun obj(vararg pairs: Pair<String, Any?>): JSONObject {
        val o = JSONObject()
        for ((k, v) in pairs) o.put(k, v)
        return o
    }

    private fun zoomStops(stops: List<Pair<Number, Number>>): JSONArray {
        val a = JSONArray()
        a.put("interpolate")
        a.put(ja("linear"))
        a.put(ja("zoom"))
        for ((z, w) in stops) {
            a.put(z)
            a.put(w)
        }
        return a
    }

    private fun matchColor(map: Map<String, String>, fallback: String): JSONArray {
        val a = JSONArray()
        a.put("match")
        a.put(ja("get", "class"))
        for ((k, v) in map) {
            a.put(k)
            a.put(v)
        }
        a.put(fallback)
        return a
    }

    private fun classFilter(classes: List<String>): JSONArray =
        ja("match", ja("get", "class"), JSONArray(classes), true, false)

    /** عرض بدنهٔ هر کلاس راه بر حسب زوم (پیکسل منطقی) */
    private val ROAD_WIDTHS: Map<String, List<Pair<Number, Number>>> = mapOf(
        // v3.6.0: سلسله‌مراتب واضح‌تر — راه‌های فرعی کمی باریک‌تر، شریانی‌ها در زوم میانی پهن‌تر
        "path" to listOf(11 to 0.4, 14 to 0.9, 16 to 1.8, 18 to 3.6),
        "track" to listOf(12 to 0.6, 15 to 1.4, 16 to 2.4, 18 to 5.0),
        "service" to listOf(13 to 0.8, 15 to 1.8, 16 to 3.1, 18 to 7.0),
        "living" to listOf(13 to 1.0, 15 to 2.2, 16 to 3.9, 18 to 9.0),
        "residential" to listOf(12 to 0.5, 13 to 1.2, 14 to 2.1, 15 to 3.5, 16 to 6.2, 18 to 15.0),
        "pedestrian" to listOf(13 to 0.9, 15 to 2.0, 16 to 4.0, 18 to 9.0),
        "tertiary" to listOf(12 to 0.9, 13 to 1.8, 14 to 2.9, 15 to 4.7, 16 to 8.3, 18 to 19.0),
        "secondary" to listOf(10 to 0.4, 11 to 0.7, 12 to 1.4, 13 to 2.2, 14 to 3.5, 15 to 5.7, 16 to 10.4, 18 to 24.0),
        "primary" to listOf(8 to 0.4, 9 to 0.6, 10 to 0.9, 11 to 1.5, 12 to 2.2, 13 to 3.3, 14 to 4.9, 15 to 7.8, 16 to 13.2, 18 to 30.0),
        "trunk" to listOf(7 to 0.5, 8 to 0.7, 9 to 0.9, 10 to 1.5, 11 to 2.3, 12 to 3.3, 13 to 4.7, 14 to 6.8, 15 to 10.5, 16 to 16.8, 18 to 36.0),
        "motorway" to listOf(7 to 0.6, 8 to 0.8, 9 to 1.1, 10 to 1.7, 11 to 2.6, 12 to 3.7, 13 to 5.3, 14 to 7.7, 15 to 12.0, 16 to 19.2, 18 to 40.0),
    )

    private val ROAD_DRAW_ORDER = listOf(
        "path", "track", "service", "living", "residential", "pedestrian",
        "tertiary", "secondary", "primary", "trunk", "motorway"
    )

    private val POI_ICONS = listOf(
        "fuel" to "poi_fuel", "hospital" to "poi_hospital", "pharmacy" to "poi_pharmacy",
        "mosque" to "poi_mosque", "restaurant" to "poi_restaurant", "cafe" to "poi_cafe",
        "school" to "poi_school", "university" to "poi_university", "bank" to "poi_bank",
        "supermarket" to "poi_supermarket", "shop" to "poi_shop", "metro" to "poi_metro",
        "bus" to "poi_bus", "park" to "poi_park", "hotel" to "poi_hotel",
        "attraction" to "poi_attraction", "museum" to "poi_museum", "sport" to "poi_sport",
        "taxi" to "poi_taxi", "police" to "poi_police"
    )

    private val POI_LABELED = listOf(
        "fuel", "hospital", "pharmacy", "mosque", "restaurant", "cafe", "school",
        "university", "bank", "supermarket", "metro", "bus", "park", "hotel",
        "attraction", "museum"
    )

    /** منبع MBTiles اضافی (نقشهٔ آفلاین یک استان) که کنار منبع پایهٔ تهران رسم می‌شود. */
    data class ExtraSource(val id: String, val mbtilesUrl: String, val bounds: DoubleArray, val minzoom: Int, val maxzoom: Int)

    fun build(
        theme: MapTheme,
        mbtilesUrl: String,
        glyphsUrl: String,
        spriteUrl: String,
        bounds: DoubleArray,
        centerLon: Double,
        centerLat: Double,
        initialZoom: Double = 14.6,
        extraSources: List<ExtraSource> = emptyList()
    ): String {
        val style = JSONObject()
        style.put("version", 8)
        style.put("name", "Iran Nav — ${theme.nameFa}")
        style.put("center", ja(centerLon, centerLat))
        style.put("zoom", initialZoom)
        style.put("pitch", 0)
        style.put("bearing", 0)
        style.put("light", obj(
            "anchor" to "viewport",
            "color" to (if (theme.isDark) "#FFE9CC" else "#FFFFFF"),
            "intensity" to (if (theme.isDark) 0.32 else 0.22),
            "position" to ja(1.4, 210, 32)
        ))
        style.put("glyphs", glyphsUrl)
        style.put("sprite", spriteUrl)

        val sources = JSONObject()
        sources.put("base", obj(
            "type" to "vector",
            "tiles" to ja(mbtilesUrl),
            "minzoom" to 10,
            "maxzoom" to 16,
            "bounds" to ja(bounds[0], bounds[1], bounds[2], bounds[3]),
            "attribution" to "© OpenStreetMap contributors (ODbL)"
        ))
        for (x in extraSources) {
            sources.put("prov-${x.id}", obj(
                "type" to "vector",
                "tiles" to ja(x.mbtilesUrl),
                "minzoom" to x.minzoom,
                "maxzoom" to x.maxzoom,
                "bounds" to ja(x.bounds[0], x.bounds[1], x.bounds[2], x.bounds[3])
            ))
        }
        sources.put("manual", obj(
            "type" to "geojson",
            "data" to obj("type" to "FeatureCollection", "features" to JSONArray())
        ))
        for (gid in listOf("pin", "route", "route-alt")) sources.put(gid, obj(
            "type" to "geojson",
            "data" to obj("type" to "FeatureCollection", "features" to JSONArray())
        ))
        sources.put("user", obj(
            "type" to "geojson",
            "data" to obj("type" to "FeatureCollection", "features" to JSONArray())
        ))
        style.put("sources", sources)

        val layers = JSONArray()

        // ---------- پایه
        layers.put(obj(
            "id" to "background", "type" to "background",
            "paint" to obj("background-color" to theme.background)
        ))

        layers.put(obj(
            "id" to "landuse", "type" to "fill", "source" to "base", "source-layer" to "landuse",
            "paint" to obj(
                "fill-color" to matchColor(theme.landuse, theme.landuseFallback),
                "fill-opacity" to 0.95
            )
        ))

        layers.put(obj(
            "id" to "park", "type" to "fill", "source" to "base", "source-layer" to "park",
            "paint" to obj(
                "fill-color" to matchColor(theme.park, theme.parkFallback),
                "fill-opacity" to 0.95
            )
        ))

        layers.put(obj(
            "id" to "water", "type" to "fill", "source" to "base", "source-layer" to "water",
            "paint" to obj("fill-color" to theme.water, "fill-opacity" to 1.0)
        ))

        layers.put(obj(
            "id" to "waterway", "type" to "line", "source" to "base", "source-layer" to "waterway",
            "layout" to obj("line-cap" to "round", "line-join" to "round"),
            "paint" to obj(
                "line-color" to theme.waterway,
                "line-opacity" to 0.95,
                "line-width" to ja(
                    "match", ja("get", "class"), "river",
                    zoomStops(listOf(12 to 1.2, 16 to 4.2, 18 to 9.0)),
                    zoomStops(listOf(14 to 0.7, 16 to 1.6, 18 to 3.5))
                )
            )
        ))

        layers.put(obj(
            "id" to "rail", "type" to "line", "source" to "base", "source-layer" to "rail",
            "minzoom" to 10,
            "layout" to obj("line-cap" to "butt", "line-join" to "round"),
            "paint" to obj(
                "line-color" to theme.rail,
                "line-opacity" to 0.85,
                "line-width" to zoomStops(listOf(12 to 0.9, 15 to 1.8, 17 to 3.2)),
                "line-dasharray" to ja(2.2, 1.6)
            )
        ))

        // ---------- ساختمان‌های سه‌بعدی
        layers.put(obj(
            "id" to "building-3d", "type" to "fill-extrusion",
            "source" to "base", "source-layer" to "building", "minzoom" to 15,
            "paint" to obj(
                "fill-extrusion-color" to ja(
                    "interpolate", ja("linear"), ja("get", "render_height"),
                    0, theme.buildingLow, 12, theme.buildingMid, 42, theme.buildingHigh
                ),
                "fill-extrusion-height" to ja("get", "render_height"),
                "fill-extrusion-base" to ja("get", "render_min_height"),
                "fill-extrusion-opacity" to theme.buildingOpacity,
                "fill-extrusion-vertical-gradient" to true
            )
        ))

        // ---------- شبکهٔ راه: دوپاسه (حاشیهٔ تیره + بدنه) با گوشه‌های گرد
        val casingExtra = zoomStops(listOf(7 to 0.2, 9 to 0.4, 10 to 0.7, 12 to 1.1, 14 to 1.6, 16 to 2.6, 18 to 4.2))
        for (cls in ROAD_DRAW_ORDER) {
            val width = zoomStops(ROAD_WIDTHS[cls]!!)
            val filter = ja("==", ja("get", "class"), cls)
            layers.put(obj(
                "id" to "road-casing-$cls", "type" to "line", "source" to "base", "source-layer" to "road",
                "filter" to filter,
                "layout" to obj("line-cap" to "round", "line-join" to "round"),
                "paint" to obj(
                    "line-color" to theme.roadCasing,
                    "line-opacity" to 0.9,
                    "line-width" to ja("+", width, casingExtra)
                )
            ))
            layers.put(obj(
                "id" to "road-fill-$cls", "type" to "line", "source" to "base", "source-layer" to "road",
                "filter" to filter,
                "layout" to obj("line-cap" to "round", "line-join" to "round"),
                "paint" to obj(
                    "line-color" to (theme.roadFill[cls] ?: theme.roadFill["residential"]!!),
                    "line-width" to width
                )
            ))
        }

        // ---------- خط گرم کهربایی روی بزرگراه‌ها و شاهراه‌ها (تمایز خلاقانه)
        val accent = theme.highwayAccent
        if (accent != null) {
            layers.put(obj(
                "id" to "highway-accent", "type" to "line", "source" to "base", "source-layer" to "road",
                "minzoom" to 9,
                "filter" to ja(
                    "all",
                    ja("match", ja("get", "class"), ja("motorway", "trunk"), true, false),
                    ja("!", ja("has", "tunnel"))
                ),
                "layout" to obj("line-cap" to "round", "line-join" to "round"),
                "paint" to obj(
                    "line-color" to accent,
                    "line-opacity" to 0.9,
                    "line-width" to ja(
                        "max", 0.55,
                        ja("*", zoomStops(ROAD_WIDTHS["motorway"]!!), 0.15)
                    )
                )
            ))
        }

        // ---------- برچسب خیابان‌ها (symbol-placement: line، بدون تداخل)
        layers.put(obj(
            "id" to "road-label-major", "type" to "symbol", "source" to "base", "source-layer" to "road",
            "minzoom" to 12,
            "filter" to ja(
                "all", ja("has", "name"),
                ja("match", ja("get", "class"), ja("motorway", "trunk", "primary", "secondary"), true, false)
            ),
            "layout" to obj(
                "symbol-placement" to "line",
                "symbol-spacing" to 300,
                "text-field" to ja("get", "name"),
                "text-font" to ja(FONT_REGULAR),
                "text-size" to ja(
                    "interpolate", ja("linear"), ja("zoom"),
                    12, ja("match", ja("get", "class"), "motorway", 10.5, "trunk", 10.0, 9.2),
                    15, ja("match", ja("get", "class"), "motorway", 12.8, "trunk", 12.2, 11.2),
                    17, ja("match", ja("get", "class"), "motorway", 15.0, "trunk", 14.4, 13.2)
                ),
                "text-max-angle" to 28,
                "text-padding" to 8,
                "text-allow-overlap" to false,
                "symbol-avoid-edges" to true,
                "text-pitch-alignment" to "viewport",
                "text-rotation-alignment" to "map"
            ),
            "paint" to obj(
                "text-color" to ja(
                    "match", ja("get", "class"), "motorway", theme.labelMajor, "trunk", theme.labelMajor, theme.label
                ),
                "text-halo-color" to theme.labelHalo,
                "text-halo-width" to 1.7,
                "text-halo-blur" to 0.55,
                "text-opacity" to 0.96
            )
        ))

        layers.put(obj(
            "id" to "road-label-minor", "type" to "symbol", "source" to "base", "source-layer" to "road",
            "minzoom" to 15,
            "filter" to ja(
                "all", ja("has", "name"),
                ja("match", ja("get", "class"), ja("tertiary", "residential", "living", "pedestrian"), true, false)
            ),
            "layout" to obj(
                "symbol-placement" to "line",
                "symbol-spacing" to 230,
                "text-field" to ja("get", "name"),
                "text-font" to ja(FONT_REGULAR),
                "text-size" to ja(
                    "interpolate", ja("linear"), ja("zoom"),
                    15, ja("match", ja("get", "class"), "tertiary", 10.2, 9.2),
                    17, ja("match", ja("get", "class"), "tertiary", 12.2, 11.2)
                ),
                "text-max-angle" to 30,
                "text-padding" to 5,
                "text-allow-overlap" to false,
                "symbol-avoid-edges" to true,
                "text-pitch-alignment" to "viewport",
                "text-rotation-alignment" to "map"
            ),
            "paint" to obj(
                "text-color" to theme.labelMinor,
                "text-halo-color" to theme.labelHalo,
                "text-halo-width" to 1.5,
                "text-halo-blur" to 0.5,
                "text-opacity" to 0.94
            )
        ))

        // ---------- نام شهر و محله‌ها
        layers.put(obj(
            "id" to "place-city", "type" to "symbol", "source" to "base", "source-layer" to "place",
            "minzoom" to 6,
            "filter" to classFilter(listOf("city", "town")),
            "layout" to obj(
                "text-field" to ja("get", "name"),
                "text-font" to ja(FONT_BOLD),
                "text-size" to zoomStops(listOf(9 to 12.5, 12 to 17.0, 15 to 25.0)),
                "text-max-width" to 8,
                "text-allow-overlap" to false,
                "text-padding" to 10,
                "symbol-avoid-edges" to true
            ),
            "paint" to obj(
                "text-color" to theme.place,
                "text-halo-color" to theme.labelHalo,
                "text-halo-width" to 2.0,
                "text-halo-blur" to 0.7,
                "text-opacity" to 0.97
            )
        ))

        layers.put(obj(
            "id" to "place-area", "type" to "symbol", "source" to "base", "source-layer" to "place",
            "minzoom" to 10,
            "filter" to classFilter(listOf("suburb", "borough", "quarter", "neighbourhood", "village", "hamlet")),
            "layout" to obj(
                "text-field" to ja("get", "name"),
                "text-font" to ja(FONT_BOLD),
                "text-size" to ja(
                    "interpolate", ja("linear"), ja("zoom"),
                    11, ja(
                        "match", ja("get", "class"),
                        "suburb", 11.0, "borough", 11.0, "quarter", 11.0,
                        "neighbourhood", 10.2, "village", 11.5, 10.5
                    ),
                    16, ja(
                        "match", ja("get", "class"),
                        "suburb", 17.5, "borough", 16.0, "quarter", 15.0,
                        "neighbourhood", 14.5, "village", 17.0, 14.0
                    )
                ),
                "text-max-width" to 8,
                "text-allow-overlap" to false,
                "text-padding" to 9,
                "symbol-avoid-edges" to true
            ),
            "paint" to obj(
                "text-color" to ja(
                    "match", ja("get", "class"), "neighbourhood", theme.placeSub, "quarter", theme.placeSub, theme.place
                ),
                "text-halo-color" to theme.labelHalo,
                "text-halo-width" to 1.8,
                "text-halo-blur" to 0.6,
                "text-opacity" to 0.95
            )
        ))

        // ---------- نقاط شاخص (آیکن + نام در زوم بالا)
        val poiMatch = JSONArray()
        poiMatch.put("match")
        poiMatch.put(ja("get", "class"))
        for ((cls, icon) in POI_ICONS) {
            poiMatch.put(cls)
            poiMatch.put(icon)
        }
        poiMatch.put("poi_default")

        layers.put(obj(
            "id" to "poi-icon", "type" to "symbol", "source" to "base", "source-layer" to "poi",
            "minzoom" to 14.5,
            "filter" to ja("!=", ja("get", "class"), "shop"),
            "layout" to obj(
                "icon-image" to poiMatch,
                "icon-size" to zoomStops(listOf(15 to 0.48, 17 to 0.72)),
                "icon-allow-overlap" to false,
                "icon-padding" to 3,
                "symbol-sort-key" to ja("match", ja("get", "class"), "fuel", 1, "hospital", 1, "metro", 2, "park", 2, 5)
            )
        ))

        layers.put(obj(
            "id" to "poi-icon-shop", "type" to "symbol", "source" to "base", "source-layer" to "poi",
            "minzoom" to 16.4,
            "filter" to ja("==", ja("get", "class"), "shop"),
            "layout" to obj(
                "icon-image" to "poi_shop",
                "icon-size" to zoomStops(listOf(16.4 to 0.42, 18 to 0.6)),
                "icon-allow-overlap" to false,
                "icon-padding" to 3,
                "symbol-sort-key" to 9
            )
        ))

        layers.put(obj(
            "id" to "poi-label", "type" to "symbol", "source" to "base", "source-layer" to "poi",
            "minzoom" to 15.5,
            "filter" to ja("all", ja("has", "name"), classFilter(POI_LABELED)),
            "layout" to obj(
                "text-field" to ja("get", "name"),
                "text-font" to ja(FONT_REGULAR),
                "text-size" to zoomStops(listOf(16 to 10.2, 17.5 to 11.6)),
                "text-max-width" to 7,
                "text-offset" to ja(0, 1.25),
                "text-anchor" to "top",
                "text-optional" to true,
                "text-allow-overlap" to false,
                "text-padding" to 4
            ),
            "paint" to obj(
                "text-color" to theme.poiLabel,
                "text-halo-color" to theme.poiHalo,
                "text-halo-width" to 1.4,
                "text-halo-blur" to 0.5,
                "text-opacity" to 0.93
            )
        ))

        // ---------- v3.3: پلاک ساختمان‌ها (z17+)
        layers.put(obj(
            "id" to "housenumber", "type" to "symbol", "source" to "base", "source-layer" to "housenumber",
            "minzoom" to 17,
            "layout" to obj(
                "text-field" to ja("get", "n"),
                "text-font" to ja(FONT_REGULAR),
                "text-size" to zoomStops(listOf(17 to 9.5, 19 to 11.5)),
                "text-padding" to 2,
                "text-allow-overlap" to false
            ),
            "paint" to obj("text-color" to theme.poiLabel, "text-halo-color" to theme.poiHalo,
                "text-halo-width" to 1.2, "text-opacity" to 0.7)
        ))

        // ---------- دست‌انداز و دوربین سرعت
        layers.put(obj(
            "id" to "hazard-icon", "type" to "symbol", "source" to "base", "source-layer" to "traffic_calming",
            "minzoom" to 15,
            "layout" to obj(
                "icon-image" to "hazard",
                "icon-size" to zoomStops(listOf(15 to 0.52, 17 to 0.78)),
                "icon-allow-overlap" to false,
                "icon-padding" to 2,
                "symbol-sort-key" to 3
            )
        ))

        layers.put(obj(
            "id" to "camera-icon", "type" to "symbol", "source" to "base", "source-layer" to "speed_camera",
            "minzoom" to 14,
            "layout" to obj(
                "icon-image" to "speed_camera",
                "icon-size" to zoomStops(listOf(14 to 0.5, 16 to 0.72, 18 to 0.95)),
                "icon-allow-overlap" to false,
                "icon-padding" to 3,
                "symbol-sort-key" to 2
            )
        ))

        // ---------- مسیر و پین مقصد (جستجو/مسیریابی آفلاین)
        // v3.3: مسیرهای جایگزین (کم‌رنگ، زیر مسیر اصلی؛ لمس ← انتخاب)
        layers.put(obj(
            "id" to "route-alt-line", "type" to "line", "source" to "route-alt",
            "layout" to obj("line-cap" to "round", "line-join" to "round"),
            "paint" to obj("line-color" to theme.uiTextDim, "line-opacity" to 0.75,
                "line-width" to zoomStops(listOf(8 to 2.5, 14 to 6, 18 to 12)))
        ))
        if (theme.routeGlow) {
            // v3.7.1: هالهٔ نرم به رنگ تأکید زیر مسیر (درخشش طرح شب)
            layers.put(obj(
                "id" to "route-glow", "type" to "line", "source" to "route",
                "layout" to obj("line-cap" to "round", "line-join" to "round"),
                "paint" to obj("line-color" to theme.accent, "line-opacity" to 0.35, "line-blur" to 6,
                    "line-width" to zoomStops(listOf(8 to 10, 14 to 22, 18 to 40)))
            ))
        }
        layers.put(obj(
            "id" to "route-casing", "type" to "line", "source" to "route",
            "layout" to obj("line-cap" to "round", "line-join" to "round"),
            // v3.6.0: لبهٔ مسیر سفید در تم روشن و تیره در تم شب؛ مسیر پهن‌تر و خواناتر
            // v3.7.1: MapLibre رنگ ۸ رقمی را #RRGGBBAA می‌خواند؛ «#E6000000» عملاً شفاف بود ← rgba
            "paint" to obj("line-color" to (if (theme.isDark) "rgba(0,0,0,0.9)" else "#FFFFFF"), "line-width" to zoomStops(listOf(8 to 5, 14 to 11, 18 to 22)))
        ))
        layers.put(obj(
            "id" to "route-line", "type" to "line", "source" to "route",
            "layout" to obj("line-cap" to "round", "line-join" to "round"),
            "paint" to obj("line-color" to theme.accent, "line-width" to zoomStops(listOf(8 to 3, 14 to 7, 18 to 15)))
        ))
        layers.put(obj(
            "id" to "pin-halo", "type" to "circle", "source" to "pin",
            "paint" to obj("circle-radius" to 13, "circle-color" to theme.accent, "circle-opacity" to 0.28)
        ))
        layers.put(obj(
            "id" to "pin-core", "type" to "circle", "source" to "pin",
            "paint" to obj("circle-radius" to 6.5, "circle-color" to theme.accent,
                "circle-stroke-color" to "#FFFFFF", "circle-stroke-width" to 2)
        ))

        // ---------- نقاط «ثبت سریع» کاربر (GeoJSON آفلاین)
        layers.put(obj(
            "id" to "manual-icon", "type" to "symbol", "source" to "manual",
            "layout" to obj(
                "icon-image" to ja(
                    "match", ja("get", "kind"), "camera", "manual_camera", "manual_hazard"
                ),
                "icon-size" to 0.78,
                "icon-allow-overlap" to true,
                "symbol-sort-key" to 0
            )
        ))

        // ---------- نشان موقعیت کاربر (نقطهٔ گرم با هاله)
        layers.put(obj(
            "id" to "user-accuracy", "type" to "circle", "source" to "user",
            "paint" to obj(
                "circle-radius" to ja(
                    "interpolate", ja("linear"), ja("get", "accuracy"),
                    5, 12, 30, 26, 100, 68, 300, 140
                ),
                "circle-color" to theme.accent,
                "circle-opacity" to 0.13,
                "circle-stroke-color" to theme.accent,
                "circle-stroke-opacity" to 0.25,
                "circle-stroke-width" to 1
            )
        ))
        layers.put(obj(
            "id" to "user-halo", "type" to "circle", "source" to "user",
            "paint" to obj(
                "circle-radius" to 13,
                "circle-color" to theme.accent,
                "circle-opacity" to 0.22
            )
        ))
        layers.put(obj(
            "id" to "user-core", "type" to "circle", "source" to "user",
            "paint" to obj(
                "circle-radius" to 7.5,
                "circle-color" to "#FFFFFF",
                "circle-stroke-color" to theme.accent,
                "circle-stroke-width" to 3.6
            )
        ))

        style.put("layers", withExtraSources(layers, extraSources))
        return style.toString()
    }

    /**
     * هر لایهٔ منبع «base» برای هر استانِ نصب‌شده یک‌بار دیگر (با همان اسکیما و سبک) درست پس از خودش
     * تکرار می‌شود تا ترتیب رسم (پهنه ← راه ← برچسب) میان همهٔ منابع یکسان بماند.
     */
    private fun withExtraSources(layers: JSONArray, extras: List<ExtraSource>): JSONArray {
        if (extras.isEmpty()) return layers
        val out = JSONArray()
        for (i in 0 until layers.length()) {
            val l = layers.getJSONObject(i)
            out.put(l)
            if (l.optString("source") != "base") continue
            for (x in extras) {
                val copy = JSONObject(l.toString())
                copy.put("id", l.getString("id") + "@" + x.id)
                copy.put("source", "prov-${x.id}")
                out.put(copy)
            }
        }
        return out
    }
}
