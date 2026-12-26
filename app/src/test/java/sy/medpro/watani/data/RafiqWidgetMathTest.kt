package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Test
import sy.medpro.watani.ui.widget.RafiqSurface
import sy.medpro.watani.ui.widget.RafiqWidgetMath
import sy.medpro.watani.ui.widget.WidgetDestination
import sy.medpro.watani.ui.widget.WidgetRouter

/**
 * «رفيق ميد برو» widget pins: surface by phone mode, Arabic
 * countdown wording, honest stat text, the real goal percent,
 * and the two Rafiq buttons landing on their own screens.
 */
class RafiqWidgetMathTest {

    @Test
    fun surfaceFollowsPhoneModeOnPlainBackground() {
        assertEquals(RafiqSurface.PAPER, RafiqWidgetMath.surfaceFor(hasPhoto = false, nightMode = false))
        assertEquals(RafiqSurface.NIGHT, RafiqWidgetMath.surfaceFor(hasPhoto = false, nightMode = true))
    }

    @Test
    fun chosenPhotoKeepsPhotoSurface() {
        assertEquals(RafiqSurface.PHOTO, RafiqWidgetMath.surfaceFor(hasPhoto = true, nightMode = false))
        assertEquals(RafiqSurface.PHOTO, RafiqWidgetMath.surfaceFor(hasPhoto = true, nightMode = true))
    }

    @Test
    fun daysLabelArabicPlurals() {
        assertEquals("اليوم", RafiqWidgetMath.daysLabel(0))
        assertEquals("يوم واحد", RafiqWidgetMath.daysLabel(1))
        assertEquals("يومان", RafiqWidgetMath.daysLabel(2))
        assertEquals("3 أيام", RafiqWidgetMath.daysLabel(3))
        assertEquals("10 أيام", RafiqWidgetMath.daysLabel(10))
        assertEquals("11 يومًا", RafiqWidgetMath.daysLabel(11))
        assertEquals("100 يومًا", RafiqWidgetMath.daysLabel(100))
    }

    @Test
    fun statTextNeverFakesZero() {
        assertEquals("0", RafiqWidgetMath.statText(0))
        assertEquals("12", RafiqWidgetMath.statText(12))
        assertEquals("—", RafiqWidgetMath.statText(null))
    }

    @Test
    fun questionsStatWithAndWithoutTarget() {
        assertEquals("30/50", RafiqWidgetMath.questionsStatText(30, 50))
        assertEquals("30", RafiqWidgetMath.questionsStatText(30, null))
    }

    @Test
    fun goalPercentIsRealAndCapped() {
        assertEquals(60, RafiqWidgetMath.goalPercent(30, 50))
        assertEquals(0, RafiqWidgetMath.goalPercent(0, 50))
        assertEquals(100, RafiqWidgetMath.goalPercent(80, 50))
        assertEquals(0, RafiqWidgetMath.goalPercent(30, null))
    }

    @Test
    fun rafiqButtonsOpenTheirOwnScreens() {
        // «سؤال سريع» → شاشة التحدي اليومي، «تركيز 25 دقيقة» →
        // شاشة مؤقت التركيز — عبر مسارَي WidgetRouter القائمين.
        assertEquals(
            WidgetDestination.Drawer(WidgetRouter.DRAWER_CHALLENGE),
            WidgetRouter.destinationFor(WidgetRouter.ROUTE_CHALLENGE)
        )
        assertEquals(
            WidgetDestination.Drawer(WidgetRouter.DRAWER_FOCUS),
            WidgetRouter.destinationFor(WidgetQuickAction.FOCUS.route)
        )
    }
}
