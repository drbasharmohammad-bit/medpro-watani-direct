package sy.medpro.watani.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Fixed study/reading surface (research spec 1 Dec 2026): in
 *  Girl mode the quiz, cases and reader surfaces sit on the flat
 *  paper pink #FBEBEF — no gradient, no sprigs, no petals behind
 *  long text. Other modes keep the scheme background exactly. */
@Composable
fun studySurface(): Color =
    if (wataniGirlTheme()) GirlPaper else MaterialTheme.colorScheme.background

/** True when the system asks for reduced motion (animator
 *  duration scale 0 — Android's "remove animations" setting).
 *  Girl's falling petals honour it with a full stop. */
fun systemReduceMotion(context: android.content.Context): Boolean =
    android.provider.Settings.Global.getFloat(
        context.contentResolver,
        android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) == 0f
