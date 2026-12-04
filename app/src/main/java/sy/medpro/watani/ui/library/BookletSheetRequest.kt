package sy.medpro.watani.ui.library

import sy.medpro.watani.data.LibraryItem

/** What the booklet sheet is showing: one video's linked booklet. */
data class BookletSheetRequest(
    val video: LibraryItem,
    val subjectName: String?,
    val bookletPath: String
)
