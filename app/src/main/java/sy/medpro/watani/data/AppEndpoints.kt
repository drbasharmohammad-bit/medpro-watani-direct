package sy.medpro.watani.data

import sy.medpro.watani.BuildConfig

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

    /**
     * Private-test content origin (flavor privateTest, build
     * 1.2.73-private): the full origin of the test content host —
     * "https://watani-test.pages.dev" on privateTest builds, "" on
     * production builds (BuildConfig.TEST_CONTENT_HOST is "" in the
     * production flavor). The section-fetch path reads this
     * explicitly (WataniRepository.testContentRequest); no other
     * path uses it.
     *
     * NOTE — why this is a separate val while CONTENT_HOST stays a
     * const: six other files pin the production host in `const val`
     * initializers (AppUpdate.FALLBACK_APK_URL, CoursesModels /
     * CourseLogic.CONTENT_ORIGIN, DavidsonModels.BASE_URL and
     * CONTENT_MANIFEST_URL, PrivacyConsent.OFFICIAL_POLICY_URL,
     * WataniApi.BASE_URL, NetworkPinning.CONTENT_HOST), and a
     * `const val` cannot derive from a non-const `val` — turning
     * CONTENT_HOST into a flavor-aware val would break compilation
     * of those files. So the production consts stay exactly as they
     * are and the test override lives here, read only where the
     * private build needs it. The manifest fetch therefore still
     * reads the LIVE manifest; the test loop still works because
     * the staged files are fetched from the test host and the
     * stale-manifest recovery in WataniRepository accepts a
     * well-formed file even when the manifest entry is old.
     */
    val TEST_CONTENT_ORIGIN: String
        get() = BuildConfig.TEST_CONTENT_HOST.trim().trimEnd('/')

    /**
     * Effective versioned content root for content that lives on
     * the test host in the private build (Wadih): the test host's
     * v1/ when a test host is configured, else the live
     * CONTENT_V1_URL. Production builds always get the live URL
     * (TEST_CONTENT_ORIGIN is "" there). Used by DavTrack.WADIH
     * so the private build fetches the Wadih course from the
     * test host (it exists only there) while production keeps
     * the live host.
     */
    val CONTENT_V1_URL_EFFECTIVE: String
        get() = if (TEST_CONTENT_ORIGIN.isNotBlank()) "$TEST_CONTENT_ORIGIN/v1/" else CONTENT_V1_URL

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
