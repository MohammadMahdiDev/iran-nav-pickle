package ir.mahdi.irannav.core

import ir.mahdi.irannav.theme.StyleBuilder
import ir.mahdi.irannav.theme.Themes
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StyleBuilderTest {

    private fun styleFor(themeId: String): JSONObject {
        val t = Themes.byId(themeId)
        val json = StyleBuilder.build(
            theme = t,
            mbtilesUrl = "mbtiles:///data/user/0/ir.mahdi.irannav/files/mapdata/maps/tehran-sample.mbtiles",
            glyphsUrl = "file:///data/user/0/ir.mahdi.irannav/files/mapdata/glyphs/{fontstack}/{range}.pbf",
            spriteUrl = "file:///data/user/0/ir.mahdi.irannav/files/mapdata/sprites/sprite",
            bounds = doubleArrayOf(51.32, 35.68, 51.48, 35.77),
            centerLon = 51.40,
            centerLat = 35.725
        )
        return JSONObject(json)
    }

    @Test
    fun allThemesBuildValidStyleWithRequiredLayers() {
        for (t in Themes.ALL) {
            val s = styleFor(t.id)
            assertEquals(8, s.getInt("version"))
            assertTrue(s.getString("glyphs").contains("{fontstack}"))
            assertTrue(s.getString("sprite").endsWith("/sprites/sprite"))
            val src = s.getJSONObject("sources").getJSONObject("base")
            assertEquals("vector", src.getString("type"))
            assertTrue(src.getJSONArray("tiles").getString(0).startsWith("mbtiles://"))

            val layers = s.getJSONArray("layers")
            val byId = HashMap<String, JSONObject>()
            for (i in 0 until layers.length()) {
                val l = layers.getJSONObject(i)
                byId[l.getString("id")] = l
            }
            assertTrue(layers.length() > 35)
            assertEquals(layers.length(), byId.size)

            val b = byId["building-3d"]!!
            assertEquals("fill-extrusion", b.getString("type"))
            assertNotNull(b.getJSONObject("paint").opt("fill-extrusion-height"))
            assertEquals("building", b.getString("source-layer"))

            val rf = byId["road-fill-residential"]!!
            assertEquals("line", rf.getString("type"))
            assertEquals("round", rf.getJSONObject("layout").getString("line-cap"))
            assertEquals("round", rf.getJSONObject("layout").getString("line-join"))
            assertFalse(rf.toString().contains("dasharray"))

            val label = byId["road-label-major"]!!
            assertEquals("symbol", label.getString("type"))
            assertEquals("line", label.getJSONObject("layout").getString("symbol-placement"))
            assertFalse(label.getJSONObject("layout").getBoolean("text-allow-overlap"))
            assertEquals("map", label.getJSONObject("layout").getString("text-rotation-alignment"))

            assertNotNull(byId["camera-icon"])
            assertNotNull(byId["hazard-icon"])
            assertNotNull(byId["manual-icon"])
            assertNotNull(byId["poi-icon"])
            assertNotNull(byId["place-area"])

            // اطمینان از صحت ساختاری عبارت‌های استایل (interpolate-match-get)
            for ((id, l) in byId) validateExpressions(l, id)

            // ذخیرهٔ خروجی برای بازبینی
            val dir = File("build/style-dumps").apply { mkdirs() }
            File(dir, "style-${t.id}.json").writeText(s.toString(1))
        }
    }

    private fun validateExpressions(node: Any?, ctx: String) {
        when (node) {
            is JSONArray -> {
                if (node.length() == 0) return
                val head = (node.opt(0) as? String) ?: ""
                when (head) {
                    "interpolate" -> {
                        // ["interpolate", ["linear"], ["zoom"|["get",...]], z1, v1, z2, v2, ...]
                        assertTrue("interpolate در $ctx", node.length() >= 6)
                        val input = node.optJSONArray(2)
                        assertNotNull("ورودی interpolate در $ctx", input)
                        val isZoom = input!!.optString(0) == "zoom"
                        var prev = Double.NEGATIVE_INFINITY
                        var i = 3
                        while (i + 1 < node.length()) {
                            val z = node.getDouble(i)
                            if (isZoom) assertTrue("ترتیب زوم در $ctx", z > prev)
                            prev = z
                            i += 2
                        }
                        assertTrue("جفت‌های زوج در $ctx", (node.length() - 3) % 2 == 0)
                    }
                    "match" -> {
                        // ["match", input, k1, v1, ..., fallback] → طول فرد
                        assertTrue("longitud match در $ctx: ${node.length()}", node.length() % 2 == 1)
                    }
                    "get" -> assertEquals("get در $ctx", 2, node.length())
                    "==" -> assertEquals("== در $ctx", 3, node.length())
                    "!=" -> assertEquals("!= در $ctx", 3, node.length())
                    "!" -> assertEquals("! در $ctx", 2, node.length())
                    "*", "+", "max" -> assertTrue(head.length in 1..3 && node.length() >= 3)
                    "all" -> assertTrue("all در $ctx", node.length() >= 2)
                }
                for (i in 0 until node.length()) validateExpressions(node.opt(i), ctx)
            }
            is JSONObject -> {
                for (k in node.keys()) validateExpressions(node.opt(k), "$ctx.$k")
            }
        }
    }

    @Test
    fun persianDigitsFormat() {
        assertEquals("۱۲۳", PersianFormat.digits(123))
        assertEquals("۰", PersianFormat.speedKmh(0.0))
        assertEquals("۶۰", PersianFormat.speedKmh(60.0))
    }

    @Test
    fun manualPointsPersistAndValidate() {
        val f = File.createTempFile("manual", ".json")
        f.delete()
        val store = ManualPointStore(f)
        val p = store.add(MANUAL_KIND_CAMERA, 35.71, 51.44, 1000L)
        assertEquals(1L, p.id)
        store.add(MANUAL_KIND_HAZARD, 35.72, 51.45, 2000L)
        val again = ManualPointStore(f)
        assertEquals(2, again.all().size)
        assertEquals(MANUAL_KIND_CAMERA, again.all()[0].kind)
        f.delete()
    }
}
