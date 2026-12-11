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

// D1 (Wave-5 cluster 4, coordinator ruling): the scheme's remaining
// literal (error) is a definition-site value of this scheme; the
// property name/scheme role already names it — same justification
// pattern as Color.kt's SeasonalCream.
@Suppress("MagicNumber")
private val DarkColorScheme = darkColorScheme(
    // 1.2.67: primary/tertiary are the LIFTED burgundy (DarkPrimaryLift)
    // — Material dark guidance desaturates + lightens the brand colour
    // until it passes WCAG on dark surfaces; surfaces are the neutral
    // charcoal family (see Color.kt). Burgundy stays an accent only.
    primary = DarkPrimaryLift,
    onPrimary = Color.White,
    primaryContainer = MaroonDark,
    onPrimaryContainer = MaroonContainer,
    secondary = GoldAccent,
    onSecondary = OnFeaturedContainer,
    secondaryContainer = DarkMaroonSurfaceVariant,
    onSecondaryContainer = TextOnDark,
    tertiary = DarkPrimaryLift,
    onTertiary = Color.White,
    background = DarkMaroonBackground,
    onBackground = TextOnDark,
    surface = DarkMaroonSurface,
    onSurface = TextOnDark,
    surfaceVariant = DarkMaroonSurfaceVariant,
    onSurfaceVariant = MutedOnDarkSurface,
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

/** «الحبر الإلكتروني»: مخطط ورقي دافئ يحل محل مخطط الثيم ما دام
 *  الوضع مفعّلًا (انظر EinkMode.kt) — يصل للنوافذ المنفصلة
 *  كالحوار التي لا يبلغها فلتر الجذر، والفلتر يهدّئ فوقه كل شيء. */
private val EinkColorScheme = lightColorScheme(
    primary = EinkPrimary,
    onPrimary = EinkPaperSurface,
    primaryContainer = EinkPrimaryContainer,
    onPrimaryContainer = EinkOnPrimaryContainer,
    secondary = EinkSecondary,
    onSecondary = EinkPaperSurface,
    secondaryContainer = EinkPaperSurfaceVariant,
    onSecondaryContainer = EinkInk,
    tertiary = EinkTertiary,
    onTertiary = EinkPaperSurface,
    tertiaryContainer = EinkPaperSurfaceVariant,
    onTertiaryContainer = EinkInk,
    background = EinkPaperBackground,
    onBackground = EinkInk,
    surface = EinkPaperSurface,
    onSurface = EinkInk,
    surfaceVariant = EinkPaperSurfaceVariant,
    onSurfaceVariant = EinkInkSoft,
    outline = EinkOutline,
    error = EinkError,
    onError = EinkPaperSurface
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

/**
 * Girl-mode screen-transition timing (1.2.67 bars/touches package):
 * a touch softer than the shared spec (fade 200/180, slide 1/8) —
 * longer fades and a shallower slide, applied ONLY inside Girl
 * mode; the other two modes keep their existing specs untouched.
 */
object GirlMotion {
    const val FADE_IN_MS = 280
    const val FADE_OUT_MS = 220
    const val SLIDE_DIVISOR = 16
}

/** True in the «Girl» appearance mode (1.2.66) — and never while
 *  «الحبر الإلكتروني» covers it (the saved mode itself is untouched). */
@Composable
fun wataniGirlTheme(): Boolean =
    !LocalWataniEink.current && LocalWataniThemeMode.current == ThemeMode.GIRL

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
    eink: Boolean = false,
    content: @Composable () -> Unit
) {
    val appearance = resolveEinkAppearance(eink, mode)
    val colorScheme = if (eink) {
        EinkColorScheme
    } else {
        when (mode) {
            ThemeMode.LIGHT -> LightColorScheme
            ThemeMode.DARK -> DarkColorScheme
            ThemeMode.GIRL -> GirlColorScheme
        }
    }
    val darkTheme = appearance.effectiveDark
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            // 1.2.70 S-BAR: while a seasonal entry claims the
            // bars (SeasonalStatusBarOverride, set by the entry
            // path) this effect writes NOTHING — the entry's
            // cream survives every recomposition. Unclaimed,
            // the maroon below is applied exactly as before.
            if (window != null && StatusBarOwnership.themeAppliesMaroonNow()) {
                @Suppress("DEPRECATION")
                window.statusBarColor = if (eink) {
                    EinkPaperBackground.toArgb()
                } else {
                    MaroonPrimary.toArgb()
                }
                WindowCompat.getInsetsController(window, view)
                    .isAppearanceLightStatusBars = eink
            }
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalWataniDarkTheme provides darkTheme,
        LocalWataniThemeMode provides mode,
        LocalWataniEink provides eink
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = WataniShapes
        ) {
            // 1.2.67 Girl touches package: inside Girl mode ONLY,
            // every card/button ripple is the mode's petal pink
            // (the LocalIndication override lives inside the theme,
            // so it reaches every clickable in the tree and touches
            // nothing else — no behaviour, no data, and the other
            // two modes keep the stock Material ripple).
            if (eink) {
                // حبر إلكتروني: لمسة رمادية دافئة هادئة بدل أي لون صارخ.
                CompositionLocalProvider(
                    androidx.compose.foundation.LocalIndication provides EinkRippleIndication
                ) {
                    content()
                }
            } else if (mode == ThemeMode.GIRL) {
                CompositionLocalProvider(
                    androidx.compose.foundation.LocalIndication provides GirlRippleIndication
                ) {
                    content()
                }
            } else {
                content()
            }
        }
    }
}

/** The «الحبر الإلكتروني» touch ripple: soft warm grey (see [WataniTheme]). */
private val EinkRippleIndication = androidx.compose.material3.ripple(
    color = EinkInkSoft
)

/** The Girl mode touch ripple: petal-deep pink (see [WataniTheme]). */
private val GirlRippleIndication = androidx.compose.material3.ripple(
    color = GirlPetalDeep
)
