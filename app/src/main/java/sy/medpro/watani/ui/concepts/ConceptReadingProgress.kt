package sy.medpro.watani.ui.concepts

import android.content.Context

/**
 * Durable scroll position of a concepts unit page (1.2.75
 * universal resume) — the PDF reader's `last_page_<name>`
 * pattern, per unit id: (first visible item index, pixel
 * offset). The page used to keep its scroll in `rememberSaveable`
 * only, which survived a detour to a linked bank question but
 * NOT leaving the unit — re-opening it always started at the
 * top. The unit's items are the pack's sections in pack order,
 * so an index stays meaningful across opens; a pack update that
 * shortens a unit can leave a stale index, and the list clamps
 * it to its end instead of jumping wrong.
 *
 * Plain (not account-bound) prefs, like the PDF reader: the
 * concepts pack is free content, and the position is a reading
 * bookmark, not progress.
 */
object ConceptReadingProgress {

    private const val PREFS_NAME = "concept_reading_progress"

    /** The quiet period (ms) of the scroll tracker — one saved
     * position per pause instead of one disk write per pixel. */
    internal const val SCROLL_DEBOUNCE_MS = 500L

    fun readingScroll(context: Context, unitId: String): Pair<Int, Int>? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(scrollKey(unitId), null)
        val parts = raw?.split(":")
        val index = parts?.getOrNull(0)?.toIntOrNull()
        val offset = parts?.getOrNull(1)?.toIntOrNull()
        return if (parts?.size == 2 && index != null && index >= 0 &&
            offset != null && offset >= 0
        ) {
            index to offset
        } else {
            null
        }
    }

    fun recordReadingScroll(context: Context, unitId: String, itemIndex: Int, offset: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(scrollKey(unitId), "$itemIndex:$offset").apply()
    }

    private fun scrollKey(unitId: String): String = "scroll_$unitId"
}
