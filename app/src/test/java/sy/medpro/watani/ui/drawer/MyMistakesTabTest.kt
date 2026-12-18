package sy.medpro.watani.ui.drawer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * «أخطائي» merge (1.2.82): the three pre-merge drawer/tile titles
 * and the canonical title all land on the same tabbed screen, on
 * the tab each title names — no old entry may fall through to the
 * unknown-title fallback, and no unrelated title may claim a tab.
 */
class MyMistakesTabTest {

    @Test
    fun canonicalTitleOpensOnReviewTab() {
        assertEquals(MyMistakesTab.REVIEW, myMistakesTabForTitle("أخطائي"))
    }

    @Test
    fun bankAliasOpensOnReviewTab() {
        assertEquals(MyMistakesTab.REVIEW, myMistakesTabForTitle("بنك أخطائي"))
    }

    @Test
    fun historyAliasOpensOnHistoryTab() {
        assertEquals(MyMistakesTab.HISTORY, myMistakesTabForTitle("سجل أخطائي والاختبارات"))
    }

    @Test
    fun ankiAliasesOpenOnAnkiTab() {
        assertEquals(MyMistakesTab.ANKI, myMistakesTabForTitle("المراجعة الذكية Anki"))
        assertEquals(MyMistakesTab.ANKI, myMistakesTabForTitle("المراجعة الذكية Anki - الخاطئة"))
    }

    @Test
    fun fsrsDrawerTitleOpensOnAnkiTab() {
        // 1.2.86: «بطاقات FSRS» بند ظاهر بالدرج — يفتح تبويب
        // البطاقات مباشرة، وبوضع كل البطاقات لا الخاطئة فقط.
        assertEquals(MyMistakesTab.ANKI, myMistakesTabForTitle("بطاقات FSRS"))
        assertFalse(myMistakesWrongOnlyForTitle("بطاقات FSRS"))
    }

    @Test
    fun unknownTitlesClaimNoTab() {
        assertNull(myMistakesTabForTitle("مؤقت التركيز"))
        assertNull(myMistakesTabForTitle("دليل الدراسة"))
        assertNull(myMistakesTabForTitle(""))
        assertNull(myMistakesTabForTitle("أخطاء"))
    }

    @Test
    fun wrongOnlyOnlyForTheWrongAnkiAlias() {
        assertTrue(myMistakesWrongOnlyForTitle("المراجعة الذكية Anki - الخاطئة"))
        assertFalse(myMistakesWrongOnlyForTitle("المراجعة الذكية Anki"))
        assertFalse(myMistakesWrongOnlyForTitle("أخطائي"))
        assertFalse(myMistakesWrongOnlyForTitle("بنك أخطائي"))
        assertFalse(myMistakesWrongOnlyForTitle("سجل أخطائي والاختبارات"))
    }

    @Test
    fun exactlyThreeTabs() {
        assertEquals(3, MyMistakesTab.entries.size)
        assertEquals(3, MyMistakesTab.entries.map { it.ordinal }.toSet().size)
    }
}
