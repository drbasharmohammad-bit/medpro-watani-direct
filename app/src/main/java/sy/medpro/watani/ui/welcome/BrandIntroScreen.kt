package sy.medpro.watani.ui.welcome
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.rememberLottieComposition
import kotlinx.coroutines.delay
import sy.medpro.watani.data.BrandIntroTiming
import sy.medpro.watani.data.SeasonalAppearance
import sy.medpro.watani.data.SeasonalPackStore
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDark
import sy.medpro.watani.ui.theme.MaroonInk
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SeasonalCream
import sy.medpro.watani.ui.theme.SeasonalStatusBarOverride
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.ThmanyahFontFamily

// Wave5-C4: named constants (values byte-identical).
private const val ICON_RASTER_SIZE_PX = 240
private const val GRADIENT_STOP_MID = 0.48f
private const val ENTRANCE_INITIAL_SCALE = 0.22f
private const val ENTRANCE_DELAY_1_MS = 140
private const val ENTRANCE_DELAY_2_MS = 220
private const val ROTATE_DIAMOND_DEGREES = 45f



/**
 * Brand intro — every cold start (build 1.2.21, doctor's order:
 * the welcome video is deleted for good and replaced by an intro
 * drawn entirely in code, no video file, no sound).
 *
 * Same slot and contract as the old video splash: MainActivity
 * shows it in the `showSplash` branch — after the mandatory-update
 * gate and before [sy.medpro.watani.ui.auth.SignInGate] — and it
 * advances exclusively through [onDone], exactly once.
 *
 * Presentation is the luxury sign-in gate's own family, value for
 * value (see SignInGate): the deep-maroon vertical gradient
 * (MaroonInk → MaroonDark → MaroonPrimary), the muted-copper radial
 * halo behind the official app icon (rasterized from the installed
 * application icon, exactly as the gate does), the «وطني» wordmark,
 * the «MED PRO» copper tracking line, the official slogan and the
 * hairline divider with its centre diamond.
 *
 * Timing: staggered entrance (tween 550ms, delays 0/140/220ms,
 * alpha + vertical rise only — cheap on weak devices), then a
 * short hold; [onDone] fires 1.8s after first composition, inside
 * the 1.6–2.2s budget. A tap anywhere skips at once. The finish
 * guard mirrors the old splash: [onDone] runs at most once, so
 * the student can never be stuck here. No startup work is added:
 * no sleeps, no network, no disk waits.
 *
 * Seasonal extension (1.2.69): when a seasonal entry is in
 * force, the stay follows [BrandIntroTiming]'s chain — the
 * entry's own configured `durationMs` first (the duration is
 * flexible, set per entry from the gateway), else its
 * animation's measured duration plus a small tail, else the
 * 1.8s above, exactly. The fixed 1.8s used to cut the
 * Liberation Day animation mid-play.
 *
 * Seasonal immersion (1.2.69, real-device finding): while an
 * entry is in force the entry is immersive in the pack cream —
 * the backdrop behind the animation is the cream itself, the
 * animation fills the display edge to edge (crop, never
 * letterboxed fit), and the phone's status/navigation bars
 * take the cream with dark icons, restored the moment the
 * intro leaves. No entry in force: the maroon intro above,
 * pixel for pixel as before.
 */
@Composable
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S3/T5: entry logo decode, same pattern as S1.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
fun BrandIntroScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var doneCalled by remember { mutableStateOf(false) }
    fun finish() {
        if (!doneCalled) {
            doneCalled = true
            onDone()
        }
    }

    val (seasonal, stayMs) = rememberSeasonalIntro(context)

    SeasonalStatusBarEffects(seasonal)

    // Entrance choreography (same helper shape as SignInGate): one
    // trigger, staggered fades/rises; the same effect owns the
    // timed finish so the total stay stays in the 1.6–2.2s budget
    // (or the seasonal extension above, when an entry is in force).
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        shown = true
        delay(stayMs)
        finish()
    }
    fun entrance(delayMs: Int, riseFraction: Float) = fadeIn(
        animationSpec = tween(durationMillis = 550, delayMillis = delayMs)
    ) + slideInVertically(
        animationSpec = tween(durationMillis = 550, delayMillis = delayMs)
    ) { (it * riseFraction).toInt() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(brandIntroBackdrop(seasonal))
            .clickable { finish() },
        contentAlignment = Alignment.Center
    ) {
        // 1.2.71 item C (the doctor's device finding): while a
        // seasonal entry is in force, the entry owns the screen
        // from the FIRST frame — the default brand column is not
        // composed underneath the animation at all. The Lottie
        // composition lands a few frames after the first frame;
        // whatever sits underneath IS the flash the student saw
        // (the maroon icon tile and the light wordmark on cream —
        // «the red interface» flipping into the entry). With no
        // entry in force the default column renders exactly as
        // before, pixel for pixel.
        if (seasonal !is SeasonalAppearance.Active) {
            BrandIntroDefaultColumn(context, shown) { d, f -> entrance(d, f) }
        }
        BrandIntroSeasonalLayer(seasonal)
    }
}

@Composable
private fun rememberSeasonalIntro(context: android.content.Context): Pair<SeasonalAppearance, Long> {
    // Seasonal appearance (1.2.68): the look in force right now,
    // resolved from the stored pack + on-disk cache only (no
    // network, no waiting — see the render block below). It is
    // resolved up here because it also drives the stay: with an
    // entry in force the intro stays by BrandIntroTiming's
    // chain (the entry's configured durationMs, else its
    // animation's measured duration + a small tail — 1.2.69);
    // with none, the stay is the default 1.8s exactly.
    val seasonal = remember(context) {
        SeasonalPackStore.appearance(context).also {
            // 1.2.70 S-BAR: claim the bars SYNCHRONOUSLY, during
            // composition — remember{} runs before this frame's
            // SideEffects are applied, so WataniTheme's effect
            // already sees the claim on the very first frame and
            // never writes its maroon over the entry's cream.
            SeasonalStatusBarOverride.setClaimed(it is SeasonalAppearance.Active)
        }
    }
    // 1.2.70 S2: the measured duration comes from the appearance
    // itself — computed and stored beside the animation file at
    // CACHE time by SeasonalAssetCache. The pre-S2 code read and
    // parsed the whole Lottie file HERE, on the main thread, in a
    // remember during composition, at every seasonal cold start.
    // The stay chain itself (BrandIntroTiming.stayMs: configured
    // durationMs -> measured + 300ms tail -> 1800 default) is
    // byte-for-byte the 1.2.69 behaviour.
    val stayMs = remember(seasonal) {
        BrandIntroTiming.stayMs(
            seasonal,
            (seasonal as? SeasonalAppearance.Active)?.animationDurationMs
        )
    }
    return seasonal to stayMs
}

@Composable
private fun SeasonalStatusBarEffects(seasonal: SeasonalAppearance) {
    // Seasonal immersion (1.2.69, the doctor's real-device
    // finding during the live trial): the phone's STATUS BAR is
    // coloured maroon by the app, so over the cream seasonal
    // entry a maroon strip stayed on top. While — and only
    // while — a seasonal entry is in force, the status bar (and
    // the navigation bar) take the pack cream with dark icons;
    // the exact previous bar state is restored when the intro
    // leaves composition, so the rest of the app is untouched.
    // With no entry in force this effect changes nothing.
    // 1.2.70 S-BAR: this one-shot write alone was NOT enough on
    // the doctor's real device — WataniTheme's SideEffect
    // re-applied the maroon after every recomposition. The
    // claim above (SeasonalStatusBarOverride) is what makes
    // the cream stick: while it is held, the theme writes
    // nothing at all.
    val view = LocalView.current
    // 1.2.70 S-BAR: keep the claim for the intro's whole
    // composition and RELEASE it when the intro leaves — the
    // bar DisposableEffect below then restores the exact
    // previous bar state, and WataniTheme (claim gone) reclaims
    // ownership with its maroon on the next recomposition.
    DisposableEffect(seasonal) {
        SeasonalStatusBarOverride.setClaimed(seasonal is SeasonalAppearance.Active)
        onDispose { SeasonalStatusBarOverride.setClaimed(false) }
    }
    DisposableEffect(seasonal, view) {
        val window = (view.context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (seasonal is SeasonalAppearance.Active && window != null && controller != null) {
            val prevStatusBarColor = window.statusBarColor
            val prevNavBarColor = window.navigationBarColor
            val prevLightStatus = controller.isAppearanceLightStatusBars
            val prevLightNav = controller.isAppearanceLightNavigationBars
            val creamArgb = SeasonalCream.toArgb()
            window.statusBarColor = creamArgb
            window.navigationBarColor = creamArgb
            controller.isAppearanceLightStatusBars = true
            controller.isAppearanceLightNavigationBars = true
            onDispose {
                window.statusBarColor = prevStatusBarColor
                window.navigationBarColor = prevNavBarColor
                controller.isAppearanceLightStatusBars = prevLightStatus
                controller.isAppearanceLightNavigationBars = prevLightNav
            }
        } else {
            onDispose { }
        }
    }
}

private fun brandIntroBackdrop(seasonal: SeasonalAppearance): Modifier =
    // Seasonal immersion: while an entry is in force
    // the backdrop IS the pack cream, so any pixel the
    // animation does not cover (a taller/narrower
    // screen than the animation's canvas) is cream —
    // never the default intro's maroon.
    if (seasonal is SeasonalAppearance.Active) {
        Modifier.background(SeasonalCream)
    } else {
        Modifier.background(
            Brush.verticalGradient(
                0.0f to MaroonInk,
                GRADIENT_STOP_MID to MaroonDark,
                1.0f to MaroonPrimary
            )
        )
    }

@Composable
private fun BrandIntroDefaultColumn(
    context: android.content.Context,
    shown: Boolean,
    entrance: (Int, Float) -> androidx.compose.animation.EnterTransition
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BrandIntroLogoBlock(context, shown, entrance)
        // ---------- Wordmark ----------
        AnimatedVisibility(visible = shown, enter = entrance(ENTRANCE_DELAY_1_MS, ENTRANCE_INITIAL_SCALE)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(sy.medpro.watani.data.tr("Med Pro"),
                    fontFamily = ThmanyahFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 40.sp, lineHeight = 60.sp,
                    color = TextOnDark
                )
            }
        }
        // ---------- Diamond divider ----------
        AnimatedVisibility(visible = shown, enter = entrance(ENTRANCE_DELAY_2_MS, ENTRANCE_INITIAL_SCALE)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(18.dp))
                // Hairline divider with a centre diamond.
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .width(74.dp)
                            .height(1.5.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        GoldAccent,
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .rotate(ROTATE_DIAMOND_DEGREES)
                            .background(GoldAccent)
                    )
                }
            }
        }
    }
}

@Composable
private fun BrandIntroLogoBlock(
    context: android.content.Context,
    shown: Boolean,
    entrance: (Int, Float) -> androidx.compose.animation.EnterTransition
) {
    // ---------- Logo with its copper halo ----------
    AnimatedVisibility(visible = shown, enter = entrance(0, ENTRANCE_INITIAL_SCALE)) {
        // The official app logo (the launcher icon itself —
        // the fixed white M + gold plus on maroon).
        // Rasterized from the installed application icon so
        // adaptive-icon resources render correctly;
        // painterResource on a mipmap can resolve to the
        // anydpi XML. (Same technique as SignInGate.)
        val appIconBitmap = rememberBrandIntroAppIcon(context)
        Box(contentAlignment = Alignment.Center) {
            // Muted-copper halo behind the logo (brand
            // accent only — never a yellow UI surface).
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                GoldAccent.copy(alpha = 0.20f),
                                Color.Transparent
                            )
                        ),
                        CircleShape
                    )
            )
            if (appIconBitmap != null) {
                Image(
                    bitmap = appIconBitmap,
                    contentDescription = sy.medpro.watani.data.tr("شعار Med Pro"),
                    modifier = Modifier
                        .size(112.dp)
                        .shadow(18.dp, RoundedCornerShape(28.dp))
                        .clip(RoundedCornerShape(28.dp))
                        .border(
                            1.dp,
                            GoldAccent.copy(alpha = 0.55f),
                            RoundedCornerShape(28.dp)
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .shadow(18.dp, RoundedCornerShape(28.dp))
                        .clip(RoundedCornerShape(28.dp))
                        .background(MaroonInk)
                        .border(
                            1.dp,
                            GoldAccent.copy(alpha = 0.55f),
                            RoundedCornerShape(28.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(sy.medpro.watani.data.tr("M"),
                        color = Color.White,
                        fontSize = 52.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
// see CLUSTER2 disposition plan. S3/T5: entry logo decode, same
// pattern as S1. (Re-established from BrandIntroScreen, wave-5
// batch 5.8 repair.)
@Suppress("SwallowedException", "TooGenericExceptionCaught")
private fun rememberBrandIntroAppIcon(
    context: android.content.Context
): androidx.compose.ui.graphics.ImageBitmap? = remember(context) {
    try {
        val drawable = context.packageManager.getApplicationIcon(context.packageName)
        val bmp = android.graphics.Bitmap.createBitmap(
            ICON_RASTER_SIZE_PX, ICON_RASTER_SIZE_PX, android.graphics.Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(bmp)
        drawable.setBounds(0, 0, ICON_RASTER_SIZE_PX, ICON_RASTER_SIZE_PX)
        drawable.draw(canvas)
        bmp.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}

@Composable
private fun BrandIntroSeasonalLayer(seasonal: SeasonalAppearance) {
    // Seasonal appearance (1.2.68): when the gateway's pack is
    // inside its window AND its Lottie file is already cached
    // on disk, the animation plays over the default intro —
    // a pure visual layer: tap-to-skip and the single-finish
    // contract above are untouched, a missing or unparseable
    // file draws nothing, and entry never waits for any
    // download (assets are prefetched in the background by
    // SeasonalPackStore.refreshAssets). The one timing
    // change (1.2.69): the stay follows the entry's
    // configured durationMs / measured animation duration
    // (BrandIntroTiming, resolved above).
    if (seasonal is SeasonalAppearance.Active) {
        val composition by rememberLottieComposition(
            LottieCompositionSpec.File(seasonal.animationFile.absolutePath)
        )
        LottieAnimation(
            composition = composition,
            iterations = 1,
            // Fill/crop edge to edge (1.2.69): the animation
            // covers the whole display at ANY aspect ratio —
            // fit-inside letterboxed it on taller phones and
            // let the maroon backdrop show as bands.
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}
