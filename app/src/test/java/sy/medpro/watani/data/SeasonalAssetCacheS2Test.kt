package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/**
 * 1.2.70 S2 — the Lottie duration is computed and STORED beside
 * the animation at cache time. Red before the fix:
 * storedAnimationDurationMs did not exist and the intro parsed
 * the whole animation file on the main thread at every start.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SeasonalAssetCacheS2Test {

    private fun entry(): SeasonalEntry = SeasonalEntry(
        animationUrl = "https://example.test/anim.json",
        imageUrl = "",
        greetingText = "",
        startMs = 0L,
        endMs = Long.MAX_VALUE
    )

    // fr=30, ip=0, op=135 -> (135/30)s = 4500ms exactly.
    private val lottie = """{"fr":30,"ip":0,"op":135,"w":100,"h":100,"layers":[]}"""

    @Test
    fun durationIsComputedAndStoredAtCacheTime() {
        val dir = Files.createTempDirectory("s2-cache").toFile()
        try {
            val cache = SeasonalAssetCache(dir) { lottie.toByteArray(Charsets.UTF_8) }
            assertTrue(cache.ensure(entry()))
            assertEquals(4500L, cache.storedAnimationDurationMs())
            // Second ensure (fingerprint match) keeps serving it
            // without any refetch or reparse on the read path.
            assertTrue(cache.ensure(entry()))
            assertEquals(4500L, cache.storedAnimationDurationMs())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun headerlessAnimationStoresNoDuration() {
        val dir = Files.createTempDirectory("s2-cache2").toFile()
        try {
            val cache = SeasonalAssetCache(dir) { """{"layers":[]}""".toByteArray(Charsets.UTF_8) }
            assertTrue(cache.ensure(entry()))
            assertNull(cache.storedAnimationDurationMs())
        } finally {
            dir.deleteRecursively()
        }
    }
}
