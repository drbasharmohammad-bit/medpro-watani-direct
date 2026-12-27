package sy.medpro.watani.ui

// Tablet detection, split out of WidthBreakpoints.kt (1.2.75):
// the device rules (isTablet + the tablet-aware medium/expanded
// checks) live here so WidthBreakpoints.kt stays under detekt's
// TooManyFunctions cap; the pure width functions stay there.
// Same package, same behaviour - only the file changed.

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sy.medpro.watani.data.DeviceInfo

/** This device is a tablet, by the strict shared rule in [DeviceInfo]. */
@Composable
fun isTablet(): Boolean {
    val config = LocalConfiguration.current
    return DeviceInfo.isTabletDevice(
        config.smallestScreenWidthDp,
        config.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK
    )
}

/** Pure tablet-aware medium rule (the testable core of [isMediumWidth]). */
fun isMediumForDevice(
    width: Dp,
    smallestWidthDp: Int,
    screenLayoutSize: Int
): Boolean =
    DeviceInfo.isTabletDevice(smallestWidthDp, screenLayoutSize) ||
        width >= WidthBreakpoints.MEDIUM
/** Pure tablet-aware expanded rule (the testable core of [isExpandedWidth]). */
fun isExpandedForDevice(
    width: Dp,
    smallestWidthDp: Int,
    screenLayoutSize: Int
): Boolean =
    DeviceInfo.isTabletDevice(smallestWidthDp, screenLayoutSize) ||
        width >= WidthBreakpoints.EXPANDED
@Composable
fun isMediumWidth(): Boolean {
    val config = LocalConfiguration.current
    return isMediumForDevice(
        config.screenWidthDp.dp,
        config.smallestScreenWidthDp,
        config.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK
    )
}

@Composable
fun isExpandedWidth(): Boolean {
    val config = LocalConfiguration.current
    return isExpandedForDevice(
        config.screenWidthDp.dp,
        config.smallestScreenWidthDp,
        config.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK
    )
}

/**
 * Genuinely wide window (tabletCardsRoomy): the window itself is
 * ≥840 dp — a landscape tablet or a very large portrait one.
 * Column-count and side-by-side decisions that were designed
 * for ≥840 dp must use THIS, not [isExpandedWidth]: the latter
 * is true on ANY tablet, so it forced landscape layouts (three
 * columns, split panes) onto 560–800 dp portrait tablets and
 * crushed their cards. The NavigationRail keeps using
 * [isExpandedWidth] — every tablet gets the rail.
 */
@Composable
fun isWideWindow(): Boolean =
    LocalConfiguration.current.screenWidthDp.dp >= WidthBreakpoints.EXPANDED

/** 1.2.109: a phone in landscape (wide but short, not a
 * tablet). The side navigation rail crushed the question and
 * explanation content on the owner's phone, so phone landscape
 * gets no rail and no bottom bar — content takes the window. */
@Composable
fun isPhoneLandscape(): Boolean {
    val config = LocalConfiguration.current
    return !isTablet() && config.screenWidthDp > config.screenHeightDp
}
