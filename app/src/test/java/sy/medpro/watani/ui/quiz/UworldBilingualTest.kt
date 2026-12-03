package sy.medpro.watani.ui.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.UworldEnglishDto

/**
 * The UWorld English view mapper (build 1.2.65): the English record
 * replaces stem/options/explanation, the correct key is re-expressed
 * as the SAME option's 0-based index, and a question without a
 * proven English record renders exactly as published (Arabic).
 *
 * D-02 (Wave 1): the switch is ALL-OR-NOTHING per record — the
 * English view exists only when stemEn is non-blank AND optionsEn
 * is non-empty AND explanationEn is non-blank AND the English
 * option count equals the Arabic record's. Any partial shape
 * returns the Arabic record untouched; a hybrid question is never
 * produced.
 */
class UworldBilingualTest {

    private fun arabicQuestion(correct: Any? = "ج") = QuestionDto(
        id = "UW-2025-CARD-001",
        text = "جذع عربي",
        options = listOf("أ١", "أ٢", "أ٣", "أ٤", "أ٥"),
        optionLabels = listOf("أ", "ب", "ج", "د", "هـ"),
        correct = correct,
        correctIndices = null,
        explanation = "شرح عربي",
        whyCorrect = "لماذا الصح",
        whyWrong = mapOf("أ" to "لماذا الخطأ"),
        summary = "تجميعة",
        zubda = "الزبدة",
        years = listOf(2025),
        source = "UWorld 2025",
        session = null,
        topics = null,
        free = false
    )

    private fun englishRecord() = UworldEnglishDto(
        stemEn = "English stem",
        optionsEn = listOf("E1", "E2", "E3", "E4", "E5"),
        explanationEn = "English explanation"
    )

    @Test
    fun letterKeyResolvesToTheSameOptionsIndex() {
        val en = arabicQuestion(correct = "ج").withUworldEnglish(englishRecord())
        assertEquals("English stem", en.text)
        assertEquals(listOf("E1", "E2", "E3", "E4", "E5"), en.options)
        assertEquals(listOf("A", "B", "C", "D", "E"), en.optionLabels)
        // ج is the third Arabic label — the English view must mark
        // the third option too (the records share one option order).
        assertEquals(2, en.correct)
        assertEquals("English explanation", en.explanation)
    }

    @Test
    fun numericKeyPassesThrough() {
        val en = arabicQuestion(correct = 3).withUworldEnglish(englishRecord())
        assertEquals(3, en.correct)
    }

    @Test
    fun arabicStructuredFieldsAreClearedInTheEnglishView() {
        val en = arabicQuestion().withUworldEnglish(englishRecord())
        assertNull(en.whyCorrect)
        assertNull(en.whyWrong)
        assertNull(en.summary)
        assertNull(en.zubda)
        // Identity fields survive the switch untouched.
        assertEquals("UW-2025-CARD-001", en.id)
        assertEquals(listOf(2025), en.years)
        assertEquals("UWorld 2025", en.source)
    }

    @Test
    fun missingRecordLeavesTheQuestionExactlyAsPublished() {
        val ar = arabicQuestion()
        assertSame(ar, ar.withUworldEnglish(null))
    }

    @Test
    fun emptyEnglishOptionsLeaveTheQuestionArabic() {
        val ar = arabicQuestion()
        val record = UworldEnglishDto(stemEn = "S", optionsEn = emptyList(), explanationEn = "E")
        assertSame(ar, ar.withUworldEnglish(record))
    }

    // ── D-02 all-or-nothing contract (Wave 1): EVERY partial shape
    // below must return the Arabic record untouched (assertSame) —
    // a hybrid question (one language's stem over the other's
    // options/explanation) is never produced.

    @Test
    fun missingEnglishStemLeavesTheQuestionArabic() {
        val ar = arabicQuestion()
        val record = englishRecord().copy(stemEn = null)
        assertSame(ar, ar.withUworldEnglish(record))
    }

    @Test
    fun blankEnglishStemLeavesTheQuestionArabic() {
        val ar = arabicQuestion()
        val record = englishRecord().copy(stemEn = "   ")
        assertSame(ar, ar.withUworldEnglish(record))
    }

    @Test
    fun missingEnglishExplanationLeavesTheQuestionArabic() {
        val ar = arabicQuestion()
        val record = englishRecord().copy(explanationEn = null)
        assertSame(ar, ar.withUworldEnglish(record))
    }

    @Test
    fun blankEnglishExplanationLeavesTheQuestionArabic() {
        val ar = arabicQuestion()
        val record = englishRecord().copy(explanationEn = "")
        assertSame(ar, ar.withUworldEnglish(record))
    }

    @Test
    fun fewerEnglishOptionsThanArabicLeaveTheQuestionArabic() {
        val ar = arabicQuestion()
        val record = englishRecord().copy(optionsEn = listOf("E1", "E2", "E3", "E4"))
        assertSame(ar, ar.withUworldEnglish(record))
    }

    @Test
    fun moreEnglishOptionsThanArabicLeaveTheQuestionArabic() {
        val ar = arabicQuestion()
        val record = englishRecord().copy(optionsEn = listOf("E1", "E2", "E3", "E4", "E5", "E6"))
        assertSame(ar, ar.withUworldEnglish(record))
    }

    @Test
    fun nullEnglishOptionsLeaveTheQuestionArabic() {
        val ar = arabicQuestion()
        val record = englishRecord().copy(optionsEn = null)
        assertSame(ar, ar.withUworldEnglish(record))
    }

    @Test
    fun tenOptionsGetLabelsThroughJ() {
        val labels = listOf("أ", "ب", "ج", "د", "هـ", "و", "ز", "ح", "ط", "ي")
        val ar = arabicQuestion(correct = "ي").copy(
            options = (1..10).map { "خيار $it" },
            optionLabels = labels
        )
        val record = UworldEnglishDto(
            stemEn = "S",
            optionsEn = (1..10).map { "Option $it" },
            explanationEn = "E"
        )
        val en = ar.withUworldEnglish(record)
        assertEquals(UWORLD_LABELS_EN, en.optionLabels)
        assertEquals(9, en.correct)
    }
}
