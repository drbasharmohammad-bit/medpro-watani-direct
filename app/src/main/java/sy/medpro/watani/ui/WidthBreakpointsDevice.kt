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
