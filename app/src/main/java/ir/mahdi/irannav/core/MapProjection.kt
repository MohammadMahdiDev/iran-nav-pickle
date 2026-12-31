package ir.mahdi.irannav.core

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

data class ScreenPoint(val x: Float, val y: Float, val scale: Float, val zc: Double)

/**
 * دوربین پرسپکتیو ۲٫۵ بعدی روی سطح زمین (پورت مستقیم هندسهٔ پیش‌نمایش‌های تأییدشده):
 * خودرو در مرکز پایین صفحه رو به بالا؛ جاده‌ها با pitch واقعی به سمت افق کوچک می‌شوند.
 * ورودی world: x = راست، y = جلو (متر)، مبدأ = موقعیت خودرو.
 */
class MapProjection(
    val width: Float,
    val height: Float,
    val phiDeg: Double,
    val kv: Double,
    val sV: Double = 30.0,
    val vehicleScreenY: Float,
    val yc0: Float
) {
    val phi: Double = Math.toRadians(phiDeg)
    val cosPhi: Double = cos(phi)
    val sinPhi: Double = sin(phi)

    /** ارتفاع دوربین از سطح زمین (متر) — از همان رابطهٔ پیش‌نمایش */
    val h: Double = (sV * sinPhi + (vehicleScreenY - yc0) / kv) / cosPhi
    val zcV: Double = sV * cosPhi + h * sinPhi
    val f: Double = kv * zcV
    val horizonY: Float = (yc0 - f * tan(phi)).toFloat()

    /** تصویر نقطهٔ (x راست، y جلو) روی صفحه؛ null اگر پشت دوربین باشد */
    fun project(x: Double, y: Double): ScreenPoint? {
        val s = sV + y
        val zc = s * cosPhi + h * sinPhi
        if (zc <= 0.5) return null
        val yc = s * sinPhi - h * cosPhi
        val k = f / zc
        val sx = width / 2.0 + f * x / zc
        val sy = yc0 - f * yc / zc
        return ScreenPoint(sx.toFloat(), sy.toFloat(), k.toFloat(), zc)
    }

    /** تبدیل یک نقطهٔ جغرافیایی به دستگاه محلی (راست، جلو) نسبت به مبدأ و جهت [headingDeg] */
    fun geoToWorld(originLat: Double, originLon: Double, headingDeg: Double, lat: Double, lon: Double): Pair<Double, Double> {
        val (east, north) = Geo.toLocalMeters(originLat, originLon, lat, lon)
        return Geo.rotateToHeading(east, north, headingDeg)
    }

    /** حداکثر فاصلهٔ قابل‌مشاهده (متر) برای حذف سریع نقاط دور از دوربین */
    fun visibleForwardRange(): ClosedFloatingPointRange<Double> = -sV + 2.0..2200.0
}
