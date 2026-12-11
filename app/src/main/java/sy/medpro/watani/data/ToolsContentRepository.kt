package sy.medpro.watani.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import sy.medpro.watani.security.NetworkFactory

/**
 * 1.2.83 — offline-first loader for the four server-driven tools
 * (tools-content-format §6).
 *
 * Protocol:
 * 1. Fetch `tools/index.json` through the gateway (content token
 *    first, activation/ID token fallback — never a direct Pages
 *    fetch for a restricted path).
 * 2. Compare sha256 per file with the local copies; download ONLY
 *    changed or missing files, verify each sha256, write atomically.
 * 3. Everything downloaded works fully OFFLINE afterwards — the
 *    token is for downloading only, never for opening a case.
 * 4. Radiology images are fetched ON DEMAND (never pre-downloaded
 *    as a batch); a failed image download never blocks play.
 * 5. Any fetch failure = keep the local copy, retry silently on
 *    the next online open. No error screen ever blocks a tool.
 * 6. 429: read Retry-After, exponential back-off, max 3 attempts
 *    per file (APP_CHANGE_SPEC §7).
 *
 * Storage: internal files dir `tools1283/` — index + one JSON per
 * case + radiology images. `tools/` server paths are stored
 * without the prefix (`forensic/01-….json`).
 */
// One cohesive offline-first loader (sync + fetch + images +
// atomic writes); splitting it would scatter one protocol.
@Suppress("TooManyFunctions")
class ToolsContentRepository(private val context: Context) {

    data class SyncResult(
        val indexFetched: Boolean,
        val downloaded: Int,
        val failed: List<String>,
        val totalCases: Int,
        val error: String?
    )

    data class ToolListState(
        val cases: List<ToolsIndexFileDto>,
        val localCases: Map<String, ToolCaseDto>
    )

    fun toolsDir(): File = File(context.filesDir, "tools1283")

    fun localFile(serverPath: String): File {
        val rel = serverPath.removePrefix("tools/")
        return File(toolsDir(), rel)
    }

    private fun indexFile(): File = File(toolsDir(), "index.json")

    fun loadLocalIndex(): ToolsIndexDto? {
        val file = indexFile()
        if (!file.exists()) return null
        return runCatching { ToolsContent.parseIndex(file.readText()) }.getOrNull()
    }

    fun loadLocalCase(serverPath: String): ToolCaseDto? {
        val file = localFile(serverPath)
        if (!file.exists()) return null
        return runCatching { ToolsContent.parseCase(file.readText()) }.getOrNull()
    }

    /** Cases of one tool that are playable offline right now. */
    fun listLocalCases(tool: NewToolKind): List<ToolCaseDto> {
        val files = loadLocalIndex()?.tools?.get(tool.key)?.files.orEmpty()
        val out = mutableListOf<ToolCaseDto>()
        for (file in files) {
            val parsed = file.path?.let { loadLocalCase(it) }
            if (parsed != null && ToolsContent.validateCase(parsed).isEmpty()) out.add(parsed)
        }
        return out.sortedBy { it.number ?: Int.MAX_VALUE }
    }

    /** Full sync: index + changed files. Safe to call on every tool open. */
    suspend fun sync(): SyncResult = withContext(Dispatchers.IO) {
        val indexBytes = fetchBytes(ToolsContent.INDEX_PATH, useContentToken = true)
        if (indexBytes == null) {
            val local = loadLocalIndex()
            val total = local?.tools?.values?.sumOf { it.files?.size ?: 0 } ?: 0
            return@withContext SyncResult(
                indexFetched = false, downloaded = 0,
                failed = emptyList(), totalCases = total,
                error = "تعذّر جلب الفهرس — تُستخدم النسخة المحلية"
            )
        }
        val remote = ToolsContent.parseIndex(String(indexBytes, Charsets.UTF_8))
            ?: return@withContext SyncResult(
                indexFetched = false, downloaded = 0,
                failed = emptyList(), totalCases = 0,
                error = "فهرس غير صالح"
            )
        val localIndex = loadLocalIndex()
        val localSha = ToolsContent.localShaMap(localIndex) { path ->
            localFile(path).exists()
        }
        val wanted = ToolsContent.planSync(remote, localSha)
        val failed = mutableListOf<String>()
        var downloaded = 0
        for (file in wanted) {
            if (downloadOne(file)) {
                downloaded++
            } else {
                file.path?.let { failed.add(it) }
            }
        }
        // The new index is stored even when some files failed: it
        // lists the files we already have, so the next sync only
        // retries the rest — and the old files stay playable.
        writeAtomically(indexFile(), indexBytes)
        val total = remote.tools?.values?.sumOf { it.files?.size ?: 0 } ?: 0
        SyncResult(
            indexFetched = true, downloaded = downloaded,
            failed = failed, totalCases = total, error = null
        )
    }

    /** One file: fetch, verify sha256, write atomically. False
     * means "keep the local copy, retry next sync" — never fatal. */
    private suspend fun downloadOne(file: ToolsIndexFileDto): Boolean {
        val path = file.path ?: return false
        val bytes = fetchBytes(path, useContentToken = true)
        val shaOk = bytes != null && (file.sha256 == null || ToolsContent.sha256Hex(bytes) == file.sha256)
        return shaOk && bytes != null && writeAtomically(localFile(path), bytes)
    }

    /**
     * A radiology image, on demand. Returns the local file when it
     * exists with a matching sha256 (from the case JSON); downloads
     * it through the gateway otherwise. Never throws; null means
     * «الصورة غير متاحة دون اتصال» — play continues without it.
     */
    suspend fun imageFile(image: ToolImageDto): File? = withContext(Dispatchers.IO) {
        val serverPath = image.file ?: return@withContext null
        val local = localFile(serverPath)
        if (local.exists() && image.sha256 != null) {
            val actual = runCatching {
                ToolsContent.sha256Hex(local.readBytes())
            }.getOrNull()
            if (actual == image.sha256) return@withContext local
        } else if (local.exists() && image.sha256 == null) {
            return@withContext local
        }
        val bytes = fetchBytes(serverPath, useContentToken = true) ?: return@withContext null
        if (image.sha256 != null && ToolsContent.sha256Hex(bytes) != image.sha256) {
            return@withContext null
        }
        if (!writeAtomically(local, bytes)) return@withContext null
        local
    }

    /**
     * One content fetch through the gateway. Content token first
     * (§5); on 401 the token is invalidated and the request is
     * retried once through [WorkerContentGate.contentRequest]
     * (activation token, or the Firebase ID token for free paths —
     * radiology is free for any signed-in student, always).
     * 429 honours Retry-After with exponential back-off (max 3).
     */
    suspend fun fetchBytes(serverPath: String, useContentToken: Boolean): ByteArray? {
        var attempt = 0
        var useToken = useContentToken
        var result: ByteArray? = null
        var retry = true
        while (attempt < MAX_FETCH_ATTEMPTS && retry) {
            attempt++
            val built = buildFetchRequest(serverPath, useToken)
            if (built == null) {
                retry = false
            } else {
                val (decision, bytes) = decideFetch(
                    executeFetch(built.request), attempt, built.usedContentToken
                )
                result = bytes
                when (decision) {
                    FetchDecision.DONE -> retry = false
                    FetchDecision.RETRY -> Unit
                    FetchDecision.RETRY_NO_TOKEN -> useToken = false
                }
            }
        }
        return result
    }

    /** What one fetch attempt means for the retry loop. */
    private enum class FetchDecision { DONE, RETRY, RETRY_NO_TOKEN }

    /** One attempt's outcome, translated to a loop decision. */
    private suspend fun decideFetch(
        outcome: FetchOutcome,
        attempt: Int,
        usedContentToken: Boolean
    ): Pair<FetchDecision, ByteArray?> {
        return when (outcome) {
            is FetchOutcome.Ok -> FetchDecision.DONE to outcome.bytes
            is FetchOutcome.Unauthorized -> {
                if (usedContentToken) {
                    ToolsContentToken.invalidate()
                    FetchDecision.RETRY_NO_TOKEN to null
                } else {
                    FetchDecision.DONE to null
                }
            }
            is FetchOutcome.RateLimited -> {
                if (attempt >= MAX_FETCH_ATTEMPTS) {
                    FetchDecision.DONE to null
                } else {
                    val waitMs = outcome.retryAfterMs
                        .coerceIn(MIN_RETRY_WAIT_MS, MAX_RETRY_WAIT_MS)
                    kotlinx.coroutines.delay(waitMs * attempt)
                    FetchDecision.RETRY to null
                }
            }
            is FetchOutcome.Failed -> FetchDecision.DONE to null
        }
    }

    private data class BuiltRequest(val request: Request, val usedContentToken: Boolean)

    private suspend fun buildFetchRequest(
        serverPath: String,
        useContentToken: Boolean
    ): BuiltRequest? {
        val tokenRequest = if (useContentToken) {
            ToolsContentToken.validToken(context)?.let { token ->
                BuiltRequest(
                    Request.Builder()
                        .url(WorkerContentGate.buildGatewayUrl(serverPath))
                        .header("Authorization", "Bearer $token")
                        .build(),
                    true
                )
            }
        } else {
            null
        }
        return tokenRequest
            ?: WorkerContentGate.contentRequest(context, serverPath)
                ?.let { BuiltRequest(it, false) }
    }

    private sealed interface FetchOutcome {
        data class Ok(val bytes: ByteArray) : FetchOutcome
        data object Unauthorized : FetchOutcome
        data class RateLimited(val retryAfterMs: Long) : FetchOutcome
        data object Failed : FetchOutcome
    }

    private fun executeFetch(request: Request): FetchOutcome {
        return try {
            val client = NetworkFactory.client(NetworkFactory.Profile.GENERAL)
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> {
                        val bytes = response.body?.bytes() ?: return FetchOutcome.Failed
                        FetchOutcome.Ok(bytes)
                    }
                    response.code == HTTP_UNAUTHORIZED || response.code == HTTP_FORBIDDEN ->
                        FetchOutcome.Unauthorized
                    response.code == HTTP_TOO_MANY_REQUESTS -> {
                        val retryAfterSec = response.header("Retry-After")
                            ?.toLongOrNull() ?: DEFAULT_RETRY_AFTER_SEC
                        FetchOutcome.RateLimited(retryAfterSec * MS_PER_SECOND)
                    }
                    else -> FetchOutcome.Failed
                }
            }
        } catch (_: Exception) {
            FetchOutcome.Failed
        }
    }

    private fun writeAtomically(target: File, bytes: ByteArray): Boolean {
        return try {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val MAX_FETCH_ATTEMPTS = 3
        const val MIN_RETRY_WAIT_MS = 1_000L
        const val MAX_RETRY_WAIT_MS = 60_000L
        const val DEFAULT_RETRY_AFTER_SEC = 30L
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_FORBIDDEN = 403
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val MS_PER_SECOND = 1_000L
    }
}
