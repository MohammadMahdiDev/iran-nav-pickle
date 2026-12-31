package ir.mahdi.irannav.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StoreTest {

    @Test
    fun sha256_matchesKnownVectors() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", ProvinceStore.sha256Bytes("abc".toByteArray()))
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", ProvinceStore.sha256Bytes(ByteArray(0)))
        val f = File.createTempFile("sha", ".bin")
        try {
            f.writeBytes("abc".toByteArray())
            assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", ProvinceStore.sha256File(f))
        } finally {
            f.delete()
        }
    }

    @Test
    fun installDownloadStateTransitions_installVerifyDelete() {
        val root = File.createTempFile("store", "dir").apply { delete(); mkdirs() }
        try {
            val store = ProvinceStore(root)
            val p = ProvinceInfo("tehran", "تهران", "Tehran", BoundingBox(35.5, 51.0, 36.0, 51.6), 100, "h")
            // AVAILABLE
            assertEquals(ProvinceStatus.AVAILABLE, store.statusOf(p, emptySet()))
            // DOWNLOADING
            assertEquals(ProvinceStatus.DOWNLOADING, store.statusOf(p, setOf("tehran")))
            // فایل موقت بنویس و نصب کن
            val content = "IRNV-package-bytes".toByteArray()
            store.tempFile("tehran").writeBytes(content)
            val sha = ProvinceStore.sha256Bytes(content)
            val res = store.installVerified("tehran", sha, content.size.toLong())
            assertEquals(InstallResult.Success, res)
            assertTrue(store.isInstalled("tehran"))
            assertFalse(store.tempFile("tehran").exists())
            assertEquals(ProvinceStatus.INSTALLED, store.statusOf(p, emptySet()))
            // هنگام به‌روزرسانی (دانلود مجدد روی نصب موجود)، وضعیت دانلود نمایش داده می‌شود
            assertEquals(ProvinceStatus.DOWNLOADING, store.statusOf(p, setOf("tehran")))
            assertEquals(listOf("tehran"), store.installedIds())
            assertEquals(content.size.toLong(), store.installedBytes())
            // حذف
            assertTrue(store.delete("tehran"))
            assertFalse(store.isInstalled("tehran"))
            assertEquals(0L, store.installedBytes())
            assertEquals(ProvinceStatus.AVAILABLE, store.statusOf(p, emptySet()))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun badHash_deletesTempAndDoesNotInstall() {
        val root = File.createTempFile("store", "dir").apply { delete(); mkdirs() }
        try {
            val store = ProvinceStore(root)
            store.tempFile("fars").writeBytes("corrupted".toByteArray())
            val res = store.installVerified("fars", "0".repeat(64), -1L)
            assertTrue(res is InstallResult.BadHash)
            assertFalse(store.isInstalled("fars"))
            assertFalse("فایل موقت خراب باید پاک شود", store.tempFile("fars").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun badSize_deletesTemp_andMissingTempFails() {
        val root = File.createTempFile("store", "dir").apply { delete(); mkdirs() }
        try {
            val store = ProvinceStore(root)
            store.tempFile("qom").writeBytes("12345".toByteArray())
            val res = store.installVerified("qom", "", 999L)
            assertTrue(res is InstallResult.BadSize)
            assertFalse(store.isInstalled("qom"))
            val missing = store.installVerified("qom", "", -1L)
            assertTrue(missing is InstallResult.Failed)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun catalogCache_savesAndReadsAtomically() {
        val root = File.createTempFile("store", "dir").apply { delete(); mkdirs() }
        try {
            val store = ProvinceStore(root)
            assertEquals(null, store.readCatalogCache())
            store.saveCatalogCache("{\"version\":1}")
            assertEquals("{\"version\":1}", store.readCatalogCache())
            store.saveCatalogCache("{\"version\":2}")
            assertEquals("{\"version\":2}", store.readCatalogCache())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun manualPointStore_addDeletePersist_isOfflineLocal() {
        val root = File.createTempFile("manual", "dir").apply { delete(); mkdirs() }
        try {
            val file = File(root, "manual_points.json")
            val store = ManualPointStore(file)
            assertTrue(store.all().isEmpty())
            val a = store.add(MANUAL_KIND_HAZARD, 35.71, 51.41, 1000L)
            val b = store.add(MANUAL_KIND_CAMERA, 35.72, 51.42, 2000L)
            assertEquals(1L, a.id)
            assertEquals(2L, b.id)
            assertEquals(2, store.all().size)
            // بارگذاری دوباره از فایل = ماندگاری روی دستگاه
            val reloaded = ManualPointStore(file)
            assertEquals(2, reloaded.all().size)
            assertEquals(MANUAL_KIND_CAMERA, reloaded.all()[1].kind)
            assertEquals(35.72, reloaded.all()[1].lat, 1e-9)
            assertEquals(2000L, reloaded.all()[1].createdAt)
            // حذف
            assertTrue(reloaded.remove(1L))
            assertFalse(reloaded.remove(999L))
            assertEquals(1, ManualPointStore(file).all().size)
            val c = reloaded.add(MANUAL_KIND_HAZARD, 35.73, 51.43, 3000L)
            assertEquals(3L, c.id)
            reloaded.clear()
            assertEquals(0, ManualPointStore(file).all().size)
            // نوع نامعتبر رد می‌شود
            var threw = false
            try { reloaded.add(9, 1.0, 2.0) } catch (e: IllegalArgumentException) { threw = true }
            assertTrue(threw)
        } finally {
            root.deleteRecursively()
        }
    }
}
