package ir.mahdi.irannav.search

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchHistoryTest {
    private fun hit(n: String, lat: Double = 35.7, lon: Double = 51.4) = PlaceHit(n, n, "", "street", lat, lon, 1)

    @Test fun newestFirstNoDuplicatesCapped() {
        var l = emptyList<PlaceHit>()
        for (i in 0 until 20) l = SearchHistory.add(l, hit("مکان $i", 35.7 + i * 0.01))
        assertEquals(SearchHistory.MAX, l.size)
        assertEquals("مکان 19", l[0].title)
        l = SearchHistory.add(l, hit("مکان 10", 35.7 + 10 * 0.01))
        assertEquals("مکان 10", l[0].title)
        assertEquals(SearchHistory.MAX, l.size)
        assertEquals(1, l.count { it.title == "مکان 10" })
    }

    @Test fun roundTrip() {
        val l = listOf(hit("میدان انقلاب", 35.7009, 51.3917), hit("آزادی"))
        val back = SearchHistory.decode(SearchHistory.encode(l))
        assertEquals(l.map { it.title to it.lat }, back.map { it.title to it.lat })
        assertEquals(emptyList<PlaceHit>(), SearchHistory.decode("not json"))
    }
}
