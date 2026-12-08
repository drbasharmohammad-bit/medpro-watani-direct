package sy.medpro.watani.ui.drawer

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.ui.leaderboard.DoctorsFemaleNameDark
import sy.medpro.watani.ui.leaderboard.DoctorsFemalePinkLightDark
import sy.medpro.watani.ui.leaderboard.DoctorsFemalePinkSoftDark
import sy.medpro.watani.ui.leaderboard.DoctorsMaleBlueLightDark
import sy.medpro.watani.ui.leaderboard.DoctorsMaleBlueSoftDark
import sy.medpro.watani.ui.leaderboard.DoctorsMaleNameDark
import kotlin.math.pow

/**
 * 1.2.78 — اختبارات إعادة تصميم الملف الشخصي (بلا جهاز):
 * دقة الإجابة (حارس القسمة على صفر) وتباين نص حبتي الجنس في
 * الوضع الليلي (WCAG AA ‏4.5:1) — الأرقام المقاسة في التعليقات
 * حُسبت محليًا قبل التثبيت، والاختبار يمنع أي تراجع صامت عنها.
 */
class ProfileRedesignTest {

    @Test
    fun accuracy_zeroAnswered_isZero() {
        assertEquals(0, profileAccuracyPercent(0, 0))
    }

    @Test
    fun accuracy_eightyPercent() {
        assertEquals(80, profileAccuracyPercent(498, 620))
    }

    @Test
    fun accuracy_fullMarks() {
        assertEquals(100, profileAccuracyPercent(5, 5))
    }

    @Test
    fun accuracy_zeroCorrect() {
        assertEquals(0, profileAccuracyPercent(0, 5))
    }

    @Test
    fun darkPillText_meetsAA_onBothBackgrounds() {
        // وردي: 9.76 على غير المختارة، 7.68 على المختارة.
        assertTrue(contrast(DoctorsFemaleNameDark, DoctorsFemalePinkLightDark) >= 4.5)
        assertTrue(contrast(DoctorsFemaleNameDark, DoctorsFemalePinkSoftDark) >= 4.5)
        // أزرق: 9.79 على غير المختارة، 7.17 على المختارة.
        assertTrue(contrast(DoctorsMaleNameDark, DoctorsMaleBlueLightDark) >= 4.5)
        assertTrue(contrast(DoctorsMaleNameDark, DoctorsMaleBlueSoftDark) >= 4.5)
    }

    // نفس معادلة DarkContrastTest (الإضاءة النسبية WCAG).
    private fun luminance(c: Color): Double {
        fun channel(v: Float): Double {
            val s = v.toDouble()
            return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}
