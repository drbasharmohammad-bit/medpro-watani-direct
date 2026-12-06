package sy.medpro.watani.ui.library

import com.squareup.moshi.JsonAdapter

/**
 * Highlight export (1.2.75, P1-2): the student's highlights of one
 * book as shareable text or JSON, through ACTION_SEND. The text form
 * is the human one (page + colour label + note + snippet, one block
 * per highlight); the JSON form is the machine one (the stored DTOs
 * verbatim, so an export re-imports cleanly through the same
 * adapter the reader persists with). Both builders are pure so the
 * exact shared wording is unit-testable; the share intent itself
 * lives in the dialogs file, next to the button that fires it.
 */
object ReaderHighlightExport {

    /** The text form: a header line plus one block per highlight. */
    fun formatText(bookTitle: String, highlights: List<TextHighlightDto>): String {
        val out = StringBuilder()
        out.append("تظليلاتي من كتاب: ").append(bookTitle).append('\n')
        out.append("عدد التظليلات: ").append(highlights.size).append('\n')
        val sorted = highlights.sortedWith(compareBy({ it.page }, { it.text }))
        for (h in sorted) {
            out.append('\n')
                .append("— الصفحة ").append(h.page + 1)
                .append(" • ").append(HighlightColor.label(h.color)).append('\n')
                .append(h.text).append('\n')
            if (!h.note.isNullOrBlank()) {
                out.append("ملاحظتي: ").append(h.note.trim()).append('\n')
            }
        }
        return out.toString().trimEnd()
    }

    /** The JSON form: the DTO list through the reader's own
     * adapter (null adapter = no JSON export, the caller falls
     * back to the text form). */
    fun formatJson(
        adapter: JsonAdapter<List<TextHighlightDto>>?,
        highlights: List<TextHighlightDto>
    ): String? {
        if (adapter == null) return null
        return try {
            adapter.toJson(highlights)
        } catch (_: Exception) {
            null
        }
    }
}
