package sy.medpro.watani.ui.explanation

private const val LINKED_HASH_MAP_LOAD_FACTOR = 0.75f

/**
 * 1.2.70 M6 — bounded, thread-safe LRU cache for parsed explanation
 * shards.
 *
 * Before M6 the repository kept shards in a plain `mutableMapOf`
 * (plus a parallel fingerprint map): no size bound of any kind (a
 * long browsing session accumulated every shard ever opened until
 * the process died) and no synchronization, while IO coroutines
 * could touch it concurrently.
 *
 * This cache caps BOTH the shard count ([MAX_SHARDS]) and the total
 * record count ([MAX_RECORDS], the weight proxy — a shard's memory
 * is its parsed records), evicts least-recently-used first, and
 * guards every operation with one lock. The G1 index fingerprint
 * travels with the entry, so the freshness check in the repository
 * reads one consistent snapshot instead of two maps that could be
 * mutated between reads. Pure (no Android, no I/O) so the eviction
 * rules are unit-testable.
 */
class ExplanationShardCache(
    private val maxShards: Int = MAX_SHARDS,
    private val maxRecords: Int = MAX_RECORDS
) {
    class Entry(val records: List<ExplanationRecordDto>, val fingerprint: String?)

    // Access-ordered: iteration order is least-recently-used first.
    private val entries = LinkedHashMap<String, Entry>(0, LINKED_HASH_MAP_LOAD_FACTOR, true)
    private var totalRecords = 0

    @Synchronized
    fun get(shardName: String): Entry? = entries[shardName]

    /** Stores [records] under [shardName]; evicts LRU entries until
     * both caps fit. A shard heavier than the whole record budget
     * is not stored (and evicts nothing). */
    @Synchronized
    fun put(shardName: String, records: List<ExplanationRecordDto>, fingerprint: String?) {
        removeLocked(shardName)
        if (records.size > maxRecords) return
        entries[shardName] = Entry(records, fingerprint)
        totalRecords += records.size
        val iterator = entries.entries.iterator()
        while (iterator.hasNext() && (entries.size > maxShards || totalRecords > maxRecords)) {
            val eldest = iterator.next()
            if (eldest.key == shardName) break
            totalRecords -= eldest.value.records.size
            iterator.remove()
        }
    }

    @Synchronized
    fun remove(shardName: String) = removeLocked(shardName)

    @Synchronized
    fun clear() {
        entries.clear()
        totalRecords = 0
    }

    @Synchronized
    fun size(): Int = entries.size

    @Synchronized
    fun totalRecords(): Int = totalRecords

    private fun removeLocked(shardName: String) {
        entries.remove(shardName)?.let { totalRecords -= it.records.size }
    }

    companion object {
        /** Shard-count cap: far above one subject's working set,
         * far below "every shard ever opened". */
        const val MAX_SHARDS = 16

        /** Record-count (weight) cap across all cached shards. */
        const val MAX_RECORDS = 200_000
    }
}
