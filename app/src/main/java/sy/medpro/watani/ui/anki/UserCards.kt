package sy.medpro.watani.ui.anki

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A flashcard authored by the student (doctor's order 27 Nov 2026).
 * (1.2.75, P0-1 «ظلِّل ← احفظ»): a card made from a book highlight
 * also carries its source — [sourceBook] (the book title as shown
 * in the reader) and [sourcePage] (ZERO-based page, like the
 * reader's own numbering) — so the cards screen can show «بطاقاتي
 * من الكتب» with a button back to the exact page. Both are null for
 * hand-written cards, and for cards stored before 1.2.75. */
data class UserCard(
    val id: String,
    val front: String,
    val back: String,
    val createdAtMillis: Long,
    val sourceBook: String? = null,
    val sourcePage: Int? = null
) {
    /** True when this card came from a book highlight. */
    val isFromBook: Boolean get() = sourceBook != null

    /** «الكتاب • صفحة N» (1-based page for display), or null for a
     * hand-written card. */
    fun sourceLabel(): String? =
        sourceBook?.let { book ->
            val page = sourcePage?.let { " • صفحة ${it + 1}" } ?: ""
            "$book$page"
        }
}

/**
 * Student-authored flashcards store: per-account SharedPreferences
 * (`user_cards_<uid>`, guest file without a suffix — the same
 * account-binding pattern as the SRS store), one JSON array under a
 * single key. Cards live only on the device and are scheduled by the
 * same FSRS store as the built-in deck (their ids are the FSRS card
 * keys). Deleting a card also drops its scheduling state.
 */
object UserCards {
    private const val KEY = "cards"
    private const val ID_RANDOM_CHARS = 16

    private val _changes = MutableStateFlow(0L)
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private fun prefs(context: Context) =
        context.getSharedPreferences(
            FirebaseAuth.getInstance().currentUser?.uid
                ?.takeIf { it.isNotBlank() }
                ?.let { "user_cards_$it" } ?: "user_cards",
            Context.MODE_PRIVATE
        )

    fun list(context: Context): List<UserCard> {
        val arr = prefs(context).getString(KEY, null)?.let { raw ->
            try {
                JSONArray(raw)
            } catch (_: Exception) {
                null
            }
        } ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)
                ?.takeIf { it.optString("id").isNotBlank() }
                ?.let { o ->
                    UserCard(
                        id = o.optString("id"),
                        front = o.optString("front"),
                        back = o.optString("back"),
                        createdAtMillis = o.optLong("created", 0L),
                        // 1.2.75: absent in cards stored before the
                        // book-source fields existed — optString("") /
                        // a missing page read back as null, so old
                        // cards load exactly as before.
                        sourceBook = o.optString("book", "").takeIf { it.isNotBlank() },
                        sourcePage = o.optInt("page", -1).takeIf { it >= 0 }
                    )
                }
        }
    }

    /** Only the cards made from book highlights (P0-1), newest
     * first — the «بطاقاتي من الكتب» section of the cards screen. */
    fun listFromBooks(context: Context): List<UserCard> =
        list(context).filter { it.isFromBook }

    private fun save(context: Context, cards: List<UserCard>) {
        val arr = JSONArray()
        for (c in cards) {
            val obj = JSONObject()
                .put("id", c.id)
                .put("front", c.front)
                .put("back", c.back)
                .put("created", c.createdAtMillis)
            // 1.2.75: the book source is written only for book
            // cards — hand-written cards keep the exact old shape.
            if (c.sourceBook != null) obj.put("book", c.sourceBook)
            if (c.sourcePage != null) obj.put("page", c.sourcePage)
            arr.put(obj)
        }
        prefs(context).edit().putString(KEY, arr.toString()).apply()
        _changes.value = _changes.value + 1
    }

    fun add(context: Context, front: String, back: String): UserCard {
        val card = UserCard(
            id = "u" + UUID.randomUUID().toString().replace("-", "").take(ID_RANDOM_CHARS),
            front = front.trim(),
            back = back.trim(),
            createdAtMillis = System.currentTimeMillis()
        )
        save(context, list(context) + card)
        return card
    }

    /**
     * «ظلِّل ← احفظ» (1.2.75, P0-1): one highlight becomes a review
     * card — [front] is the student's question/term, [back] the
     * highlighted text — with its book + page attached. Scheduling
     * is the same as every hand-written card: the card enters FSRS
     * on its first grade in the study session (FsrsStore), so no
     * scheduling state is written here.
     */
    fun addFromBook(
        context: Context,
        front: String,
        back: String,
        book: String,
        page: Int
    ): UserCard {
        val card = UserCard(
            id = "u" + UUID.randomUUID().toString().replace("-", "").take(ID_RANDOM_CHARS),
            front = front.trim(),
            back = back.trim(),
            createdAtMillis = System.currentTimeMillis(),
            sourceBook = book,
            sourcePage = page.coerceAtLeast(0)
        )
        save(context, list(context) + card)
        return card
    }

    fun update(context: Context, id: String, front: String, back: String) {
        save(
            context,
            list(context).map {
                if (it.id == id) it.copy(front = front.trim(), back = back.trim()) else it
            }
        )
    }

    fun delete(context: Context, id: String) {
        save(context, list(context).filterNot { it.id == id })
        FsrsStore.forget(context, id)
    }
}

/**
 * Pure decisions of the manual-card flow (1.2.85), kept Android-free
 * so they are unit-tested directly: when a hand-filled draft may be
 * saved, and which cards a due-study session contains. Scheduling
 * itself stays in [FsrsStore] — a student card's id IS its FSRS key,
 * exactly like the built-in deck's stringified ids.
 */
internal object UserCardLogic {

    /** A card is savable only when BOTH faces carry real text —
     * whitespace alone on either face never saves. */
    fun isSavable(front: String, back: String): Boolean =
        front.isNotBlank() && back.isNotBlank()

    /**
     * Due-session queue: due cards first, in the order [dueIds]
     * gives them (FsrsStore.dueKeys sorts earliest-due first), then
     * never-graded cards in list order. A graded card that is not
     * due yet stays out of the session — its FSRS date stands.
     * Ids in [dueIds] with no matching card are ignored.
     */
    fun studyQueue(
        cards: List<UserCard>,
        dueIds: List<String>,
        gradedIds: Set<String>
    ): List<UserCard> {
        val byId = cards.associateBy { it.id }
        val due = dueIds.mapNotNull { byId[it] }
        val fresh = cards.filter { it.id !in gradedIds }
        return due + fresh
    }
}
