package sy.medpro.watani.data

/** Batch 5.1: one fetchLibrary attempt's outcome — the attempt
 * result when the loop should stop, the error to remember, and
 * whether the next attempt starts without the backoff delay. */
internal class FetchLibraryAttemptOutcome(
    val result: Result<LibraryEnvelope?>?,
    val lastError: Exception?,
    val retryImmediately: Boolean
)
