package sy.medpro.watani.integration

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.SeasonalAppearance
import sy.medpro.watani.data.SeasonalAppearancePolicy
import sy.medpro.watani.data.SeasonalAssetCache
import sy.medpro.watani.data.SeasonalEntry
import sy.medpro.watani.data.SeasonalPack
import java.io.File
import java.nio.file.Files

/**
 * Layer 3 — the 1.2.68 server-driven seasonal appearance pack
 * (dated-entries model), driven through the REAL production
 * seams ([SeasonalPack.parse] — the exact parser of the GET
 * /v1/config body — [SeasonalAssetCache] — the exact
 * download-once cache SeasonalPackStore wires to OkHttp, one
 * instance per entry directory — and [SeasonalAppearancePolicy]
 * — the exact decision the intro and Home render by) with a
 * scripted fake transport, reproducing the doctor's contract
 * for the Liberation Day pack (5–8 Dec 2026, one entry per day:
 * الوفاء / الذكرى / النصر / اليوم الوطني):
 *
 *  1. Each day resolves to ITS OWN entry — its animation, its
 *     banner, its greeting — and the day after the last entry
 *     the appearance is the DEFAULT again, automatically, even
 *     with every asset sitting in the cache.
 *  2. Assets are fetched exactly ONCE per entry and then read
 *     from cache on every later launch.
 *  3. A failed download never blocks or half-applies: the
 *     appearance resolves to Default, the cache keeps no
 *     fingerprint (so a later launch retries), nothing throws.
 *  4. A malformed entry is dropped, a malformed or empty pack
 *     parses to NO pack; a disabled pack never activates.
 *  5. A changed entry (new fingerprint) refetches its assets.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SeasonalPackIntegrationTest {

    private val dayMs = 86_400_000L
    // 5 Dec 2026 00:00 Damascus (UTC+3) = 2026-12-04T21:00:00Z.
    private val day1Start = 1_796_076_000_000L

    private fun entryJson(
        dayIndex: Int,
        greeting: String,
        start: Long,
        end: Long
    ): JSONObject = JSONObject()
        .put("animationUrl", "https://example.test/seasonal/day$dayIndex.json")
        .put("imageUrl", "https://example.test/seasonal/day$dayIndex.png")
        .put("greetingText", greeting)
        .put("startAt", start)
        .put("endAt", end)

    private val greetings = listOf("يوم الوفاء", "يوم الذكرى", "يوم النصر", "اليوم الوطني")

    /** The Liberation-shaped pack: 4 consecutive day entries. */
    private fun liberationConfig(): JSONObject {
        val entries = JSONArray()
        for (i in 0 until 4) {
            entries.put(
                entryJson(
                    dayIndex = i + 1,
                    greeting = greetings[i],
                    start = day1Start + i * dayMs,
                    end = day1Start + (i + 1) * dayMs - 1
                )
            )
        }
        return JSONObject().put(
            "seasonalPack",
            JSONObject().put("enabled", true).put("entries", entries)
        )
    }

    private fun animBytes(day: Int) =
        "{\"v\":\"5.7\",\"fr\":30,\"day\":$day,\"layers\":[]}".toByteArray()

    private fun imageBytes(day: Int) = ByteArray(64) { (day * 7 + it * 3 % 251).toByte() }

    private fun payloads(): Map<String, ByteArray> {
        val map = mutableMapOf<String, ByteArray>()
        for (i in 1..4) {
            map["https://example.test/seasonal/day$i.json"] = animBytes(i)
            map["https://example.test/seasonal/day$i.png"] = imageBytes(i)
        }
        return map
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

    /** Mirrors SeasonalPackStore: one cache per entry directory. */
    private fun cacheFor(
        root: File,
        entry: SeasonalEntry,
        fake: FakeFetch
    ): SeasonalAssetCache =
        SeasonalAssetCache(File(root, entry.cacheKey()), fake::fetch)

    private fun resolveAt(
        pack: SeasonalPack,
        root: File,
        fake: FakeFetch,
        nowMs: Long
    ): SeasonalAppearance {
        val entry = pack.activeEntry(nowMs)
        val cache = entry?.let { cacheFor(root, it, fake) }
        return SeasonalAppearancePolicy.resolve(
            pack, nowMs, cache?.animationFile()
        )
    }

    @Test
    fun liberationPack_eachDayResolvesToItsOwnEntry_thenDefault() {
        val dir = Files.createTempDirectory("seasonal-days").toFile()
        val pack = SeasonalPack.parse(liberationConfig())
        assertTrue(pack != null)
        pack!!
        assertEquals(4, pack.entries.size)
        val fake = FakeFetch(payloads())
        // Prefetch every entry (what refreshAssets does).
        for (entry in pack.entries) {
            assertTrue(cacheFor(dir, entry, fake).ensure(entry))
        }

        for (i in 0 until 4) {
            val noon = day1Start + i * dayMs + dayMs / 2
            val resolved = resolveAt(pack, dir, fake, noon)
            assertTrue("day ${i + 1} must be active", resolved is SeasonalAppearance.Active)
            resolved as SeasonalAppearance.Active
            assertEquals(greetings[i], resolved.entry.greetingText)
            assertEquals(
                animBytes(i + 1).size.toLong(),
                resolved.animationFile?.length()
            )
        }
        // The morning after the last day: default again.
        val after = day1Start + 4 * dayMs + 3_600_000L
        assertTrue(resolveAt(pack, dir, fake, after) is SeasonalAppearance.Default)
        // And the day before the first: default.
        assertTrue(
            resolveAt(pack, dir, fake, day1Start - 3_600_000L)
                is SeasonalAppearance.Default
        )
    }

    @Test
    fun assetsFetchedOncePerEntry_thenServedFromCache() {
        val dir = Files.createTempDirectory("seasonal-once").toFile()
        val pack = SeasonalPack.parse(liberationConfig())!!
        val fake = FakeFetch(payloads())
        val entry = pack.entries[1]
        val cache = cacheFor(dir, entry, fake)
        assertTrue(cache.ensure(entry))
        assertTrue(cache.ensure(entry))
        assertEquals(1, fake.calls[entry.animationUrl])
        // Entry-screen-only scope: the banner image is never fetched.
        assertEquals(null, fake.calls[entry.imageUrl])
    }

    @Test
    fun failedDownload_defaultAppearance_noFingerprint_retryNextLaunch() {
        val dir = Files.createTempDirectory("seasonal-fail").toFile()
        val pack = SeasonalPack.parse(liberationConfig())!!
        val entry = pack.entries[0]
        val failing = FakeFetch(
            payloads(),
            failing = setOf(entry.animationUrl, entry.imageUrl)
        )
        val cache = cacheFor(dir, entry, failing)
        assertFalse(cache.ensure(entry))
        assertTrue(
            SeasonalAppearancePolicy.resolve(
                pack, entry.startMs + 1_000L, cache.animationFile()
            ) is SeasonalAppearance.Default
        )
        // Later launch, healthy network: the pack lands.
        val healthy = FakeFetch(payloads())
        val retryCache = cacheFor(dir, entry, healthy)
        assertTrue(retryCache.ensure(entry))
        assertTrue(
            SeasonalAppearancePolicy.resolve(
                pack, entry.startMs + 1_000L, retryCache.animationFile()
            ) is SeasonalAppearance.Active
        )
    }

    @Test
    fun entryWithoutAnimation_neverActivates() {
        // Entry-screen-only scope: an entry carrying no entry
        // animation has nothing to show — the intro stays default
        // even inside its window, and nothing is downloaded.
        val dir = Files.createTempDirectory("seasonal-noanim").toFile()
        val entry = SeasonalEntry(
            animationUrl = "",
            imageUrl = "",
            greetingText = "كل عام وأنتم بخير",
            startMs = day1Start,
            endMs = day1Start + dayMs - 1
        )
        val pack = SeasonalPack(enabled = true, entries = listOf(entry))
        val fake = FakeFetch(emptyMap())
        val cache = cacheFor(dir, entry, fake)
        assertFalse(cache.ensure(entry))
        assertTrue(
            SeasonalAppearancePolicy.resolve(
                pack, day1Start + 1_000L, cache.animationFile()
            ) is SeasonalAppearance.Default
        )
    }

    @Test
    fun malformedEntriesDropped_disabledPackNeverActivates() {
        // One good entry + one http (rejected) + one empty
        // (rejected): the pack keeps only the good one.
        val entries = JSONArray()
            .put(entryJson(1, "يوم الوفاء", day1Start, day1Start + dayMs - 1))
            .put(
                JSONObject()
                    .put("animationUrl", "http://insecure.test/a.json")
                    .put("imageUrl", "")
                    .put("greetingText", "x")
                    .put("startAt", day1Start)
                    .put("endAt", day1Start + dayMs - 1)
            )
            .put(entryJson(2, "", day1Start, day1Start + dayMs - 1)
                .put("animationUrl", "").put("imageUrl", ""))
        val cfg = JSONObject().put(
            "seasonalPack",
            JSONObject().put("enabled", true).put("entries", entries)
        )
        val pack = SeasonalPack.parse(cfg)
        assertTrue(pack != null)
        assertEquals(1, pack!!.entries.size)

        // Disabled: parses, never activates.
        val disabledCfg = JSONObject().put(
            "seasonalPack",
            JSONObject().put("enabled", false).put("entries", entries)
        )
        val disabled = SeasonalPack.parse(disabledCfg)
        assertTrue(disabled != null)
        assertTrue(
            SeasonalAppearancePolicy.resolve(
                disabled, day1Start + 1_000L, null
            ) is SeasonalAppearance.Default
        )

        // Absent field / empty pack: no pack at all.
        assertEquals(null, SeasonalPack.parse(JSONObject()))
        val emptyCfg = JSONObject().put(
            "seasonalPack",
            JSONObject().put("enabled", true).put("entries", JSONArray())
        )
        assertEquals(null, SeasonalPack.parse(emptyCfg))
    }

    @Test
    fun legacyFlatShape_parsesAsOneEntryPack() {
        val cfg = JSONObject().put(
            "seasonalPack",
            JSONObject()
                .put("enabled", true)
                .put("animationUrl", "https://example.test/seasonal/day1.json")
                .put("imageUrl", "")
                .put("greetingText", "موسم واحد")
                .put("startAt", day1Start)
                .put("endAt", day1Start + dayMs - 1)
        )
        val pack = SeasonalPack.parse(cfg)
        assertTrue(pack != null)
        assertEquals(1, pack!!.entries.size)
        assertEquals("موسم واحد", pack.entries[0].greetingText)
    }

    @Test
    fun changedEntry_refetchesAssets() {
        val dir = Files.createTempDirectory("seasonal-change").toFile()
        val first = SeasonalEntry(
            "https://example.test/seasonal/day1.json",
            "https://example.test/seasonal/day1.png",
            "يوم الوفاء", day1Start, day1Start + dayMs - 1
        )
        val fake = FakeFetch(payloads())
        assertTrue(cacheFor(dir, first, fake).ensure(first))
        assertEquals(1, fake.calls[first.animationUrl])
        // Same URLs, new greeting: a new fingerprint — and a new
        // cache directory — so assets are fetched for it afresh.
        val second = first.copy(greetingText = "يوم الوفاء — نسخة معدّلة")
        assertTrue(cacheFor(dir, second, fake).ensure(second))
        assertEquals(2, fake.calls[first.animationUrl])
    }
}
