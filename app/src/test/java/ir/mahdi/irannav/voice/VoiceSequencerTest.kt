package ir.mahdi.irannav.voice

import ir.mahdi.irannav.route.CueKind
import ir.mahdi.irannav.route.Maneuver
import ir.mahdi.irannav.route.SpeechCue
import ir.mahdi.irannav.route.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VoiceSequencerTest {

    private val P = VoiceKind.PIPER

    private fun step(m: Maneuver, name: String = "", exit: Int = 0) = Step(m, name, 0.0, 0.0, 0.0, 0.0, exit)

    @Test fun twoHundredMetersLeft() {
        val cue = SpeechCue.maneuver(step(Maneuver.LEFT, "خیابان آزادی"), 205.0)
        assertEquals(listOf("dist_200m", "turn_left"), VoiceSequencer.plan(cue, voice = P).clips)
        assertNull(VoiceSequencer.plan(cue, voice = P).tail)   // بدون TTS فارسی نام خیابان گفته نمی‌شود
        assertEquals("و وارد خیابان آزادی شوید", VoiceSequencer.plan(cue, streetTts = true, voice = P).tail)
        assertEquals("۲۰۰ متر دیگر، به چپ بپیچید و وارد خیابان آزادی شوید", cue.text)
    }

    @Test fun roundaboutThirdExit() {
        val cue = SpeechCue.maneuver(step(Maneuver.ROUNDABOUT, exit = 3), 600.0)
        assertEquals(listOf("dist_600m", "roundabout_exit_3"), VoiceSequencer.plan(cue, voice = P).clips)
    }

    @Test fun kilometersRounded() {
        assertEquals("dist_1km", VoiceSequencer.distanceClip(1200.0))
        assertEquals("dist_1_5km", VoiceSequencer.distanceClip(1490.0))
        assertEquals("dist_2km", VoiceSequencer.distanceClip(1800.0))
        assertEquals("dist_10km", VoiceSequencer.distanceClip(14000.0))
        assertEquals("dist_800m", VoiceSequencer.distanceClip(760.0))
        assertEquals("dist_50m", VoiceSequencer.distanceClip(40.0))
        val cue = SpeechCue.maneuver(step(Maneuver.RIGHT), 1200.0)
        assertEquals(listOf("dist_1km", "turn_right"), VoiceSequencer.plan(cue, voice = P).clips)
    }

    @Test fun nowCue() {
        val cue = SpeechCue.maneuver(step(Maneuver.SLIGHT_RIGHT), null)
        assertEquals(listOf("now", "slight_right"), VoiceSequencer.plan(cue, voice = P).clips)
        assertTrue(cue.text.startsWith("اکنون "))
        assertEquals(3, VoiceSequencer.priority(cue))
    }

    @Test fun arrived() {
        assertEquals(listOf("alert_arrived"), VoiceSequencer.plan(SpeechCue.arrived(), voice = P).clips)
        assertEquals(listOf("alert_arrived", "dest_right"), VoiceSequencer.plan(SpeechCue.arrived(1), voice = P).clips)
        assertEquals(listOf("dist_200m", "dest_left"), VoiceSequencer.plan(SpeechCue.maneuver(step(Maneuver.ARRIVE), 200.0, -1), voice = P).clips)
        assertEquals(listOf("alert_camera", "limit_60"), VoiceSequencer.plan(SpeechCue.camera(60), voice = P).clips)
        assertEquals(listOf("alert_overspeed"), VoiceSequencer.plan(SpeechCue.overspeed(65), voice = P).clips)
    }

    // ---------------------------------------------------------------- v3.6.0: صدای انسانی OsmAnd (ترتیب fa_tts.js)
    private fun h(c: SpeechCue) = VoiceSequencer.plan(c, voice = VoiceKind.HUMAN).clips

    @Test fun humanTurnsFollowOsmandWordOrder() {
        assertEquals(listOf("osm_after", "osm_200", "osm_meters", "osm_left"), h(SpeechCue.maneuver(step(Maneuver.LEFT), 205.0)))
        assertEquals(listOf("osm_after", "osm_1", "osm_kilometers", "osm_right_sl"), h(SpeechCue.maneuver(step(Maneuver.SLIGHT_RIGHT), 1200.0)))
        assertEquals(listOf("osm_after", "osm_1000", "osm_and", "osm_500", "osm_meters", "osm_right_sh"), h(SpeechCue.maneuver(step(Maneuver.SHARP_RIGHT), 1490.0)))
        assertEquals(listOf("osm_after", "osm_10", "osm_kilometers", "osm_make_uturn"), h(SpeechCue.maneuver(step(Maneuver.UTURN), 14000.0)))
        assertEquals(listOf("now", "osm_left"), h(SpeechCue.maneuver(step(Maneuver.LEFT), null)))
        assertEquals(listOf("osm_follow", "osm_3", "osm_kilometers"), h(SpeechCue.maneuver(step(Maneuver.STRAIGHT), 3100.0)))
        assertEquals(listOf("osm_go_ahead"), h(SpeechCue.maneuver(step(Maneuver.STRAIGHT), null)))
    }

    @Test fun humanRoundaboutArrivalAndAlerts() {
        assertEquals(listOf("osm_after", "osm_600", "osm_meters", "osm_roundabout", "osm_and", "osm_take", "osm_3rd", "osm_exit"),
            h(SpeechCue.maneuver(step(Maneuver.ROUNDABOUT, exit = 3), 600.0)))
        assertEquals(listOf("now", "osm_take", "osm_8th", "osm_exit"), h(SpeechCue.maneuver(step(Maneuver.ROUNDABOUT, exit = 11), null)))
        assertEquals(listOf("osm_follow", "osm_200", "osm_meters", "osm_and_arrive_destination", "dest_left"),
            h(SpeechCue.maneuver(step(Maneuver.ARRIVE), 200.0, -1)))
        assertEquals(listOf("osm_reached_destination", "dest_right"), h(SpeechCue.arrived(1)))
        assertEquals(listOf("osm_route_calculate"), h(SpeechCue.rerouted()))
        assertEquals(listOf("alert_nav_started"), h(SpeechCue.navStarted()))
        assertEquals(listOf("osm_attention", "alert_camera", "limit_60"), h(SpeechCue.camera(60)))
        assertEquals(listOf("osm_exceed_limit", "limit_80"), h(SpeechCue.overspeed(80)))
        // هر شناسهٔ غیر OsmAnd در دنبالهٔ انسانی باید در فهرست جایگزین‌های Piper باشد
        for (id in allUsedIds(VoiceKind.HUMAN)) if (!id.startsWith("osm_")) assertTrue(id, id in VoiceSequencer.HUMAN_FALLBACK_IDS)
    }

    @Test fun queuePriorityAndDuplicates() {
        var now = 0L
        val q = VoiceQueue({ now })
        val far = SpeechCue.maneuver(step(Maneuver.LEFT), 600.0)
        assertEquals(VoiceQueue.Decision.PLAY, q.offer(far))
        assertEquals(VoiceQueue.Decision.QUEUED, q.offer(SpeechCue.camera(80)))
        // مانور نزدیک اعلان قبلی را قطع می‌کند و هشدار کم‌اهمیت صف را کنار می‌زند
        assertEquals(VoiceQueue.Decision.INTERRUPT, q.offer(SpeechCue.maneuver(step(Maneuver.LEFT), null)))
        assertEquals(0, q.pendingCount)
        // «رسیدید» قطع می‌کند و خودش با هیچ چیز قطع نمی‌شود
        assertEquals(VoiceQueue.Decision.INTERRUPT, q.offer(SpeechCue.arrived()))
        assertEquals(VoiceQueue.Decision.QUEUED, q.offer(SpeechCue.maneuver(step(Maneuver.RIGHT), null)))
        assertEquals(CueKind.ARRIVED, q.current?.kind)
        assertEquals(false, q.clear(keepArrival = true))
        assertEquals(CueKind.ARRIVED, q.current?.kind)
        assertNull(q.onFinished())
        // هشدار تکراری در ۱۰ ثانیه گفته نمی‌شود
        now = 20_000
        assertEquals(VoiceQueue.Decision.PLAY, q.offer(SpeechCue.rerouted()))
        q.onFinished()
        now = 25_000
        assertEquals(VoiceQueue.Decision.DROPPED, q.offer(SpeechCue.rerouted()))
        now = 31_000
        assertEquals(VoiceQueue.Decision.PLAY, q.offer(SpeechCue.rerouted()))
    }

    // ------------------------------------------------------------ v3.6.0: سخنگوی زن (پیش‌فرض)
    @Test fun femaleIsDefaultAndFollowsPhraseOrder() {
        val cue = SpeechCue.maneuver(step(Maneuver.LEFT, "خیابان آزادی"), 205.0)
        assertEquals(listOf("fem_dist_200m", "fem_turn_left"), VoiceSequencer.plan(cue).clips)
        assertEquals("و وارد خیابان آزادی شوید", VoiceSequencer.plan(cue, streetTts = true).tail)
        val rb = SpeechCue.maneuver(step(Maneuver.ROUNDABOUT, exit = 3), 1400.0)
        assertEquals(listOf("fem_dist_1_5km", "fem_roundabout_exit_3"), VoiceSequencer.plan(rb, voice = VoiceKind.FEMALE).clips)
        assertEquals(listOf("fem_now", "fem_slight_left"), VoiceSequencer.plan(SpeechCue.maneuver(step(Maneuver.SLIGHT_LEFT), 10.0)).clips)
    }

    @Test fun femaleAlerts() {
        assertEquals(listOf("fem_alert_arrived", "fem_dest_right"), VoiceSequencer.plan(SpeechCue.arrived(1)).clips)
        assertEquals(listOf("fem_alert_camera", "fem_limit_60"), VoiceSequencer.plan(SpeechCue.camera(60)).clips)
        assertEquals(listOf("fem_alert_overspeed", "fem_limit_80"), VoiceSequencer.plan(SpeechCue.overspeed(80)).clips)
        assertEquals(listOf("fem_alert_rerouted"), VoiceSequencer.plan(SpeechCue.rerouted()).clips)
        assertEquals(listOf("fem_alert_nav_started"), VoiceSequencer.plan(SpeechCue.navStarted()).clips)
    }

    @Test fun femaleUsesOnlyFemaleClips() {
        for (id in allUsedIds(VoiceKind.FEMALE)) assertTrue(id, id.startsWith(FEMALE_PREFIX))
    }

    /** همهٔ کلیپ‌هایی که Sequencer می‌تواند بخواهد */
    private fun allUsedIds(kind: VoiceKind? = null): Set<String> {
        if (kind == null) return allUsedIds(VoiceKind.FEMALE) + allUsedIds(VoiceKind.HUMAN) + allUsedIds(VoiceKind.PIPER)
        val ids = HashSet<String>()
        val dists = listOf<Double?>(null, 10.0, 50.0, 90.0, 150.0, 250.0, 350.0, 450.0, 550.0, 650.0, 700.0, 850.0, 950.0, 1100.0,
            1300.0, 1600.0) + (2..12).map { it * 1000.0 }
        for (m in Maneuver.values()) for (d in dists) for (side in -1..1) for (ex in 0..9)
            ids += VoiceSequencer.plan(SpeechCue.maneuver(step(m, exit = ex), d, side), voice = kind).clips
        for (side in -1..1) ids += VoiceSequencer.plan(SpeechCue.arrived(side), voice = kind).clips
        ids += VoiceSequencer.plan(SpeechCue.rerouted(), voice = kind).clips
        ids += VoiceSequencer.plan(SpeechCue.navStarted(), voice = kind).clips
        for (l in 0..150) {
            ids += VoiceSequencer.plan(SpeechCue.camera(l), voice = kind).clips
            ids += VoiceSequencer.plan(SpeechCue.overspeed(l), voice = kind).clips
        }
        return ids
    }

    private fun find(vararg c: String): File? = c.map { File(it) }.firstOrNull { it.isFile }

    @Test fun everyUsedIdExistsInPhrasesAndManifest() {
        val used = allUsedIds()
        val tsv = find("../voice/phrases.tsv", "voice/phrases.tsv") ?: error("phrases.tsv not found")
        val osm = find("../voice/osmand.tsv", "voice/osmand.tsv") ?: error("osmand.tsv not found")
        val piperIds = tsv.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.substringBefore('\t') }
        val phraseIds = (osm.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.substringBefore('\t') } +
            piperIds + piperIds.map { FEMALE_PREFIX + it }).toSet()
        val missing = used - phraseIds
        assertTrue("missing in phrases.tsv/osmand.tsv: $missing", missing.isEmpty())
        val man = find("src/main/assets/voice/manifest.json", "app/src/main/assets/voice/manifest.json")
        if (man == null) {
            // بستهٔ صوتی در job «voice» همان ران CI ساخته و پیش از این تست کامیت می‌شود؛ محلی ممکن است نباشد
            println("manifest.json not present locally — skipped manifest check")
            return
        }
        val text = man.readText()
        val inManifest = Regex("\"id\"\\s*:\\s*\"([a-z0-9_]+)\"").findAll(text).map { it.groupValues[1] }.toSet()
        val notInManifest = used - inManifest
        assertTrue("missing in manifest.json: $notInManifest", notInManifest.isEmpty())
        for (id in used) assertTrue("missing file $id.ogg", File(man.parentFile, "$id.ogg").isFile)
    }
}
