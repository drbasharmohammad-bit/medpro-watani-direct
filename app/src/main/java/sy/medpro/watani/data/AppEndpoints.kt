package sy.medpro.watani.data

/**
 * 1.2.70 C8: THE single source of every server host this app
 * talks to. Before this object, the content host was defined
 * independently in five places (WataniApi, CourseLogic,
 * DavidsonAccess ×2, AppUpdate, PrivacyConsent), the gateway
 * host in two (WorkerActivationApi, NetworkPinning), and the
 * update allowlist carried its own copies — a domain migration
 * had to touch 6–8 files, and one missed site would have kept
 * part of the app on the old host in silence.
 *
 * Every former definition now DERIVES from here (the public
 * constant names are unchanged, so no caller moved). A host
 * migration is now: edit this file, then re-pin (NetworkPinning
 * derives its hosts from here too; the SPKI pins themselves
 * still live there, next to the pinner they configure).
 *
 * Grep proof (main sources): the literals
 * `watani-content.pages.dev` and
 * `watani-api.drbasharmohammad.workers.dev` occur ONLY in this
 * file (test sources keep literal expectations on purpose —
 * they pin these derivations to the known values).
 */
object AppEndpoints {

    /** Content host (Cloudflare Pages): sections, explanations,
     * First Aid, Davidson, library, the update APK, the policy. */
    const val CONTENT_HOST = "watani-content.pages.dev"

    /** Content origin, no trailing slash. */
    const val CONTENT_ORIGIN = "https://$CONTENT_HOST"

    /** The versioned content root every content path hangs off. */
    const val CONTENT_V1_URL = "$CONTENT_ORIGIN/v1/"

    /** Activation/content gateway host (Cloudflare Worker). */
    const val WORKER_HOST = "watani-api.drbasharmohammad.workers.dev"

    /** Gateway base, no trailing slash (paths are appended). */
    const val WORKER_BASE = "https://$WORKER_HOST"

    /** Update mirror host (GitHub releases of the app repo). */
    const val GITHUB_HOST = "github.com"

    /** Release-asset directory the update mirror serves from. */
    const val GITHUB_RELEASES_BASE =
        "https://$GITHUB_HOST/drbasharmohammad-bit/medpro-watani-direct/releases/download/"

    /** Hosts an update download may START from (AppUpdate). The
     * signing certificate — not this list — decides what may
     * install; see AppUpdate's docs. */
    val UPDATE_ALLOWED_HOSTS: Set<String> = setOf(CONTENT_HOST, GITHUB_HOST)
}
