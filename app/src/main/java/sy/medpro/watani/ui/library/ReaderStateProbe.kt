package sy.medpro.watani.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Semantics tag of the reader state probe (D-03 test seam). */
const val READER_STATE_TAG = "readerStateProbe"

/** Whether the reader chrome (bars) is currently shown. */
val ReaderChromeVisibleKey = SemanticsPropertyKey<Boolean>("ReaderChromeVisible")

/** The reader's current page (0-based). */
val ReaderCurrentPageKey = SemanticsPropertyKey<Int>("ReaderCurrentPage")

/**
 * D-03 test seam (Wave 1): an invisible, zero-size, semantics-only
 * node that exists for the whole life of an open book and reports
 * the reader's chrome visibility and current page as semantics
 * properties.
 *
 * Why it exists — diagnosed from CI run 47018368460, where the
 * split reader gate passed (a) open+render and (b) scroll+advance
 * but (c) chrome reveal failed at its AUTO-HIDE step: the «صفحة»
 * text needle the old test inferred chrome state from also
 * matches nodes that are NOT the chrome (the per-page
 * «جارٍ تجهيز الصفحة…» placeholder lives outside the bars), so
 * text-node presence/absence cannot prove chrome state either
 * way. This probe reports the state itself; the gate asserts
 * through it. It renders nothing and intercepts nothing.
 */
@Composable
internal fun ReaderStateProbe(showBars: Boolean, currentPage: Int) {
    Box(
        Modifier
            .size(0.dp)
            .testTag(READER_STATE_TAG)
            .semantics {
                this[ReaderChromeVisibleKey] = showBars
                this[ReaderCurrentPageKey] = currentPage
            }
    )
}
