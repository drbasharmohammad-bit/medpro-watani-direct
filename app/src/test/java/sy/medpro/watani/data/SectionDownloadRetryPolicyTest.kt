package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Unit pins for the 1.2.67 weak-connection retry policy
 * ([SectionDownloadRetryPolicy]): the backoff table, the retry
 * bound, and the transient/terminal classification. The behaviour
 * contract itself (attempt counts, resume assembly) is proven at
 * Layer 3 by SectionDownloadResumeIntegrationTest.
 */
class SectionDownloadRetryPolicyTest {

    @Test
    fun backoffSchedule_isTheDocumentedTable_andCapped() {
        assertEquals(2_000L, SectionDownloadRetryPolicy.backoffMs(1))
        assertEquals(5_000L, SectionDownloadRetryPolicy.backoffMs(2))
        assertEquals(12_000L, SectionDownloadRetryPolicy.backoffMs(3))
        // Capped: any later retry reuses the last step, never more.
        assertEquals(12_000L, SectionDownloadRetryPolicy.backoffMs(4))
        assertEquals(12_000L, SectionDownloadRetryPolicy.backoffMs(10))
    }

    @Test
    fun backoffSchedule_isMonotonicNonDecreasing() {
        var previous = 0L
        for (retry in 1..8) {
            val current = SectionDownloadRetryPolicy.backoffMs(retry)
            assertTrue("backoff must never shrink", current >= previous)
            previous = current
        }
    }

    @Test
    fun retryBound_isSixRetriesAfterTheFirstAttempt() {
        assertEquals(6, SectionDownloadRetryPolicy.MAX_RETRIES)
    }

    @Test
    fun networkWeather_isRetryable() {
        assertTrue(SectionDownloadRetryPolicy.isRetryable(IOException("drop")))
        assertTrue(SectionDownloadRetryPolicy.isRetryable(SocketTimeoutException("slow")))
        // The historical HTTP-failure / empty-body plain exceptions.
        assertTrue(
            SectionDownloadRetryPolicy.isRetryable(
                Exception("فشل التحميل — تأكد من اتصال الإنترنت أو صحة الرابط.")
            )
        )
        assertTrue(
            SectionDownloadRetryPolicy.isRetryable(Exception("استجابة فارغة من الخادم."))
        )
    }

    /** 1.2.116: definitive HTTP refusals surface at once —
     * retrying a 404 six times turned a wrong-route fetch into
     * a minute-long hang. Transient HTTP stays retryable. */
    @Test
    fun definitiveHttpRefusals_areTerminal() {
        assertFalse(
            SectionDownloadRetryPolicy.isRetryable(
                HttpDownloadException(404, null, "not found")
            )
        )
        assertFalse(
            SectionDownloadRetryPolicy.isRetryable(
                HttpDownloadException(400, null, "invalid path")
            )
        )
        assertFalse(
            SectionDownloadRetryPolicy.isRetryable(
                HttpDownloadException(410, null, "gone")
            )
        )
        assertTrue(
            SectionDownloadRetryPolicy.isRetryable(
                HttpDownloadException(503, null, "busy")
            )
        )
        assertTrue(
            SectionDownloadRetryPolicy.isRetryable(
                HttpDownloadException(429, 5_000L, "slow down")
            )
        )
    }

    @Test
    fun decisions_areTerminal_neverRetried() {
        assertFalse(
            SectionDownloadRetryPolicy.isRetryable(
                ActivationRevokedException("انتهى التفعيل على هذا الجهاز — أعد إدخال كود التفعيل.")
            )
        )
        assertFalse(
            SectionDownloadRetryPolicy.isRetryable(
                TerminalSectionFetchException("هذا القسم يحتاج كود تفعيل — فعّل حسابك من نافذة التفعيل أولاً.")
            )
        )
    }
}
