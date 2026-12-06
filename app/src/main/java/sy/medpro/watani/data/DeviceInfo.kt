package sy.medpro.watani.data

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import org.json.JSONObject
import sy.medpro.watani.BuildConfig

/**
 * Device information sent with activation/restore (1.2.62, doctor's
 * device item): the gateway stores it next to the device id so the
 * admin panel can show WHAT each registered device is, and enforces
 * the one-phone + one-tablet rule on NEW device registrations.
 *
 * The kind rule is STRICT (1.2.75 small-tablet fix, doctor's order):
 * a device is a tablet when its smallest width is ≥600dp (the
 * standard Android rule, unchanged) OR when Android itself
 * classifies its screen as LARGE/XLARGE *and* its smallest width
 * is ≥560dp — a small tablet whose density puts it just under
 * 600dp. The 560dp floor is the guard: a normal phone (smallest
 * width ~360-480dp, SIZE_NORMAL) can never satisfy either branch,
 * and SIZE_LARGE alone without the floor never makes a tablet, so
 * no phone can claim the tablet slot and no code can ever run on
 * two mobiles. Only the system configuration values
 * (smallestScreenWidthDp and the screenLayout size mask) are
 * trusted — nothing the user can set. [DeviceInfo] owns this rule;
 * the UI ([sy.medpro.watani.ui.WidthBreakpoints]) delegates to it
 * so activation kind and tablet layout can never disagree.
 */
object DeviceInfo {

    const val KIND_PHONE = "phone"
    const val KIND_TABLET = "tablet"

    private const val TABLET_MIN_SMALLEST_WIDTH_DP = 600

    /** Floor for the large-screen branch: below this, never a tablet. */
    private const val TABLET_SMALL_MIN_SMALLEST_WIDTH_DP = 560

    /**
     * Pure tablet rule (unit-tested): tablet at ≥600dp smallest
     * width, or at ≥560dp when Android reports a LARGE/XLARGE
     * screen. [screenLayoutSize] is the masked size class
     * ([Configuration.SCREENLAYOUT_SIZE_MASK] applied), one of
     * [Configuration.SCREENLAYOUT_SIZE_SMALL],
     * [Configuration.SCREENLAYOUT_SIZE_NORMAL],
     * [Configuration.SCREENLAYOUT_SIZE_LARGE] or
     * [Configuration.SCREENLAYOUT_SIZE_XLARGE].
     */
    fun isTabletDevice(smallestWidthDp: Int, screenLayoutSize: Int): Boolean =
        smallestWidthDp >= TABLET_MIN_SMALLEST_WIDTH_DP ||
            (isLargeScreen(screenLayoutSize) &&
                smallestWidthDp >= TABLET_SMALL_MIN_SMALLEST_WIDTH_DP)

    private fun isLargeScreen(screenLayoutSize: Int): Boolean =
        screenLayoutSize == Configuration.SCREENLAYOUT_SIZE_LARGE ||
            screenLayoutSize == Configuration.SCREENLAYOUT_SIZE_XLARGE

    /** Pure kind rule (unit-tested): tablet at ≥600dp smallest width. */
    fun kindForSmallestWidthDp(smallestWidthDp: Int): String =
        if (smallestWidthDp >= TABLET_MIN_SMALLEST_WIDTH_DP) KIND_TABLET else KIND_PHONE

    /** Pure kind rule from both system signals (unit-tested). */
    fun kindForDevice(smallestWidthDp: Int, screenLayoutSize: Int): String =
        if (isTabletDevice(smallestWidthDp, screenLayoutSize)) KIND_TABLET else KIND_PHONE

    fun kind(context: Context): String {
        val config = context.resources.configuration
        return kindForDevice(
            config.smallestScreenWidthDp,
            config.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK
        )
    }

    /** The `device` object embedded in activation payloads. */
    fun toJson(context: Context): JSONObject = JSONObject().apply {
        put("kind", kind(context))
        put("maker", Build.MANUFACTURER ?: "")
        put("model", Build.MODEL ?: "")
        put("android", Build.VERSION.RELEASE ?: "")
        put("app", BuildConfig.VERSION_NAME)
    }
}
