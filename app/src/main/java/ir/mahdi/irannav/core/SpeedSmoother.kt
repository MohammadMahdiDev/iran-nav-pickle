package ir.mahdi.irannav.core

import kotlin.math.exp

/**
 * هموارسازی سرعت خام GPS برای نمایشگر سرعت‌سنج.
 *
 * سرعت خام GPS (هر ثانیه یک نمونه) پرنویز است و نمایش مستقیم آن باعث «تند و تند پریدن» عدد و عقربه می‌شود.
 * این کلاس چهار مرحلهٔ پشت‌سرهم دارد (همگی خالص و تست‌پذیر، بدون وابستگی به Android):
 *
 * ۱) **دروازهٔ نویز (deadband):** هر نمونهٔ زیر [deadbandKmh] (۱٫۵ کیلومتر بر ساعت) صفر در نظر گرفته می‌شود
 *    تا لرزش‌های کوچک GPS در حالت توقف، عدد را از صفر تکان ندهند.
 * ۲) **محدودکنندهٔ نرخ تغییر (rate limit):** هدف هر نمونه حداکثر [maxRateKmhPerS] در هر ثانیه از مقدار فعلی
 *    فاصله می‌گیرد تا پرش‌های تک‌نمونه‌ای و غیرممکن GPS (مثل ۱۹۰ از ۸۰) نمایش را نخوانند.
 * ۳) **میانگین متحرک نمایی (EMA / فیلتر پایین‌گذر):** `value += (1 - e^(-dt/τ)) × (target - value)`
 *    که به فاصلهٔ زمانی واقعی نمونه‌ها وابسته است؛ خروجی هیچ‌وقت از هدف رد نمی‌شود (overshoot ندارد) و یکنوا حرکت می‌کند.
 * ۴) **چسبیدن تمیز به صفر:** وقتی نمونه‌ها در دروازهٔ نویزند و مقدار به زیر [snapZeroKmh] رسید، دقیقاً صفر می‌شود.
 *
 * اولین نمونهٔ پس از قفل GPS مستقیماً مقدار اولیه می‌شود تا بعد از روشن شدن، عقربه از صفر به سمت سرعت واقعی
 * «بالا نخزد»؛ هموارسازی از نمونهٔ دوم آغاز می‌شود. لایهٔ دوم نرمی (میان‌یابی ۶۰ فریمی روی کمان و عدد)
 * در `SpeedClusterView` با `ValueAnimator` انجام می‌شود.
 */
class SpeedSmoother(
    private val deadbandKmh: Double = DEFAULT_DEADBAND_KMH,
    private val timeConstantS: Double = DEFAULT_TIME_CONSTANT_S,
    private val maxRateKmhPerS: Double = DEFAULT_MAX_RATE_KMH_PER_S,
    private val snapZeroKmh: Double = DEFAULT_SNAP_ZERO_KMH
) {

    /** مقدار هموارشدهٔ فعلی (کیلومتر بر ساعت) */
    var value: Double = 0.0
        private set

    var initialized: Boolean = false
        private set

    private var lastTimestampMs: Long = 0L

    /**
     * یک نمونهٔ خام سرعت (کیلومتر بر ساعت) در زمان [timestampMs] (زمان یکنوا، مثل elapsedRealtime) می‌دهد
     * و مقدار هموارشده را برمی‌گرداند.
     */
    fun onSample(rawKmh: Double, timestampMs: Long): Double {
        val raw = if (rawKmh.isFinite() && rawKmh > 0.0) rawKmh.coerceAtMost(MAX_KMH) else 0.0

        // ۱) دروازهٔ نویز
        val gated = if (raw < deadbandKmh) 0.0 else raw

        if (!initialized) {
            initialized = true
            lastTimestampMs = timestampMs
            value = gated
            return value
        }

        val dtMs = (timestampMs - lastTimestampMs).coerceIn(MIN_DT_MS, MAX_DT_MS)
        lastTimestampMs = timestampMs
        val dt = dtMs / 1000.0

        // ۲) محدودکنندهٔ نرخ تغییر
        val maxDelta = maxRateKmhPerS * dt
        val target = gated.coerceIn(value - maxDelta, value + maxDelta).coerceAtLeast(0.0)

        // ۳) میانگین متحرک نمایی با ثابت زمانی وابسته به dt
        val alpha = 1.0 - exp(-dt / timeConstantS)
        value += alpha * (target - value)
        if (value < 0.0) value = 0.0

        // ۴) چسبیدن تمیز به صفر در توقف
        if (gated == 0.0 && value < snapZeroKmh) value = 0.0

        return value
    }

    /** پاک کردن حالت (وقتی GPS قطع/خاموش می‌شود یا برنامه به پس‌زمینه می‌رود). */
    fun reset() {
        initialized = false
        lastTimestampMs = 0L
        value = 0.0
    }

    companion object {
        const val MAX_KMH = 240.0
        const val DEFAULT_DEADBAND_KMH = 1.5
        const val DEFAULT_TIME_CONSTANT_S = 0.75
        const val DEFAULT_MAX_RATE_KMH_PER_S = 35.0
        const val DEFAULT_SNAP_ZERO_KMH = 0.6
        const val MIN_DT_MS = 200L
        const val MAX_DT_MS = 5000L
    }
}
