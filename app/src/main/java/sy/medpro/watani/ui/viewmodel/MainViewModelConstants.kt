package sy.medpro.watani.ui.viewmodel

// Wave5-C4 sidecar constants for MainViewModel.kt (frozen file,
// zero headroom). Values byte-identical to the literals replaced.
internal const val SHARING_STOP_TIMEOUT_MS = 5000L
internal const val BACK_STACK_MAX_ENTRIES = 24
internal const val SHARD_SWEEP_PARALLELISM = 4
internal const val ARABIC_BLOCK_START = 0x0600
internal const val ARABIC_BLOCK_END = 0x06FF
/** 1.2.77 (lag fix 4): a download-progress state update is emitted
 * only when progress moved at least this much (or the final 100%),
 * or at least [DOWNLOAD_PROGRESS_MIN_INTERVAL_MS] elapsed since
 * the last emit — the copy loop reports per 8 KB chunk (~1,400
 * reports for one subject), and every report used to rewrite the
 * whole uiStateFlow and re-evaluate the composed screens. */
internal const val DOWNLOAD_PROGRESS_MIN_STEP = 0.01f
internal const val DOWNLOAD_PROGRESS_MIN_INTERVAL_MS = 200L
