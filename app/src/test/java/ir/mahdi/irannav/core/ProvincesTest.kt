package ir.mahdi.irannav.core

import ir.mahdi.irannav.theme.StyleBuilder
import ir.mahdi.irannav.theme.Themes
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProvincesTest {
    private val sha = "a".repeat(64)
    private val manifestJson = """
    {"version":2,"tag":"provinces-v2","provinces":[
     {"id":"isfahan","nameFa":"اصفهان","nameEn":"Isfahan","bbox":{"minLat":30.7,"minLon":49.6,"maxLat":34.5,"maxLon":55.5},
      "fileName":"isfahan.mbtiles","sizeBytes":123456789,"sha256":"$sha","url":"https://github.com/x/releases/download/provinces-v2/isfahan.mbtiles","minzoom":8,"maxzoom":15},
     {"id":"qom","nameFa":"قم","bbox":{"minLat":34.1,"minLon":50.1,"maxLat":35.2,"maxLon":51.9},
      "sizeBytes":1000,"sha256":"${"B".repeat(64)}","url":"https://h/qom.mbtiles"},
     {"id":"bad-sha","nameFa":"x","bbox":{"minLat":1,"minLon":1,"maxLat":2,"maxLon":2},"sizeBytes":5,"sha256":"zz","url":"https://h/a"},
     {"id":"bad-url","nameFa":"x","bbox":{"minLat":1,"minLon":1,"maxLat":2,"maxLon":2},"sizeBytes":5,"sha256":"$sha","url":"http://h/a"},
     {"id":"no-bbox","nameFa":"x","sizeBytes":5,"sha256":"$sha","url":"https://h/a"}
    ]}"""

    @Test fun parsesValidEntriesAndSkipsInvalid() {
        val m = ProvinceManifestParser.parse(manifestJson)
        assertEquals(2, m.version)
        assertEquals(listOf("isfahan", "qom"), m.provinces.map { it.id })
        val i = m.byId("isfahan")!!
        assertEquals("اصفهان", i.nameFa)
        assertEquals(123456789L, i.sizeBytes)
        assertEquals(49.6, i.minLon, 1e-9); assertEquals(34.5, i.maxLat, 1e-9)
        assertEquals(15, i.maxzoom)
        val q = m.byId("qom")!!
        assertEquals("b".repeat(64), q.sha256)       // حروف کوچک
        assertEquals("qom.mbtiles", q.fileName)      // پیش‌فرض
        assertEquals(8, q.minzoom)
    }

    @Test fun sha256OfKnownContent() {
        val f = File.createTempFile("prov", ".bin")
        f.writeText("abc")
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Sha256.hex(f))
        assertTrue(Sha256.matches(f, "BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD"))
        assertFalse(Sha256.matches(f, sha))
        f.delete()
        assertFalse(Sha256.matches(f, sha))
    }

    @Test fun statusAndTabs() {
        val e = ProvinceManifestParser.parse(manifestJson).byId("isfahan")!!
        val inst = ProvinceLogic.installedRecord(e)
        assertEquals(ProvinceStatus.NOT_INSTALLED, ProvinceLogic.status(e, null, null))
        assertEquals(ProvinceStatus.INSTALLED, ProvinceLogic.status(e, inst, null))
        assertEquals(ProvinceStatus.UPDATE_AVAILABLE, ProvinceLogic.status(e, inst.copy(sha256 = "c".repeat(64)), null))
        assertEquals(ProvinceStatus.DOWNLOADING, ProvinceLogic.status(e, null, ActiveDownload("isfahan", 5, 10)))
        assertEquals(ProvinceStatus.VERIFYING, ProvinceLogic.status(e, inst, ActiveDownload("isfahan", 10, 10, verifying = true)))
        assertEquals(ProvinceStatus.FAILED, ProvinceLogic.status(e, null, ActiveDownload("isfahan", 5, 10, error = "x")))
        assertTrue(ProvinceLogic.inTab(ProvinceTab.INSTALLED, ProvinceStatus.UPDATE_AVAILABLE))
        assertFalse(ProvinceLogic.inTab(ProvinceTab.INSTALLED, ProvinceStatus.DOWNLOADING))
        assertTrue(ProvinceLogic.inTab(ProvinceTab.DOWNLOADING, ProvinceStatus.VERIFYING))
        assertEquals(0.5f, ActiveDownload("a", 5, 10).fraction, 1e-6f)
    }

    @Test fun searchAndFilter() {
        val m = ProvinceManifestParser.parse(manifestJson)
        val e = m.byId("isfahan")!!
        assertTrue(ProvinceLogic.matches(e, "اصف"))
        assertTrue(ProvinceLogic.matches(e, "isf"))
        assertTrue(ProvinceLogic.matches(m.byId("qom")!!, "قم"))
        assertFalse(ProvinceLogic.matches(e, "قم"))
        val inst = mapOf("qom" to ProvinceLogic.installedRecord(m.byId("qom")!!))
        assertEquals(listOf("qom"), ProvinceLogic.filter(m, inst, emptyMap(), ProvinceTab.INSTALLED, "").map { it.id })
        assertEquals(listOf("isfahan"), ProvinceLogic.filter(m, inst, mapOf("isfahan" to ActiveDownload("isfahan", 1, 2)), ProvinceTab.DOWNLOADING, "").map { it.id })
        assertEquals(2, ProvinceLogic.filter(m, inst, emptyMap(), ProvinceTab.ALL, " ").size)
    }

    @Test fun installedRoundTripAndResume() {
        val m = ProvinceManifestParser.parse(manifestJson)
        val recs = m.provinces.map { ProvinceLogic.installedRecord(it) }
        val back = ProvinceLogic.decodeInstalled(ProvinceLogic.encodeInstalled(recs))
        assertEquals(recs.associateBy { it.id }, back)
        assertTrue(ProvinceLogic.decodeInstalled("not json").isEmpty())
        assertEquals(0L, ProvinceLogic.resumeOffset(0, 100))
        assertEquals(40L, ProvinceLogic.resumeOffset(40, 100))
        assertEquals(0L, ProvinceLogic.resumeOffset(100, 100))
        assertEquals(0L, ProvinceLogic.resumeOffset(150, 100))
        assertNull(m.byId("bad-sha"))
    }

    @Test fun styleGetsOneSourceAndLayerCopiesPerInstalledProvince() {
        val extras = listOf("isfahan", "qom").map {
            StyleBuilder.ExtraSource(it, "mbtiles:///data/p/$it.mbtiles", doubleArrayOf(50.0, 30.0, 55.0, 35.0), 8, 15)
        }
        val base = JSONObject(build(emptyList()))
        val s = JSONObject(build(extras))
        val src = s.getJSONObject("sources")
        assertTrue(src.has("base") && src.has("prov-isfahan") && src.has("prov-qom"))
        assertEquals(15, src.getJSONObject("prov-qom").getInt("maxzoom"))
        val baseLayers = base.getJSONArray("layers")
        var baseCount = 0
        for (i in 0 until baseLayers.length()) if (baseLayers.getJSONObject(i).optString("source") == "base") baseCount++
        assertEquals(baseLayers.length() + 2 * baseCount, s.getJSONArray("layers").length())
        val ids = (0 until s.getJSONArray("layers").length()).map { s.getJSONArray("layers").getJSONObject(it).getString("id") }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.indexOf("road-label-major@qom") > ids.indexOf("road-label-major"))
    }

    private fun build(extras: List<StyleBuilder.ExtraSource>) = StyleBuilder.build(
        theme = Themes.ALL.first(), mbtilesUrl = "mbtiles:///t.mbtiles", glyphsUrl = "file:///g/{fontstack}/{range}.pbf",
        spriteUrl = "file:///s/sprite", bounds = doubleArrayOf(51.3, 35.6, 51.5, 35.8), centerLon = 51.4, centerLat = 35.7,
        extraSources = extras
    )
}
