package sy.medpro.watani.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * One announcement row of GET /v1/notifications (build 1.2.70,
 * package A2 — مركز الإعلانات). The gateway's table is
 * `notifications` (id / title / body / created_at / expires_at);
 * the endpoint already returns newest first and already
 * excludes expired rows, so the app adds NO parallel system —
 * this model is the row, verbatim.
 */
data class Announcement(
    val id: Long,
    val title: String,
    val body: String,
    val createdAtMs: Long,
    val expiresAtMs: Long?
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("body", body)
        .put("created_at", createdAtMs)
        .put("expires_at", expiresAtMs ?: JSONObject.NULL)

    companion object {
        /** One row; null when it carries no usable id. */
        fun fromJson(obj: JSONObject?): Announcement? {
            if (obj == null) return null
            val id = obj.optLong("id", 0L)
            if (id <= 0L) return null
            val expires = if (obj.isNull("expires_at")) {
                null
            } else {
                obj.optLong("expires_at", 0L).takeIf { it > 0L }
            }
            return Announcement(
                id = id,
                title = obj.optString("title", ""),
                body = obj.optString("body", ""),
                createdAtMs = obj.optLong("created_at", 0L),
                expiresAtMs = expires
            )
        }
    }
}

object Announcements {

    /**
     * Parses a GET /v1/notifications body
     * ({ "notifications": [ …rows… ] }) into the list the centre
     * renders: newest first (id descending — the server's own
     * order, re-asserted here so a cached or reordered payload
     * can never scramble it). Null body / malformed JSON reads
     * as an EMPTY list, never a crash; callers distinguish
     * "fetch failed" (they keep their cache) from "fetched,
     * genuinely empty" themselves.
     */
    fun parseList(body: JSONObject?): List<Announcement> {
        val arr = body?.optJSONArray("notifications") ?: return emptyList()
        return parseArray(arr)
    }

    /** Parses the cached shape (a bare JSON array of rows). */
    fun parseArray(arr: JSONArray?): List<Announcement> {
        if (arr == null) return emptyList()
        val out = mutableListOf<Announcement>()
        for (i in 0 until arr.length()) {
            Announcement.fromJson(arr.optJSONObject(i))?.let { out += it }
        }
        return out.sortedByDescending { it.id }
    }

    fun toArray(list: List<Announcement>): JSONArray {
        val arr = JSONArray()
        for (item in list) arr.put(item.toJson())
        return arr
    }

    /**
     * The local read state (Layer-3 tested): an announcement is
     * read exactly when its id is in the locally stored read
     * set. The store also keeps the highest read id alongside
     * (آخر معرّف مقروء) as the compact watermark of the set.
     */
    fun isRead(id: Long, readIds: Set<Long>): Boolean = id in readIds
}
