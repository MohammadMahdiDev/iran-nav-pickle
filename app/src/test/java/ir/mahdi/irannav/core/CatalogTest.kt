package ir.mahdi.irannav.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {

    private fun resource(name: String): String =
        javaClass.classLoader!!.getResourceAsStream(name)!!.bufferedReader(Charsets.UTF_8).use { it.readText() }

    private val provincesJson by lazy { resource("provinces.json") }
    private val manifestJson by lazy { resource("manifest.json") }

    @Test
    fun provincesJson_hasAll31IranProvinces_withValidFields() {
        val list = ProvinceCatalog.parseProvinces(provincesJson)
        assertEquals(31, list.size)
        assertEquals(list.size, list.map { it.id }.toSet().size)
        assertEquals(list.size, list.map { it.nameFa }.toSet().size)
        assertTrue("کاتالوگ باید سالم باشد: ${ProvinceCatalog.validate(list)}", ProvinceCatalog.validate(list).isEmpty())
        for (p in list) {
            assertTrue("id نامعتبر: ${p.id}", Regex("^[a-z0-9-]+$").matches(p.id))
            assertTrue("نام فارسی باید حرف فارسی داشته باشد: ${p.nameFa}", p.nameFa.any { it in '\u0600'..'\u06FF' })
            assertTrue(p.nameEn.isNotBlank())
            val b = p.bbox
            assertTrue(b.minLat < b.maxLat && b.minLon < b.maxLon)
            assertTrue(b.minLat >= 24.0 && b.maxLat <= 41.0 && b.minLon >= 43.0 && b.maxLon <= 64.5)
            assertTrue(p.fileName.endsWith(".irnav"))
            assertTrue(p.url.startsWith("https://github.com/MohammadMahdiDev/iran-nav-pickle/releases/download/"))
        }
        val faNames = list.map { it.nameFa }.toSet()
        for (expected in listOf("تهران", "البرز", "اصفهان", "فارس", "خراسان رضوی", "سیستان و بلوچستان", "آذربایجان شرقی", "هرمزگان")) {
            assertTrue("استان $expected در کاتالوگ نیست", expected in faNames)
        }
    }

    @Test
    fun manifestJson_parsesAll31_withHashesAndSizes() {
        val m = ProvinceCatalog.parseManifest(manifestJson)
        assertEquals(31, m.provinces.size)
        assertEquals(1, m.version)
        assertTrue(m.baseUrl.contains("releases/download"))
        assertTrue(ProvinceCatalog.validate(m.provinces).isEmpty())
        for (p in m.provinces) {
            assertTrue("حجم بستهٔ ${p.id} باید مثبت باشد", p.sizeBytes > 0)
            assertTrue("SHA-256 استان ${p.id} نامعتبر: ${p.sha256}", Regex("^[0-9a-f]{64}$").matches(p.sha256))
        }
        val tehran = m.provinces.first { it.id == "tehran" }
        assertTrue(tehran.roadCount > 1000)
        assertTrue(tehran.hazardCount > 0)
        assertTrue(tehran.cameraCount > 0)
    }

    @Test
    fun validate_catchesBrokenCatalog() {
        val list = ProvinceCatalog.parseProvinces(provincesJson)
        assertTrue(ProvinceCatalog.validate(list.dropLast(1)).any { it.contains("تعداد") })
        val dup = list.toMutableList()
        dup[1] = dup[0]
        assertTrue(ProvinceCatalog.validate(dup).any { it.contains("تکراری") })
        val badSha = list.mapIndexed { i, p -> if (i == 0) p.copy(sha256 = "xyz") else p }
        assertTrue(ProvinceCatalog.validate(badSha).any { it.contains("SHA-256") })
        val badBox = list.mapIndexed { i, p -> if (i == 0) p.copy(bbox = BoundingBox(10.0, 10.0, 11.0, 11.0)) else p }
        assertTrue(ProvinceCatalog.validate(badBox).any { it.contains("bbox") })
    }

    @Test
    fun findByLocation_picksCorrectProvince_andSmallestOverlap() {
        val list = ProvinceCatalog.parseProvinces(provincesJson)
        assertEquals("tehran", ProvinceCatalog.findByLocation(list, 35.69, 51.39)?.id)
        assertEquals("alborz", ProvinceCatalog.findByLocation(list, 35.84, 50.99)?.id)
        assertEquals("isfahan", ProvinceCatalog.findByLocation(list, 32.65, 51.67)?.id)
        assertEquals("fars", ProvinceCatalog.findByLocation(list, 29.61, 52.53)?.id)
        assertNull(ProvinceCatalog.findByLocation(list, 0.0, 0.0))
    }

    @Test
    fun nearestAndDownloadUrl_work() {
        val list = ProvinceCatalog.parseProvinces(provincesJson)
        assertEquals("tehran", ProvinceCatalog.nearest(list, 35.70, 51.40)?.id)
        val p = list.first { it.id == "qom" }
        assertEquals(p.url, ProvinceCatalog.downloadUrl(p))
        assertEquals("https://example.test/qom.irnav", ProvinceCatalog.downloadUrl(p.copy(url = ""), "https://example.test/"))
    }

    @Test
    fun invalidJson_throwsPersianParseException() {
        var threw = false
        try {
            ProvinceCatalog.parseProvinces("{not json")
        } catch (e: Json.ParseException) {
            threw = true
        }
        assertTrue(threw)
        val empty = ProvinceCatalog.parseProvinces("{\"provinces\":[]}")
        assertTrue(empty.isEmpty())
        assertNotNull(Json.parse("[1,2,\"سه\",{\"a\":true,\"b\":null}]"))
        assertFalse(ProvinceCatalog.validate(listOf()).isEmpty())
    }
}
