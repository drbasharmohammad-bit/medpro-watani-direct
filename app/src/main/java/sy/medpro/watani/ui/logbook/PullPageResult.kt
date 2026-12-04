package sy.medpro.watani.ui.logbook

/** One pull page's verdict for the pull loop: [finished] stops
 * the paging, [aborted] reports the mid-flight account change. */
internal data class PullPageResult(
    val authFailed: Boolean,
    val finished: Boolean,
    val aborted: Boolean
)
