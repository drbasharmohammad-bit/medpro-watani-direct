package sy.medpro.watani.ui.anki

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 1.2.70 O2: the local seam. FSRS cards must be served from what
 * is ALREADY on the device — the old load() awaited a network
 * freshness fetch (3 attempts × gateway timeouts) before
 * returning anything. [AnkiRepository.loadLocal] is the new seam:
 * it reads the adopted cache (or the bundled floor) and touches
 * no network. This test seeds the cache file on disk and proves
 * the seeded set is what loadLocal delivers, card for card.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnkiLocalFirstLoadTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun loadLocalServesTheSeededCacheWithoutNetwork() = runBlocking {
        val dir = File(context.filesDir, "anki").apply { mkdirs() }
        File(dir, "anki.json").writeText(
            """
            {"version":"2026-12-01","source":"test","total":2,
             "subjects":[{"name":"قلبية","topics":[{"name":"قصور القلب","cards":[
               {"front":"سؤال أول","back":"جواب أول"},
               {"front":"سؤال ثان","back":"جواب ثان"}
             ]}]}]}
            """.trimIndent()
        )

        val set = AnkiRepository(context).loadLocal()

        assertEquals("2026-12-01", set.version)
        assertEquals(1, set.subjects.size)
        assertEquals(2, set.cards.size)
        assertTrue(set.cards.any { it.front == "سؤال أول" && it.back == "جواب أول" })
    }

    @Test
    fun loadLocalFallsBackToTheBundledAssetWhenCacheIsCorrupt() = runBlocking {
        val dir = File(context.filesDir, "anki").apply { mkdirs() }
        File(dir, "anki.json").writeText("{not json at all")

        val set = AnkiRepository(context).loadLocal()

        // The bundled anki.json is the guaranteed floor (Z5: it
        // stays in the APK precisely so this fallback exists).
        assertTrue("bundled floor must serve cards", set.cards.isNotEmpty())
    }
}
