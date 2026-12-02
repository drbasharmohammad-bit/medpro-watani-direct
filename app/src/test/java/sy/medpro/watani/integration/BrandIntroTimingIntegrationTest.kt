package sy.medpro.watani.integration

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.BrandIntroTiming
import sy.medpro.watani.data.SeasonalAppearance
import sy.medpro.watani.data.SeasonalAppearancePolicy
import sy.medpro.watani.data.SeasonalAssetCache
import sy.medpro.watani.data.SeasonalEntry
import sy.medpro.watani.data.SeasonalPack
import java.io.File
import java.nio.file.Files

/**
 * Layer 3 — the 1.2.69 brand-intro stay extension, driven
 * through the REAL production seams the intro itself uses
 * ([SeasonalPack.parse] → per-entry [SeasonalAssetCache] →
 * [SeasonalAppearancePolicy.resolve] → [BrandIntroTiming] —
 * the exact chain BrandIntroScreen composes), proving the
 * doctor's two cases:
 *
 *  1. NO seasonal entry in force (no pack, outside every
 *     window, or the animation never landed): the stay is the
 *     default 1.8s, exactly as since 1.2.21.
 *  2. An entry IN FORCE with its animation cached: the stay
 *     follows BrandIntroTiming's chain — the entry's own
 *     configured `durationMs` when valid (the duration is
 *     flexible, set per entry from the gateway — the fixed
 *     1.8s used to cut the corrected 4.5s Liberation Day
 *     animation mid-play), else the animation's full duration
 *     (read from the Lottie header itself) plus the small
 *     tail.
 *
 * And the guard rails: a configured duration is used EXACTLY
 * as set (no tail added, no header needed); an active entry
 * whose cached file has no usable header, or whose animation
 * is SHORTER than the default stay, never changes the 1.8s —
 * the measured path only ever lengthens, and only on a
 * measured duration. `durationMs` survives the store's
 * toJson/fromJson round-trip and never touches the entry's
 * asset fingerprint (a duration-only edit refetches nothing).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrandIntroTimingIntegrationTest {

    private val dayMs = 86_400_000L
    // 8 Dec 2026 00:00 Damascus (UTC+3) — the Liberation main day.
    private val mainDayStart = 1_796_677_200_000L
    private val noon = mainDayStart + dayMs / 2

    private fun liberationAnimBytes(): ByteArray =
        ("{\"v\":\"5.7.4\",\"fr\":30,\"ip\":0,\"op\":135,\"layers\":[]}").toByteArray()

    private fun mainDayPack(durationMs: Long? = null): SeasonalPack {
        val entry = JSONObject()
            .put("animationUrl", "https://example.test/seasonal/entry-main.json")
            .put("imageUrl", "")
            .put("greetingText", "اليوم الوطني السوري")
            .put("startAt", mainDayStart)
            .put("endAt", mainDayStart + dayMs - 1)
        if (durationMs != null) entry.put("durationMs", durationMs)
        val cfg = JSONObject().put(
            "seasonalPack",
            JSONObject().put("enabled", true).put("entries", JSONArray().put(entry))
        )
        return SeasonalPack.parse(cfg)!!
    }

    /** Mirrors SeasonalPackStore: one cache per entry directory. */
    private fun cacheFor(
        root: File,
        entry: SeasonalEntry,
        payloads: Map<String, ByteArray>
    ): SeasonalAssetCache =
        SeasonalAssetCache(File(root, entry.cacheKey())) { url -> payloads[url] }

    /** The exact stay computation BrandIntroScreen performs. */
    private fun stayFor(appearance: SeasonalAppearance): Long =
        BrandIntroTiming.stayMs(
            appearance,
            BrandIntroTiming.animationDurationMs(
                (appearance as? SeasonalAppearance.Active)?.animationFile
            )
        )

    @Test
    fun noSeasonalEntry_defaultStayExactly() {
        // No pack at all.
        val noPack = SeasonalAppearancePolicy.resolve(null, noon, null)
        assertTrue(noPack is SeasonalAppearance.Default)
        assertEquals(BrandIntroTiming.DEFAULT_STAY_MS, stayFor(noPack))
        assertEquals(1800L, stayFor(noPack))

        // Pack exists, but «now» is outside the entry's window.
        val pack = mainDayPack()
        val outside = SeasonalAppearancePolicy.resolve(
            pack, mainDayStart + dayMs + 3_600_000L, null
        )
        assertTrue(outside is SeasonalAppearance.Default)
        assertEquals(1800L, stayFor(outside))
    }

    @Test
    fun activeEntry_animationNotCached_defaultStay() {
        // Inside the window, but the download failed / never
        // landed: appearance is Default and the stay is 1.8s.
        val dir = Files.createTempDirectory("intro-nocache").toFile()
        val pack = mainDayPack()
        val entry = pack.entries[0]
        val cache = cacheFor(dir, entry, emptyMap())
        assertTrue(!cache.ensure(entry))
        val resolved = SeasonalAppearancePolicy.resolve(pack, noon, cache.animationFile())
        assertTrue(resolved is SeasonalAppearance.Default)
        assertEquals(1800L, stayFor(resolved))
    }

    @Test
    fun activeEntry_fullAnimationDurationPlusTail() {
        val dir = Files.createTempDirectory("intro-active").toFile()
        val pack = mainDayPack()
        val entry = pack.entries[0]
        val cache = cacheFor(
            dir, entry, mapOf(entry.animationUrl to liberationAnimBytes())
        )
        assertTrue(cache.ensure(entry))
        val resolved = SeasonalAppearancePolicy.resolve(pack, noon, cache.animationFile())
        assertTrue(resolved is SeasonalAppearance.Active)
        // The header itself: 135 frames at 30fps = 4.5s.
        val active = resolved as SeasonalAppearance.Active
        assertEquals(4500L, BrandIntroTiming.animationDurationMs(active.animationFile))
        // Stay = full animation + the small tail.
        assertEquals(4500L + BrandIntroTiming.SEASONAL_TAIL_MS, stayFor(resolved))
        assertEquals(4800L, stayFor(resolved))
    }

    @Test
    fun activeEntry_configuredDurationMs_exactStay() {
        // The owner sets 6000ms for the entry while its
        // animation measures 4.5s: the configured value wins
        // and is used EXACTLY (no tail added on top).
        val dir = Files.createTempDirectory("intro-configured").toFile()
        val pack = mainDayPack(durationMs = 6000L)
        val entry = pack.entries[0]
        assertEquals(6000L, entry.durationMs)
        val cache = cacheFor(
            dir, entry, mapOf(entry.animationUrl to liberationAnimBytes())
        )
        assertTrue(cache.ensure(entry))
        val resolved = SeasonalAppearancePolicy.resolve(pack, noon, cache.animationFile())
        assertTrue(resolved is SeasonalAppearance.Active)
        assertEquals(6000L, stayFor(resolved))
    }

    @Test
    fun activeEntry_configuredDurationMs_headerlessAnimation_stillExactStay() {
        // A configured duration needs no header at all: even
        // with an unmeasurable cached file, the stay is the
        // configured value.
        val dir = Files.createTempDirectory("intro-configured-noheader").toFile()
        val pack = mainDayPack(durationMs = 5200L)
        val entry = pack.entries[0]
        val cache = cacheFor(
            dir, entry, mapOf(entry.animationUrl to "{\"layers\":[]}".toByteArray())
        )
        assertTrue(cache.ensure(entry))
        val resolved = SeasonalAppearancePolicy.resolve(pack, noon, cache.animationFile())
        assertTrue(resolved is SeasonalAppearance.Active)
        assertEquals(5200L, stayFor(resolved))
    }

    @Test
    fun durationMs_parsingRoundTripAndFingerprint() {
        // Present + positive: kept, and survives the store's
        // local toJson → fromJson round-trip.
        val withDuration = mainDayPack(durationMs = 4500L).entries[0]
        assertEquals(4500L, withDuration.durationMs)
        val roundTripped = SeasonalPack.fromJson(
            SeasonalPack(true, listOf(withDuration)).toJson()
        )
        assertEquals(4500L, roundTripped!!.entries[0].durationMs)

        // Absent / zero / negative: all read as "no setting",
        // and the entry itself stays valid.
        assertEquals(0L, mainDayPack().entries[0].durationMs)
        assertEquals(0L, mainDayPack(durationMs = 0L).entries[0].durationMs)
        assertEquals(0L, mainDayPack(durationMs = -5L).entries[0].durationMs)

        // Not an asset property: the fingerprint (and so the
        // cache directory) is identical with and without it —
        // a duration-only edit refetches nothing.
        val plain = mainDayPack().entries[0]
        assertEquals(plain.fingerprint(), withDuration.fingerprint())
        assertEquals(plain.cacheKey(), withDuration.cacheKey())
    }

    @Test
    fun activeEntry_headerlessOrShortAnimation_defaultStay() {
        val dir = Files.createTempDirectory("intro-guard").toFile()
        val pack = mainDayPack()
        val entry = pack.entries[0]

        // Headerless cached file: appearance is Active (a file
        // exists) but no duration can be measured — the stay
        // must NOT be extended on a guess.
        val headerless = cacheFor(
            dir, entry, mapOf(entry.animationUrl to "{\"layers\":[]}".toByteArray())
        )
        assertTrue(headerless.ensure(entry))
        val resolvedHeaderless =
            SeasonalAppearancePolicy.resolve(pack, noon, headerless.animationFile())
        assertTrue(resolvedHeaderless is SeasonalAppearance.Active)
        assertEquals(1800L, stayFor(resolvedHeaderless))

        // Short animation (1s): the extension never shortens
        // the default stay.
        val shortDir = Files.createTempDirectory("intro-short").toFile()
        val shortCache = cacheFor(
            shortDir, entry,
            mapOf(
                entry.animationUrl to
                    "{\"fr\":30,\"ip\":0,\"op\":30,\"layers\":[]}".toByteArray()
            )
        )
        assertTrue(shortCache.ensure(entry))
        val resolvedShort =
            SeasonalAppearancePolicy.resolve(pack, noon, shortCache.animationFile())
        assertTrue(resolvedShort is SeasonalAppearance.Active)
        assertEquals(1800L, stayFor(resolvedShort))
    }
}
