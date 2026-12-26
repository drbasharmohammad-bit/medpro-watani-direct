package sy.medpro.watani.integration

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import sy.medpro.watani.data.ActivationRevokedException
import sy.medpro.watani.data.SectionDownloadRetry
import sy.medpro.watani.data.SectionDownloadRetryPolicy
import sy.medpro.watani.data.TerminalSectionFetchException
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * Layer 3 — the 1.2.67 weak-connection download fix, driven
 * through the REAL production seam ([SectionDownloadRetry.run],
 * the exact runner WataniRepository.stageSectionDownload now
 * wraps its fetch in) with scripted fetchers that reproduce the
 * documented failure: a section transfer that drops mid-body on a
 * flaky connection (student report 1 Dec 2026: «أقسام كتير ما
 * تتحمل مع انو في نت», servers verified healthy).
 *
 * The fake fetcher honours the same contract as the production
 * fetch (executeSectionFetch/copySectionBodyToTemp): it appends
 * to the temp file STARTING FROM ITS CURRENT LENGTH (the Range
 * resume) and reports progress from the assembled bytes. What is
 * proven here:
 *
 *  1. Two mid-body drops then a clean attempt assemble the
 *     section file BYTE-EXACT across attempts — nothing restarts
 *     from zero, nothing is lost, and the run only succeeds when
 *     the file is complete (the per-file fingerprint verification
 *     in stageSectionDownload then runs on those exact bytes
 *     before anything is registered as downloaded).
 *  2. The backoff between attempts is the policy table, in
 *     virtual time.
 *  3. Terminal decisions (activation revocation, gate /
 *     needs-activation) are attempted exactly ONCE.
 *  4. A persistent I/O failure exhausts at 1 + MAX_RETRIES
 *     attempts and the IOException is rethrown (the historical
 *     caller-side wrap contract), and a persistent HTTP Result
 *     failure returns its original Result unchanged.
 *  5. Cancellation propagates immediately — a cancelled download
 *     is never retried behind the student's back.
 */
class SectionDownloadResumeIntegrationTest {

    /** Deterministic «section file» content (10,000 bytes). */
    private fun fullContent(): ByteArray = ByteArray(10_000) { i -> (i % 251).toByte() }

    /**
     * A fetcher with the production resume contract: each attempt
     * appends at most [chunkPerAttempt] bytes starting from the
     * temp file's current length; the first [dropsBeforeSuccess]
     * attempts then throw an IOException (the mid-body drop).
     */
    private class ResumingFakeFetch(
        private val tempFile: File,
        private val content: ByteArray,
        private val chunkPerAttempt: Int,
        private val dropsBeforeSuccess: Int
    ) {
        var attempts: Int = 0
            private set
        val progressSeen = mutableListOf<Float>()

        suspend fun fetch(): Result<Unit> {
            attempts++
            val from = if (tempFile.exists()) tempFile.length().toInt() else 0
            val to = minOf(from + chunkPerAttempt, content.size)
            if (to > from) {
                tempFile.appendBytes(content.copyOfRange(from, to))
            }
            progressSeen += to.toFloat() / content.size.toFloat()
            if (attempts <= dropsBeforeSuccess) {
                throw IOException("simulated mid-body drop at $to/${content.size}")
            }
            return if (to >= content.size) {
                Result.success(Unit)
            } else {
                Result.failure(IOException("short body"))
            }
        }
    }

    @Test
    fun interruptedDownload_resumesAcrossRetries_andAssemblesByteExactFile() = runTest {
        val dir = Files.createTempDirectory("section-resume").toFile()
        val tempFile = File(dir, "section.json.tmp")
        val content = fullContent()
        // 4,000 bytes per attempt over 10,000: attempt 1 lands
        // 4,000 then drops, attempt 2 resumes at 4,000, lands
        // 8,000 then drops, attempt 3 resumes at 8,000 and lands
        // the final 2,000 cleanly.
        val fake = ResumingFakeFetch(
            tempFile = tempFile,
            content = content,
            chunkPerAttempt = 4_000,
            dropsBeforeSuccess = 2
        )

        val result = SectionDownloadRetry.run { fake.fetch() }

        assertTrue("the resumed download must succeed", result.isSuccess)
        assertEquals(3, fake.attempts)
        assertArrayEquals(
            "the assembled temp must equal the full section, byte for byte",
            content, tempFile.readBytes()
        )
        // Progress never went backwards across the interruptions.
        assertEquals(listOf(0.4f, 0.8f, 1.0f), fake.progressSeen)
        // Backoff actually elapsed between attempts: 2s + 5s.
        assertEquals(7_000L, currentTime)
    }

    @Test
    fun terminalDecisions_areAttemptedExactlyOnce() = runTest {
        var terminalAttempts = 0
        val terminal = SectionDownloadRetry.run {
            terminalAttempts++
            Result.failure(
                TerminalSectionFetchException("هذا القسم يحتاج كود تفعيل — فعّل حسابك من نافذة التفعيل أولاً.")
            )
        }
        assertTrue(terminal.isFailure)
        assertEquals(1, terminalAttempts)
        assertEquals(0L, currentTime)

        var revokedAttempts = 0
        val revoked = SectionDownloadRetry.run {
            revokedAttempts++
            Result.failure(ActivationRevokedException("انتهى التفعيل على هذا الجهاز"))
        }
        assertTrue(revoked.isFailure)
        assertEquals(1, revokedAttempts)
    }

    @Test
    fun persistentIoFailure_exhaustsRetries_thenRethrows() = runTest {
        var attempts = 0
        try {
            SectionDownloadRetry.run {
                attempts++
                throw IOException("connection dead")
            }
            fail("an exhausted I/O failure must be rethrown, not swallowed")
        } catch (e: IOException) {
            assertEquals("connection dead", e.message)
        }
        assertEquals(1 + SectionDownloadRetryPolicy.MAX_RETRIES, attempts)
        // Full backoff table elapsed: 2s + 5s + 12s x4.
        assertEquals(55_000L, currentTime)
    }

    @Test
    fun persistentHttpResultFailure_exhaustsRetries_andReturnsOriginalResult() = runTest {
        var attempts = 0
        val failure = Exception("فشل التحميل — تأكد من اتصال الإنترنت أو صحة الرابط.")
        val result = SectionDownloadRetry.run {
            attempts++
            Result.failure(failure)
        }
        assertTrue(result.isFailure)
        assertTrue("the original failure object reaches the caller unchanged",
            result.exceptionOrNull() === failure)
        assertEquals(1 + SectionDownloadRetryPolicy.MAX_RETRIES, attempts)
    }

    @Test
    fun httpFailures_thenSuccess_recoversWithoutStudentAction() = runTest {
        var attempts = 0
        val result = SectionDownloadRetry.run {
            attempts++
            if (attempts < 3) {
                Result.failure(Exception("فشل التحميل — تأكد من اتصال الإنترنت أو صحة الرابط."))
            } else {
                Result.success(Unit)
            }
        }
        assertTrue(result.isSuccess)
        assertEquals(3, attempts)
    }

    @Test
    fun cancellation_propagatesImmediately_andIsNeverRetried() = runTest {
        var attempts = 0
        try {
            SectionDownloadRetry.run {
                attempts++
                throw CancellationException("student left the screen")
            }
            fail("cancellation must propagate")
        } catch (e: CancellationException) {
            assertEquals("student left the screen", e.message)
        }
        assertEquals(1, attempts)
        assertEquals(0L, currentTime)
    }
}
