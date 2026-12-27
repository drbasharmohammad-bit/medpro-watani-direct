package sy.medpro.watani.ui.quiz

import org.junit.Assert.assertEquals
import org.junit.Test

/** 1.2.109: explanation paragraphs, never one crowded block. */
class ExplanationParagraphsTest {

    @Test
    fun blankLinesAndOptionMarkersSplitParagraphs() {
        val text = "الفقرة الأولى شرح عام.\n\n(أ) الخيار الأول خطأ لأنه كذا.\n" +
            "(ب) الخيار الثاني خطأ لأنه كذا.\nالزبدة: كذا."
        val paragraphs = explanationParagraphsOf(text)
        assertEquals(3, paragraphs.size)
        assertEquals("الفقرة الأولى شرح عام.", paragraphs[0])
        assertEquals(true, paragraphs[1].startsWith("(أ)"))
        assertEquals(true, paragraphs[2].startsWith("(ب)"))
    }

    @Test
    fun singleParagraphStaysWhole() {
        assertEquals(
            listOf("شرح قصير واحد."),
            explanationParagraphsOf("شرح قصير واحد.")
        )
    }
}
