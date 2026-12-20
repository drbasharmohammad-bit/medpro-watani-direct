package sy.medpro.watani.data

private const val LINKED_HASH_MAP_LOAD_FACTOR = 0.75f

/**
 * In-memory parsed-envelope cache (build 1.2.27, doctor's device
 * report 16 Nov 2026: «يبقى وقتًا حتى يبدأ الاختبار»).
 *
 * Before this cache, [WataniRepository.getSubjectEnvelope] re-read,
 * re-decrypted (AES-GCM) and re-parsed the WHOLE subject shard on
 * every call — and entering «دورة كاملة» swept all 27 shards twice
 * (list build + start), ~110MB of JSON parsed sequentially before
 * the quiz could open. This cache keeps the parsed envelope keyed
 * by section path, stamped with the downloaded-section registry
 * hash (computed from the verified plaintext at download time):
 * a re-download changes the hash and the stale entry can never be
 * served. A total-weight LRU bound (weight = JSON length in chars,
 * a faithful size proxy) keeps the cache from swelling on low-end
 * devices; an entry heavier than the whole budget is never stored.
 *
 * Pure (no Android, no I/O) so the invalidation and eviction rules
 * are unit-testable off-device.
 */
class EnvelopeCache<V>(
    private val maxWeight: Int = DEFAULT_MAX_WEIGHT
) {
    private class Entry<V>(val hash: String, val weight: Int, val value: V, val pinned: Boolean)

    // Access-ordered: iteration order is least-recently-used first.
    private val entries = LinkedHashMap<String, Entry<V>>(0, LINKED_HASH_MAP_LOAD_FACTOR, true)
    private var totalWeight = 0

    /** The cached value for [path] ONLY when it was parsed from
     * bytes whose registry hash is exactly [hash]; a hash mismatch
     * drops the stale entry and returns null. */
    @Synchronized
    fun get(path: String, hash: String): V? {
        val entry = entries[path]
        if (entry != null && entry.hash != hash) removeLocked(path)
        return entry?.takeIf { it.hash == hash }?.value
    }

    /** Stores [value] for [path] under [hash]; evicts LRU entries
     * until the total weight fits the budget. An entry heavier than
     * the budget itself is not stored (and evicts nothing). */
    @Synchronized
    fun put(path: String, hash: String, weight: Int, value: V, pinned: Boolean = false) {
        // A pinned entry (the German/English audio packs) is stored
        // even past the shared budget and is never LRU-evicted by
        // other packs: eviction was what made every re-entry pay
        // the full parse behind a skeleton again.
        if (weight > maxWeight && !pinned) {
            removeLocked(path)
            return
        }
        removeLocked(path)
        entries[path] = Entry(hash, weight, value, pinned)
        totalWeight += weight
        val iterator = entries.entries.iterator()
        while (totalWeight > maxWeight && iterator.hasNext()) {
            val eldest = iterator.next()
            if (eldest.key == path || eldest.value.pinned) continue
            totalWeight -= eldest.value.weight
            iterator.remove()
        }
    }

    /** First-frame seed (1.2.93 flicker fix): the cached value
     * for [path] whatever stamp it was parsed under, or null.
     * Screens seed their initial state from this during the
     * first composition so a repeat entry renders content at
     * once instead of blinking a skeleton for one frame; the
     * normal stamped [get] in the background load still
     * validates freshness and replaces a stale seed. */
    @Synchronized
    fun peek(path: String): V? = entries[path]?.value

    @Synchronized
    fun evict(path: String) = removeLocked(path)

    @Synchronized
    fun clear() {
        entries.clear()
        totalWeight = 0
    }

    @Synchronized
    fun size(): Int = entries.size

    private fun removeLocked(path: String) {
        entries.remove(path)?.let { totalWeight -= it.weight }
    }

    companion object {
        /**
         * 1.2.70 M1 — unified envelope-cache budget.
         *
         * Decision (from the code structure): the six live instances
         * (3 per-repository in WataniRepository + 3 process-shared in
         * its companion) hold DIFFERENT value types, so a single
         * cross-instance LRU cannot evict another instance's typed
         * entries without a registry/reflection layer — disproportionate
         * machinery for a weight cap. Instead the budget is unified
         * ARITHMETICALLY: every default instance is capped at
         * [DEFAULT_MAX_WEIGHT] (8M chars, the low end of the audited
         * 8–12M band) and the instance count is fixed at
         * [KNOWN_INSTANCE_COUNT], so the worst-case total across ALL
         * envelope caches is [TOTAL_MAX_WEIGHT] — 48M chars as
         * shipped in 1.2.70, amended to 64M in 1.2.71 by the ONE
         * dedicated concepts exception ([CONCEPTS_MAX_WEIGHT]):
         * five default instances plus that single cap. The unit
         * test `m1_totalEnvelopeBudgetAcrossAllInstancesIsBounded`
         * pins the composition so adding a seventh instance (or
         * raising a cap) fails CI instead of silently re-opening
         * the OOM path.
         */
        const val DEFAULT_MAX_WEIGHT = 8_000_000

        /**
         * Dedicated cap for the ONE shared concepts cache
         * (build 1.2.71, doctor's-device fix): the published
         * concepts bundle is 15,026,967 bytes (≈15M chars of
         * JSON), so under the 8M default it could NEVER be stored
         * — every unit open re-read, re-decrypted and re-parsed
         * 15MB from disk, and the unit screen sat on its loading
         * state (the slowness half of the device report). This
         * explicit single-entry exception — 24M chars, sized to
         * the real bundle with headroom for pack growth — makes
         * the concepts cache functional again. It is NOT a general
         * raise: every other instance keeps [DEFAULT_MAX_WEIGHT],
         * and the unit tests pin both directions.
         */
        const val CONCEPTS_MAX_WEIGHT = 24_000_000

        /** Live EnvelopeCache instances: subject, years and
         * dawra-records per repository, plus the shared concepts,
         * pack and First Aid caches in the companion. Of these,
         * exactly one (the shared concepts cache) carries the
         * dedicated [CONCEPTS_MAX_WEIGHT] cap; the other five use
         * the default. */
        const val KNOWN_INSTANCE_COUNT = 6

        /** Worst-case total weight of ALL envelope caches together:
         * five default instances plus the one dedicated concepts
         * cap = 5 × 8M + 24M = 64M chars (the M1 arithmetic, as
         * amended by the 1.2.71 concepts exception above). */
        const val TOTAL_MAX_WEIGHT =
            DEFAULT_MAX_WEIGHT * (KNOWN_INSTANCE_COUNT - 1) + CONCEPTS_MAX_WEIGHT
    }
}
