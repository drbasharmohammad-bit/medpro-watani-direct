package sy.medpro.watani.ui.drawer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Drawer split (1.2.87, owner order): FSRS/Anki cards stand alone,
 * and «أخطائي» / «المراجعة المتباعدة» / «سجل الاختبارات» are each
 * their own drawer item opening its own screen directly — no
 * merged tabbed screen. Legacy titles still resolve, each to the
 * same standalone screen, never to a tab.
 */
class DrawerStudyDestinationTest {

    @Test
    fun fsrsTitlesOpenStandaloneCards() {
        assertEquals(
            DrawerStudyDestination.FSRS_CARDS,
            drawerStudyDestinationForTitle("بطاقات FSRS")
        )
        assertEquals(
            DrawerStudyDestination.FSRS_CARDS,
            drawerStudyDestinationForTitle("المراجعة الذكية Anki")
        )
        assertEquals(
            DrawerStudyDestination.FSRS_CARDS,
            drawerStudyDestinationForTitle("المراجعة الذكية Anki - الخاطئة")
        )
        assertFalse(fsrsWrongOnlyForTitle("بطاقات FSRS"))
        assertTrue(fsrsWrongOnlyForTitle("المراجعة الذكية Anki - الخاطئة"))
    }

    @Test
    fun mistakesTitlesOpenMistakesBankAlone() {
        assertEquals(
            DrawerStudyDestination.MY_MISTAKES,
            drawerStudyDestinationForTitle("أخطائي")
        )
        assertEquals(
            DrawerStudyDestination.MY_MISTAKES,
            drawerStudyDestinationForTitle("بنك أخطائي")
        )
    }

    @Test
    fun spacedReviewAndHistoryAreTheirOwnDestinations() {
        assertEquals(
            DrawerStudyDestination.SPACED_REVIEW,
            drawerStudyDestinationForTitle("المراجعة المتباعدة")
        )
        assertEquals(
            DrawerStudyDestination.EXAM_HISTORY,
            drawerStudyDestinationForTitle("سجل الاختبارات")
        )
        assertEquals(
            DrawerStudyDestination.EXAM_HISTORY,
            drawerStudyDestinationForTitle("سجل أخطائي والاختبارات")
        )
    }

    @Test
    fun unknownTitlesClaimNoDestination() {
        assertNull(drawerStudyDestinationForTitle("مؤقت التركيز"))
        assertNull(drawerStudyDestinationForTitle("دليل الدراسة"))
        assertNull(drawerStudyDestinationForTitle(""))
        assertNull(drawerStudyDestinationForTitle("أخطاء"))
    }

    @Test
    fun exactlyFourStandaloneDestinations() {
        assertEquals(4, DrawerStudyDestination.entries.size)
        assertEquals(4, DrawerStudyDestination.entries.map { it.ordinal }.toSet().size)
    }
}
