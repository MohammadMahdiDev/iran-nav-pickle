package ir.mahdi.irannav.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedDigitsTest {
    private val size = 100f
    private val measure: (Char) -> Float = { 60f }

    @Test fun zeroAloneIsLargeHollowRingCentred() {
        val slots = SpeedDigits.layout("۰", size, 200f, measure)
        assertEquals(1, slots.size)
        val r = SpeedDigits.ring(slots[0], size, 50f)
        val outerH = (r.bottom - r.top) + r.stroke
        val innerH = (r.bottom - r.top) - r.stroke
        assertTrue("۰ باید دست‌کم ۷۰٪ ارتفاع ۸ (≈67) باشد", outerH >= 0.70f * 67f)
        assertTrue("۰ باید توخالی باشد", innerH > 0.2f * size && (r.right - r.left) - r.stroke > 0.15f * size)
        assertEquals(200f, (r.left + r.right) / 2f, 0.01f)
        assertEquals(50f, (r.top + r.bottom) / 2f, 0.01f)
    }

    @Test fun zeroSameInsideNumbers() {
        val alone = SpeedDigits.ring(SpeedDigits.layout("۰", size, 0f, measure)[0], size, 0f)
        for (t in listOf("۳۰", "۱۰۰", "۱۲۰", "۲۴۰")) {
            val slots = SpeedDigits.layout(t, size, 0f, measure)
            slots.filter { it.isZero }.forEach {
                val r = SpeedDigits.ring(it, size, 0f)
                assertEquals(alone.right - alone.left, r.right - r.left, 0.001f)
                assertEquals(alone.bottom - alone.top, r.bottom - r.top, 0.001f)
            }
            // وسط‌چین و بدون هم‌پوشانی
            val total = slots.sumOf { it.advance.toDouble() }.toFloat()
            assertEquals(-total / 2f, slots.first().x, 0.01f)
            slots.zipWithNext().forEach { (a, b) -> assertEquals(a.x + a.advance, b.x, 0.01f) }
        }
    }
}
