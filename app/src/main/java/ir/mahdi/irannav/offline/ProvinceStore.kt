package ir.mahdi.irannav.offline

import android.content.Context
import android.os.Handler
import android.os.Looper
import ir.mahdi.irannav.core.ActiveDownload
import ir.mahdi.irannav.core.InstalledProvince
import ir.mahdi.irannav.core.ProvinceEntry
import ir.mahdi.irannav.core.ProvinceLogic
import ir.mahdi.irannav.core.ProvinceManifest
import ir.mahdi.irannav.core.ProvinceManifestParser
import ir.mahdi.irannav.core.Sha256
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * نقشه‌های آفلاین ۳۱ استان: manifest (نسخهٔ داخل APK + نسخهٔ تازه از ریلیز)، نصب‌شده‌ها، دانلود.
 *
 * دانلود با HttpURLConnection روی یک ترد پس‌زمینه (حداکثر ۲ هم‌زمان برای دستگاه‌های ۲ گیگ رم)،
 * جریانی و مستقیم به `<id>.mbtiles.part` با بافر ۶۴KB (بدون نگه‌داشتن فایل در حافظه)؛ اگر قطع شود
 * دفعهٔ بعد با هدر Range از همان بایت ادامه می‌دهد. پس از پایان، اندازه و SHA-256 بررسی و سپس
 * فایل به `<id>.mbtiles` تغییر نام می‌یابد. تا وقتی فرایند برنامه زنده است ادامه دارد (سرویس پیش‌زمینه نیست).
 */
object ProvinceStore {
    const val MANIFEST_URL =
        "https://github.com/MohammadMahdiDev/iran-nav-pickle/releases/download/provinces-v3/provinces-manifest.json"
    private const val BUNDLED = "provinces-manifest.json"

    interface Listener { fun onProvincesChanged() }

    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(2)
    private val listeners = LinkedHashSet<Listener>()
    private val active = ConcurrentHashMap<String, ActiveDownload>()
    private val cancels = ConcurrentHashMap<String, AtomicBoolean>()
    @Volatile private var installedCache: Map<String, InstalledProvince>? = null
    @Volatile private var manifestCache: ProvinceManifest? = null

    /** هر بار نصب/حذف تغییر کند زیاد می‌شود؛ MainActivity با آن می‌فهمد استایل را دوباره بسازد. */
    @Volatile var installedVersion = 0
        private set

    fun init(context: Context) { if (!::app.isInitialized) app = context.applicationContext }

    val dir: File get() = File(app.filesDir, "mapdata/provinces").apply { mkdirs() }
    private val installedFile get() = File(dir, "installed.json")
    private val manifestFile get() = File(dir, "manifest.json")

    fun fileFor(id: String, fileName: String = "$id.mbtiles") = File(dir, fileName)

    fun addListener(l: Listener) { listeners += l }
    fun removeListener(l: Listener) { listeners -= l }
    private fun notifyChanged() = main.post { listeners.toList().forEach { it.onProvincesChanged() } }

    fun activeDownloads(): Map<String, ActiveDownload> = HashMap(active)

    // ------------------------------------------------------------ manifest
    fun manifest(): ProvinceManifest {
        manifestCache?.let { return it }
        val m = listOfNotNull(
            manifestFile.takeIf { it.isFile }?.let { runCatching { ProvinceManifestParser.parse(it.readText()) }.getOrNull() },
            runCatching { app.assets.open(BUNDLED).bufferedReader().use { ProvinceManifestParser.parse(it.readText()) } }.getOrNull()
        ).firstOrNull { it.provinces.isNotEmpty() } ?: ProvinceManifest(0, "", emptyList())
        manifestCache = m
        return m
    }

    /** دریافت manifest تازه از ریلیز؛ callback روی ترد اصلی با null یا پیام خطا. */
    fun refreshManifest(done: (String?) -> Unit) {
        pool.execute {
            val err = try {
                val c = open(MANIFEST_URL, 0)
                val text = c.inputStream.bufferedReader().use { it.readText() }
                c.disconnect()
                val m = ProvinceManifestParser.parse(text)
                if (m.provinces.isEmpty()) throw IOException("manifest خالی")
                File(dir, "manifest.json.tmp").apply { writeText(text); renameTo(manifestFile) }
                manifestCache = m
                null
            } catch (t: Throwable) {
                t.message ?: t.javaClass.simpleName
            }
            main.post { done(err) }
            notifyChanged()
        }
    }

    // ------------------------------------------------------------ installed
    fun installed(): Map<String, InstalledProvince> {
        installedCache?.let { return it }
        val m = if (installedFile.isFile) ProvinceLogic.decodeInstalled(installedFile.readText()) else emptyMap()
        val present = m.filterValues { fileFor(it.id, it.fileName).isFile }
        installedCache = present
        return present
    }

    @Synchronized private fun saveInstalled(m: Map<String, InstalledProvince>) {
        val tmp = File(dir, "installed.json.tmp")
        tmp.writeText(ProvinceLogic.encodeInstalled(m.values))
        tmp.renameTo(installedFile)
        installedCache = m
        installedVersion++
    }

    fun storageUsedBytes(): Long = dir.listFiles()?.filter { it.name.endsWith(".mbtiles") || it.name.endsWith(".part") || it.name.endsWith(".graph") || it.name.endsWith(".search.sqlite") }
        ?.sumOf { it.length() } ?: 0L

    fun freeBytes(): Long = dir.usableSpace

    fun delete(id: String) {
        cancel(id)
        val rec = installed()[id]
        fileFor(id, rec?.fileName ?: "$id.mbtiles").delete()
        File(dir, "$id.mbtiles.part").delete()
        File(dir, "$id.mbtiles.part.sha").delete()
        searchFile(id).delete()
        graphFile(id).delete()
        saveInstalled(installed() - id)
        notifyChanged()
    }

    // ------------------------------------------------------------ download
    fun cancel(id: String) {
        cancels[id]?.set(true)
    }

    fun start(e: ProvinceEntry) {
        if (active[e.id]?.error == null && active.containsKey(e.id)) return
        val flag = AtomicBoolean(false)
        cancels[e.id] = flag
        active[e.id] = ActiveDownload(e.id, File(dir, "${e.id}.mbtiles.part").length(), e.sizeBytes)
        notifyChanged()
        pool.execute { run(e, flag) }
    }

    fun clearError(id: String) { if (active[id]?.error != null) { active.remove(id); notifyChanged() } }

    private fun run(e: ProvinceEntry, cancel: AtomicBoolean) {
        val part = File(dir, "${e.id}.mbtiles.part")
        val partSha = File(dir, "${e.id}.mbtiles.part.sha")
        try {
            // part ناقصِ نسخهٔ دیگری از manifest نباید ادامه داده شود
            if (partSha.isFile && partSha.readText().trim() != e.sha256) part.delete()
            partSha.writeText(e.sha256)
            if (dir.usableSpace < e.sizeBytes - part.length() + 50_000_000L) throw IOException("فضای خالی کافی نیست")
            var attempt = 0
            while (true) {
                try { download(e, part, cancel); break } catch (io: IOException) {
                    if (cancel.get() || ++attempt >= 4) throw io
                    Thread.sleep(2000L * attempt) // شبکهٔ ناپایدار: با Range از همان‌جا ادامه
                }
            }
            if (cancel.get()) throw InterruptedException()
            active[e.id] = ActiveDownload(e.id, e.sizeBytes, e.sizeBytes, verifying = true)
            notifyChanged()
            if (part.length() != e.sizeBytes) { part.delete(); throw IOException("اندازهٔ فایل نادرست است") }
            if (!Sha256.matches(part, e.sha256)) { part.delete(); throw IOException("SHA-256 نادرست؛ فایل خراب بود و پاک شد") }
            val target = fileFor(e.id, e.fileName)
            if (!part.renameTo(target)) throw IOException("جابه‌جایی فایل ناموفق بود")
            partSha.delete()
            saveInstalled(installed() + (e.id to ProvinceLogic.installedRecord(e)))
            downloadSearch(e, cancel)
            downloadGraph(e, cancel)
            active.remove(e.id)
        } catch (_: InterruptedException) {
            active.remove(e.id) // لغو: part می‌ماند تا بعداً با Range ادامه یابد
        } catch (t: Throwable) {
            active[e.id] = ActiveDownload(e.id, part.length(), e.sizeBytes, error = t.message ?: t.javaClass.simpleName)
        } finally {
            cancels.remove(e.id)
            notifyChanged()
        }
    }

    fun searchFile(id: String) = File(dir, "$id.search.sqlite")
    fun graphFile(id: String) = File(dir, "$id.graph")

    /** گراف مسیریابی استان (v3.3) پس از نقشه و جستجو؛ شکستش نصب را خراب نمی‌کند. */
    fun downloadGraph(e: ProvinceEntry, cancel: AtomicBoolean) =
        downloadExtra(e.graphUrl, e.graphSha256, graphFile(e.id), cancel)

    /** برای استان‌هایی که پیش از v3.3 نصب شده‌اند و هنوز گراف ندارند (از صفحهٔ مسیریابی صدا زده می‌شود). */
    fun fetchMissingGraphs(done: () -> Unit) {
        pool.execute {
            val m = runCatching { manifest() }.getOrNull()
            if (m != null) for (id in installed().keys) {
                val e = m.byId(id) ?: continue
                if (!graphFile(id).isFile) runCatching { downloadGraph(e, AtomicBoolean(false)) }
            }
            main.post(done)
        }
    }

    private fun downloadExtra(url: String, sha: String, target: File, cancel: AtomicBoolean) {
        if (url.isEmpty() || sha.isEmpty()) return
        if (target.isFile && Sha256.matches(target, sha)) return
        val part = File(target.path + ".part")
        repeat(3) { attempt ->
            if (cancel.get()) return
            try {
                part.delete()
                val c = open(url, 0)
                try { c.inputStream.use { i -> part.outputStream().use { i.copyTo(it, 64 * 1024) } } } finally { c.disconnect() }
                if (Sha256.matches(part, sha) && (!target.exists() || target.delete()) && part.renameTo(target)) return
            } catch (_: IOException) {
                Thread.sleep(1500L * (attempt + 1))
            }
        }
        part.delete()
    }

    /** نمایهٔ جستجو (چند مگابایت) پس از نقشه؛ شکستش نصب نقشه را خراب نمی‌کند. */
    private fun downloadSearch(e: ProvinceEntry, cancel: AtomicBoolean) {
        if (e.searchUrl.isEmpty() || e.searchSha256.isEmpty()) return
        val target = searchFile(e.id)
        if (target.isFile && Sha256.matches(target, e.searchSha256)) return
        val part = File(dir, "${e.id}.search.sqlite.part")
        repeat(3) { attempt ->
            if (cancel.get()) return
            try {
                part.delete()
                val c = open(e.searchUrl, 0)
                try { c.inputStream.use { i -> part.outputStream().use { i.copyTo(it, 64 * 1024) } } } finally { c.disconnect() }
                if (Sha256.matches(part, e.searchSha256) && part.renameTo(target)) return
            } catch (_: IOException) {
                Thread.sleep(1500L * (attempt + 1))
            }
        }
        part.delete()
    }

    private fun download(e: ProvinceEntry, part: File, cancel: AtomicBoolean) {
        var offset = ProvinceLogic.resumeOffset(part.length(), e.sizeBytes)
        if (part.length() >= e.sizeBytes) {
            if (part.length() == e.sizeBytes) return
            part.delete(); offset = 0
        }
        val c = open(e.url, offset)
        try {
            if (offset > 0 && c.responseCode != HttpURLConnection.HTTP_PARTIAL) offset = 0 // سرور Range را نپذیرفت
            RandomAccessFile(part, "rw").use { raf ->
                raf.setLength(offset)
                raf.seek(offset)
                val buf = ByteArray(64 * 1024)
                var done = offset
                var lastNotify = 0L
                c.inputStream.use { input ->
                    while (true) {
                        if (cancel.get()) throw InterruptedException()
                        val n = input.read(buf)
                        if (n < 0) break
                        raf.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastNotify > 300) {
                            lastNotify = now
                            active[e.id] = ActiveDownload(e.id, done, e.sizeBytes)
                            notifyChanged()
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    private fun open(url: String, offset: Long): HttpURLConnection {
        var u = URL(url)
        repeat(6) {
            val c = u.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "IranNav/3.2 (Android)")
            c.setRequestProperty("Accept-Encoding", "identity")
            if (offset > 0) c.setRequestProperty("Range", "bytes=$offset-")
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: throw IOException("redirect بدون Location")
                c.disconnect()
                u = URL(u, loc)
                return@repeat
            }
            if (code == 416) { c.disconnect(); throw IOException("Range نامعتبر") }
            if (code !in 200..299) { c.disconnect(); throw IOException("HTTP $code") }
            return c
        }
        throw IOException("redirect بیش از حد")
    }
}
