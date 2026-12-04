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
        val gateFailure = if (WorkerActivationApi.requiresActivation(path)) {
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
internal fun WataniSectionDownloadRepository.executeSectionFetch(
        path: String,
        entry: ManifestFileEntry,
        tempFile: File,
        baseRequest: okhttp3.Request,
        onProgress: (Float) -> Unit
    ): Result<Unit> {
        val (resp, existingBytes) = host.executeSectionFetchHeader(path, tempFile, baseRequest)
        val state = CopySectionBodyToTempState(resp, path, tempFile, existingBytes, entry)
        return host.executeSectionFetchException(resp, path, state, onProgress)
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
