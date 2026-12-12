package sy.medpro.watani.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sy.medpro.watani.data.DeviceInfo

/**
 * Width breakpoints for the tablet pass (build 1.2.5, doctor's
 * correction): adaptation keys on the AVAILABLE WIDTH only — never
 * on orientation. A portrait tablet (width ≥ 600 dp held upright)
 * gets its column grids and governed content width; side panels are
 * reserved for genuinely wide windows (≥ 840 dp), which in practice
 * means landscape tablets or very large portrait ones. Phones in
 * either orientation stay below 600 dp and keep the exact phone
 * layouts. (The top-bar rule — hidden on wide windows only — lives
 * in MainActivity and follows the same width rule, never
 * orientation.)
 *
 * Small-tablet fix (1.2.75, doctor's order): a small 7-8" tablet
 * in portrait is only ~560-800 dp wide, so width alone never
 * gives it the full tablet layout (NavigationRail, two-pane). The
 * medium/expanded checks below are therefore tablet-aware: a
 * device the system reports as a tablet — [DeviceInfo] strict
 * rule, smallest width ≥600 dp, or LARGE/XLARGE screen at
 * ≥560 dp — gets the tablet treatment even when its current
 * portrait width is under 840 dp. The rule keys on
 * smallestScreenWidthDp and the screen size class, both
 * orientation-independent, never on orientation; phones
 * (smallest width < 560 dp, SIZE_NORMAL) keep the exact phone
 * layouts in both orientations, and the pure width functions
 * ([gridColumnsForWidth], [drawerWidthForWidth],
 * [hideTopBarForWidth]) stay width-only. The top bar still hides
 * on ≥840 dp windows only — a portrait tablet keeps its top bar.
 * Activation kind and tablet layout share the one rule in
 * [DeviceInfo], so they can never disagree.
 */
object WidthBreakpoints {
    /** ≥ this width: two-column grids, governed content widths. */
    val MEDIUM: Dp = 600.dp

    /** ≥ this width: side-by-side panels (strip + step/measurement). */
    val EXPANDED: Dp = 840.dp

    /** Content never stretches past this; it centers instead. */
    val CONTENT_MAX: Dp = 1120.dp

    /** Reading content (lessons, details) caps tighter for line length. */
    val READING_MAX: Dp = 880.dp
}

/** Current window width from the configuration (multi-window aware). */
@Composable
fun currentWindowWidth(): Dp = LocalConfiguration.current.screenWidthDp.dp

/**
 * Two-pane splits need real content width, not just the tablet
 * flag: a 600 dp portrait tablet is "expanded" (rail) but its
 * content is only ~520 dp — a 360 dp fixed column would leave
 * ~110 dp for the main pane. Two panes only when the main pane
 * keeps >= 360 dp after the rail, the fixed column and gaps.
 * This restores the original >=840 dp design intent for splits
 * while the rail itself stays on all tablets (doctor's order).
 */
@Composable
fun twoPaneForWidth(fixedColumn: Dp): Boolean {
    if (!isExpandedWidth()) return false
    val window = currentWindowWidth()
    val rail = 80.dp // NavigationRail width in ChromeHost
    return window - rail - fixedColumn - 32.dp >= 360.dp
}

/**
 * Card-grid column count (tabletCardsRoomy, owner's tablet
 * report 2026-12-12): columns follow the ROOM A CARD ACTUALLY
 * GETS, not the tablet flag. The old rule (3 columns from
 * 600 dp, 4 from 840 dp) crushed portrait-tablet cards: an
 * 800 dp tablet loses 80 dp to the NavigationRail and 32 dp
 * to page padding, so 3 columns left ~221 dp per card and
 * titles broke mid-word («الاضطرابا ت», «Therapeu tics»).
 * Now: 2 columns until the window is genuinely expanded
 * (≥840 dp — landscape tablet, ~245 dp per card after the
 * rail), 3 there, and 4 only on very wide windows (≥1240 dp,
 * where CONTENT_MAX still leaves ~270 dp per card). Phones
 * keep their long-standing 2 columns; a small portrait
 * tablet gets 2 roomy columns instead of 3 crushed ones.
 */
private const val GRID_COLUMNS_PHONE = 2
private const val GRID_COLUMNS_EXPANDED = 3
private const val GRID_COLUMNS_WIDE = 4
private val GRID_WIDE_MIN: Dp = 1240.dp

/** Pure width → column count (the testable core of [gridColumns]). */
fun gridColumnsForWidth(width: Dp): Int = when {
    width >= GRID_WIDE_MIN -> GRID_COLUMNS_WIDE
    width >= WidthBreakpoints.EXPANDED -> GRID_COLUMNS_EXPANDED
    else -> GRID_COLUMNS_PHONE
}

/** Pure tablet-aware width → column count (the testable core of [gridColumns]).
 * The tablet flag no longer adds a column by itself — width is
 * what decides how much room a card gets (tabletCardsRoomy). */
@Suppress("UNUSED_PARAMETER") // signature kept: callers pass device facts
fun gridColumnsForDevice(
    width: Dp,
    smallestWidthDp: Int,
    screenLayoutSize: Int
): Int = gridColumnsForWidth(width)

@Composable
fun gridColumns(): Int {
    val config = LocalConfiguration.current
    return gridColumnsForDevice(
        config.screenWidthDp.dp,
        config.smallestScreenWidthDp,
        config.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK
    )
}

/** Pure width → drawer sheet width: 360 dp on tablets, 300 dp on phones. */
fun drawerWidthForWidth(width: Dp): Dp =
    if (width >= WidthBreakpoints.MEDIUM) 360.dp else 300.dp

/** Pure tablet-aware width → drawer sheet width. */
fun drawerWidthForDevice(
    width: Dp,
    smallestWidthDp: Int,
    screenLayoutSize: Int
): Dp =
    if (isMediumForDevice(width, smallestWidthDp, screenLayoutSize)) 360.dp else 300.dp

@Composable
fun drawerWidth(): Dp {
    val config = LocalConfiguration.current
    return drawerWidthForDevice(
        config.screenWidthDp.dp,
        config.smallestScreenWidthDp,
        config.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK
    )
}

/** Pure width → top-bar visibility: hidden only on expanded (≥840 dp)
 * windows, so a portrait tablet keeps its top bar and a landscape
 * phone keeps its own — width, never orientation. */
fun hideTopBarForWidth(width: Dp): Boolean = width >= WidthBreakpoints.EXPANDED

/**
 * The unified content wrapper (tablet pass 1.2.75, item 1): centers
 * [content] under a width cap instead of letting it stretch across
 * a tablet. Defaults to [WidthBreakpoints.CONTENT_MAX] (1120 dp)
 * for lists; pass [WidthBreakpoints.READING_MAX] (880 dp) for
 * reading, 720 dp for narrow lists and 560 dp for forms. The
 * wrapper itself is full-width, so it can sit directly under any
 * screen root; on phones the cap never binds and nothing changes.
 */
@Composable
fun CenteredContent(
    maxWidth: Dp = WidthBreakpoints.CONTENT_MAX,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        // tabletCardsRoomy: widthIn BEFORE fillMaxWidth — the old
        // order pinned minWidth to the incoming max, so the cap
        // never bound and content stretched across the tablet.
        Box(modifier = Modifier.widthIn(max = maxWidth).fillMaxWidth()) {
            content()
        }
    }
}
