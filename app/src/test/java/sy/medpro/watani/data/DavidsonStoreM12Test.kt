package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.2.70 M12 — isDownloaded reads the fingerprint manifest exactly
 * ONCE for a whole id set and never reads unit content. Red before
 * the fix: no isDownloaded existed; the screens ran readCached per
 * id (one manifest read + one full read + one SHA-256 per unit).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DavidsonStoreM12Test {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun isDownloadedReadsManifestOnceForManyIds() {
        val store = DavidsonStore(context)
        val lang = "en"
        val ids = (1..12).map { "unit-$it" }
        for (id in ids) {
            store.putCached(lang, DavidsonAccess.unitCachePath(lang, id), "{\"id\":\"$id\"}")
        }
        val before = DavidsonStore.manifestReadCountForTest
        assertTrue(store.isDownloaded(lang, ids))
        assertEquals(
            "one isDownloaded verdict over ${ids.size} ids must read the manifest once",
            1, DavidsonStore.manifestReadCountForTest - before
        )
        assertFalse(store.isDownloaded(lang, ids + "unit-missing"))
        assertFalse(store.isDownloaded(lang, emptyList()))
    }
}
