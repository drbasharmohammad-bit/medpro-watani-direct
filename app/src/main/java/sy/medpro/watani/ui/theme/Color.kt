// D1 (Wave-5 cluster 4, coordinator ruling): this file IS the palette —
// every literal sits inside `val <Name> = Color(0x…)`, where the property
// name already names the value; the literal is the design token's own
// definition (the SeasonalCream pattern below, applied file-wide).
@file:Suppress("MagicNumber")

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
// Dark-mode counterpart of FeaturedContainer: a warm bronze-charcoal
// (1.2.67 night palette) so featured cards keep a warm identity with
// readable ivory text in dark mode — without flooding the screen in
// saturated maroon.
val DarkFeaturedContainer = Color(0xFF2C2620)

// Light Theme Surfaces & Backgrounds (Premium ivory family; the
// historical "Rose" names are kept because app code references them)
val RoseBackground = Color(0xFFFAF6F0)

// Seasonal pack cream #F7F6F2 — the Liberation Day identity's own
// cream (official identity package, 1.2.68): while a seasonal
// entry is in force, the entry screen immerses in THIS colour —
// the backdrop behind the animation and the system bars take it,
// so no maroon of the default intro shows at any aspect ratio
// (1.2.69 device finding: the phone's maroon-coloured status bar
// stayed maroon over the cream entry).
@Suppress("MagicNumber") // the literal IS the design token this colour names
val SeasonalCream = Color(0xFFF7F6F2)
val RoseSurface = Color(0xFFFFFFFF)
val RoseSurfaceVariant = Color(0xFFF3E9E4)
// Wave5-C4 (ب2) reader tokens, added for PdfViewerScreen alias cures;
// their literals join D1's definition-site scope in this file.
val ReaderWarmPaper = Color(0xFFF3E5C8)
val ReaderHighlightYellow = Color(0xFFFFEB3B)
val ReaderSearchOrange = Color(0xFFFF9800)
val IvoryGradientStart = Color(0xFFFFFDF6)
val IvoryGradientEnd = Color(0xFFF8EFDA)
val MarkdownCodeInk = Color(0xFF5C4A33)
val MarkdownChipPaper = Color(0xFFFFF8EC)
val MarkdownQuotePaper = Color(0xFFFBF7F0)
val GoogleButtonBorder = Color(0xFFDADCE0)
val RoseOutline = Color(0xFFEFE6DA)
// Wave5-C4 second half (ب2) tokens, added for the First Aid / ECG /
// misc alias cures; their literals join D1's definition-site scope
// in this file, exactly like the reader tokens above.
val EcgPaper = Color(0xFFFFFBFB)
val MutedOnDarkSurface = Color(0xFFD8C7B8)
val BlockedMessageInk = Color(0xFF333333)
val FaCorrectBorder = Color(0xFFBFE0CF)
val FaWrongBorder = Color(0xFFEFC9BF)
val FaHeroGoldText = Color(0xFF97824F)
val FaCaptionOnHero = Color(0xFFE4CFAF)
val FaHeroCream = Color(0xFFFFF7EA)
val UnitDividerWarm = Color(0xFFEFE3D3)
val WidgetGoldAccent = Color(0xFFD4AF37)
val IvoryGradientWarm = Color(0xFFFBF4E2)
val FaQuizBorder = Color(0xFFEDDFC0)

// Dark Theme Surfaces & Backgrounds — NEUTRAL CHARCOAL family
// (1.2.67 night-mode rebuild, the doctor's direct order «ابحث و زبط
// الوضع الليلي بشكل جيد» after his device screenshot showed Home
// drowned in saturated maroon with the countdown digits at 1.07:1).
// Research basis (Material Design dark-theme guidance, m2.material.io):
// large surfaces are dark GREY, never black and never brand-tinted —
// the recommended base is #121212; depth is expressed by LIGHTNESS
// steps (white-overlay elevation), not by hue; brand colour is a
// LIMITED accent, desaturated/lifted until it passes WCAG AA on the
// dark surfaces. The historical "DarkMaroon" names are kept because
// ~15 files reference them; the VALUES are now charcoal: background
// #121212 (Material's baseline), cards one lightness step up, raised
// surfaces a second step, hairlines a warm neutral grey. Maroon
// survives ONLY as accent (buttons, headers, DarkPrimaryLift) per
// the doctor's standing rule — never as a surface flood. Every text
// ink of the scheme measures >= 7:1 on every surface below
// (DarkContrastTest pins the matrix).
val DarkMaroonBackground = Color(0xFF121212)
val DarkMaroonSurface = Color(0xFF1F1F1F)
val DarkMaroonSurfaceVariant = Color(0xFF2A2A2A)
val DarkMaroonOutline = Color(0xFF55504B)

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

// ── Dark-mode lifted primary (1.2.67 night palette) ─────────────────
// Material dark guidance: the brand primary is DESATURATED and
// LIFTED until it passes WCAG on dark surfaces at every elevation.
// Raw MaroonLight (#7A2233) as the dark scheme's primary measured
// ~1.9:1 on the dark background — progress indicators, switches and
// selection controls drawn in it were nearly invisible. DarkPrimaryLift
// keeps the burgundy identity at a value that measures >= 3.1:1 as a
// foreground on EVERY dark surface (WCAG UI-component floor) and
// 4.58:1 under white button text (AA). Used ONLY by the dark
// ColorScheme and dark progress/selection accents; filled brand
// buttons keep their explicit maroon containers in every mode.
val DarkPrimaryLift = Color(0xFFB25A6E)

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

/** Gold-family TEXT ink on theme surfaces (1.2.68 app-wide theme
 *  audit): raw GoldAccentDark (#8A6D2F) as text measures ~2.9:1 on
 *  the dark charcoal surfaces — the «اضغط…» hints and gold labels
 *  across the cases/explanation/trainers screens were washed out
 *  at night. Dark mode lifts to GoldAccent itself (~7:1 on the
 *  charcoal family, the same move faGoldText made in 1.2.43);
 *  Girl mode takes the research spec's deep gold for
 *  meaning-bearing text; light mode keeps the design value
 *  byte-identical. Never on gold/maroon containers. */
/**
 * The deep near-black plum ink (card titles on themed surfaces). In dark
 * mode it lifts to the warm off-white primary text; light and Girl keep
 * [MaroonInk] exactly, so light rendering is unchanged.
 */
@Composable
fun deepInk(): Color = when {
    wataniDarkTheme() -> TextOnDark
    else -> MaroonInk
}

@Composable
fun goldInk(): Color = when {
    wataniGirlTheme() -> GirlDeepGold
    wataniDarkTheme() -> GoldAccent
    else -> GoldAccentDark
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
// 1.2.67 Girl bars package (the doctor's device verdict on 1.2.66:
// the two bars carried none of the mode's identity): BOTH bars now
// wear one translucent pink glass — the gradient's own top pink at
// 90% alpha — so the header melts into the page gradient instead of
// sitting on it as a separate slab, and the floating bottom bar
// floats as pink glass over the content with a soft pink shadow.
val GirlBarGlass = Color(0xE6FBDCE6)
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
