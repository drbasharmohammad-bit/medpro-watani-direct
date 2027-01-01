package sy.medpro.watani.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.IOException

/**
 * A section-fetch failure that must NOT be auto-retried
 * (build 1.2.67, weak-connection download fix): the device gate
 * and the «needs an activation code» refusal are DECISIONS, not
 * network weather — retrying them would only delay the student's
 * answer and hammer the gateway. The message text is unchanged
 * from the historical plain-Exception failures, so every surface
 * that shows it behaves exactly as before; only the retry policy
 * can tell it apart.
 */
class TerminalSectionFetchException(message: String) : Exception(message)

/**
 * The automatic-retry policy for section downloads (1.2.67).
 *
 * The documented student complaint (1 Dec 2026): «أقسام كتير ما
 * تتحمل مع انو في نت» — sections failed wholesale on flaky Syrian
 * connections although the servers were verified healthy. The
 * fetch layer already resumed by Range against the on-disk temp
 * file, but only when the STUDENT tapped again by hand: a single
 * mid-body drop killed the whole attempt. This policy adds the
 * missing half — bounded automatic retries with backoff, each one
 * resuming from the bytes already on disk — while the manual
 * retry button stays as the final fallback.
 *
 * Pure and JVM-testable: no Context, no clock reads; the backoff
 * schedule is a fixed table, not a random jitter, so behaviour on
 * a weak connection is predictable and testable.
 */
private const val HTTP_BAD_REQUEST = 400
private const val HTTP_NOT_FOUND = 404
private const val HTTP_GONE = 410

object SectionDownloadRetryPolicy {

    /** Automatic retries AFTER the first attempt (4 attempts in
     * total). Bounded on purpose: a section that cannot land in
     * four resumed attempts hands control back to the student via
     * the existing error + manual retry, never loops forever. */
    const val MAX_RETRIES: Int = 6

    private const val FIRST_BACKOFF_MS: Long = 2_000L
    private const val SECOND_BACKOFF_MS: Long = 5_000L
    private const val THIRD_BACKOFF_MS: Long = 12_000L

    /** Backoff before retry number [retry] (1-based). Later
     * retries reuse the last step, so the schedule is capped —
     * total worst-case added wait is 2s + 5s + 12s = 19s. */
    fun backoffMs(retry: Int): Long = when (retry) {
        1 -> FIRST_BACKOFF_MS
        2 -> SECOND_BACKOFF_MS
        else -> THIRD_BACKOFF_MS
    }

    const val MAX_RETRY_AFTER_MS: Long = 120_000L

    /** Wait before the next retry, honouring Retry-After. Null
     * means the server asked for longer than we will wait in
     * the foreground: surface the failure, never retry early. */
    fun retryWaitMs(retry: Int, error: Throwable?): Long? {
        val serverWait = (error as? HttpDownloadException)?.retryAfterMs
        if (serverWait != null && serverWait > MAX_RETRY_AFTER_MS) return null
        return maxOf(backoffMs(retry), serverWait ?: 0L)
    }

    /** Retryable = transient network weather (I/O drops, timeouts,
     * HTTP failures, empty bodies). Terminal = a decision the
     * network cannot change: activation revocation, the device
     * gate, or the needs-activation refusal. */
    fun isRetryable(error: Throwable): Boolean = when (error) {
        is ActivationRevokedException -> false
        is TerminalSectionFetchException -> false
        // 1.2.116: a definitive HTTP refusal (400 invalid path,
        // 404/410 file not there) cannot heal by retrying the
        // identical request — retrying it 6 times with 55s of
        // backoff is what turned the medboss Pages-404 into a
        // minute-long «جارٍ تجهيز القسم…» hang. Surface it at
        // once; the manual retry button stays.
        is HttpDownloadException -> error.code !in setOf(HTTP_BAD_REQUEST, HTTP_NOT_FOUND, HTTP_GONE)
        else -> true
    }
}

/**
 * Runs one section fetch under [SectionDownloadRetryPolicy]:
 * a retryable Result failure or a thrown [IOException] waits out
 * the backoff and calls [fetch] again — and because the fetch
 * resumes by Range against the temp file, every retry continues
 * from the bytes already on disk instead of restarting.
 *
 * Exit contract (identical to the pre-1.2.67 single attempt):
 *  - success → the success Result;
 *  - terminal or exhausted Result failure → that Result, so the
 *    historical Arabic failure messages reach the UI unchanged;
 *  - exhausted thrown IOException → RETHROWN, so the caller's
 *    existing catch wraps it exactly as it did before;
 *  - [CancellationException] → propagates immediately, never
 *    retried and never swallowed (a cancelled download stays
 *    cancelled — leaving the screen must stop the transfer).
 */
object SectionDownloadRetry {

    suspend fun run(fetch: suspend () -> Result<Unit>): Result<Unit> {
        var retriesUsed = 0
        var outcome: Result<Unit>? = null
        var lastError: Throwable? = null
        var lastResult: Result<Unit>? = null
        while (outcome == null) {
            try {
                val result = fetch()
                lastResult = result
                val error = result.exceptionOrNull()
                lastError = error
                outcome = when {
                    result.isSuccess -> result
                    error == null -> result
                    !SectionDownloadRetryPolicy.isRetryable(error) -> result
                    retriesUsed >= SectionDownloadRetryPolicy.MAX_RETRIES -> result
                    else -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                lastError = e
                lastResult = null
                if (retriesUsed >= SectionDownloadRetryPolicy.MAX_RETRIES) throw e
            }
            if (outcome == null) {
                retriesUsed++
                val wait = SectionDownloadRetryPolicy.retryWaitMs(retriesUsed, lastError)
                if (wait == null) {
                    outcome = lastResult ?: Result.failure(
                        lastError ?: Exception("الخادم مشغول — حاول بعد قليل.")
                    )
                } else {
                    delay(wait)
                }
            }
        }
        return outcome
    }
}
