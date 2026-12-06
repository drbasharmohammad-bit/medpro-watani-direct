package sy.medpro.watani.ui.quiz

// Wave5-C4 sidecar constants for QuizScreen.kt (frozen file, zero
// headroom). Values byte-identical to the literals replaced.

internal const val PERCENT_FACTOR = 100
internal const val TICK_MILLIS = 1000L

// Alpha of a ruled-out (struck-through) option and its toggle icon.
internal const val RULED_OUT_ALPHA = 0.45f

// Background tint alpha of the explanation / zubda cards.
internal const val EXPLANATION_CARD_TINT_ALPHA = 0.45f

// Explanation reveal animation durations (ms).
internal const val EXPLANATION_EXPAND_MS = 280
internal const val EXPLANATION_COLLAPSE_MS = 200

// 1.2.75 universal resume: the scroll tracker's quiet period
// (ms) — a fling past many questions settles to one saved
// position instead of one disk write per question passed.
internal const val SCROLL_POSITION_DEBOUNCE_MS = 500L
