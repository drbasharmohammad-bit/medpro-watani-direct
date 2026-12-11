package sy.medpro.watani.ui.host

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import sy.medpro.watani.TAB_FADE_IN_MS
import sy.medpro.watani.TAB_FADE_OUT_MS
import sy.medpro.watani.ui.theme.EINK_FADE_MS
import sy.medpro.watani.ui.theme.GirlMotion
import sy.medpro.watani.ui.theme.wataniEinkTheme
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.viewmodel.ScreenState

/** The drawer-screen transition wrapper of MainActivity. */
@Composable
internal fun DrawerTransitionHost(
    drawerScreen: String?,
    content: @Composable (String?) -> Unit
) {
    val eink = wataniEinkTheme()
    AnimatedContent(
        targetState = drawerScreen,
        transitionSpec = {
            if (eink) {
                // حبر إلكتروني: تلاشٍ هادئ بلا انزلاق.
                fadeIn(tween(EINK_FADE_MS)) togetherWith fadeOut(tween(EINK_FADE_MS))
            } else {
            (fadeIn(animationSpec = tween(TAB_FADE_IN_MS)) + slideInVertically(
                initialOffsetY = { it / 8 },
                animationSpec = tween(TAB_FADE_IN_MS)
            )) togetherWith (fadeOut(animationSpec = tween(TAB_FADE_OUT_MS)) + slideOutVertically(
                targetOffsetY = { it / 8 },
                animationSpec = tween(TAB_FADE_OUT_MS)
            ))
            }
        },
        label = "drawerScreenTransition"
    ) { activeDrawer ->
        content(activeDrawer)
    }
}

/** The detail-screen transition wrapper (Girl mode softens
 * the spec — 1.2.67 Girl touches). */
@Composable
internal fun ScreenTransitionHost(
    girlMode: Boolean,
    screenState: ScreenState,
    content: @Composable (ScreenState) -> Unit
) {
    val eink = wataniEinkTheme()
    AnimatedContent(
                targetState = screenState,
                transitionSpec = {
                    // 1.2.67 Girl touches: inside
                    // Girl mode only, the detail
                    // transitions soften (longer
                    // fades, shallower slide —
                    // GirlMotion); the other modes
                    // keep the shared spec exactly.
                    if (eink) {
                        fadeIn(tween(EINK_FADE_MS)) togetherWith fadeOut(tween(EINK_FADE_MS))
                    } else if (girlMode) {
                        (fadeIn(animationSpec = tween(GirlMotion.FADE_IN_MS)) + slideInVertically(
                            initialOffsetY = { it / GirlMotion.SLIDE_DIVISOR },
                            animationSpec = tween(GirlMotion.FADE_IN_MS)
                        )) togetherWith (fadeOut(animationSpec = tween(GirlMotion.FADE_OUT_MS)) + slideOutVertically(
                            targetOffsetY = { it / GirlMotion.SLIDE_DIVISOR },
                            animationSpec = tween(GirlMotion.FADE_OUT_MS)
                        ))
                    } else {
                        (fadeIn(animationSpec = tween(TAB_FADE_IN_MS)) + slideInVertically(
                            initialOffsetY = { it / 8 },
                            animationSpec = tween(TAB_FADE_IN_MS)
                        )) togetherWith (fadeOut(animationSpec = tween(TAB_FADE_OUT_MS)) + slideOutVertically(
                            targetOffsetY = { it / 8 },
                            animationSpec = tween(TAB_FADE_OUT_MS)
                        ))
                    }
                },
                label = "screenTransition"
            ) { screen ->
        content(screen)
    }
}

/** The tab transition wrapper (Girl mode softens the spec). */
@Composable
internal fun TabTransitionHost(
    girlMode: Boolean,
    currentTab: AppTab,
    content: @Composable (AppTab) -> Unit
) {
    val eink = wataniEinkTheme()
    AnimatedContent(
        targetState = currentTab,
        transitionSpec = {
            // 1.2.67 Girl touches: tab
            // switches soften the same
            // way inside Girl mode only
            // (fade + a shallow slide);
            // other modes keep the
            // plain fade, unchanged.
            if (eink) {
                fadeIn(tween(EINK_FADE_MS)) togetherWith fadeOut(tween(EINK_FADE_MS))
            } else if (girlMode) {
                (fadeIn(animationSpec = tween(GirlMotion.FADE_IN_MS)) + slideInVertically(
                    initialOffsetY = { it / GirlMotion.SLIDE_DIVISOR },
                    animationSpec = tween(GirlMotion.FADE_IN_MS)
                )) togetherWith (fadeOut(animationSpec = tween(GirlMotion.FADE_OUT_MS)) + slideOutVertically(
                    targetOffsetY = { it / GirlMotion.SLIDE_DIVISOR },
                    animationSpec = tween(GirlMotion.FADE_OUT_MS)
                ))
            } else {
                fadeIn(tween(TAB_FADE_IN_MS)) togetherWith fadeOut(tween(TAB_FADE_OUT_MS))
            }
        },
        label = "tabTransition"
    ) { tab ->
        content(tab)
    }
}
