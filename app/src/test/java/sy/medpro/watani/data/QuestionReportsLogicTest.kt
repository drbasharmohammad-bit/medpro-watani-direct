package sy.medpro.watani.data

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «إبلاغ عن سؤال» (1.2.74) — layer-2 pins for the pure core:
 * the five reasons and their wire values, the report JSON
 * round-trip, the outbox state machine (one pending report per
 * question, re-report replaces, sent is never re-sent), and the
 * build-time trims (comment capped at 500, blank key rejected).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuestionReportsLogicTest {

    // ---------------- reasons ----------------

    @Test
    fun reasonsHaveFiveEntriesInDialogOrder() {
        val labels = QuestionReportReason.entries.map { it.arabicLabel }
        assertEquals(
            listOf("إجابة خاطئة", "خطأ إملائي", "سؤال غير واضح", "خيارات خاطئة", "أخرى"),
            labels
        )
        assertEquals(
            listOf("wrong_answer", "spelling", "unclear", "wrong_options", "other"),
            QuestionReportReason.entries.map { it.serverValue }
        )
    }

    @Test
    fun reasonRoundTripsFromServerValue() {
        assertEquals(QuestionReportReason.WRONG_ANSWER, QuestionReportReason.fromServerValue("wrong_answer"))
        assertEquals(QuestionReportReason.OTHER, QuestionReportReason.fromServerValue("other"))
        assertNull(QuestionReportReason.fromServerValue("nope"))
        assertNull(QuestionReportReason.fromServerValue(null))
    }

    // ---------------- JSON round-trip ----------------

    private fun sampleReport(sent: Boolean = false) = QuestionReport(
        localId = "local-1",
        questionKey = "NAT-JRA-0291",
        questionId = "NAT-JRA-0291",
        sourcePath = "questions/الجراحة العامة.json",
        subject = "الجراحة العامة",
        title = "الجراحة العامة",
        questionTextSnippet = "أشيع سبب للنزف الهضمي العلوي هو:",
        reason = QuestionReportReason.WRONG_ANSWER,
        comment = "الإجابة الصحيحة قرحة الاثني عشر لا المعدة",
        appVersion = "1.2.73-private",
        deviceId = "device-1",
        createdAt = 1796496000000L,
        sent = sent
    )

    @Test
    fun reportJsonRoundTrip() {
        val restored = QuestionReport.fromJson(sampleReport().toJson())
        assertNotNull(restored)
        assertEquals("local-1", restored!!.localId)
        assertEquals("NAT-JRA-0291", restored.questionKey)
        assertEquals(QuestionReportReason.WRONG_ANSWER, restored.reason)
        assertEquals("الإجابة الصحيحة قرحة الاثني عشر لا المعدة", restored.comment)
        assertFalse(restored.sent)
    }

    @Test
    fun reportJsonRejectsBlankKeyOrUnknownReason() {
        val noKey = JSONObject(sampleReport().toJson().toString()).apply { put("questionKey", "") }
        assertNull(QuestionReport.fromJson(noKey))
        val badReason = JSONObject(sampleReport().toJson().toString()).apply { put("reason", "bogus") }
        assertNull(QuestionReport.fromJson(badReason))
    }

    // ---------------- outbox state machine ----------------

    @Test
    fun enqueueKeepsOnePendingPerQuestionLatestWins() {
        val first = sampleReport()
        val second = sampleReport().copy(localId = "local-2", reason = QuestionReportReason.SPELLING, comment = "همزة")
        val afterFirst = QuestionReportsOutboxLogic.enqueue(emptyList(), first)
        assertEquals(1, afterFirst.size)
        val afterSecond = QuestionReportsOutboxLogic.enqueue(afterFirst, second)
        assertEquals(1, afterSecond.size)
        assertEquals("local-2", afterSecond[0].localId)
        assertEquals(QuestionReportReason.SPELLING, afterSecond[0].reason)
    }

    @Test
    fun enqueueKeepsDifferentQuestionsAndSentReports() {
        val a = sampleReport()
        val b = sampleReport().copy(localId = "local-2", questionKey = "NAT-NSA-0130")
        val sent = sampleReport().copy(localId = "local-3", questionKey = "NAT-JRA-0291", sent = true)
        val entries = QuestionReportsOutboxLogic.enqueue(
            QuestionReportsOutboxLogic.enqueue(listOf(sent), a), b
        )
        assertEquals(3, entries.size)
        assertEquals(2, QuestionReportsOutboxLogic.pending(entries).size)
    }

    @Test
    fun markSentOnlyMarksTheNamedReport() {
        val entries = listOf(sampleReport(), sampleReport().copy(localId = "local-2", questionKey = "X"))
        val marked = QuestionReportsOutboxLogic.markSent(entries, "local-2")
        assertFalse(marked[0].sent)
        assertTrue(marked[1].sent)
        assertEquals(1, QuestionReportsOutboxLogic.pending(marked).size)
    }

    @Test
    fun outboxSerializeRoundTrip() {
        val entries = listOf(sampleReport(), sampleReport(sent = true).copy(localId = "local-2", questionKey = "X"))
        val restored = QuestionReportsOutboxLogic.deserialize(QuestionReportsOutboxLogic.serialize(entries))
        assertEquals(2, restored.size)
        assertEquals("local-1", restored[0].localId)
        assertTrue(restored[1].sent)
        assertTrue(QuestionReportsOutboxLogic.deserialize(null).isEmpty())
        assertTrue(QuestionReportsOutboxLogic.deserialize("not json").isEmpty())
    }

    // ---------------- build-time rules ----------------

    @Test
    fun buildTrimsCommentTo500AndRejectsBlankKey() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val longComment = "x".repeat(600)
        val built = buildQuestionReport(
            questionKey = "NAT-JRA-0291",
            questionId = "NAT-JRA-0291",
            sourcePath = "questions/الجراحة العامة.json",
            subject = "الجراحة العامة",
            title = "الجراحة العامة",
            questionTextSnippet = "نص السؤال",
            reason = QuestionReportReason.UNCLEAR,
            comment = longComment,
            context = context
        )
        assertNotNull(built)
        assertEquals(QUESTION_REPORT_MAX_COMMENT_CHARS, built!!.comment.length)
        assertFalse(built.deviceId.isBlank())
        assertFalse(built.appVersion.isBlank())
        assertNull(
            buildQuestionReport(
                questionKey = "   ",
                questionId = "",
                sourcePath = "",
                subject = "",
                title = "",
                questionTextSnippet = "",
                reason = QuestionReportReason.OTHER,
                comment = "",
                context = context
            )
        )
    }
}
