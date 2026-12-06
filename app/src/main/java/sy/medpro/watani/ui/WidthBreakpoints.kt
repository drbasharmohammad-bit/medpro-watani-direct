package sy.medpro.watani.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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

@Composable
fun isMediumWidth(): Boolean = currentWindowWidth() >= WidthBreakpoints.MEDIUM

@Composable
fun isExpandedWidth(): Boolean = currentWindowWidth() >= WidthBreakpoints.EXPANDED

/**
 * Card-grid column count following the same breakpoints (build
 * 1.2.68 tablet-compat pass): phones keep the long-standing
 * 2-column rows; medium windows (tablets, ≥600 dp) get 3 and
 * expanded windows (≥840 dp) get 4, so tiles widen by adding
 * columns instead of stretching the phone layout.
 */
private const val GRID_COLUMNS_PHONE = 2
private const val GRID_COLUMNS_MEDIUM = 3
private const val GRID_COLUMNS_EXPANDED = 4

/** Pure width → column count (the testable core of [gridColumns]). */
fun gridColumnsForWidth(width: Dp): Int = when {
    width >= WidthBreakpoints.EXPANDED -> GRID_COLUMNS_EXPANDED
    width >= WidthBreakpoints.MEDIUM -> GRID_COLUMNS_MEDIUM
    else -> GRID_COLUMNS_PHONE
}

@Composable
fun gridColumns(): Int = gridColumnsForWidth(currentWindowWidth())

/** Pure width → drawer sheet width: 360 dp on tablets, 300 dp on phones. */
fun drawerWidthForWidth(width: Dp): Dp =
    if (width >= WidthBreakpoints.MEDIUM) 360.dp else 300.dp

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
        Box(modifier = Modifier.fillMaxWidth().widthIn(max = maxWidth)) {
            content()
        }
    }
}
