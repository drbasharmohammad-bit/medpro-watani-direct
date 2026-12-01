package sy.medpro.watani.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.GirlCardSurface
import sy.medpro.watani.ui.theme.RoseDivider

/** Girl-mode variant pickers (1.2.66): the feminine/rose variant
 *  applies ONLY in Girl mode; both other modes take the neutral
 *  value. Tiny helpers, so the mode branches stay out of the big
 *  home composables' own branch counts. */
fun girlText(girl: Boolean, feminine: String, neutral: String): String =
    if (girl) feminine else neutral

fun girlColor(girl: Boolean, rose: Color, other: Color): Color =
    if (girl) rose else other

/** The readiness card's background step: Girl gets the models'
 *  translucent white; other modes keep the maroon brush. */
fun Modifier.readinessBackground(girl: Boolean): Modifier =
    if (girl) {
        background(GirlCardSurface)
    } else {
        background(brush = LibColors.MaroonBrush)
    }

/** The readiness play circle: Girl gets the primary-button
 *  treatment (maroon disc, ivory glyph — research spec); other
 *  modes keep the gold brush disc. */
fun Modifier.playCircleBackground(girl: Boolean): Modifier =
    if (girl) {
        background(LibColors.Maroon)
    } else {
        background(brush = LibColors.GoldBrush)
    }

/** The readiness card's second line, per mode and progress. */
fun readinessSubText(girl: Boolean, totalAns: Int): String = when {
    girl && totalAns == 0 -> "ابدئي أول جلسة اليوم — خطوة أقرب للنجاح"
    girl -> "أجبتِ عن $totalAns سؤالًا حتى الآن — واصلي التقدّم"
    totalAns == 0 -> "ابدأ أول جلسة اليوم — خطوة أقرب للنجاح"
    else -> "أجبت عن $totalAns سؤالًا حتى الآن — واصل التقدّم"
}

/** Girl mode: the models' rose divider as its own LazyColumn item
 *  (between the countdown and the readiness card, home only). */
fun androidx.compose.foundation.lazy.LazyListScope.roseDividerItem(girl: Boolean) {
    if (girl) {
        item {
            RoseDivider(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 10.dp)
            )
        }
    }
}
