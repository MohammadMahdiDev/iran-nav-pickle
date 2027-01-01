package ir.mahdi.irannav.route

/** نوع اعلان صوتی (v3.5.0) */
enum class CueKind { MANEUVER, ARRIVED, REROUTED, SPEED_CAMERA, OVERSPEED, NAV_STARTED }

/**
 * یک اعلان صوتی ساخت‌یافته به‌جای رشتهٔ آزاد.
 * [distanceM] فاصلهٔ گردنشده تا مانور (null = «اکنون»)، [maneuver]/[exit] نوع مانور و شمارهٔ خروجی میدان،
 * [street] نام خیابان (اختیاری؛ فقط با TTS فارسی گفته می‌شود)، [limitKmh] محدودیت سرعت برای هشدارها،
 * [destSide] سمت مقصد (+1 راست، -1 چپ، 0 نامعلوم)، [text] جملهٔ کامل برای TTS گوشی.
 */
data class SpeechCue(
    val kind: CueKind,
    val text: String,
    val distanceM: Double? = null,
    val maneuver: Maneuver? = null,
    val exit: Int = 0,
    val street: String = "",
    val limitKmh: Int = 0,
    val destSide: Int = 0
) {
    companion object {
        fun arrived(destSide: Int = 0) = SpeechCue(CueKind.ARRIVED, "به مقصد رسیدید", destSide = destSide)
        fun rerouted() = SpeechCue(CueKind.REROUTED, "مسیر دوباره محاسبه شد")
        fun navStarted() = SpeechCue(CueKind.NAV_STARTED, "مسیریابی شروع شد")
        fun camera(limitKmh: Int = 0) = SpeechCue(CueKind.SPEED_CAMERA,
            "دوربین کنترل سرعت" + if (limitKmh > 0) "، محدودیت سرعت " + Instructions.faDigits(limitKmh.toString()) else "", limitKmh = limitKmh)
        fun overspeed(limitKmh: Int = 0) = SpeechCue(CueKind.OVERSPEED,
            "سرعت بیش از حد" + if (limitKmh > 0) "، محدودیت سرعت " + Instructions.faDigits(limitKmh.toString()) else "", limitKmh = limitKmh)

        /** اعلان مانور با همان متن TTS نسخه‌های قبل («۲۰۰ متر دیگر، …» یا «اکنون …») */
        fun maneuver(s: Step, distanceM: Double?, destSide: Int = 0) = SpeechCue(
            CueKind.MANEUVER,
            if (distanceM == null) "اکنون " + s.text else Instructions.spokenDistance(distanceM) + " دیگر، " + s.text,
            distanceM, s.maneuver, s.exit, s.name, destSide = destSide)
    }
}
