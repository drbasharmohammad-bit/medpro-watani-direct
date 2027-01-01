@file:Suppress("MagicNumber") // 1.2.106 download system
package sy.medpro.watani.data

import android.content.Context
import androidx.annotation.WorkerThread
import okhttp3.Request
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * D-16 (wave 5) split of [WorkerActivationApi]: the content-gate family —
 * restricted-path classification and the single gateway switch point
 * ([contentRequest] / [contentRequestForUrl]). Bodies moved verbatim from
 * WorkerActivationApi; the public surface is unchanged because
 * WorkerActivationApi keeps one-line delegates for every member that had
 * external callers. Activation state stays on WorkerActivationApi and is
 * reached through its qualified members (WORKER_BASE, client,
 * validTokenOrRefresh).
 */
// One contract — restricted-path classification plus the single
// gateway switch point; the gateway carries the mirror lists.
@Suppress("TooManyFunctions")
object WorkerContentGate {

    /**
     * THE gateway set: restricted prefixes under v1/ (contract) + the
     * exact library.json file. ONE set, shared by every classification
     * in this file (downloads, streaming, wipe inventory) — phase-3
     * hardening (Nov 2026) added "library/" so HLS playlists, segments
     * and SRT side-cars are fetched through the gateway with the
     * activation token like every other restricted path, in downloads
     * (WataniRepository) and in streaming (GatewayHlsDataSource) alike.
     * The gateway (watani-api) carries the mirror-image prefix in its
     * own RESTRICTED_PREFIXES; the two lists are one contract and must
     * change together.
     */
    private val RESTRICTED_PREFIXES = listOf(
        "questions/",
        "questions_en/",
        "dawrat/",
        "dawrat_jami3at/",
        "uworld/",
        "explanations/",
        "books/",
        "library/",
        // Standalone per-dawra files (1.2.32): the same R2-mirrored
        // restricted class as questions/ — the gateway's
        // RESTRICTED_PREFIXES gained the same entry in the same round.
        "dawrat_sessions/",
        // ─── GATING 1.2.83 (APP_CHANGE_SPEC §1) — mirror of the
        // gateway's GATEWAY_PREFIXES. These prefixes were gateway-
        // served since Stage A; 1.2.83 routes them through the
        // gateway in the app too, so the app never fetches them
        // directly from Pages again.
        "davidson/",
        "firstaid/",
        "wadih/",
        "uworlden/",
        // Full prefix (replaces the media/-only carve-out below):
        // the 14 uwenrich/*.json indexes move behind the gateway too.
        "uwenrich/",
        "booklets/",
        "concept-images/",
        "auscultation/",
        "anki/",
        "tips/",
        // 1.2.83 — the four new server-driven tools live here
        // (tools/index.json + case files + radiology images).
        "tools/",
        // 1.2.116 ROOT FIX: «ادرس مع MEDBOSS» files live ONLY
        // on R2 behind the gateway (gateway GATEWAY_PREFIXES
        // gained 'medboss/' on 2026-12-27), but this mirror list
        // never gained it — so contentRequest sent every
        // medboss/… fetch straight to Pages, which 404s (the
        // files are not Pages assets), and the section hung on
        // «جارٍ تجهيز القسم…» through 6 retries x2 attempts on
        // every open with no local copy. Same treatment as
        // questions/: free mode opens it to any signed-in
        // student, paid mode to activated only.
        "medboss/"
    )

    /**
     * Restricted exact files (APP_CHANGE_SPEC §1): the section
     * indexes that are the map to restricted content — they go
     * through the gateway exactly like the prefixes above.
     */
    private val RESTRICTED_EXACT_FILES = listOf(
        "concepts.json", "uworld.json", "cases.json", "cases_de.json",
        "osce.json", "guide.json", "ddx.json", "reverse.json",
        "questions.json", "questions_en.json", "auscultation.json",
        "auscultation_ar.json", "ecg.json", "ecg_ptbxl.json", "osce_procedures.json",
        "dosing_drills.json", "courses.json", "parallel_questions.json"
    )

    // ------------------------------------------------------------------
    // THE switch point: restricted paths -> Worker gateway, free -> Pages.
    // ------------------------------------------------------------------

    /** Relative path under v1/ (leading "v1/" or "/" stripped). */
    fun normalizeRelativePath(path: String): String {
        var p = path.trim().trimStart('/')
        if (p.startsWith("v1/")) p = p.removePrefix("v1/")
        return p
    }

    fun isRestrictedPath(path: String): Boolean {
        val rel = normalizeRelativePath(path)
        var result = rel == "library.json"
        // The dawrat_sessions index file (1.2.32): restricted exact
        // file on the gateway side too (RESTRICTED_EXACT there).
        if (!result) result = rel == "dawrat_sessions.json"
        // 1.2.83 (§1): the restricted exact files (section indexes).
        if (!result) result = RESTRICTED_EXACT_FILES.contains(rel)
        if (!result) result = RESTRICTED_PREFIXES.any { rel.startsWith(it) }
        return result
    }

    /**
     * 1.2.83 — radiology is FREE FOREVER (owner order; the
     * Radiopaedia CC BY-NC-SA 3.0 licence forbids any paywall):
     * served to ANY signed-in student even if `payment_mode`
     * returns to `paid`. No activation check on radiology paths,
     * in the app or on the gateway (mirror rule there).
     */
    fun isFreeForeverPath(rel: String): Boolean =
        normalizeRelativePath(rel).startsWith("tools/radiology/")

    /**
     * True when opening/fetching [path] requires an ACTIVATION
     * (build 1.2.47, the doctor's free-subjects policy, extended
     * in 1.2.79): restricted paths are activation-gated EXCEPT
     * the paths a signed-in student may open with no activation
     * ([isFreeForSignedIn] — the free-bank subjects, the whole
     * app while `paymentMode` is 'free', and the national bank
     * inside the free-national window). Every consumer that used
     * to ask [isRestrictedPath] to decide "must this student be
     * activated?" asks this instead; the places that classify
     * content for STORAGE (encryption at rest) keep
     * [isRestrictedPath] — free files stay encrypted on the
     * device exactly like the rest of the bank.
     */
    fun requiresActivation(context: Context, path: String): Boolean {
        val rel = normalizeRelativePath(path)
        return isRestrictedPath(rel) && !isFreeForSignedIn(context, rel)
    }

    /**
     * True when a SIGNED-IN student may open [rel] with no
     * activation (1.2.79): a free-bank subject
     * ([FreeBankSubjects]), the whole app while the stored
     * payment mode is 'free' ([PaymentModeStore] — the gateway
     * enforces the same rule server-side), or a national-bank
     * path inside the free-national window ([FreeNationalStore]
     * + [FreeNationalWindow]). The fetch layer falls back to the
     * student's Firebase ID token for exactly these paths; a
     * signed-OUT student still gets no request (the free
     * subjects are for registered students, per the order).
     */
    fun isFreeForSignedIn(context: Context, rel: String): Boolean {
        val nationalOpen = FreeNationalStore.isActive(context) &&
            FreeNationalWindow.isNationalBankPath(rel)
        // 1.2.93: the supporting pack is part of the national
        // simulator for signed-in students — never gated on a
        // locally-stale window/payment snapshot (owner's phone:
        // its download failed although he was signed in). The
        // gateway mirror serves it to signed-in students too.
        return rel == "parallel_questions.json" ||
            isFreeForeverPath(rel) ||
            FreeBankSubjects.isFreeBankPath(rel) ||
            PaymentModeStore.isFree(context) || nationalOpen
    }

    private fun encodeRelativePath(rel: String): String =
        rel.split("/").joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }

    /**
     * Pure gateway URL builder (M1, unit-tested).
     *
     * The gateway REJECTS %2F before decoding (encoded-slash smuggling
     * guard), so the `path` query value MUST carry literal '/' separators
     * with only each SEGMENT percent-encoded. OkHttp's
     * `addQueryParameter("path", rel)` encodes '/' as %2F and is therefore
     * unusable here — every restricted path (all contain '/') would be
     * rejected 400. This builder concatenates the encoded segments
     * manually; see WorkerActivationApiUrlTest for the pinned behaviour.
     */
    fun buildGatewayUrl(rel: String): String {
        return "${WorkerActivationApi.WORKER_BASE}/v1/content?path=${encodeRelativePath(rel)}"
    }

    /**
     * Pure double-encoding guard (M9): after one decode, no segment may
     * still carry '%'. A remaining '%' means the input was double-encoded
     * (%252F -> %2F) or smuggles an encoded byte — reject, never fetch.
     */
    fun validateDecodedPath(decoded: String): Boolean {
        return decoded.split("/").none { it.contains('%') }
    }

    /**
     * Builds the request for a content file given its RAW relative path
     * under v1/ (e.g. "questions/foo.json", "books/x.pdf", "library.json").
     * Restricted paths go to GET {WORKER_BASE}/v1/content?path=... with
     * `Authorization: Bearer <token>`; free paths go directly to Pages.
     * Returns null ONLY when the path is restricted and no usable token
     * exists (expired + refresh failed, or never activated) — callers
     * must then show the activation prompt instead of fetching.
     * Exception (1.2.47, extended in 1.2.79): the free paths
     * ([isFreeForSignedIn] — the free-bank subjects, the whole
     * app while `paymentMode` is 'free', and the national bank
     * inside the free-national window) fall back to the signed-in
     * student's Firebase ID token when no activation token exists,
     * and return null only when signed out.
     *
     * Call only from a background thread: a restricted fetch with an
     * expired token performs one blocking refresh here.
     *
     * 1.2.70 M5 — DECISION (after reading every caller): the chain
     * stays SYNCHRONOUS and is now fenced with @WorkerThread instead
     * of being converted to suspend. Reason: the call graph is not
     * coroutine-shaped at its edges — GatewayHlsDataSource.open()
     * is a Media3 DataSource callback on a loader thread (it cannot
     * suspend), and WataniRepository's HLS fetchers
     * (hlsFetchText/hlsFetchBytes) are plain blocking functions on
     * IO threads by design. A suspend conversion would still need
     * exactly one runBlocking bridge at the HLS edge, i.e. the same
     * blocking call with extra machinery around it. So:
     * [firebaseIdTokenBlocking] is THE one documented synchronous
     * bridge in the app (time-bounded like googleIdToken), and
     * @WorkerThread on this function, [contentRequestForUrl] and
     * the bridge makes any future main-thread caller a lint error
     * instead of a silent freeze. Verified callers, all background:
     * WataniRepository (inside withContext(Dispatchers.IO) download
     * paths + the blocking HLS fetchers), ExplanationRepository
     * (IO fetch paths), GatewayHlsDataSource (Media3 loader thread).
     */
    @WorkerThread
    fun contentRequest(context: Context, rawRelativePath: String): Request? {
        val rel = normalizeRelativePath(rawRelativePath)
        var result: Request? = null
        var resolved = false
        if (!isRestrictedPath(rel)) {
            result = Request.Builder().url("${WataniApi.BASE_URL}${encodeRelativePath(rel)}").build()
            resolved = true
        }
        if (!resolved) {
            val token = WorkerActivationApi.validTokenOrRefresh(context)
            if (token != null) {
                result = Request.Builder()
                    .url(buildGatewayUrl(rel))
                    .header("Authorization", "Bearer $token")
                    .build()
                resolved = true
            }
        }
        // Free paths (1.2.47, extended in 1.2.79): no activation
        // token — a signed-in student's Firebase ID token is the
        // credential instead. The gateway's /v1/content accepts it
        // ONLY for the free paths (its own mirror lists); for
        // every other restricted path a missing activation token
        // still returns null here and the caller prompts. A
        // signed-OUT student gets null on free paths too: the free
        // subjects are for registered students, per the order.
        // 1.2.79: the same fallback now covers the whole app
        // while `paymentMode` is 'free' and the national bank
        // inside the free-national window ([isFreeForSignedIn]).
        if (!resolved && isFreeForSignedIn(context, rel)) {
            val idToken = firebaseIdTokenBlocking()
            if (idToken != null) {
                result = Request.Builder()
                    .url(buildGatewayUrl(rel))
                    .header("Authorization", "Bearer $idToken")
                    .build()
            }
        }
        return result
    }

    /**
     * Blocking Firebase ID-token read for [contentRequest]'s
     * free-bank branch — 1.2.70 M5: THE single documented
     * synchronous bridge of the request-building path (see the
     * decision note on [contentRequest]); do not add another
     * runBlocking to this path. (contentRequest is a
     * background-thread API; its restricted branch already blocks
     * on a token refresh.)
     * Time-bounded exactly like the suspending [googleIdToken]
     * (hotfix 1.2.34): a stalled refresh returns null and the
     * caller degrades to the sign-in/activation prompt at once.
     */
    /** Force-mints a fresh Firebase ID token after a 401 on the
     * free-for-signed-in route. Null when signed out / stalled. */
    @WorkerThread
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    internal fun forceRefreshFirebaseIdTokenBlocking(): String? {
        return try {
            val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                ?: return null
            kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.withTimeoutOrNull(15_000L) {
                    com.google.android.gms.tasks.Tasks.await(user.getIdToken(true)).token
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    @WorkerThread
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    internal fun firebaseIdTokenBlocking(): String? {
        return try {
            val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                ?: return null
            kotlinx.coroutines.runBlocking { WorkerGatewayTransport.googleIdToken(user) }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Same switch point for absolute content URLs (e.g. LibraryItem.fileUrl
     * values such as https://<content-host>/v1/books/...).
     * Pages /v1/ URLs are mapped to their relative path and routed above;
     * any other host is fetched directly, unchanged.
     *
     * @throws IllegalArgumentException with an Arabic message when the
     * URL is malformed: encoded slashes/backslashes in any RAW segment
     * (detector b7 — decoding first would turn %2F into a real
     * separator and build a gateway URL for a DIFFERENT file), or when
     * the decoded path still carries '%' in any segment (M9
     * double-encoding guard). Callers must NOT turn this into an
     * activation prompt: it is a malformed URL, not a missing token.
     */
    @WorkerThread
    // Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
    // carried from the host object’s T25 cover when this function left
    // WorkerActivationApi; a decode failure falls back to the raw remainder
    // and the M9 double-encoding guard still rejects it (fail-closed).
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    fun contentRequestForUrl(context: Context, absoluteUrl: String): Request? {
        if (!absoluteUrl.startsWith(WataniApi.BASE_URL)) {
            return Request.Builder().url(absoluteUrl).build()
        }
        val remainder = absoluteUrl.removePrefix(WataniApi.BASE_URL)
        // Detector fix (b7): reject encoded separators BEFORE decoding.
        require(
            remainder.split("/").none {
                it.contains("%2F", ignoreCase = true) || it.contains("%5C", ignoreCase = true)
            }
        ) { "رابط المحتوى غير صالح" }
        val decoded = try {
            URLDecoder.decode(remainder.replace("+", "%2B"), "UTF-8")
        } catch (_: Exception) {
            remainder
        }
        require(validateDecodedPath(decoded)) { "رابط المحتوى غير صالح" }
        return contentRequest(context, decoded)
    }

}
