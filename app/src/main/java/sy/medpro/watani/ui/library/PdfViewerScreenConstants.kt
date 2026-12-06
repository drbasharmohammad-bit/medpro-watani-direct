package sy.medpro.watani.ui.library

// Wave5-C4 sidecar constants for PdfViewerScreen.kt (frozen file, zero
// headroom). Values byte-identical to the literals replaced; the two
// delay constants are Long because delay() takes Long (the source
// literals adapted implicitly).
internal const val ZOOM_PAN_THRESHOLD = 1.01f
internal const val MAX_ZOOM = 4f
internal const val BAR_AUTO_HIDE_MS = 3000L
internal const val SEARCH_DEBOUNCE_MS = 300L
internal const val RECENTS_CAP = 12
internal const val PERCENT_FACTOR = 100
internal const val HIGHLIGHT_SNIPPET_MAX_CHARS = 80
internal const val REMAINING_PAGES_PLURAL_MIN = 3
internal const val REMAINING_PAGES_PLURAL_MAX = 10
internal const val HIGHLIGHT_FILL_ALPHA = 0.45f
internal const val SEARCH_HIT_ALPHA = 0.55f
internal const val HIGHLIGHT_DIM_ALPHA = 0.35f
internal const val DIALOG_WIDTH_FRACTION = 0.8f
internal const val SHEET_WIDTH_FRACTION = 0.9f

// C1 file-length split (1.2.75): the reader constants + text-layer
// state moved verbatim from PdfViewerScreen.kt (same package).

/** Hard cap on simultaneously held page bitmaps (build 1.2.37):
 * the cache keeps the visible pages ±1 plus at most one
 * zoom-resolution replacement per visible page — never more
 * than this many bitmaps alive; eviction always recycles.
 * (1.2.52: the cap rose from 4 to 6 because the vertical stack
 * legitimately shows more pages at once than the old pager —
 * a tall page plus parts of both neighbours, with one more
 * composed beyond each edge. The per-bitmap pixel budgets are
 * unchanged, so the worst case grows by the same pages the
 * student can actually see.) */
internal const val READER_MAX_CACHED_BITMAPS = 6

/** Fallback page size (A4 points) for a page whose size the
 * engine could not report — layout only; the render itself
 * always uses the page's real size (build 1.2.52). */
internal const val DEFAULT_PAGE_WIDTH_PT = 595
internal const val DEFAULT_PAGE_HEIGHT_PT = 842

/** The seam between stacked pages in the vertical reader
 * (build 1.2.52): enough to read as a page boundary while
 * scrolling, never a layout band. */
internal const val READER_PAGE_GAP_DP = 6

/** Settle delay before a zoom level earns its hi-res re-render
 * (1.2.46): pinch movements stream zoom values continuously, and
 * only the level the student actually stops at is rendered. */
internal const val READER_HIRES_DEBOUNCE_MS = 250L

/** How long the "drag over the words themselves" hint stays in
 * the highlight panel after a selection matched nothing
 * (1.2.50). */
internal const val SELECTION_MISS_HINT_MS = 2500L

/**
 * Whether the book's text layer — the extracted words that
 * search and yellow text highlighting run on — is still
 * extracting, ready, or absent (1.2.50). Before this the two
 * non-ready states were the same null: the highlight pen
 * simply did not exist while extraction ran (or after it
 * failed), with no explanation to the student.
 */
enum class TextLayerState { LOADING, READY, UNAVAILABLE }
