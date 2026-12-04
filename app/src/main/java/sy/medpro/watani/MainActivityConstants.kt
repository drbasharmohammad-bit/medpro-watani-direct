package sy.medpro.watani

// Wave5-C4 sidecar constants for MainActivity.kt (frozen file, zero
// headroom). Values byte-identical to the literals replaced.
internal const val NANOS_PER_MILLI_L = 1_000_000L
internal const val ICON_RASTER_SIZE_PX = 240
internal const val Z_INDEX_LAYER_TOP = 30f
internal const val Z_INDEX_LAYER_PANEL = 10f
internal const val Z_INDEX_LAYER_BADGE = 9f
internal const val Z_INDEX_LAYER_CARD = 5f
internal const val TAB_FADE_IN_MS = 200
internal const val TAB_FADE_OUT_MS = 180

/** Bottom-bar badge counts render verbatim up to this cap, then as "99+". */
internal const val BADGE_COUNT_CAP = 99

/** 1.2.70 S4: non-critical post-entry network trips (FCM token
 * upload, referral fetch) wait this long after entry so they never
 * compete with the student's first interaction. */
internal const val DEFERRED_POST_ENTRY_MS = 4_000L
