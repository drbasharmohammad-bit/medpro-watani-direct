package sy.medpro.watani.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.theme.RoseDivider

/** Girl-mode variant pickers (1.2.66): the feminine/rose variant
 *  applies ONLY in Girl mode; both other modes take the neutral
 *  value. Tiny helpers, so the mode branches stay out of the big
 *  home composables' own branch counts. */
fun girlText(girl: Boolean, feminine: String, neutral: String): String =
    if (girl) feminine else neutral

fun girlColor(girl: Boolean, rose: Color, other: Color): Color =
    if (girl) rose else other

/** Girl mode: the models' rose divider as its own LazyColumn item
 *  (under the countdown, home only). */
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
