package sy.medpro.watani.data

import android.content.Context
import android.os.Build
import org.json.JSONObject
import sy.medpro.watani.BuildConfig

/**
 * Device information sent with activation/restore (1.2.62, doctor's
 * device item): the gateway stores it next to the device id so the
 * admin panel can show WHAT each registered device is, and enforces
 * the one-phone + one-tablet rule on NEW device registrations.
 *
 * The kind rule is the standard Android one: a device whose smallest
 * width is ≥600dp is a tablet, anything below is a phone.
 */
object DeviceInfo {

    const val KIND_PHONE = "phone"
    const val KIND_TABLET = "tablet"

    private const val TABLET_MIN_SMALLEST_WIDTH_DP = 600

    /** Pure kind rule (unit-tested): tablet at ≥600dp smallest width. */
    fun kindForSmallestWidthDp(smallestWidthDp: Int): String =
        if (smallestWidthDp >= TABLET_MIN_SMALLEST_WIDTH_DP) KIND_TABLET else KIND_PHONE

    fun kind(context: Context): String =
        kindForSmallestWidthDp(context.resources.configuration.smallestScreenWidthDp)

    /** The `device` object embedded in activation payloads. */
    fun toJson(context: Context): JSONObject = JSONObject().apply {
        put("kind", kind(context))
        put("maker", Build.MANUFACTURER ?: "")
        put("model", Build.MODEL ?: "")
        put("android", Build.VERSION.RELEASE ?: "")
        put("app", BuildConfig.VERSION_NAME)
    }
}
