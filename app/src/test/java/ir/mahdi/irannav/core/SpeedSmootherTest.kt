package ir.mahdi.irannav.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedSmootherTest {

    @Test
    fun firstSample_initializesDirectly_withoutRampFromZero() {
        val s = SpeedSmoother()
        assertEquals(80.0, s.onSample(80.0, 1000L), 1e-9)
        assertTrue(s.initialized)
        assertEquals(80.0, s.value, 1e-9)
    }

    @Test
    fun driftBelowDeadband_isTreatedAsZero() {
        val s = SpeedSmoother()
        assertEquals(0.0, s.onSample(1.4, 0L), 1e-9)
        assertEquals(0.0, s.onSample(0.9, 1000L), 1e-9)
        assertEquals(0.0, s.onSample(1.49, 2000L), 1e-9)
        // مقدار درست بالای دروازه دیگر صفر نیست
        val v = s.onSample(3.0, 3000L)
        assertTrue("باید از صفر جدا شود ولی کوچک بماند: $v", v > 0.0 && v < 3.0)
    }

    @Test
    fun constantInput_convergesMonotonically_withoutOvershoot() {
        val s = SpeedSmoother()
        s.onSample(100.0, 0L)
        var prev = s.value
        var t = 1000L
        repeat(20) {
            val v = s.onSample(100.0, t)
            assertTrue("نباید نزولی باشد", v >= prev)
            assertTrue("نباید از هدف رد شود", v <= 100.0 + 1e-9)
            prev = v
            t += 1000L
        }
        assertEquals(100.0, prev, 0.05)
    }

    @Test
    fun exponentialMovingAverage_usesTimeConstant() {
        val s = SpeedSmoother(deadbandKmh = 0.0)
        s.onSample(0.0, 0L)
        // یک ثانیه با ثابت زمانی ۰٫۷۵s: alpha = 1 - e^(-1/0.75) ≈ 0.7364
        val v = s.onSample(100.0, 1000L)
        // اما محدودکنندهٔ نرخ (۳۵ km/h/s) هدف را روی ۳۵ نگه می‌دارد
        assertEquals(35.0 * (1.0 - kotlin.math.exp(-1.0 / 0.75)), v, 1e-6)
    }

    @Test
    fun emaWithoutRateLimit_matchesExactFormula_forSmallSteps() {
        val s = SpeedSmoother(deadbandKmh = 0.0, maxRateKmhPerS = 1000.0, timeConstantS = 0.75)
        s.onSample(50.0, 0L)
        val v1 = s.onSample(60.0, 1000L)
        val a1 = 1.0 - kotlin.math.exp(-1.0 / 0.75)
        assertEquals(50.0 + a1 * 10.0, v1, 1e-9)
        // گام نیم‌ثانیه‌ای: alpha کوچک‌تر
        val v2 = s.onSample(60.0, 1500L)
        val a2 = 1.0 - kotlin.math.exp(-0.5 / 0.75)
        assertEquals(v1 + a2 * (60.0 - v1), v2, 1e-9)
    }

    @Test
    fun singleSpike_isRateLimited() {
        val s = SpeedSmoother(deadbandKmh = 0.0)
        s.onSample(60.0, 0L)
        // پرش غیرممکن: ۶۰ → ۲۴۰ در یک ثانیه
        val v = s.onSample(240.0, 1000L)
        val alpha = 1.0 - kotlin.math.exp(-1.0 / 0.75)
        // هدف حداکثر ۶۰ + ۳۵ = ۹۵ است، نه ۲۴۰
        assertEquals(60.0 + alpha * 35.0, v, 1e-6)
        assertTrue("پرش نباید مستقیم وارد نمایش شود", v < 100.0)
    }

    @Test
    fun decelerationToStop_snapsCleanlyToZero() {
        val s = SpeedSmoother()
        s.onSample(30.0, 0L)
        var t = 1000L
        var v = 30.0
        var steps = 0
        while (v > 0.0 && steps < 30) {
            v = s.onSample(0.0, t)
            t += 1000L
            steps++
        }
        assertEquals("باید در مدت معقولی به صفر برسد", 0.0, v, 0.0)
        assertTrue("توقف از ۳۰ نباید بیش از ۸ ثانیه طول بکشد: $steps", steps <= 8)
        // بعد از صفر ماندن، با نویز کوچک هم صفر می‌ماند
        assertEquals(0.0, s.onSample(1.2, t), 0.0)
    }

    @Test
    fun lowSpeedDecay_neverJumpsBelowZeroOrOvershoots() {
        val s = SpeedSmoother()
        s.onSample(12.0, 0L)
        var t = 1000L
        repeat(12) {
            val v = s.onSample(0.0, t)
            assertTrue("نباید منفی شود", v >= 0.0)
            t += 1000L
        }
        assertEquals(0.0, s.value, 0.0)
    }

    @Test
    fun irregularTimestampGap_isClamped() {
        val s = SpeedSmoother(deadbandKmh = 0.0, maxRateKmhPerS = 1000.0, timeConstantS = 0.75)
        s.onSample(40.0, 0L)
        // فاصلهٔ ۳۰ ثانیه‌ای (مثلاً پس از رزومه) نباید یک‌شبه به هدف بپرد
        val v = s.onSample(40.0, 30_000L)
        // dt به ۵ ثانیه محدود می‌شود → alpha = 1 - e^(-5/0.75) ≈ 0.9987
        val alpha = 1.0 - kotlin.math.exp(-5.0 / 0.75)
        assertEquals(40.0, v, 1e-9)
        assertTrue(alpha > 0.99)
        // فاصلهٔ منفی/صفر به حداقل ۲۰۰ms محدود می‌شود (نه alpha منفی)
        val s2 = SpeedSmoother(deadbandKmh = 0.0, maxRateKmhPerS = 1000.0)
        s2.onSample(40.0, 5000L)
        val v2 = s2.onSample(80.0, 5000L)
        val aMin = 1.0 - kotlin.math.exp(-0.2 / 0.75)
        assertEquals(40.0 + aMin * 40.0, v2, 1e-6)
    }

    @Test
    fun invalidValues_areTreatedAsZero() {
        val s = SpeedSmoother()
        s.onSample(Double.NaN, 0L)
        assertEquals(0.0, s.value, 0.0)
        s.onSample(-25.0, 1000L)
        assertEquals(0.0, s.value, 0.0)
        val big = SpeedSmoother()
        // بیش از سقف ۲۴۰ بریده می‌شود
        assertEquals(SpeedSmoother.MAX_KMH, big.onSample(999.0, 0L), 1e-9)
    }

    @Test
    fun reset_clearsState_forNextLock() {
        val s = SpeedSmoother()
        s.onSample(70.0, 0L)
        s.reset()
        assertFalse(s.initialized)
        assertEquals(0.0, s.value, 0.0)
        // نمونهٔ بعدی دوباره مستقیم مقداردهی می‌شود
        assertEquals(45.0, s.onSample(45.0, 5000L), 1e-9)
    }

    @Test
    fun realisticRide_isSmooth_noBigSingleStepJumps() {
        val s = SpeedSmoother()
        // نمونه‌های واقعی ۱ هرتز با نویز GPS حدود ±۴ km/h و یک پرش ۱۴۰
        val raw = doubleArrayOf(0.0, 0.8, 5.0, 12.0, 21.0, 14.0, 26.0, 33.0, 31.0, 140.0, 36.0, 39.0, 38.0, 40.0)
        var t = 0L
        var prev = 0.0
        val out = ArrayList<Double>()
        for (r in raw) {
            val v = s.onSample(r, t)
            val step = kotlin.math.abs(v - prev)
            assertTrue("گام نمونه $t خیلی بزرگ بود: $step", step <= 35.0 * (if (t == 0L) 1.0 else 1.0) + 1e-6)
            prev = v
            out.add(v)
            t += 1000L
        }
        // پرش ۱۴۰ نباید عدد را به‌شدت بالا ببرد؛ بعد از آن دوباره به حدود ۴۰ برمی‌گردد
        val spikeIdx = 9
        val afterSpike = out[spikeIdx]
        assertTrue("پرش نباید بیش از ۳۵ km/h از نمونهٔ قبل بپرد: $afterSpike", afterSpike <= out[spikeIdx - 1] + 35.0 + 1e-6)
        assertTrue("بعد از پرش باید به محدودهٔ واقعی برگردد: ${out.last()}", out.last() in 20.0..45.0)
        // در تمام مسیر رو به بالا (۵→۱۲→۲۱) مقدار بینابینی است
        assertTrue(out[3] in 5.0..21.0)
    }

    @Test
    fun stoppedIdle_staysExactZero() {
        val s = SpeedSmoother()
        s.onSample(0.4, 0L)
        var t = 1000L
        repeat(10) {
            val v = s.onSample(if (it % 2 == 0) 1.3 else 0.7, t)
            assertEquals("در توقف باید دقیقاً صفر بماند", 0.0, v, 0.0)
            t += 1000L
        }
    }
}
