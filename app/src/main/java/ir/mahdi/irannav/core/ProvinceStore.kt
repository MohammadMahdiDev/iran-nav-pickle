package ir.mahdi.irannav.core

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

enum class ProvinceStatus { INSTALLED, DOWNLOADING, AVAILABLE }

sealed class InstallResult {
    object Success : InstallResult()
    data class BadHash(val actual: String, val expected: String) : InstallResult()
    data class BadSize(val actual: Long, val expected: Long) : InstallResult()
    data class Failed(val reason: String) : InstallResult()
}

/**
 * انبار بسته‌های آفلاین استان‌ها روی حافظهٔ داخلی برنامه:
 *  - کش فهرست (catalog_cache.json)
 *  - فایل‌های نصب‌شده در maps/{id}.irnav
 *  - دانلود در maps/{id}.irnav.part و انتقال اتمیک پس از اعتبارسنجی SHA-256
 * کاملاً با java.io تا در تست JVM بدون Android قابل آزمایش باشد.
 */
class ProvinceStore(rootDir: File) {
    val mapsDir: File = File(rootDir, "maps")
    val catalogCacheFile: File = File(rootDir, "catalog_cache.json")

    init {
        try { mapsDir.mkdirs() } catch (_: Throwable) {}
    }

    fun mapFile(id: String): File = File(mapsDir, "$id.irnav")
    fun tempFile(id: String): File = File(mapsDir, "$id.irnav.part")

    fun isInstalled(id: String): Boolean {
        val f = mapFile(id)
        return f.isFile && f.length() > 0
    }

    fun installedIds(): List<String> =
        mapsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".irnav") && it.length() > 0 }
            ?.map { it.name.removeSuffix(".irnav") }
            ?.sorted()
            ?: emptyList()

    fun installedBytes(): Long =
        mapsDir.listFiles()?.filter { it.isFile && it.name.endsWith(".irnav") }?.sumOf { it.length() } ?: 0L

    fun pendingBytes(id: String): Long = tempFile(id).let { if (it.isFile) it.length() else 0L }

    fun statusOf(p: ProvinceInfo, downloadingIds: Set<String>): ProvinceStatus = when {
        // دانلود/به‌روزرسانی در جریان، بر وضعیت نصب‌شده اولویت دارد تا نوار پیشرفت دیده شود
        p.id in downloadingIds -> ProvinceStatus.DOWNLOADING
        isInstalled(p.id) -> ProvinceStatus.INSTALLED
        else -> ProvinceStatus.AVAILABLE
    }

    fun delete(id: String): Boolean {
        var ok = false
        try {
            tempFile(id).delete()
            val f = mapFile(id)
            if (f.exists()) ok = f.delete()
        } catch (_: Throwable) {
            ok = false
        }
        return ok
    }

    fun deleteTemp(id: String) {
        try { tempFile(id).delete() } catch (_: Throwable) {}
    }

    /**
     * فایل موقت دانلودشده را اعتبارسنجی و به‌صورت اتمیک به مقصد منتقل می‌کند.
     * expectedSha خالی یعنی فقط بررسی وجود/حجم.
     */
    fun installVerified(id: String, expectedSha: String, expectedSize: Long = -1L): InstallResult {
        val tmp = tempFile(id)
        if (!tmp.isFile) return InstallResult.Failed("فایل دانلودشده پیدا نشد")
        if (expectedSize > 0 && tmp.length() != expectedSize) {
            val actual = tmp.length()
            tmp.delete()
            return InstallResult.BadSize(actual, expectedSize)
        }
        val actualSha = sha256File(tmp)
        if (expectedSha.isNotBlank() && !actualSha.equals(expectedSha, ignoreCase = true)) {
            tmp.delete()
            return InstallResult.BadHash(actualSha, expectedSha)
        }
        val dest = mapFile(id)
        try {
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                // انتقال غیراتمیک جایگزین در همان پوشه
                val copied = tmp.copyTo(dest, overwrite = true)
                if (!copied.isFile || copied.length() != tmp.length()) {
                    dest.delete()
                    tmp.delete()
                    return InstallResult.Failed("انتقال فایل بستهٔ نقشه ناموفق بود")
                }
                tmp.delete()
            }
            return InstallResult.Success
        } catch (e: Throwable) {
            return InstallResult.Failed("انتقال فایل بستهٔ نقشه ناموفق بود")
        }
    }

    fun readCatalogCache(): String? = try {
        if (catalogCacheFile.isFile) catalogCacheFile.readText(Charsets.UTF_8).takeIf { it.isNotBlank() } else null
    } catch (_: Throwable) {
        null
    }

    fun saveCatalogCache(text: String) {
        try {
            val tmp = File(catalogCacheFile.parentFile, catalogCacheFile.name + ".tmp")
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(catalogCacheFile)) {
                catalogCacheFile.writeText(text, Charsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Throwable) {
        }
    }

    companion object {
        fun sha256File(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { ins ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = ins.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        fun sha256Bytes(bytes: ByteArray): String {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(bytes)
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
