package sy.medpro.watani.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import sy.medpro.watani.BuildConfig

/**
 * In-app update download + install (build 1.2.28, doctor's order
 * 16 Nov 2026): the update-required screen carries a «تحميل التحديث
 * وتثبيته» button that downloads the new APK itself and hands it to
 * the system installer, which installs it OVER the current build —
 * same signing certificate, so no data is lost and no Telegram trip
 * is needed.
 *
 * Build 1.2.32 (doctor's Syria report, 20 Nov 2026): on Syrian
 * connections without a VPN the 21 MB download from the content
 * host never completed — and the old downloader made a bad link
 * fatal (default OkHttp timeouts, a 10 s read timeout, no resume,
 * no retry, the partial discarded on every attempt). The download
 * layer is now hardened and multi-address:
 *
 * - Generous timeouts (30 s connect / 120 s read, no overall call
 *   cap — a throttled 21 MB transfer may legitimately take many
 *   minutes; the read timeout still detects a dead stall).
 * - The partial download is KEPT (a `.part` file plus a small meta
 *   sidecar: URL + ETag + expected total) and resumed with
 *   `Range`/`If-Range`. A server that answers a range request with
 *   200 (the content host does exactly that today — verified) is
 *   handled by restarting that stream cleanly, never by appending
 *   a full body onto a partial; a 416 discards the stale partial.
 * - Automatic retries with exponential backoff (2 s → 30 s cap),
 *   four attempts per address, then the NEXT candidate address is
 *   tried: the config URL first when trustworthy, then the fixed
 *   content-host URL, then the GitHub release mirror of the live
 *   build — whichever address a student's network can actually
 *   reach completes the update.
 *
 * Trust model (unchanged in spirit since 1.2.28): the app only
 * ever STARTS a download from an https URL whose host is on
 * [ALLOWED_HOSTS] — a poisoned config can never point the
 * installer at a foreign file. Redirects after that first hop are
 * followed by OkHttp as usual (github.com release links redirect
 * to GitHub's own asset host); the pin is on the initial host,
 * exactly like a browser trusting the link it was given.
 *
 * Audit hardening (21 Nov 2026, SEC-N2 + SEC-C1): the initial-host
 * check now uses OkHttp's own URL parser and refuses userinfo
 * URLs, and — decisively — a completed download is handed to the
 * installer ONLY when its signing certificate matches the pinned
 * release certificate ([sy.medpro.watani.security.ApkSigningPin]);
 * a mismatch deletes the file. The host allowlist decides where a
 * download may START; the certificate decides what may INSTALL.
 *
 * Wave 5 cluster 5 batch 5.3: this object keeps the pure,
 * unit-tested helpers and the [PartMeta] sidecar type. The
 * stream/download family lives in [AppUpdateDownload], the trust
 * family in [AppUpdateTrust], and the install intents in
 * [AppUpdateInstall] (TooManyFunctions cure).
 */
object AppUpdate {
    // Wave5-C4: named constants (values byte-identical).
    private const val HTTP_PARTIAL_CONTENT = 206
    private const val BACKOFF_BASE_MS = 2000L
    private const val BACKOFF_CAP_MS = 30_000L
    private const val BACKOFF_MAX_SHIFT = 10


    /** The fixed update address on the content host; replaced in
     * place per release. */
    // 1.2.70 C8: derived from the single host source.
    const val FALLBACK_APK_URL = AppEndpoints.CONTENT_ORIGIN + "/apk/watani-latest.apk"

    /** GitHub release mirror of the live build (release asset on
     * the app repository — a different network path than the
     * content host, for networks where *.pages.dev is throttled).
     * 1.2.70 D1: the release tag is DERIVED from this build's own
     * versionName (BuildConfig is generated from the same
     * build.gradle.kts values the release ships with) — the mirror
     * can never again pin an old release the way the hand-written
     * v1.2.46 constant did while the tree built 1.2.69. */
    val GITHUB_APK_URL: String =
        AppEndpoints.GITHUB_RELEASES_BASE +
            "v${BuildConfig.VERSION_NAME}/watani-latest.apk"

    // 1.2.70 C8: the allowlist derives from the single host source.
    private val ALLOWED_HOSTS = AppEndpoints.UPDATE_ALLOWED_HOSTS

    /** Pure (unit-tested): only an https URL whose host is exactly
     * one of the trusted update hosts is installable.
     *
     * Audit fix (21 Nov 2026, SEC-N2): the host is now taken from a
     * real URL parse (OkHttp HttpUrl — the same parser the download
     * itself uses), not from string surgery. The old string split
     * read «github.com» out of `https://github.com:443@evil/…`
     * while OkHttp would have connected to the userinfo host
     * (evil). Any URL carrying userinfo (user@host) is refused
     * outright, and the compared host is the parser's host. */
    fun isApkUrlAllowed(url: String?): Boolean {
        val parsed = url?.trim().orEmpty().toHttpUrlOrNull()
        return parsed != null &&
            parsed.scheme == "https" &&
            parsed.username.isEmpty() && parsed.password.isEmpty() &&
            parsed.host in ALLOWED_HOSTS
    }

    /** Pure (unit-tested): the config value when it is trustworthy,
     * the fixed URL otherwise. */
    fun resolveApkUrl(configValue: String?): String =
        if (isApkUrlAllowed(configValue)) configValue!!.trim() else FALLBACK_APK_URL

    /** Pure (unit-tested): the ordered candidate addresses the
     * downloader tries until one completes — the trustworthy
     * config value first (the operator's chosen primary), then the
     * built-in addresses, de-duplicated. */
    fun candidateUrls(configValue: String?): List<String> {
        val out = mutableListOf<String>()
        if (isApkUrlAllowed(configValue)) out += configValue!!.trim()
        for (u in listOf(FALLBACK_APK_URL, GITHUB_APK_URL)) {
            if (u !in out) out += u
        }
        return out
    }

    /** Pure (unit-tested): where a kept partial may resume from.
     * A partial is only trusted when its length sits strictly
     * inside the expected total; a complete-looking, oversized or
     * total-less partial restarts from zero. */
    fun resumeOffset(partialLength: Long, expectedTotal: Long): Long =
        if (expectedTotal > 0 && partialLength in 1L until expectedTotal) {
            partialLength
        } else {
            0L
        }

    /** Pure (unit-tested): only a 206 answer may be appended to a
     * kept partial; a 200 means the server ignored the range and
     * is streaming the whole file again. */
    fun shouldAppend(responseCode: Int): Boolean = responseCode == HTTP_PARTIAL_CONTENT

    /** Pure (unit-tested): retry backoff — 2 s doubling to a 30 s
     * cap. */
    fun backoffMs(attempt: Int): Long =
        minOf(BACKOFF_BASE_MS shl attempt.coerceIn(0, BACKOFF_MAX_SHIFT), BACKOFF_CAP_MS)

    /** Pure (unit-tested): completion check at end of stream. */
    fun isComplete(downloaded: Long, total: Long): Boolean =
        if (total > 0) downloaded == total else downloaded > 0

    /** Pure (unit-tested): the total out of a `Content-Range:
     * bytes a-b/TOTAL` header; -1 when absent or malformed. */
    fun parseContentRangeTotal(header: String?): Long {
        val slash = header?.takeIf { it.isNotBlank() }?.lastIndexOf('/') ?: -1
        return if (slash < 0) {
            -1
        } else {
            header!!.substring(slash + 1).trim().toLongOrNull() ?: -1
        }
    }

    /** The kept partial's sidecar: which URL it belongs to, the
     * ETag it was started under, and the expected total. */
    data class PartMeta(val url: String, val etag: String, val total: Long)

    /** Pure (unit-tested): sidecar serialization (key=value lines). */
    fun encodeMeta(meta: PartMeta): String =
        "url=${meta.url}\netag=${meta.etag}\ntotal=${meta.total}\n"

    /** Pure (unit-tested): sidecar parsing; null on anything
     * incomplete or malformed (the partial is then discarded). */
    fun parseMeta(text: String?): PartMeta? {
        if (text.isNullOrBlank()) return null
        var url: String? = null
        var etag = ""
        var total: Long? = null
        for (line in text.lineSequence()) {
            val idx = line.indexOf('=')
            if (idx <= 0) continue
            when (line.substring(0, idx).trim()) {
                "url" -> url = line.substring(idx + 1).trim()
                "etag" -> etag = line.substring(idx + 1).trim()
                "total" -> total = line.substring(idx + 1).trim().toLongOrNull()
            }
        }
        val parsedUrl = url?.takeIf { it.isNotEmpty() }
        return if (parsedUrl != null && total != null) {
            PartMeta(parsedUrl, etag, total!!)
        } else {
            null
        }
    }

}

/** Pure (unit-tested): a downloaded APK may only be installed
 * when it is strictly NEWER than the installed build — the
 * signing certificate is identical across releases, so the cert
 * check alone cannot tell an old mirror file from an update
 * (1.2.70 D1). An unreadable archive version (0) never passes.
 * Declared as a top-level extension on the object (Wave-5
 * cluster-5 batch 5.3 detekt cure): it reads no object state,
 * and every call site is in this package, so all
 * `AppUpdate.isNewerThanInstalled(...)` calls resolve unchanged
 * while the object itself stays under the function-count gate. */
fun AppUpdate.isNewerThanInstalled(archiveVersionCode: Long, installedVersionCode: Long): Boolean =
    archiveVersionCode > 0L && archiveVersionCode > installedVersionCode
