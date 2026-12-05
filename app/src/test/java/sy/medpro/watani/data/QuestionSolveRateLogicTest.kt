package sy.medpro.watani.data

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «نسبة الحل لكل سؤال» (1.2.74) — layer-2 pins for the local
 * first-attempt collection (DESIGN.md §3.2 A1):
 * a question id is recorded ONCE per device (re-answering after
 * seeing the answer must not inflate the percentage), the pending
 * queue holds the exact {q, sel, ok} rows the gateway expects, and
 * dropping the server-accepted ids removes exactly those rows.
 * The server enforces the same rule per uid (question_answers);
 * these tests pin the client half. There is deliberately NO test
 * here that the percentage itself is computed — that is the
 * gateway's question_stats_core (8/8, node) and the Worker harness.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuestionSolveRateLogicTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val uid = "test-uid-solve-rate"

    // ---------------- first attempt only ----------------

    @Test
    fun firstAttemptRecordedOnceReAnswerIsNoop() {
        val q = "NAT-TF1-0005"
        assertFalse(OfflineStudyVault.hasFirstAttempt(context, uid, q))
        OfflineStudyVault.recordFirstAttempt(context, uid, q, 2, true)
        assertTrue(OfflineStudyVault.hasFirstAttempt(context, uid, q))
        // Re-answering (even with a different selection) changes nothing.
        OfflineStudyVault.recordFirstAttempt(context, uid, q, 0, false)
        val pending = OfflineStudyVault.takePendingAnswers(context, uid)
        assertEquals(1, pending.size)
        assertEquals(q, pending[0].optString("q"))
        assertEquals(2, pending[0].optInt("sel"))
        assertTrue(pending[0].optBoolean("ok"))
    }

    @Test
    fun eachQuestionQueuedSeparately() {
        OfflineStudyVault.recordFirstAttempt(context, uid, "Q-A", 1, true)
        OfflineStudyVault.recordFirstAttempt(context, uid, "Q-B", 3, false)
        val pending = OfflineStudyVault.takePendingAnswers(context, uid)
        assertEquals(2, pending.size)
        assertEquals("Q-A", pending[0].optString("q"))
        assertEquals(1, pending[0].optInt("sel"))
        assertTrue(pending[0].optBoolean("ok"))
        assertEquals("Q-B", pending[1].optString("q"))
        assertEquals(3, pending[1].optInt("sel"))
        assertFalse(pending[1].optBoolean("ok"))
    }

    // ---------------- guards ----------------

    @Test
    fun blankQuestionIdAndOutOfRangeIndexAreIgnored() {
        OfflineStudyVault.recordFirstAttempt(context, uid, "", 1, true)
        OfflineStudyVault.recordFirstAttempt(context, uid, "   ", 1, true)
        OfflineStudyVault.recordFirstAttempt(context, uid, "Q-X", -1, true)
        OfflineStudyVault.recordFirstAttempt(context, uid, "Q-X", 5, true)
        assertTrue(OfflineStudyVault.takePendingAnswers(context, uid).isEmpty())
        assertFalse(OfflineStudyVault.hasFirstAttempt(context, uid, "Q-X"))
    }

    @Test
    fun boundaryIndicesZeroAndFourAreAccepted() {
        OfflineStudyVault.recordFirstAttempt(context, uid, "Q-0", 0, false)
        OfflineStudyVault.recordFirstAttempt(context, uid, "Q-4", 4, true)
        val pending = OfflineStudyVault.takePendingAnswers(context, uid)
        assertEquals(2, pending.size)
        assertEquals(0, pending[0].optInt("sel"))
        assertEquals(4, pending[1].optInt("sel"))
    }

    // ---------------- queue drain ----------------

    @Test
    fun dropUploadedRemovesExactlyTheResolvedIds() {
        OfflineStudyVault.recordFirstAttempt(context, uid, "Q-1", 0, true)
        OfflineStudyVault.recordFirstAttempt(context, uid, "Q-2", 1, false)
        OfflineStudyVault.recordFirstAttempt(context, uid, "Q-3", 2, true)
        // Only Q-1 and Q-3 were accepted; Q-2 stays queued.
        OfflineStudyVault.dropUploadedAnswers(context, uid, setOf("Q-1", "Q-3"))
        val pending = OfflineStudyVault.takePendingAnswers(context, uid)
        assertEquals(1, pending.size)
        assertEquals("Q-2", pending[0].optString("q"))
        // …and the answered-ids set still remembers Q-1/Q-3, so a
        // re-answer of them is still a no-op (they were sent, not lost).
        assertTrue(OfflineStudyVault.hasFirstAttempt(context, uid, "Q-1"))
        assertTrue(OfflineStudyVault.hasFirstAttempt(context, uid, "Q-3"))
    }

    @Test
    fun dropUploadedWithEmptySetIsNoop() {
        OfflineStudyVault.recordFirstAttempt(context, uid, "Q-9", 0, true)
        OfflineStudyVault.dropUploadedAnswers(context, uid, emptySet())
        assertEquals(1, OfflineStudyVault.takePendingAnswers(context, uid).size)
    }

    // ---------------- isolation ----------------

    @Test
    fun queuesArePerAccount() {
        OfflineStudyVault.recordFirstAttempt(context, "uid-A", "Q-1", 0, true)
        assertTrue(OfflineStudyVault.takePendingAnswers(context, "uid-B").isEmpty())
        assertFalse(OfflineStudyVault.hasFirstAttempt(context, "uid-B", "Q-1"))
        assertEquals(1, OfflineStudyVault.takePendingAnswers(context, "uid-A").size)
    }
}
