package ir.mahdi.irannav.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import ir.mahdi.irannav.CrashLogger
import ir.mahdi.irannav.route.SpeechCue
import org.json.JSONObject
import java.io.File

/**
 * سخنگوی فارسی آفلاین (v3.5.0): اعلان‌ها را با کلیپ‌های Opus بستهٔ `assets/voice/` (manifest.json) پخش می‌کند.
 * - حالت‌ها (pref `voice_mode`): [MODE_CLIPS] پیش‌فرض = سخنگوی زن (صدای رسمی پروژه، v3.6.0)، [MODE_MALE] سخنگوی مرد
 *   (صدای انسانی OsmAnd)، [MODE_TTS] صدای گوشی، [MODE_MUTE] بی‌صدا. [MODE_PIPER] دیگر در تنظیمات نیست ولی مقدار قدیمی
 *   کار می‌کند. زنجیرهٔ جایگزین: زن ← OsmAnd ← Piper ← TTS گوشی (مرد: OsmAnd ← Piper ← TTS).
 * - AudioAttributes با USAGE_ASSISTANCE_NAVIGATION_GUIDANCE و AudioFocus با AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
 *   تا موسیقی خودرو کم و پس از پایان اعلان آزاد شود.
 * - صف اولویت‌دار و حذف تکرار ۱۰ ثانیه‌ای در [VoiceQueue]؛ دو MediaPlayer پشت‌سرهم با setNextMediaPlayer.
 * - کلیپ ناموجود یا خطای پخش ← همان جمله با TTS گوشی + ثبت در CrashLogger.
 * همهٔ متدها روی ترد اصلی صدا زده شوند.
 */
class VoicePrompter(
    private val context: Context,
    private val mode: () -> String,
    private val tts: () -> TextToSpeech?,
    private val ttsReady: () -> Boolean
) {
    companion object {
        const val MODE_CLIPS = "clips"
        const val MODE_MALE = "male"
        const val MODE_PIPER = "piper"
        const val MODE_TTS = "tts"
        const val MODE_MUTE = "mute"
        private const val ASSET_DIR = "voice"
        private const val UTT = "irannav-voice"
    }

    private val main = Handler(Looper.getMainLooper())
    private val queue = VoiceQueue({ SystemClock.elapsedRealtime() })
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focusReq: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attrs)
        .setOnAudioFocusChangeListener { }
        .build()
    private var focusHeld = false
    private var players = ArrayList<MediaPlayer>()
    private var pendingTail: String? = null
    private var generation = 0
    private var ttsListenerSet = false

    /** شناسه → فایل کلیپ روی دیسک (کپی‌شده از assets؛ null = بسته نصب نیست) */
    private val clips: Map<String, File> by lazy { installClips() }

    val clipsAvailable: Boolean get() = clips.isNotEmpty()

    fun speak(cue: SpeechCue) {
        if (mode() == MODE_MUTE) return
        when (queue.offer(cue)) {
            VoiceQueue.Decision.PLAY -> play(cue)
            VoiceQueue.Decision.INTERRUPT -> { stopPlayback(); play(cue) }
            else -> Unit
        }
    }

    /** توقف همه؛ با [keepArrival] «به مقصد رسیدید» در حال پخش بریده نمی‌شود. */
    fun stop(keepArrival: Boolean = false) {
        if (queue.clear(keepArrival)) { stopPlayback(); abandonFocus() }
    }

    fun release() {
        queue.clear(false)
        stopPlayback()
        abandonFocus()
    }

    // ------------------------------------------------------------------ پخش

    private fun play(cue: SpeechCue) {
        val gen = ++generation
        requestFocus()
        if (mode() == MODE_TTS) { sayTts(cue.text, gen); return }
        val chain = when (mode()) {
            MODE_PIPER -> listOf(VoiceKind.PIPER)
            MODE_MALE -> listOf(VoiceKind.HUMAN, VoiceKind.PIPER)
            else -> listOf(VoiceKind.FEMALE, VoiceKind.HUMAN, VoiceKind.PIPER)
        }
        var plan = VoiceSequencer.plan(cue, streetTts = ttsReady(), voice = chain[0])
        for (k in chain.drop(1)) {
            if (plan.clips.all { clips[it]?.isFile == true }) break
            val alt = VoiceSequencer.plan(cue, streetTts = ttsReady(), voice = k)
            if (alt.clips.all { clips[it]?.isFile == true }) plan = alt
        }
        val files = plan.clips.map { clips[it] }
        if (files.isEmpty() || files.any { it == null || !it.isFile }) {
            fallback(cue, gen, IllegalStateException("voice clip missing: " + plan.clips.filterIndexed { i, _ -> files[i]?.isFile != true }))
            return
        }
        try {
            val list = ArrayList<MediaPlayer>()
            for (f in files) {
                val mp = MediaPlayer()
                list += mp
                mp.setAudioAttributes(attrs)
                mp.setDataSource(f!!.absolutePath)
                mp.prepare()   // فایل محلی چندکیلوبایتی؛ سریع
            }
            for (i in 0 until list.size - 1) list[i].setNextMediaPlayer(list[i + 1])
            for ((i, mp) in list.withIndex()) {
                mp.setOnErrorListener { _, what, extra ->
                    main.post { if (gen == generation) fallback(cue, gen, IllegalStateException("MediaPlayer error $what/$extra")) }
                    true
                }
                if (i == list.size - 1) mp.setOnCompletionListener { main.post { if (gen == generation) clipsDone(gen) } }
            }
            players = list
            pendingTail = plan.tail
            list[0].start()
        } catch (t: Throwable) {
            fallback(cue, gen, t)
        }
    }

    private fun clipsDone(gen: Int) {
        releasePlayers()
        val tail = pendingTail
        pendingTail = null
        if (tail != null && ttsReady()) sayTts(tail, gen) else next()
    }

    private fun fallback(cue: SpeechCue, gen: Int, t: Throwable) {
        releasePlayers()
        runCatching { CrashLogger.logNonFatal(context, "VoicePrompter", t) }
        if (ttsReady()) sayTts(cue.text, gen) else next()
    }

    private fun sayTts(text: String, gen: Int) {
        val t = tts()
        if (t == null || !ttsReady()) { next(); return }
        if (!ttsListenerSet) {
            ttsListenerSet = true
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { main.post { if (id == UTT + generation) next() } }
                @Deprecated("deprecated in API") override fun onError(id: String?) { main.post { if (id == UTT + generation) next() } }
            })
        }
        runCatching { t.setAudioAttributes(attrs) }
        val r = runCatching { t.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTT + gen) }.getOrDefault(TextToSpeech.ERROR)
        if (r != TextToSpeech.SUCCESS) next()
    }

    private fun next() {
        val n = queue.onFinished()
        if (n == null) { abandonFocus(); return }
        play(n)
    }

    private fun stopPlayback() {
        generation++
        pendingTail = null
        releasePlayers()
        runCatching { tts()?.stop() }
    }

    private fun releasePlayers() {
        for (mp in players) runCatching { mp.setOnCompletionListener(null); mp.stop() }.also { runCatching { mp.release() } }
        players = ArrayList()
    }

    private fun requestFocus() {
        if (focusHeld) return
        focusHeld = runCatching { audio.requestAudioFocus(focusReq) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED }.getOrDefault(false)
    }

    private fun abandonFocus() {
        if (!focusHeld) return
        runCatching { audio.abandonAudioFocusRequest(focusReq) }
        focusHeld = false
    }

    // ------------------------------------------------------------------ نصب کلیپ‌ها

    /**
     * کلیپ‌ها یک بار (به ازای sourceHash manifest و هر نصب/به‌روزرسانی APK) از assets به filesDir/voice کپی می‌شوند تا MediaPlayer
     * مستقل از فشرده‌سازی assets مسیر فایل داشته باشد. جایگزینی با صدای ضبط‌شده = همان نام فایل‌ها.
     */
    private fun installClips(): Map<String, File> {
        return try {
            val manText = context.assets.open("$ASSET_DIR/manifest.json").use { it.readBytes().toString(Charsets.UTF_8) }
            val man = JSONObject(manText)
            val dir = File(context.filesDir, ASSET_DIR)
            val stamp = File(dir, ".installed")
            // هر به‌روزرسانی APK دوباره کپی می‌کند تا جایگزینی فایل‌های هم‌نام (صدای ضبط‌شده) بدون تغییر manifest اعمال شود
            val updated = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)
            val hash = man.optString("sourceHash") + ":" + manText.length + ":" + updated
            val fresh = !(stamp.isFile && stamp.readText() == hash)
            if (fresh) dir.mkdirs()
            val out = HashMap<String, File>()
            val arr = man.optJSONArray("clips") ?: return emptyMap()
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val id = c.optString("id"); val file = c.optString("file")
                if (id.isEmpty() || file.isEmpty()) continue
                val dst = File(dir, file)
                if (fresh || !dst.isFile) {
                    val tmp = File(dir, "$file.tmp")
                    context.assets.open("$ASSET_DIR/$file").use { input -> tmp.outputStream().use { input.copyTo(it) } }
                    tmp.renameTo(dst)
                }
                out[id] = dst
            }
            if (fresh) stamp.writeText(hash)
            out
        } catch (t: Throwable) {
            runCatching { CrashLogger.logNonFatal(context, "VoicePrompter.install", t) }
            emptyMap()
        }
    }
}
