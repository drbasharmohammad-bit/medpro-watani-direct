package sy.medpro.watani.data

import org.json.JSONObject
import java.io.File

/**
 * Brand-intro stay timing (the 1.8s default since 1.2.21;
 * seasonal extension 1.2.69, the doctor's order after the
 * Liberation Day trial: the fixed 1.8s cut the corrected 4.5s
 * entry animation mid-play).
 *
 * The rule is deliberately narrow: the intro's stay is
 * [DEFAULT_STAY_MS] EXACTLY as before, unless a seasonal entry
 * is in force ([SeasonalAppearance.Active]) AND its cached
 * animation's own duration is known and longer — then the stay
 * covers the whole animation plus a small tail margin, so the
 * settled final frame is seen before the intro advances.
 * Tap-to-skip is untouched either way: a tap finishes at once,
 * whatever the stay.
 *
 * The animation duration is read from the Lottie file's own
 * header (fr / ip / op — the same fields the player itself
 * runs by), off the entry path's critical timing: the file is
 * already on disk (appearance resolves from cache only), and
 * any unreadable or headerless file reads as "unknown", which
 * falls back to the default stay — never a longer guess.
 */
object BrandIntroTiming {

    /** The default intro stay — unchanged since 1.2.21. */
    const val DEFAULT_STAY_MS = 1800L

    /** Small tail after a seasonal animation's last frame, so
     * the settled frame registers before the intro advances. */
    const val SEASONAL_TAIL_MS = 300L

    private const val MILLIS_PER_SECOND = 1000.0

    /** The intro's stay for this launch: the default, extended
     * only by an active seasonal entry with a known, longer
     * animation duration. Never shorter than the default. */
    fun stayMs(appearance: SeasonalAppearance, animationDurationMs: Long?): Long {
        val extended = if (appearance is SeasonalAppearance.Active) {
            animationDurationMs?.let { it + SEASONAL_TAIL_MS }
        } else {
            null
        }
        return maxOf(DEFAULT_STAY_MS, extended ?: DEFAULT_STAY_MS)
    }

    /** The duration encoded in a Lottie file's header:
     * (op − ip) frames at fr frames/second. Null when the file
     * is missing, empty, unparseable, or its header carries no
     * usable frame range — the caller falls back to the
     * default stay. */
    fun animationDurationMs(animationFile: File?): Long? {
        val header = try {
            durationFile
                ?.takeIf { it.exists() && it.length() > 0L }
                ?.let { JSONObject(it.readText()) }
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
