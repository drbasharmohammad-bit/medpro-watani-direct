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
 *    A sync covers ONE tool only — opening a tool never downloads
 *    the other three (116 files at once neared the gateway's
 *    small-files rate limit and failed silently).
 * 3. Everything downloaded works fully OFFLINE afterwards — the
 *    token is for downloading only, never for opening a case.
 * 4. Case images (radiology main/annotated, forensic figures) are
 *    downloaded in the same sync, best-effort: a failed image
 *    never fails the sync or blocks play, and [imageFile] stays
 *    as the on-demand fallback.
 * 5. A failed case download is SURFACED in [SyncResult.error] —
 *    never a silent empty list. Local copies stay playable and
 *    the next sync retries only what is missing.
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
            for (parsed in file.path?.let { loadLocalCases(it) }.orEmpty()) {
                if (ToolsContent.validateCase(parsed).isEmpty()) out.add(parsed)
            }
        }
        return out.sortedBy { it.number ?: Int.MAX_VALUE }
    }

    /**
     * Cases in one local index file: a single case, or every case
     * of a bundle file (audio cases ship as one bundle — see
     * [ToolCaseBundleDto]). A bundle is recognised by its `cases`
     * array; a plain case file has none.
     */
    fun loadLocalCases(serverPath: String): List<ToolCaseDto> {
        val file = localFile(serverPath)
        val text = if (file.exists()) {
            runCatching { file.readText() }.getOrNull()
        } else {
            null
        }
        return when {
            text == null -> emptyList()
            else -> ToolsContent.parseBundle(text)
                ?: listOfNotNull(ToolsContent.parseCase(text))
        }
    }

    /**
     * Sync ONE tool: index + that tool's changed case files +
     * their images (best-effort), reporting [onProgress] as
     * (done, total) files. Safe to call on every tool open.
     * [SyncResult.downloaded] counts case files; image outcomes
     * only move the progress bar. A case failure always sets
     * [SyncResult.error] — never a silent empty list.
     */
    suspend fun sync(
        tool: NewToolKind,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): SyncResult = withContext(Dispatchers.IO) {
        val indexBytes = fetchBytes(ToolsContent.INDEX_PATH, useContentToken = true)
        if (indexBytes == null) {
            onProgress(0, 0)
            return@withContext SyncResult(
                indexFetched = false, downloaded = 0,
                failed = emptyList(),
                totalCases = toolCaseCount(loadLocalIndex(), tool),
                error = "تعذّر جلب الفهرس — تُستخدم النسخة المحلية"
            )
        }
        val remote = ToolsContent.parseIndex(String(indexBytes, Charsets.UTF_8))
        if (remote == null) {
            onProgress(0, 0)
            return@withContext SyncResult(
                indexFetched = false, downloaded = 0,
                failed = emptyList(),
                totalCases = toolCaseCount(loadLocalIndex(), tool),
                error = "فهرس غير صالح"
            )
        }
        syncTool(tool, remote, indexBytes, onProgress)
    }

    private fun toolCaseCount(index: ToolsIndexDto?, tool: NewToolKind): Int =
        index?.tools?.get(tool.key)?.files?.size ?: 0

    /** Case files first, then their images; progress covers both. */
    private suspend fun syncTool(
        tool: NewToolKind,
        remote: ToolsIndexDto,
        indexBytes: ByteArray,
        onProgress: (done: Int, total: Int) -> Unit
    ): SyncResult {
        val localSha = ToolsContent.localShaMap(loadLocalIndex()) { path ->
            localFile(path).exists()
        }
        val prefix = "tools/${tool.key}/"
        val wanted = ToolsContent.planSync(remote, localSha)
            .filter { it.path?.startsWith(prefix) == true }
        // Images of cases already on disk are known up front; a
        // first sync learns the rest only after its cases land,
        // so the total can grow once — done never goes backwards.
        var total = wanted.size + collectAssetJobs(remote, tool).size
        onProgress(0, total)
        val failed = mutableListOf<String>()
        var downloaded = 0
        var done = 0
        for (file in wanted) {
            if (downloadOne(file)) {
                downloaded++
            } else {
                file.path?.let { failed.add(it) }
            }
            done++
            onProgress(done, total)
        }
        // The new index is stored even when some files failed: it
        // lists the files we already have, so the next sync only
        // retries the rest — and the old files stay playable.
        writeAtomically(indexFile(), indexBytes)
        val assetJobs = collectAssetJobs(remote, tool)
        total = wanted.size + assetJobs.size
        onProgress(done, total)
        for (job in assetJobs) {
            // Best-effort: a missing asset never fails the sync; the
            // case screen offers an on-demand retry for its audio.
            downloadOne(ToolsIndexFileDto(null, job.path, job.sha256, null))
            done++
            onProgress(done, total)
        }
        return SyncResult(
            indexFetched = true, downloaded = downloaded,
            failed = failed, totalCases = toolCaseCount(remote, tool),
            error = if (failed.isEmpty()) {
                null
            } else {
                "تعذّر تنزيل ${failed.size} قضية — تحقق من الاتصال وحاول مجدداً"
            }
        )
    }

    private data class AssetJob(val path: String, val sha256: String?)

    /**
     * Assets this tool's local cases reference that are not on
     * disk yet (or whose sha256 differs): case images and, for
     * audio cases, the narration MP3 — all downloaded in the same
     * sync so every case then works fully offline. Explicitly
     * not-downloaded images (`downloaded == false` — the server
     * has no such file) are skipped, never fetched blindly.
     */
    private fun collectAssetJobs(
        remote: ToolsIndexDto,
        tool: NewToolKind
    ): List<AssetJob> {
        val jobs = mutableListOf<AssetJob>()
        val files = remote.tools?.get(tool.key)?.files.orEmpty()
        for (file in files) {
            for (parsed in file.path?.let { loadLocalCases(it) }.orEmpty()) {
                if (ToolsContent.validateCase(parsed).isEmpty()) {
                    jobs.addAll(assetJobsForCase(parsed))
                }
            }
        }
        return jobs.groupBy { it.path }.values
            .map { group -> group.firstOrNull { it.sha256 != null } ?: group.first() }
            .filter { assetNeedsDownload(it) }
    }

    private fun assetJobsForCase(c: ToolCaseDto): List<AssetJob> {
        val jobs = mutableListOf<AssetJob>()
        for (image in listOfNotNull(c.image, c.annotatedImage)) {
            val path = image.file
            if (!path.isNullOrBlank() && image.downloaded != false) {
                jobs.add(AssetJob(path, image.sha256))
            }
        }
        for (image in c.images.orEmpty()) {
            val path = image.file
            if (!path.isNullOrBlank() && image.downloaded != false) {
                jobs.add(AssetJob(path, image.sha256))
            }
        }
        val audioPath = c.audio?.file
        if (!audioPath.isNullOrBlank()) {
            jobs.add(AssetJob(audioPath, c.audio?.sha256))
        }
        return jobs
    }

    private fun assetNeedsDownload(job: AssetJob): Boolean {
        val local = localFile(job.path)
        val sha = job.sha256
        return when {
            !local.exists() -> true
            sha == null -> false
            else -> runCatching { ToolsContent.sha256Hex(local.readBytes()) }
                .getOrNull() != sha
        }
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

    /** The local narration file when present with a matching sha256, else null. */
    fun localAudioFile(audio: ToolAudioDto): File? {
        val local = audio.file?.let { localFile(it) }?.takeIf { it.exists() }
        val shaOk = local != null && (audio.sha256 == null ||
            runCatching { ToolsContent.sha256Hex(local.readBytes()) }.getOrNull() == audio.sha256)
        return if (shaOk) local else null
    }

    /**
     * A case narration, on demand (audioCasesTool): the local file
     * when its sha256 matches, otherwise downloaded through the
     * gateway and verified before it is kept. Null means the audio
     * could not be fetched — the screen says so and offers retry,
     * never a dead player. The transcript stays readable either way.
     */
    suspend fun audioFile(audio: ToolAudioDto): File? = withContext(Dispatchers.IO) {
        localAudioFile(audio)?.let { return@withContext it }
        val serverPath = audio.file ?: return@withContext null
        val bytes = fetchBytes(serverPath, useContentToken = true) ?: return@withContext null
        if (audio.sha256 != null && ToolsContent.sha256Hex(bytes) != audio.sha256) {
            return@withContext null
        }
        val local = localFile(serverPath)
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
