package sy.medpro.watani.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = MaroonLight,
    onPrimary = Color.White,
    primaryContainer = MaroonDark,
    onPrimaryContainer = MaroonContainer,
    secondary = GoldAccent,
    onSecondary = OnFeaturedContainer,
    secondaryContainer = DarkMaroonSurfaceVariant,
    onSecondaryContainer = TextOnDark,
    tertiary = MaroonLight,
    onTertiary = Color.White,
    background = DarkMaroonBackground,
    onBackground = TextOnDark,
    surface = DarkMaroonSurface,
    onSurface = TextOnDark,
    surfaceVariant = DarkMaroonSurfaceVariant,
    onSurfaceVariant = Color(0xFFD8C7B8),
    outline = DarkMaroonOutline,
    error = Color(0xFFEF5350),
    onError = Color.White
)

/**
 * The app's three appearance modes (1.2.66): LIGHT and DARK are the
 * original pair (structurally untouched); GIRL is the doctor's «Girl»
 * mode — an appearance-only layer transcribed from the approved
 * pink3r models (pink gradient over ivory, white cards, maroon ink,
 * deep-rose primary, gold accents, drawn roses). The mode is chosen
 * in the drawer's appearance picker and persisted as «theme_mode»
 * in watani_settings (the legacy «dark» boolean is kept in sync so
 * older builds/widgets reading it stay correct).
 */
enum class ThemeMode { LIGHT, DARK, GIRL }

/** Stored-value mapping for the «theme_mode» preference. Pure and
 *  unit-tested: an explicit stored value wins; the legacy «dark»
 *  boolean is the fallback for installs that predate the key. */
fun themeModeFromStored(stored: String?, legacyDark: Boolean): ThemeMode = when (stored) {
    "girl" -> ThemeMode.GIRL
    "dark" -> ThemeMode.DARK
    "light" -> ThemeMode.LIGHT
    else -> if (legacyDark) ThemeMode.DARK else ThemeMode.LIGHT
}

/** The «theme_mode» preference value for this mode. */
fun ThemeMode.storedValue(): String = when (this) {
    ThemeMode.LIGHT -> "light"
    ThemeMode.DARK -> "dark"
    ThemeMode.GIRL -> "girl"
}

private val GirlColorScheme = lightColorScheme(
    primary = GirlAccent,
    onPrimary = Color.White,
    primaryContainer = GirlGradientTop,
    onPrimaryContainer = MaroonPrimary,
    secondary = GoldAccent,
    onSecondary = OnFeaturedContainer,
    secondaryContainer = FeaturedContainer,
    onSecondaryContainer = OnMaroonContainer,
    tertiary = GirlRoseDeep,
    onTertiary = Color.White,
    tertiaryContainer = GirlSurfaceVariant,
    onTertiaryContainer = MaroonPrimary,
    background = GirlBackground,
    onBackground = MaroonPrimary,
    surface = Color.White,
    onSurface = MaroonPrimary,
    surfaceVariant = GirlSurfaceVariant,
    onSurfaceVariant = GirlSoftText,
    outline = GirlOutline,
    error = ErrorRed,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = MaroonPrimary,
    onPrimary = Color.White,
    primaryContainer = MaroonContainer,
    onPrimaryContainer = OnMaroonContainer,
    secondary = MaroonDark,
    onSecondary = Color.White,
    secondaryContainer = RoseSurfaceVariant,
    onSecondaryContainer = TextPrimary,
    tertiary = GoldAccent,
    onTertiary = OnFeaturedContainer,
    tertiaryContainer = FeaturedContainer,
    onTertiaryContainer = OnFeaturedContainer,
    background = RoseBackground,
    onBackground = TextPrimary,
    surface = RoseSurface,
    onSurface = TextPrimary,
    surfaceVariant = RoseSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = RoseOutline,
    error = ErrorRed,
    onError = Color.White
)

val WataniShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/**
 * The app's OWN dark-mode state (the «dark» setting toggled in-app),
 * provided by [WataniTheme] to the whole tree. Design-token helpers
 * (First Aid Fa*, Library lib*, featured cards) MUST read this —
 * never `isSystemInDarkTheme()`: the phone's system setting and the
 * in-app toggle are independent, and reading the system flag was the
 * 1.2.43 root cause of «الوضع الليلي لا يعمل على الواجهة الجديدة»
 * (Premium surfaces stayed light while MaterialTheme went dark).
 */
val LocalWataniDarkTheme = staticCompositionLocalOf { false }

/** The app's active appearance mode (see [ThemeMode]). */
val LocalWataniThemeMode = staticCompositionLocalOf { ThemeMode.LIGHT }

/** True when the app itself is in dark mode (see [LocalWataniDarkTheme]). */
@Composable
fun wataniDarkTheme(): Boolean = LocalWataniDarkTheme.current

/** The active appearance mode. */
@Composable
fun wataniThemeMode(): ThemeMode = LocalWataniThemeMode.current

/** True in the «Girl» appearance mode (1.2.66). */
@Composable
fun wataniGirlTheme(): Boolean = LocalWataniThemeMode.current == ThemeMode.GIRL

/** The Girl models' page backdrop: pink #FBDCE6 melting into the
 *  Premium ivory #FAF6F0 (stops 0 / .34 / .78 / 1, as in the models'
 *  stylesheet). Painted at the app root in Girl mode; screens whose
 *  root fill is [screenBackdrop] let it show through. */
@Suppress("MagicNumber") // the stops ARE the approved models' gradient
fun girlBackgroundBrush(): androidx.compose.ui.graphics.Brush =
    androidx.compose.ui.graphics.Brush.verticalGradient(
        colorStops = arrayOf(
            0f to GirlGradientTop,
            0.34f to GirlGradientMid,
            0.78f to GirlGradientLow,
            1f to RoseBackground
        )
    )

/** Root fill for full-screen surfaces: transparent in Girl mode (the
 *  root gradient shows), the scheme background in the other modes. */
@Composable
fun screenBackdrop(): Color =
    if (wataniGirlTheme()) Color.Transparent else MaterialTheme.colorScheme.background

@Composable
fun WataniTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    WataniTheme(
        mode = if (darkTheme) ThemeMode.DARK else ThemeMode.LIGHT,
        content = content
    )
}

@Composable
fun WataniTheme(
    mode: ThemeMode,
    content: @Composable () -> Unit
) {
    val colorScheme = when (mode) {
        ThemeMode.LIGHT -> LightColorScheme
        ThemeMode.DARK -> DarkColorScheme
        ThemeMode.GIRL -> GirlColorScheme
    }
    val darkTheme = mode == ThemeMode.DARK
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = MaroonPrimary.toArgb()
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
            }
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalWataniDarkTheme provides darkTheme,
        LocalWataniThemeMode provides mode
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = WataniShapes,
            content = content
        )
    }
}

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
