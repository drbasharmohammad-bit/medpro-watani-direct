package sy.medpro.watani.ui.girls

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Surprise-draw state for the Girls motivational cards (1.2.75).
 *
 * All local, on the device: one SharedPreferences file holding the
 * ids of the phrases the student has already seen. A draw picks
 * uniformly at random among the UNSEEN phrases; when all 100 have
 * been seen the set resets, so the surprise never dead-ends. A phrase
 * is marked seen the moment it is drawn (she has previewed it), never
 * before — so a drawn card is always one she has not seen.
 *
 * The design follows a phrase's theme (see [GirlsDesigns]), so
 * tracking phrases tracks designs with them: no separate design set.
 */
object GirlsCardStore {
    private const val PREFS_NAME = "girls_cards"
    private const val KEY_SEEN_IDS = "seen_phrase_ids"

    private val _changes = MutableStateFlow(0L)
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Ids of phrases already drawn, as stored (may contain stale ids). */
    fun seenIds(context: Context): Set<Int> =
        prefs(context).getStringSet(KEY_SEEN_IDS, emptySet()).orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .filter { GirlsPhrases.byId(it) != null }
            .toSet()

    fun seenCount(context: Context): Int = seenIds(context).size

    /**
     * Draws the next surprise card: a random unseen phrase. Marks it
     * seen before returning, so the same draw can never repeat while
     * unseen phrases remain. Resets the set first when everything
     * has been seen.
     */
    fun drawNext(context: Context): GirlsPhrase {
        val seen = seenIds(context).toMutableSet()
        var unseen = GirlsPhrases.all.filter { it.id !in seen }
        if (unseen.isEmpty()) {
            seen.clear()
            unseen = GirlsPhrases.all
        }
        val drawn = unseen.random()
        seen.add(drawn.id)
        prefs(context).edit().putStringSet(KEY_SEEN_IDS, seen.map { it.toString() }.toSet()).apply()
        _changes.value = _changes.value + 1
        return drawn
    }

    /** Starts the surprise over from the beginning. */
    fun reset(context: Context) {
        prefs(context).edit().remove(KEY_SEEN_IDS).apply()
        _changes.value = _changes.value + 1
    }
}
