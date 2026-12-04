package sy.medpro.watani.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistence + fetch seam for مركز الإعلانات (build 1.2.70,
 * package A2), following the repo's store pattern: the last
 * list the gateway served is cached in plain SharedPreferences
 * so the centre renders OFFLINE from the cache with no error
 * wall, and the read/unread state is purely local (a set of
 * read ids plus the highest read id as its watermark) — the
 * gateway has no read-state concept and none is invented.
 */
object AnnouncementStore {
    // Wave5-C4: named constants (values byte-identical).
    private const val HTTP_OK = 200


    private const val PREFS_NAME = "announcements"
    private const val KEY_LIST = "list_json"
    private const val KEY_READ_IDS = "read_ids"
    private const val KEY_LAST_READ_ID = "last_read_id"

    /** The last cached list (empty when nothing was ever fetched). */
    fun cached(context: Context): List<Announcement> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null) ?: return emptyList()
        return try {
            Announcements.parseArray(JSONArray(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Replaces the cached list with a freshly fetched one. */
    fun saveCache(context: Context, list: List<Announcement>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, Announcements.toArray(list).toString())
            .apply()
    }

    /** The locally stored set of read announcement ids. */
    fun readIds(context: Context): Set<Long> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_READ_IDS, emptySet()) ?: emptySet()
        return raw.mapNotNull { it.toLongOrNull() }.toSet()
    }

    /** آخر معرّف مقروء: the highest id ever marked read (0 = none). */
    fun lastReadId(context: Context): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_READ_ID, 0L)

    fun isRead(context: Context, id: Long): Boolean =
        Announcements.isRead(id, readIds(context))

    /** Marks one announcement read (opening it in the centre). */
    fun markRead(context: Context, id: Long) {
        if (id <= 0L) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = readIds(context) + id
        prefs.edit()
            .putStringSet(KEY_READ_IDS, next.map { it.toString() }.toSet())
            .putLong(KEY_LAST_READ_ID, maxOf(lastReadId(context), id))
            .apply()
    }

    /**
     * One live fetch of GET /v1/notifications through the
     * production authenticated worker seam
     * ([WorkerActivationApi.getFromWorker] — the endpoint
     * requires the signed-in student's token). Returns the
     * parsed list on success, null on ANY failure (signed out,
     * offline, non-200, malformed) — the caller then keeps
     * showing the cache, per the offline contract.
     */
    suspend fun fetchRemote(): List<Announcement>? {
        val user = try {
            FirebaseAuth.getInstance().currentUser
        } catch (_: Exception) {
            null
        }
        val result = user?.let { WorkerActivationApi.getFromWorker(it, "/v1/notifications") }
        val body = if (result != null && result.code == HTTP_OK) result.body else null
        return try {
            body?.let { Announcements.parseList(JSONObject(it)) }
        } catch (_: Exception) {
            null
        }
    }
}
