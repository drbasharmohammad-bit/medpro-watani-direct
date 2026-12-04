package sy.medpro.watani.ui.explanation

/** One shard-download attempt's verdict (detekt cure, batch 5.3
 * follow-up): [result] is the finished outcome, or null when the
 * attempt must be retried inside the caller's loop. */
internal data class ShardAttemptResult(val result: Result<String>?)
