package sy.medpro.watani.security

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * The ONE network construction site (1.2.70 D12/C7, audit
 * finding 12): before this, the app built 6+ OkHttp clients with
 * divergent timeouts — sections 60/60 + a 120 s call cap, update
 * 30/120 with NO certificate pinning, the gateway 30/60/45, tips
 * 30/30/45, library booklets 30/60, Davidson 20 s raw, seasonal
 * 15/20 unpinned, and CoursesRepository on OkHttp's DEFAULTS
 * (10 s everything, unpinned) which cut slow catalog fetches.
 *
 * Four documented profiles replace the sprawl:
 *  - [Profile.INTERACTIVE]: short calls whose caller waits —
 *    gateway/activation traffic and small catalog fetches.
 *    30 s connect / 60 s read / 45 s whole-call cap.
 *  - [Profile.GENERAL]: the content repository's general-purpose
 *    fetchers (library index, HLS playlists/segments, subtitles,
 *    clips, booklet/media resumable fetch). 30 s connect / 60 s
 *    read / 120 s whole-call cap — the F2 discipline (cache audit
 *    1.2.45): a trickling caller-waiting fetch must resolve, never
 *    spin for minutes. NOT used for section downloads.
 *  - [Profile.DOWNLOAD]: file transfers. 30 s connect / 60 s read
 *    and NO whole-call cap — the read timeout is the stall
 *    detector (the AppUpdate discipline; a throttled multi-MB
 *    transfer may legitimately take many minutes). This profile
 *    is also where D9b's «no call cap on the section path» lives:
 *    the section-download path (and only it, in the repository)
 *    uses this profile.
 *  - [Profile.BACKGROUND]: small best-effort fetches (seasonal
 *    pack/config). 15 s connect / 20 s read / 45 s call cap.
 *
 * Every factory client carries the SPKI pinning
 * ([NetworkPinning]) — including the update and seasonal clients,
 * which previously had none. Clients are shared singletons per
 * profile (one connection pool per profile for the process).
 *
 * [moshi] is the single shared Moshi for the data/network
 * repositories (identical configuration everywhere before: a
 * bare KotlinJsonAdapterFactory build).
 */
object NetworkFactory {

    enum class Profile {
        INTERACTIVE,
        GENERAL,
        DOWNLOAD,
        BACKGROUND
    }

    val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    /**
     * Construction-identical twin of the reader's former bare
     * build (D-19): NO Kotlin factory — for types resolved
     * entirely by Moshi's built-in standard adapters (the
     * reader's bookmark `List<Int>`). Routing that lookup
     * through [moshi] would insert the reflective Kotlin
     * factory ahead of the built-ins in the lookup chain; the
     * bare twin keeps the resolution path exactly as it was.
     */
    val plainMoshi: Moshi = Moshi.Builder().build()

    private val interactiveClient: OkHttpClient by lazy {
        build(connectSeconds = 30, readSeconds = 60, callSeconds = 45)
    }

    private val generalClient: OkHttpClient by lazy {
        build(connectSeconds = 30, readSeconds = 60, callSeconds = 120)
    }

    private val downloadClient: OkHttpClient by lazy {
        build(connectSeconds = 30, readSeconds = 60, callSeconds = 0)
    }

    private val backgroundClient: OkHttpClient by lazy {
        build(connectSeconds = 15, readSeconds = 20, callSeconds = 45)
    }

    fun client(profile: Profile): OkHttpClient = when (profile) {
        Profile.INTERACTIVE -> interactiveClient
        Profile.GENERAL -> generalClient
        Profile.DOWNLOAD -> downloadClient
        Profile.BACKGROUND -> backgroundClient
    }

    private fun build(
        connectSeconds: Long,
        readSeconds: Long,
        callSeconds: Long
    ): OkHttpClient = NetworkPinning.apply(
        OkHttpClient.Builder()
            .connectTimeout(connectSeconds, TimeUnit.SECONDS)
            .readTimeout(readSeconds, TimeUnit.SECONDS)
            .callTimeout(callSeconds, TimeUnit.SECONDS)
    ).build()
}
