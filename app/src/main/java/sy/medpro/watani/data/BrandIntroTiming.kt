package sy.medpro.watani.data

import org.json.JSONObject
import java.io.File

/**
 * Brand-intro stay timing (the 1.8s default since 1.2.21;
 * seasonal extension 1.2.69, the doctor's order after the
 * Liberation Day trial: the fixed 1.8s cut the corrected 4.5s
 * entry animation mid-play — and his amendment the same day:
 * the duration is FLEXIBLE, read from the seasonal entry
 * itself, not fixed in code).
 *
 * The stay is decided by a strict fallback chain:
 *  1. A seasonal entry in force ([SeasonalAppearance.Active])
 *     carrying a valid `durationMs` (> 0, set from the
 *     gateway/panel per entry) → the stay IS that value.
 *  2. Otherwise, when the entry's cached animation duration
 *     can be measured from the Lottie file's own header
 *     (fr / ip / op — the same fields the player itself runs
 *     by), the stay covers the whole animation plus a small
 *     tail margin, so the settled final frame is seen before
 *     the intro advances.
 *  3. Otherwise → [DEFAULT_STAY_MS], exactly as since 1.2.21.
 *
 * The chain only ever reads what is already on disk (the
 * appearance resolves from cache only), and any unreadable or
 * headerless file reads as "unknown" — never a longer guess.
 * Tap-to-skip is untouched either way: a tap finishes at once,
 * whatever the stay.
 */
object BrandIntroTiming {

    /** The default intro stay — unchanged since 1.2.21. */
    const val DEFAULT_STAY_MS = 1800L

    /** Small tail after a seasonal animation's last frame, so
     * the settled frame registers before the intro advances
     * (fallback chain step 2 only — a configured `durationMs`
     * is used exactly as set). */
    const val SEASONAL_TAIL_MS = 300L

    private const val MILLIS_PER_SECOND = 1000.0

    /** The intro's stay for this launch, by the fallback chain
     * in the class doc: the active entry's configured
     * `durationMs` when valid, else its measured animation
     * duration + tail, else the default. Never shorter than
     * the default on the measured path. */
    fun stayMs(appearance: SeasonalAppearance, animationDurationMs: Long?): Long {
        val active = appearance as? SeasonalAppearance.Active ?: return DEFAULT_STAY_MS
        val configured = active.entry.durationMs
        return when {
            configured > 0L -> configured
            animationDurationMs != null ->
                maxOf(DEFAULT_STAY_MS, animationDurationMs + SEASONAL_TAIL_MS)
            else -> DEFAULT_STAY_MS
        }
    }

    /** The duration encoded in a Lottie file's header:
     * (op − ip) frames at fr frames/second. Null when the file
     * is missing, empty, unparseable, or its header carries no
     * usable frame range — the caller falls back to the
     * default stay. */
    fun animationDurationMs(file: File?): Long? {
        val usable = file?.takeIf { it.exists() && it.length() > 0L }
        val header = try {
            usable?.let { JSONObject(it.readText()) }
        } catch (_: Exception) {
            null
        }
        val frameRate = header?.optDouble("fr", 0.0) ?: 0.0
        val inFrame = header?.optDouble("ip", 0.0) ?: 0.0
        val outFrame = header?.optDouble("op", 0.0) ?: 0.0
        return if (frameRate > 0.0 && outFrame > inFrame) {
            ((outFrame - inFrame) / frameRate * MILLIS_PER_SECOND).toLong()
        } else {
            null
        }
    }
}
