package sy.medpro.watani.data

import java.io.File

/**
 * The fetch half of section staging, moved verbatim out of
 * [WataniSectionDownloadRepository] (D16-C2 TooManyFunctions
 * discipline, D16-A/B pattern) as same-package extension
 * functions — every call site keeps its receiver shape. The
 * bodies call the Batch 5.1 extraction children in
 * WataniRepositorySections.kt through [WataniSectionDownloadRepository.host],
 * exactly as they called them on the host before the move.
 */

    /**
     * The fetch half of staging: device gate, gateway/Pages request
     * (Range-resumed against the temp file), auth/status checks and
     * the body copy into [tempFile]. Failures are the historical
     * download failures, unchanged; exceptions propagate to the
     * caller's catch (which wraps them, M3).
     *
     * D16-C2: private -> internal extension on
     * WataniSectionDownloadRepository (call site: stageSectionDownload
     * in WataniSectionDownloadRepository.kt, a different file).
     */
internal fun WataniSectionDownloadRepository.fetchSectionToTemp(
        path: String,
        entry: ManifestFileEntry,
        tempFile: File,
        onProgress: (Float) -> Unit
    ): Result<Unit> {
        // M8: device-integrity gate at the restricted-download entry.
        // Blocked devices never reach the gateway (and never get a
        // partial file to keep). 1.2.47: the gate guards content that
        // requires activation — the free-bank subjects are free
        // content and download without it, like any free section.
        val gateFailure = if (WorkerActivationApi.requiresActivation(context, path)) {
            val gate = sy.medpro.watani.ui.security.RestrictedContentGate.check(context)
            // 1.2.67: a gate refusal is a decision, not network
            // weather — marked terminal so SectionDownloadRetry
            // never retries it (message text unchanged).
            if (gate.allowed) null else TerminalSectionFetchException(
                gate.userMessage ?: "المحتوى المحمي غير متاح على هذا الجهاز."
            )
        } else {
            null
        }
        // Private-test builds (1.2.73-private): section files in
        // TEST_CONTENT_HOST_PREFIXES are fetched straight from the
        // test content host — plain GET, no gateway, no token — so
        // the owner can verify re-published content (explanations,
        // spelling fixes) staged on the test host without touching
        // live content. The device-integrity gate above still
        // applies; the branch runs BEFORE contentRequest, so a test
        // fetch never spends a token refresh and never fails for
        // want of a token. Production builds (TEST_CONTENT_HOST
        // blank) get null here and the normal path below runs
        // unchanged.
        if (gateFailure == null) {
            testContentRequest(path)?.let { testRequest ->
                return executeSectionFetch(
                    path, entry, tempFile, testRequest, onProgress,
                    isTestHostFetch = true
                )
            }
        }
        // THE fetch-layer switch point (Team 1): restricted paths
        // (questions/, dawrat/, dawrat_jami3at/, uworld/,
        // explanations/, books/, library.json) are fetched via the
        // Worker gateway with the activation token; free paths keep
        // fetching directly from Pages, unchanged. Null = restricted
        // but no usable token -> activation prompt, never a direct fetch.
        val baseRequest = if (gateFailure == null) {
            WorkerActivationApi.contentRequest(context, path)
        } else {
            null
        }
        return when {
            gateFailure != null -> Result.failure(gateFailure)
            baseRequest == null -> Result.failure(
                // 1.2.67: terminal for the retry policy (no token
                // can appear by retrying) — message unchanged.
                TerminalSectionFetchException("هذا القسم يحتاج كود تفعيل — فعّل حسابك من نافذة التفعيل أولاً.")
            )
            else -> executeSectionFetch(path, entry, tempFile, baseRequest, onProgress)
        }
    }

    /**
     * Private-test builds only (flavor privateTest, 1.2.73-private):
     * builds the direct request for a section file the test content
     * host carries ([WataniRepository.TEST_CONTENT_HOST_PREFIXES] —
     * the Aleppo university files, the national subject banks, the
     * English banks and the national session files). Plain GET against
     * "$TEST_CONTENT_ORIGIN/v1/<path>", no gateway, no token: the
     * test host is a separate Pages project serving these files
     * publicly. Returns null on production builds
     * (TEST_CONTENT_HOST blank) and for every other path, so the
     * normal gateway/Pages route runs unchanged. The app only ever
     * requests files listed in the manifest, so a file the test
     * host does not carry is simply never requested.
     */
    private fun testContentRequest(path: String): okhttp3.Request? =
        // OkHttp percent-encodes the non-ASCII path segments
        // (Arabic file names, spaces) when parsing the URL string,
        // so no manual segment encoding is needed here.
        AppEndpoints.TEST_CONTENT_ORIGIN.takeIf { it.isNotBlank() }
            ?.takeIf { WataniRepository.TEST_CONTENT_HOST_PREFIXES.any { prefix -> path.startsWith(prefix) } }
            ?.let { origin -> okhttp3.Request.Builder().url("$origin/v1/$path").build() }

    /** Executes the built section request into [tempFile]:
     * Range resume, the 416 stale-range restart (detector fix b5:
     * a temp longer than a shrunk origin file restarts from zero
     * instead of looping on the same bad Range — the gateway now
     * passes 416 through instead of masking it as 502), then the
     * auth/status checks and the body copy. F-13: the response is
     * closed on EVERY exit path (use{}), including the early
     * 401/403 and HTTP-failure branches — an interrupted download
     * on a weak network must not leak connections or leave the
     * resume temp file unflushed.
     *
     * D16-C2: private -> internal extension on
     * WataniSectionDownloadRepository (call site: fetchSectionToTemp
     * in this file).
     */
@Suppress("LongParameterList") // 1.2.73-private: fetch params.
internal fun WataniSectionDownloadRepository.executeSectionFetch(
        path: String,
        entry: ManifestFileEntry,
        tempFile: File,
        baseRequest: okhttp3.Request,
        onProgress: (Float) -> Unit,
        isTestHostFetch: Boolean = false
    ): Result<Unit> {
        var request = baseRequest
        var authRetried = false
        while (true) {
            val (resp, existingBytes) = host.executeSectionFetchHeader(path, entry, tempFile, request)
            val authFailed = resp.code == WataniRepository.HTTP_UNAUTHORIZED ||
                resp.code == WataniRepository.HTTP_FORBIDDEN
            if (!authFailed || authRetried || isTestHostFetch) {
                val state = CopySectionBodyToTempState(resp, path, tempFile, existingBytes, entry)
                return host.executeSectionFetchException(resp, path, state, onProgress, isTestHostFetch)
            }
            // 401/403 on a live-looking token: force ONE renewal
            // and retry once before anything is wiped. Only a
            // proven revocation from the renewal itself wipes.
            resp.close()
            authRetried = true
            val needsActivation = WorkerActivationApi.requiresActivation(context, path) ||
                WorkerActivationApi.isActivated(context)
            if (needsActivation) {
                when (WorkerActivationApi.forceRefreshToken(context)) {
                    WorkerActivationApi.RefreshOutcome.REVOKED ->
                        return Result.failure(host.gatewayAuthFailure(context))
                    WorkerActivationApi.RefreshOutcome.UNAVAILABLE ->
                        return Result.failure(
                            Exception("تعذّر تجديد جلسة التفعيل الآن — تحقق من الاتصال وحاول مجددًا.")
                        )
                    WorkerActivationApi.RefreshOutcome.REFRESHED -> Unit
                }
            } else if (WorkerContentGate.forceRefreshFirebaseIdTokenBlocking() == null) {
                return Result.failure(
                    Exception("انتهت جلسة تسجيل الدخول — أعد تسجيل الدخول ثم حاول مجددًا.")
                )
            }
            request = WorkerActivationApi.contentRequest(context, path)
                ?: return Result.failure(
                    TerminalSectionFetchException("هذا القسم يحتاج كود تفعيل — فعّل حسابك من نافذة التفعيل أولاً.")
                )
        }
    }

    /** Streams a section response body into [tempFile], resuming
     * from [existingBytes] when the server answered 206 (A1: a 200
     * answer discards the partial temp and restarts from zero). */
internal fun WataniSectionDownloadRepository.copySectionBodyToTemp(
        state: CopySectionBodyToTempState,
        onProgress: (Float) -> Unit
    ): Result<Unit> {
        val (failure, ready) = host.copySectionBodyToTempException(state)
        return failure ?: host.copySectionBodyToTempFileOutputStream(state, ready!!, onProgress)
    }
