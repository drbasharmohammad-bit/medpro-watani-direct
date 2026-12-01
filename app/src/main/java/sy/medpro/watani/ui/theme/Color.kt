package sy.medpro.watani.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Featured/call-to-action card background: gold-tint ivory in light
 *  mode (Premium identity, libGoldTint()), dark maroon in dark mode,
 *  so onSurface text stays readable in both. Girl mode (1.2.66): the
 *  approved models' soft pink tint. */
@Composable
fun featuredCardBackground(): Color = when {
    wataniGirlTheme() -> GirlSurfaceVariant
    wataniDarkTheme() -> DarkFeaturedContainer
    else -> FeaturedContainer
}

// Brand Primary Maroon Family
// Launcher/logo ink: the official app icon's own background (#2D1015 in
// ic_launcher_background) — the dark family the video splash and the
// luxury sign-in gate are built on, so cold start reads as one surface.
val MaroonInk = Color(0xFF2D1015)
val MaroonPrimary = Color(0xFF5E1224)
val MaroonDark = Color(0xFF42091A)
val MaroonDeep = Color(0xFF340713)
val MaroonLight = Color(0xFF7A2233)
val MaroonContainer = Color(0xFFF7EFDC)
val OnMaroonContainer = Color(0xFF42091A)

// Premium gold accent (LibColors.Gold / GoldText). The historical
// "Gold" names are kept because ~20 files reference them.
val GoldAccent = Color(0xFFC2A059)
val GoldAccentDark = Color(0xFF8A6D2F)
// Featured container family: gold-tint ivory of the Premium identity
// (libGoldTint()) in light mode.
val FeaturedContainer = Color(0xFFF7EFDC)
val OnFeaturedContainer = Color(0xFF42091A)
// Dark-mode counterpart of FeaturedContainer: a dark maroon so featured
// cards keep the maroon identity with readable light text in dark mode.
val DarkFeaturedContainer = Color(0xFF402228)

// Light Theme Surfaces & Backgrounds (Premium ivory family; the
// historical "Rose" names are kept because app code references them)
val RoseBackground = Color(0xFFFAF6F0)
val RoseSurface = Color(0xFFFFFFFF)
val RoseSurfaceVariant = Color(0xFFF3E9E4)
val RoseOutline = Color(0xFFEFE6DA)

// Dark Theme Surfaces & Backgrounds (Dark Maroon Surfaces)
val DarkMaroonBackground = Color(0xFF1A0A10)
val DarkMaroonSurface = Color(0xFF26101A)
val DarkMaroonSurfaceVariant = Color(0xFF381824)
val DarkMaroonOutline = Color(0xFF6E4C55)

// Typography & Semantic Colors
val TextPrimary = Color(0xFF2B2320)
val TextSecondary = Color(0xFF8A7A6E)
val TextOnDark = Color(0xFFF5EDE3)
val SuccessGreen = Color(0xFF2E7D32)
val ErrorRed = Color(0xFFC62828)
val WarningAmber = Color(0xFFEF6C00)

// ── Dark-mode ink family (1.2.62 night-mode repair) ──────────────────
// MaroonPrimary (#5E1224) used as TEXT on the dark maroon surfaces
// measures 1.07–1.45:1 contrast — headings, labels and icons across the
// trainer/drawer/quiz screens were effectively invisible in dark mode
// (student complaint, Nov 2026). SuccessGreen/ErrorRed as text measured
// 3.5/3.2:1 on DarkMaroonSurface — below WCAG AA for normal text.
// The dark inks below keep the same identities lifted to values that
// measure ≥7:1 on every dark surface of the scheme (verified by
// DarkContrastTest). Use the *Ink() helpers for any text/icon drawn on
// a theme surface; raw MaroonPrimary/SuccessGreen/ErrorRed stay correct
// as CONTAINER colors and on light/gold surfaces, whose on-colors are
// pinned separately.
val BrandInkDark = Color(0xFFF0C6D0)
val SuccessInkDark = Color(0xFF8FD0AB)
val ErrorInkDark = Color(0xFFF2A794)
val WarningInkDark = Color(0xFFFFB86B)

/** Brand ink for text/icons on theme surfaces: maroon in light mode,
 *  pale rose in dark mode. Never on gold/maroon containers. */
@Composable
fun brandInk(): Color = if (wataniDarkTheme()) BrandInkDark else MaroonPrimary

/** Success/verdict ink on theme surfaces (AA in both modes). */
@Composable
fun successInk(): Color = if (wataniDarkTheme()) SuccessInkDark else SuccessGreen

/** Error/verdict ink on theme surfaces (AA in both modes). */
@Composable
fun errorInk(): Color = if (wataniDarkTheme()) ErrorInkDark else ErrorRed

/** Warning ink on theme surfaces (AA in both modes). */
@Composable
fun warningInk(): Color = if (wataniDarkTheme()) WarningInkDark else WarningAmber

/** Hairline/border color on theme surfaces. */
@Composable
fun lineColor(): Color = when {
    wataniGirlTheme() -> GirlOutline
    wataniDarkTheme() -> DarkMaroonOutline
    else -> RoseOutline
}

// ── Girl mode tokens (build 1.2.66, doctor's «Girl» mode) ───────────
// Transcribed EXACTLY from the approved pink3r models
// (~/workspace/pink-mode-models-2026-12-01/, build_pink3r.py + the
// model-3 stylesheet): a light pink gradient over ivory, translucent
// white cards, maroon ink, deep-rose primary, gold accents and the
// drawn rose sprig. Girl is an APPEARANCE layer only — it never
// changes behaviour, data or the light/dark schemes.
val GirlRose = Color(0xFFA12B4E)
val GirlRoseDeep = Color(0xFFB03A5F)
val GirlInk = Color(0xFF4A0E1E)
val GirlMuted = Color(0xFF9A6070)
val GirlSoftText = Color(0xFF7A4453)
val GirlBackground = Color(0xFFFBF1F2)
val GirlSurfaceVariant = Color(0xFFFBE9EC)
val GirlOutline = Color(0xFFF0D7DE)
val GirlLine = Color(0xFFDFA9BC)
val GirlPetalLight = Color(0xFFF7C9D6)
val GirlPetalMid = Color(0xFFF2A7BB)
val GirlPetalDeep = Color(0xFFE58AA5)
val GirlIconRose = Color(0xFFC4507A)
val GirlTabInactive = Color(0xFFA97F8C)
val GirlGradientTop = Color(0xFFFBDCE6)
val GirlGradientMid = Color(0xFFFBE9EC)
val GirlGradientLow = Color(0xFFFAF3EE)
val GirlOnRose = Color(0xFFFFF3F5)
val GirlCardWhite = Color(0xFFFDF1F4)
val GirlBarSurface = Color(0xF2FFFFFF)
// Research spec (1 Dec 2026, girl-mode-research): the single
// interactive accent, the fixed paper-pink reading surface, the
// deep gold for meaning-bearing icons (decorative gold #C2A059
// fails even the 3:1 icon floor), the spec card colour, and the
// ivory of the primary button (maroon + ivory, 12.28:1).
val GirlAccent = Color(0xFFA4133C)
val GirlPaper = Color(0xFFFBEBEF)
val GirlDeepGold = Color(0xFF8C6D1F)
val GirlCardSurface = Color(0xFFFDF3F5)
val GirlIvory = Color(0xFFFAF6F0)
