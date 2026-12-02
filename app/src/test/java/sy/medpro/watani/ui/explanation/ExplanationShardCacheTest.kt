package sy.medpro.watani.ui.explanation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 1.2.70 M6 — the shard cache eviction contract. Red before the
 * fix: ExplanationShardCache did not exist; the repository's plain
 * mutableMapOf grew without any bound for the process lifetime.
 */
class ExplanationShardCacheTest {

    private fun records(count: Int): List<ExplanationRecordDto> =
        List(count) { ExplanationRecordDto(id = "q$it") }

    @Test
    fun evictsLeastRecentlyUsedWhenShardCapExceeded() {
        val cache = ExplanationShardCache(maxShards = 3, maxRecords = 10_000)
        cache.put("a", records(1), "fa")
        cache.put("b", records(1), "fb")
        cache.put("c", records(1), "fc")
        // Touch "a" so "b" becomes the LRU entry.
        assertNotNull(cache.get("a"))
        cache.put("d", records(1), "fd")
        assertEquals(3, cache.size())
        assertNull("LRU entry b must be evicted", cache.get("b"))
        assertNotNull(cache.get("a"))
        assertNotNull(cache.get("d"))
    }

    @Test
    fun evictsWhenRecordWeightCapExceeded() {
        val cache = ExplanationShardCache(maxShards = 100, maxRecords = 10)
        cache.put("a", records(6), null)
        cache.put("b", records(6), null)
        assertEquals(6, cache.totalRecords())
        assertNull(cache.get("a"))
        assertNotNull(cache.get("b"))
    }

    @Test
    fun oversizedShardIsNotStoredAndEvictsNothing() {
        val cache = ExplanationShardCache(maxShards = 100, maxRecords = 5)
        cache.put("a", records(3), null)
        cache.put("huge", records(6), null)
        assertNotNull(cache.get("a"))
        assertNull(cache.get("huge"))
    }

    @Test
    fun fingerprintTravelsWithTheEntry() {
        val cache = ExplanationShardCache()
        cache.put("a", records(2), "fp-1")
        assertEquals("fp-1", cache.get("a")?.fingerprint)
    }
}
