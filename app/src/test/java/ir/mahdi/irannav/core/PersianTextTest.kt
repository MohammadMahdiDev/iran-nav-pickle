package ir.mahdi.irannav.core

import ir.mahdi.irannav.search.PlaceHit
import ir.mahdi.irannav.search.SearchRank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PersianTextTest {
    // همان بردارهایی که با tools/build_search.py بررسی شد
    @Test fun normalizeMatchesPython() {
        assertEquals("خیابان ولی عصر", PersianText.normalize("خيابان ولي\u200cعصر"))
        assertEquals("کتابخانه مرکزی", PersianText.normalize("كتابخانهٔ مركزي"))
        assertEquals("مسجد جامع", PersianText.normalize("مَسجدِ جامع"))
        assertEquals("ازادی", PersianText.normalize("آزادی"))
        assertEquals("azadi sq", PersianText.normalize("Azadi Sq."))
        assertEquals("پلاک 123", PersianText.normalize("پلاک ۱۲۳"))
        assertEquals("شهر ری تهران", PersianText.normalize("شهرِ ری، تهران"))
    }

    @Test fun ftsQuery() {
        assertEquals("ولی* عصر*", PersianText.ftsQuery(" ولي  عصر "))
        assertNull(PersianText.ftsQuery(" ،. "))
        assertEquals("a*", PersianText.ftsQuery("\"a\""))
    }

    @Test fun rankingPrefersExactThenNear() {
        val far = PlaceHit("آزادی", "", "", "residential", 36.0, 52.0, 25)
        val near = PlaceHit("آزادی", "", "", "residential", 35.70, 51.40, 25)
        val other = PlaceHit("بیمارستان آزادی نو", "", "", "hospital", 35.70, 51.40, 35)
        val out = SearchRank.sort(listOf(far, other, near), "ازادی", 35.70, 51.40)
        assertEquals(near, out[0]); assertEquals(far, out[1]); assertEquals(other, out[2])
    }
}
