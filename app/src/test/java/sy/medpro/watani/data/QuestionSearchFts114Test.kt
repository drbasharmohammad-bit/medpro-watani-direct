package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuestionSearchFts114Test {
    @Test
    fun normalizationUnifiesHamzaTaMarbutaAndTashkeel() {
        assertEquals(
            "التهاب الريه الحاد",
            ArabicSearchNormalize.normalize("إلْتِهابُ الرِّئَةِ الحادّ")
        )
        assertEquals("موسيقي", ArabicSearchNormalize.normalize("موسيقى"))
        assertEquals("سوال", ArabicSearchNormalize.normalize("سؤال"))
    }

    @Test
    fun ftsQueryRequiresAllTermsWithPrefix() {
        assertEquals(
            "\"التهاب\"* AND \"الريه\"*",
            ArabicSearchNormalize.ftsQuery("إلتهاب الرئة")
        )
        assertNull(ArabicSearchNormalize.ftsQuery("  "))
        assertNull(ArabicSearchNormalize.ftsQuery("أ"))
    }
}
