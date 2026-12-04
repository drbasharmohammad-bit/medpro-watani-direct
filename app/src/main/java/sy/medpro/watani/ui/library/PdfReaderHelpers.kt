package sy.medpro.watani.ui.library

import kotlinx.coroutines.launch

// D16-G: reader display/chrome-timing helpers moved verbatim from
// PdfViewerScreen (Wave 5 / D-16); see PdfViewerHelpers.kt.

internal fun PdfOuterScope.cycleDisplayMode() {
    displayMode = when (displayMode) {
        "NORMAL" -> "WARM"
        "WARM" -> "NIGHT"
        else -> "NORMAL"
    }
    prefs.edit()
        .putString("reader_display_mode", displayMode)
        .putBoolean("reader_night_mode", displayMode == "NIGHT")
        .apply()
}

internal fun PdfOuterScope.scheduleHideBar() {
    hideBarJob?.cancel()
    // Suspended for the whole text-highlight session (1.2.38):
    // the bars carry the mode's exit and must never auto-hide
    // from under it.
    if (textHighlightMode) return
    hideBarJob = coroutineScope.launch {
        kotlinx.coroutines.delay(BAR_AUTO_HIDE_MS)
        showBars = false
    }
}

internal fun PdfOuterScope.resetHideBarTimer() {
    hideBarJob?.cancel()
    if (showBars) scheduleHideBar()
}

