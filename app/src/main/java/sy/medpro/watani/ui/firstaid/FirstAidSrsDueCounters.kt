package sy.medpro.watani.ui.firstaid

import android.content.Context

/**
 * Due-counter family of [FirstAidSrs], moved verbatim out of the
 * object (batch 5.7 TooManyFunctions cure) as same-package extension
 * functions — every call site keeps its `FirstAidSrs.` shape.
 */

fun FirstAidSrs.dueCount(
    context: Context,
    keys: Collection<String>,
    now: Long = System.currentTimeMillis()
): Int = dueKeys(context, keys, now).size

/** Due counter over EVERY enrolled card (the section card's
 * «مستحق اليوم» badge): scans the account's whole SRS file. */
fun FirstAidSrs.dueCountAll(
    context: Context,
    now: Long = System.currentTimeMillis()
): Int {
    val p = prefs(context)
    return p.all.values.count { value ->
        (value as? String)?.let { parse(it) }
            ?.let { FirstAidSrsScheduler.isDue(it, now) } == true
    }
}
