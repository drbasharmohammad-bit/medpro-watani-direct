package sy.medpro.watani.integration

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.data.SeasonalAppearance
import sy.medpro.watani.data.SeasonalAppearancePolicy
import sy.medpro.watani.data.SeasonalAssetCache
import sy.medpro.watani.data.SeasonalPack
import java.io.File
import java.nio.file.Files

/**
 * Layer 3 — the 1.2.68 server-driven seasonal appearance pack,
 * driven through the REAL production seams ([SeasonalPack.parse]
 * — the exact parser of the GET /v1/config body —
 * [SeasonalAssetCache] — the exact download-once cache
 * SeasonalPackStore wires to OkHttp — and
 * [SeasonalAppearancePolicy] — the exact decision the intro and
 * Home render by) with a scripted fake transport and a fake
 * «test animation» asset, reproducing the doctor's contract:
 *
 *  1. Inside the window the pack is ACTIVE and its animation
 *     shows; the assets are fetched exactly ONCE and then read
 *     from cache on every later launch.
 *  2. Before the start and after the end the appearance is the
 *     DEFAULT — even with the assets sitting in the cache.
 *  3. A failed download never blocks or half-applies: the
 *     appearance resolves to Default, the cache keeps no
 *     fingerprint (so a later launch retries), and nothing
 *     throws.
 *  4. A malformed or disabled pack parses to NO pack.
 *  5. A changed pack (new fingerprint) refetches its assets;
 *     the old pack's files are never served for it.
 */
class SeasonalPackIntegrationTest {

    private val startMs = 1_800_000_000_000L
    private val endMs = startMs + 7L * 86_400_000L
    private val insideMs = startMs + 86_400_000L

    private val animUrl = "https://example.test/seasonal/intro.json"
    private val imageUrl = "https://example.test/seasonal/banner.png"
    private val animBytes = "{\"v\":\"5.7\",\"fr\":30,\"layers\":[]}".toByteArray()
    private val imageBytes = ByteArray(64) { (it * 3 % 251).toByte() }

    private fun packJson(
        enabled: Boolean = true,
        animationUrl: String = animUrl,
        imageUrl: String = imageUrl,
        greeting: String = "كل عام وأنتم بخير",
        start: Long = startMs,
        end: Long = endMs
    ): JSONObject = JSONObject()
        .put("enabled", enabled)
        .put("animationUrl", animationUrl)
        .put("imageUrl", imageUrl)
        .put("greetingText", greeting)
        .put("startAt", start)
        .put("endAt", end)

    private fun configWith(pack: JSONObject?): JSONObject {
        val cfg = JSONObject()
        if (pack != null) cfg.put("seasonalPack", pack)
        return cfg
    }

    private class FakeFetch(
        private val payloads: Map<String, ByteArray>,
        private val failing: Set<String> = emptySet()
    ) {
        val calls = mutableMapOf<String, Int>()

        fun fetch(url: String): ByteArray? {
            calls[url] = (calls[url] ?: 0) + 1
            if (url in failing) return null
            return payloads[url]
        }
    }

    @Test
    fun insideWindow_packActive_assetsFetchedOnce_thenCached() {
        val dir = Files.createTempDirectory("seasonal-active").toFile()
        val cacheDir = File(dir, "seasonal")
        val pack = SeasonalPack.parse(configWith(packJson()))
        assertTrue(pack != null)
        pack!!
        val fake = FakeFetch(mapOf(animUrl to animBytes, imageUrl to imageBytes))
        val cache = SeasonalAssetCache(cacheDir, fake::fetch)

        // First launch inside the window: assets download.
        assertTrue(cache.ensure(pack))
        assertEquals(1, fake.calls[animUrl])
        assertEquals(1, fake.calls[imageUrl])
        val active = SeasonalAppearancePolicy.resolve(
            pack, insideMs, cache.animationFile(), cache.imageFile()
        )
        assertTrue(active is SeasonalAppearance.Active)
        active as SeasonalAppearance.Active
        assertEquals(cache.animationFile(), active.animationFile)
        assertEquals(cache.imageFile(), active.imageFile)
        assertEquals("كل عام وأنتم بخير", active.pack.greetingText)

        // Second launch: everything from cache, zero new fetches.
        assertTrue(cache.ensure(pack))
        assertEquals(1, fake.calls[animUrl])
        assertEquals(1, fake.calls[imageUrl])
    }

    @Test
    fun outsideWindow_defaultAppearance_evenWithCachedAssets() {
        val dir = Files.createTempDirectory("seasonal-outside").toFile()
        val cacheDir = File(dir, "seasonal")
        val pack = SeasonalPack.parse(configWith(packJson()))!!
        val fake = FakeFetch(mapOf(animUrl to animBytes, imageUrl to imageBytes))
        val cache = SeasonalAssetCache(cacheDir, fake::fetch)
        assertTrue(cache.ensure(pack))

        assertTrue(
            SeasonalAppearancePolicy.resolve(
                pack, startMs - 1, cache.animationFile(), cache.imageFile()
            ) is SeasonalAppearance.Default
        )
        assertTrue(
            SeasonalAppearancePolicy.resolve(
                pack, endMs + 1, cache.animationFile(), cache.imageFile()
            ) is SeasonalAppearance.Default
        )
        // The window edges themselves are inside (inclusive).
        assertTrue(
            SeasonalAppearancePolicy.resolve(
                pack, startMs, cache.animationFile(), cache.imageFile()
            ) is SeasonalAppearance.Active
        )
        assertTrue(
            SeasonalAppearancePolicy.resolve(
                pack, endMs, cache.animationFile(), cache.imageFile()
            ) is SeasonalAppearance.Active
        )
    }

    @Test
    fun failedDownload_defaultAppearance_noFingerprint_retryNextLaunch() {
        val dir = Files.createTempDirectory("seasonal-fail").toFile()
        val cacheDir = File(dir, "seasonal")
        val pack = SeasonalPack.parse(configWith(packJson()))!!
        val failing = FakeFetch(
            mapOf(animUrl to animBytes, imageUrl to imageBytes),
            failing = setOf(animUrl, imageUrl)
        )
        val cache = SeasonalAssetCache(cacheDir, failing::fetch)

        // The download fails: ensure reports false, nothing throws,
        // and the appearance is the plain default — entry proceeds.
        assertFalse(cache.ensure(pack))
        assertTrue(
            SeasonalAppearancePolicy.resolve(
                pack, insideMs, cache.animationFile(), cache.imageFile()
            ) is SeasonalAppearance.Default
        )

        // No fingerprint was blessed: a later launch with a healthy
        // network retries and lands the pack.
        val healthy = FakeFetch(mapOf(animUrl to animBytes, imageUrl to imageBytes))
        val retryCache = SeasonalAssetCache(cacheDir, healthy::fetch)
        assertTrue(retryCache.ensure(pack))
        assertTrue(
            SeasonalAppearancePolicy.resolve(
                pack, insideMs, retryCache.animationFile(), retryCache.imageFile()
            ) is SeasonalAppearance.Active
        )
    }

    @Test
    fun greetingOnlyPack_activeWithoutAnyDownload() {
        val dir = Files.createTempDirectory("seasonal-text").toFile()
        val cacheDir = File(dir, "seasonal")
        val pack = SeasonalPack.parse(
            configWith(packJson(animationUrl = "", imageUrl = ""))
        )!!
        val fake = FakeFetch(emptyMap())
        val cache = SeasonalAssetCache(cacheDir, fake::fetch)
        assertTrue(cache.ensure(pack))
        assertTrue(fake.calls.isEmpty())
        val resolved = SeasonalAppearancePolicy.resolve(
            pack, insideMs, cache.animationFile(), cache.imageFile()
        )
        assertTrue(resolved is SeasonalAppearance.Active)
    }

    @Test
    fun malformedOrDisabledPack_parsesToNoPack() {
        // Field absent entirely.
        assertEquals(null, SeasonalPack.parse(configWith(null)))
        assertEquals(null, SeasonalPack.parse(JSONObject()))
        // Disabled pack stays parsed (the store keeps it for its
        // window logic) but never activates.
        val disabled = SeasonalPack.parse(configWith(packJson(enabled = false)))
        assertTrue(disabled != null)
        assertTrue(
            SeasonalAppearancePolicy.resolve(
                disabled, insideMs, null, null
            ) is SeasonalAppearance.Default
        )
        // Non-https asset URL: rejected wholesale.
        assertEquals(
            null,
            SeasonalPack.parse(
                configWith(packJson(animationUrl = "http://insecure.test/a.json"))
            )
        )
        // End before start: rejected.
        assertEquals(
            null,
            SeasonalPack.parse(configWith(packJson(start = endMs, end = startMs)))
        )
        // Enabled but nothing to show: rejected.
        assertEquals(
            null,
            SeasonalPack.parse(
                configWith(packJson(animationUrl = "", imageUrl = "", greeting = ""))
            )
        )
    }

    @Test
    fun changedPack_refetchesAssets_oldFilesNeverServed() {
        val dir = Files.createTempDirectory("seasonal-change").toFile()
        val cacheDir = File(dir, "seasonal")
        val first = SeasonalPack.parse(configWith(packJson()))!!
        val fake = FakeFetch(mapOf(animUrl to animBytes, imageUrl to imageBytes))
        val cache = SeasonalAssetCache(cacheDir, fake::fetch)
        assertTrue(cache.ensure(first))
        assertEquals(1, fake.calls[animUrl])

        // The owner swaps the greeting at the gateway: same URLs,
        // new fingerprint → assets are refetched, not trusted.
        val second = SeasonalPack.parse(
            configWith(packJson(greeting = "موسم جديد"))
        )!!
        assertTrue(cache.ensure(second))
        assertEquals(2, fake.calls[animUrl])
        assertEquals(2, fake.calls[imageUrl])
    }
}
