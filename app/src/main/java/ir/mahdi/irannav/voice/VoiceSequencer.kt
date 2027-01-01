package ir.mahdi.irannav.voice

import ir.mahdi.irannav.route.CueKind
import ir.mahdi.irannav.route.Maneuver
import ir.mahdi.irannav.route.SpeechCue

/**
 * دنبالهٔ پخش یک اعلان: کلیپ‌های بستهٔ صوتی ([clips] = شناسه‌های voice/phrases.tsv) و در پایان، اختیاری،
 * [tail] = متنی که فقط با TTS فارسی گوشی گفته می‌شود (نام خیابان).
 */
data class VoicePlan(val clips: List<String>, val tail: String? = null)

/**
 * v3.6.0: دو صدای بسته. [HUMAN] = صدای ضبط‌شدهٔ انسانی فارسی OsmAnd (کلیپ‌های `osm_*`، ۱٫۵ برابر تند شده در CI، GPLv3)
 * با ترتیب واژه‌های `voice/fa/fa_tts.js` و جایگزین Piper برای عبارت‌هایی که OsmAnd ندارد؛ [PIPER] = صدای مصنوعی
 * Piper fa_IR-amir (CC0؛ همان شناسه‌های v3.5.0).
 */
enum class VoiceKind { FEMALE, HUMAN, PIPER }

/** v3.6.0: پیشوند کلیپ‌های صدای زنانهٔ رسمی (`voice/source/female-v2/<id>.mp3` → `fem_<id>.ogg`) */
const val FEMALE_PREFIX = "fem_"

/**
 * تبدیل خالص [SpeechCue] به دنبالهٔ کلیپ (بدون Android؛ تست JVM در VoiceSequencerTest).
 * جملهٔ نمونه: [dist_200m, turn_left] ← «دویست متر دیگر، به چپ بپیچید».
 */
object VoiceSequencer {

    private val METERS = intArrayOf(50, 100, 200, 300, 400, 500, 600, 800)

    /** شناسهٔ کلیپ فاصله؛ null = «اکنون». ۱٫۲km → ۱km، ۱٫۴km → ۱٫۵km، بالاتر گرد به کیلومتر (حداکثر ۱۰). */
    fun distanceClip(m: Double?): String {
        if (m == null || m < 30.0) return "now"
        if (m < 900.0) {
            var best = METERS[0]
            for (v in METERS) if (Math.abs(v - m) < Math.abs(best - m)) best = v
            return "dist_${best}m"
        }
        return when {
            m < 1250.0 -> "dist_1km"
            m < 1750.0 -> "dist_1_5km"
            else -> "dist_${Math.round(m / 1000.0).toInt().coerceIn(2, 10)}km"
        }
    }

    fun maneuverClip(mv: Maneuver, exit: Int, destSide: Int): String? = when (mv) {
        Maneuver.RIGHT -> "turn_right"
        Maneuver.LEFT -> "turn_left"
        Maneuver.SLIGHT_RIGHT -> "slight_right"
        Maneuver.SLIGHT_LEFT -> "slight_left"
        Maneuver.SHARP_RIGHT -> "sharp_right"
        Maneuver.SHARP_LEFT -> "sharp_left"
        Maneuver.UTURN -> "uturn"
        Maneuver.STRAIGHT, Maneuver.DEPART -> "straight"
        Maneuver.ROUNDABOUT -> "roundabout_exit_${exit.coerceIn(1, 8)}"
        Maneuver.ARRIVE -> sideClip(destSide) ?: "alert_arrived"
    }

    fun sideClip(side: Int): String? = when {
        side > 0 -> "dest_right"
        side < 0 -> "dest_left"
        else -> null
    }

    fun limitClip(kmh: Int): String? {
        if (kmh < 30 || kmh > 120) return null
        val r = Math.round(kmh / 10.0).toInt() * 10
        return if (r == kmh) "limit_$r" else null
    }

    /** نام خیابان فقط وقتی [streetTts] (TTS فارسی روی دستگاه) باشد و فقط برای پیچ/میدان. */
    fun plan(cue: SpeechCue, streetTts: Boolean = false, voice: VoiceKind = VoiceKind.FEMALE): VoicePlan {
        val base = when (voice) {
            // صدای زنانه همهٔ ۵۵ جملهٔ phrases.tsv را دارد: همان ترتیب Piper (فاصله + مانور) با پیشوند fem_
            VoiceKind.FEMALE -> piperPlan(cue).map { FEMALE_PREFIX + it }
            VoiceKind.HUMAN -> humanPlan(cue)
            VoiceKind.PIPER -> piperPlan(cue)
        }
        val mv = cue.maneuver ?: Maneuver.STRAIGHT
        val tail = if (cue.kind == CueKind.MANEUVER && streetTts && cue.street.isNotEmpty() && mv != Maneuver.ARRIVE && mv != Maneuver.DEPART) {
            if (mv == Maneuver.ROUNDABOUT) "به سمت ${cue.street}"
            else if (mv == Maneuver.STRAIGHT) "به ${cue.street}"
            else "و وارد ${cue.street} شوید"
        } else null
        return VoicePlan(base, tail)
    }

    // ------------------------------------------------------------ صدای انسانی OsmAnd (fa_tts.js)

    /** شناسه‌های جایگزین Piper که در دنبالهٔ صدای انسانی به کار می‌روند (OsmAnd این عبارت‌ها را ضبط نکرده است). */
    val HUMAN_FALLBACK_IDS = listOf("now", "dest_right", "dest_left", "alert_camera", "alert_nav_started") +
        (3..12).map { "limit_${it * 10}" }

    /** فاصلهٔ گردشده (همان پله‌های [distanceClip]) با کلیپ‌های OsmAnd: «دویست» «متر»، «هزار» «و» «پانصد» «متر»، «سه» «کیلومتر». */
    fun humanDistance(m: Double?): List<String> {
        val id = distanceClip(m)
        if (id == "now") return emptyList()
        val v = id.removePrefix("dist_")
        return when {
            v == "1_5km" -> listOf("osm_1000", "osm_and", "osm_500", "osm_meters")
            v.endsWith("km") -> listOf("osm_" + v.removeSuffix("km"), "osm_kilometers")
            else -> listOf("osm_" + v.removeSuffix("m"), "osm_meters")
        }
    }

    private val ORD = arrayOf("1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th")

    fun humanTurn(mv: Maneuver): String? = when (mv) {
        Maneuver.RIGHT -> "osm_right"
        Maneuver.LEFT -> "osm_left"
        Maneuver.SLIGHT_RIGHT -> "osm_right_sl"
        Maneuver.SLIGHT_LEFT -> "osm_left_sl"
        Maneuver.SHARP_RIGHT -> "osm_right_sh"
        Maneuver.SHARP_LEFT -> "osm_left_sh"
        Maneuver.UTURN -> "osm_make_uturn"
        else -> null
    }

    private fun humanPlan(cue: SpeechCue): List<String> {
        val c = ArrayList<String>(10)
        when (cue.kind) {
            CueKind.MANEUVER -> {
                val mv = cue.maneuver ?: Maneuver.STRAIGHT
                val d = humanDistance(cue.distanceM)
                val now = d.isEmpty()
                val exitClips = listOf("osm_take", "osm_" + ORD[cue.exit.coerceIn(1, 8) - 1], "osm_exit")
                when {
                    mv == Maneuver.STRAIGHT || mv == Maneuver.DEPART ->
                        // fa_tts.js go_ahead: بدون فاصله «مستقیم حرکت کنید»، با فاصله «مسیر را ادامه دهید برای … متر»
                        if (now) c += "osm_go_ahead" else { c += "osm_follow"; c += d }
                    mv == Maneuver.ARRIVE -> {
                        if (now) c += "osm_reached_destination"
                        else { c += "osm_follow"; c += d; c += "osm_and_arrive_destination" }
                        sideClip(cue.destSide)?.let { c += it }
                    }
                    mv == Maneuver.ROUNDABOUT ->
                        // fa_tts.js roundabout: «بعد از … متر واردِ میدان شوید و وارد شوید به سومین خروجی»
                        if (now) { c += "now"; c += exitClips }
                        else { c += "osm_after"; c += d; c += "osm_roundabout"; c += "osm_and"; c += exitClips }
                    else -> {
                        val t = humanTurn(mv) ?: "osm_go_ahead"
                        if (now) { c += "now"; c += t } else { c += "osm_after"; c += d; c += t }
                    }
                }
            }
            CueKind.ARRIVED -> { c += "osm_reached_destination"; sideClip(cue.destSide)?.let { c += it } }
            CueKind.REROUTED -> c += "osm_route_calculate"
            CueKind.NAV_STARTED -> c += "alert_nav_started"
            CueKind.SPEED_CAMERA -> { c += "osm_attention"; c += "alert_camera"; limitClip(cue.limitKmh)?.let { c += it } }
            CueKind.OVERSPEED -> { c += "osm_exceed_limit"; limitClip(cue.limitKmh)?.let { c += it } }
        }
        return c
    }

    // ------------------------------------------------------------ صدای Piper (v3.5.0)

    private fun piperPlan(cue: SpeechCue): List<String> {
        val clips = ArrayList<String>(3)
        when (cue.kind) {
            CueKind.MANEUVER -> {
                val mv = cue.maneuver ?: Maneuver.STRAIGHT
                clips += distanceClip(cue.distanceM)
                maneuverClip(mv, cue.exit, cue.destSide)?.let { clips += it }
            }
            CueKind.ARRIVED -> { clips += "alert_arrived"; sideClip(cue.destSide)?.let { clips += it } }
            CueKind.REROUTED -> clips += "alert_rerouted"
            CueKind.NAV_STARTED -> clips += "alert_nav_started"
            CueKind.SPEED_CAMERA -> { clips += "alert_camera"; limitClip(cue.limitKmh)?.let { clips += it } }
            CueKind.OVERSPEED -> { clips += "alert_overspeed"; limitClip(cue.limitKmh)?.let { clips += it } }
        }
        return clips
    }

    /** اولویت صف: مانور نزدیک و «رسیدید» بالاترین. */
    fun priority(cue: SpeechCue): Int = when (cue.kind) {
        CueKind.ARRIVED -> 4
        CueKind.MANEUVER -> if (cue.distanceM == null || cue.distanceM <= 60.0) 3 else 2
        CueKind.REROUTED -> 2
        CueKind.SPEED_CAMERA, CueKind.OVERSPEED -> 1
        CueKind.NAV_STARTED -> 1
    }

    /** کلید تکرار: همان هشدار/دستور با همان کلیپ‌ها. */
    fun key(cue: SpeechCue): String = cue.kind.name + ":" + plan(cue).clips.joinToString(",")
}

/**
 * صف اولویت‌دار خالص. [offer] تصمیم می‌گیرد: پخش فوری، قطع اعلان جاری، در صف، یا رد (تکراری در [dupWindowMs]).
 * «رسیدید» با هیچ اعلان دیگری قطع نمی‌شود (اولویت برابر یا کمتر قطع نمی‌کند).
 */
class VoiceQueue(private val clock: () -> Long, private val dupWindowMs: Long = 10_000L) {
    enum class Decision { PLAY, INTERRUPT, QUEUED, DROPPED }

    var current: SpeechCue? = null; private set
    private val pending = ArrayList<SpeechCue>()
    private val lastSaid = HashMap<String, Long>()

    val pendingCount: Int get() = pending.size

    fun offer(cue: SpeechCue): Decision {
        val now = clock()
        val k = VoiceSequencer.key(cue)
        val last = lastSaid[k]
        if (last != null && now - last < dupWindowMs) return Decision.DROPPED
        if (pending.any { VoiceSequencer.key(it) == k } || current?.let { VoiceSequencer.key(it) } == k) return Decision.DROPPED
        lastSaid[k] = now
        val p = VoiceSequencer.priority(cue)
        val cur = current
        if (cur == null) { current = cue; return Decision.PLAY }
        if (p > VoiceSequencer.priority(cur)) {
            // اعلان‌های کم‌اهمیت‌تر در صف کهنه شده‌اند
            pending.removeAll { VoiceSequencer.priority(it) < p }
            current = cue
            return Decision.INTERRUPT
        }
        // دستور مانور تازه جای دستور مانور قدیمی در صف را می‌گیرد
        if (cue.kind == CueKind.MANEUVER) pending.removeAll { it.kind == CueKind.MANEUVER }
        var i = pending.size
        while (i > 0 && VoiceSequencer.priority(pending[i - 1]) < p) i--
        pending.add(i, cue)
        return Decision.QUEUED
    }

    /** پایان پخش اعلان جاری؛ اعلان بعدی (یا null) */
    fun onFinished(): SpeechCue? {
        current = if (pending.isEmpty()) null else pending.removeAt(0)
        return current
    }

    /** پاک کردن همه (به‌جز وقتی [keepArrival] و اعلان جاری «رسیدید» است). true اگر اعلان جاری باید قطع شود. */
    fun clear(keepArrival: Boolean = false): Boolean {
        pending.clear()
        val cur = current ?: return false
        if (keepArrival && cur.kind == CueKind.ARRIVED) return false
        current = null
        return true
    }
}
