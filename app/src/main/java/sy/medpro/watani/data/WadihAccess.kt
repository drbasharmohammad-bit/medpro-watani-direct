package sy.medpro.watani.data

/**
 * Build 1.2.73 (private update) — Wadih access rules,
 * mirroring [DavidsonAccess] exactly: the same owner
 * account, the same owner-only HIDDEN visibility, the same
 * entry decision, the same URL contract — only the track
 * ([DavTrack.WADIH]) and the section key differ. The Wadih
 * index and units use the identical Davidson schema, so the
 * Davidson DTOs parse them with no new DTOs.
 *
 * Lives in its own file (not DavidsonModels.kt) so that
 * file stays under the C1 800-line cap.
 */
@Suppress("TooManyFunctions") // 1.2.73-private: mirrors DavidsonAccess exactly (same 12 URL/gate helpers); splitting it would break the mirror.
object WadihAccess {

    /** The owner's sign-in email — the ONLY account that sees
     * the section while its switch is HIDDEN (same account
     * as Davidson). */
    const val OWNER_EMAIL = DavidsonAccess.OWNER_EMAIL

    /** Content base: `v1/wadih/` on the single content host —
     * the test host in the private build, the live host in
     * production. */
    val BASE_URL: String get() = DavTrack.WADIH.baseUrl

    fun isOwner(signedInEmail: String?): Boolean =
        DavidsonAccess.isOwner(signedInEmail)

    /**
     * Does the Wadih entry exist for this user at all? In the
     * HIDDEN state only the owner sees it; in every other state
     * the section exists for everyone.
     */
    fun isVisible(state: SwitchState, signedInEmail: String?): Boolean =
        state != SwitchState.HIDDEN || isOwner(signedInEmail)

    /** The live gate decision at the app's tab entry: the stored
     * switch state + the live activation + the signed-in email. */
    fun gateDecision(
        context: android.content.Context,
        isActivated: Boolean
    ): SectionSwitches.EntryDecision = entryDecision(
        SectionSwitchStore.state(context, SectionKey.WADIH),
        isActivated,
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
    )

    /** Is the live switch state HIDDEN right now? (The entry
     * point needs it to refuse silently instead of showing the
     * lock message.) */
    fun isHiddenNow(context: android.content.Context): Boolean =
        SectionSwitchStore.state(context, SectionKey.WADIH) == SwitchState.HIDDEN

    /** Entry decision for the Wadih section, owner-aware. */
    fun entryDecision(
        state: SwitchState,
        isActivated: Boolean,
        signedInEmail: String?
    ): SectionSwitches.EntryDecision {
        if (state == SwitchState.HIDDEN) {
            return if (isOwner(signedInEmail)) {
                SectionSwitches.EntryDecision.ALLOW
            } else {
                SectionSwitches.EntryDecision.LOCKED
            }
        }
        return SectionSwitches.entryDecision(state, isActivated)
    }

    fun indexUrl(lang: String): String = DavTrack.WADIH.indexUrl(lang)

    fun unitUrl(lang: String, unitId: String): String =
        DavTrack.WADIH.unitUrl(lang, unitId)

    /** The full URL of a figure image a Wadih block
     * references (base-relative `figs/chNN/…` paths resolve
     * against the Wadih base). */
    fun figureUrl(image: String?): String? = DavTrack.WADIH.figureUrl(image)

    /** The content-manifest key of a Wadih-base-relative
     * path. */
    fun manifestKey(baseRelativePath: String): String =
        DavTrack.WADIH.manifestKey(baseRelativePath)

    /** The content-manifest key of a figure image path. */
    fun figureManifestKey(image: String): String =
        DavTrack.WADIH.figureManifestKey(image)

    /** Cache-relative path of one unit file. */
    fun unitCachePath(lang: String, unitId: String): String =
        DavTrack.WADIH.unitCachePath(lang, unitId)

    fun indexCachePath(lang: String): String =
        DavTrack.WADIH.indexCachePath(lang)
}
