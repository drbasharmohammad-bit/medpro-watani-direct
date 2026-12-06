package sy.medpro.watani.ui.library

import org.json.JSONArray
import org.json.JSONObject
import sy.medpro.watani.data.WordBox

/**
 * Reader backup payload (1.2.75, P1-1): the student's highlights,
 * named bookmarks, quick bookmarks and reading positions, per book,
 * as ONE versioned document the gateway stores opaquely per uid
 * (PUT/GET /v1/reader/backup). The document is the unit of sync:
 * whole-document last-write-wins by [updatedAt] — the reader never
 * merges two devices' highlight sets field by field, it adopts the
 * newer whole document (the same discipline as the logbook LWW
 * decision, without per-entry ids to fight over).
 *
 * A book is keyed by its file name + length (the same length-aware
 * identity as ReaderMarkingKeys): a re-downloaded booklet keeps its
 * own highlights, and two books sharing a name never alias.
 *
 * Pure JSON codec (org.json only, no Android types beyond the DTOs)
 * so the round-trip is unit-testable off-device. The codec is
 * deliberately tolerant: unknown fields are ignored, a malformed
 * book is skipped, and a wholly malformed document returns null
 * instead of throwing — a corrupt backup must never wipe local data.
 */
object ReaderBackupCodec {

    /** Current payload version. Readers of older payloads ignore
     * unknown fields; a future version bump must keep v1 readable. */
    const val VERSION = 1

    data class BackupBook(
        val key: String,
        val name: String,
        val fileLength: Long,
        val highlights: List<TextHighlightDto>,
        val bookmarks: List<Int>,
        val namedBookmarks: List<NamedBookmarkDto>,
        val lastPage: Int,
        val totalPages: Int
    )

    data class BackupDoc(
        val version: Int,
        val updatedAt: Long,
        val books: List<BackupBook>
    )

    fun toJson(doc: BackupDoc): String {
        val root = JSONObject()
        root.put("version", doc.version)
        root.put("updatedAt", doc.updatedAt)
        val books = JSONArray()
        for (b in doc.books) {
            val bj = JSONObject()
            bj.put("key", b.key)
            bj.put("name", b.name)
            bj.put("length", b.fileLength)
            val hl = JSONArray()
            for (h in b.highlights) {
                val hj = JSONObject()
                hj.put("page", h.page)
                hj.put("text", h.text)
                if (h.color != null) hj.put("color", h.color)
                if (h.note != null) hj.put("note", h.note)
                val rects = JSONArray()
                for (r in h.rects) {
                    rects.put(
                        JSONObject()
                            .put("text", r.text)
                            .put("x0", r.x0.toDouble())
                            .put("y0", r.y0.toDouble())
                            .put("x1", r.x1.toDouble())
                            .put("y1", r.y1.toDouble())
                    )
                }
                hj.put("rects", rects)
                hl.put(hj)
            }
            bj.put("highlights", hl)
            bj.put("bookmarks", JSONArray(b.bookmarks))
            val nb = JSONArray()
            for (n in b.namedBookmarks) {
                val nj = JSONObject()
                    .put("page", n.page)
                    .put("title", n.title)
                if (n.color != null) nj.put("color", n.color)
                if (n.folder != null) nj.put("folder", n.folder)
                nb.put(nj)
            }
            bj.put("namedBookmarks", nb)
            bj.put("lastPage", b.lastPage)
            bj.put("totalPages", b.totalPages)
            books.put(bj)
        }
        root.put("books", books)
        return root.toString()
    }

    fun fromJson(json: String): BackupDoc? {
        return try {
            val root = JSONObject(json)
            val books = ArrayList<BackupBook>()
            val arr = root.optJSONArray("books") ?: return null
            for (i in 0 until arr.length()) {
                parseBook(arr.optJSONObject(i))?.let { books += it }
            }
            BackupDoc(
                version = root.optInt("version", 1),
                updatedAt = root.optLong("updatedAt", 0L),
                books = books
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseBook(o: JSONObject?): BackupBook? {
        val key = o?.optString("key", "")?.takeIf { it.isNotBlank() } ?: return null
        return BackupBook(
            key = key,
            name = o.optString("name", key),
            fileLength = o.optLong("length", 0L),
            highlights = parseHighlights(o.optJSONArray("highlights")),
            bookmarks = parseBookmarkPages(o.optJSONArray("bookmarks")),
            namedBookmarks = parseNamedBookmarks(o.optJSONArray("namedBookmarks")),
            lastPage = o.optInt("lastPage", 0),
            totalPages = o.optInt("totalPages", 0)
        )
    }

    /** The book's highlights (each with its word rects); a missing
     * or malformed entry is skipped, never fatal. */
    private fun parseHighlights(harr: JSONArray?): List<TextHighlightDto> {
        if (harr == null) return emptyList()
        val highlights = ArrayList<TextHighlightDto>()
        for (i in 0 until harr.length()) {
            val hj = harr.optJSONObject(i)
            if (hj != null) {
                highlights += TextHighlightDto(
                    page = hj.optInt("page", 0),
                    rects = parseHighlightRects(hj.optJSONArray("rects")),
                    text = hj.optString("text", ""),
                    color = hj.optString("color", "").takeIf { it.isNotBlank() },
                    note = hj.optString("note", "").takeIf { it.isNotBlank() }
                )
            }
        }
        return highlights
    }

    /** One highlight's word rects (empty when the entry has none). */
    private fun parseHighlightRects(rarr: JSONArray?): List<WordBox> {
        if (rarr == null) return emptyList()
        val rects = ArrayList<WordBox>()
        for (j in 0 until rarr.length()) {
            val rj = rarr.optJSONObject(j)
            if (rj != null) {
                rects += WordBox(
                    text = rj.optString("text", ""),
                    x0 = rj.optDouble("x0", 0.0).toFloat(),
                    y0 = rj.optDouble("y0", 0.0).toFloat(),
                    x1 = rj.optDouble("x1", 0.0).toFloat(),
                    y1 = rj.optDouble("y1", 0.0).toFloat()
                )
            }
        }
        return rects
    }

    /** The book's quick bookmarks (page numbers). */
    private fun parseBookmarkPages(barr: JSONArray?): List<Int> {
        if (barr == null) return emptyList()
        val bookmarks = ArrayList<Int>()
        for (i in 0 until barr.length()) bookmarks += barr.optInt(i)
        return bookmarks
    }

    /** The book's named bookmarks; a malformed entry is skipped. */
    private fun parseNamedBookmarks(narr: JSONArray?): List<NamedBookmarkDto> {
        if (narr == null) return emptyList()
        val named = ArrayList<NamedBookmarkDto>()
        for (i in 0 until narr.length()) {
            val nj = narr.optJSONObject(i)
            if (nj != null) {
                named += NamedBookmarkDto(
                    page = nj.optInt("page", 0),
                    title = nj.optString("title", ""),
                    color = nj.optString("color", "").takeIf { it.isNotBlank() },
                    folder = nj.optString("folder", "").takeIf { it.isNotBlank() }
                )
            }
        }
        return named
    }
}
