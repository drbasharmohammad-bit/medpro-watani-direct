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
 *    as the on-demand fallback. Section narrations are ONE
 *    download (owner rule 2026-12-13, superseding
 *    audioDownloadOnFirstOpen): entering the English
 *    audio-cases section downloads all 8 packs (~70 MB) and
 *    entering the German section all 9 bundles (~172 MB),
 *    in the background through SectionAudioDownloads —
 *    resumable per file, sha256-verified, kept permanently,
 *    so every case then plays offline with no per-case
 *    wait. Opening a case mid-download waits for its own
 *    pack/bundle and extracts its slice offline
 *    ([audioFile] / [germanNarration]); the old per-case
 *    fetch remains only as the retry fallback. Content
 *    without pack fields (the old 30 separate MP3s) keeps
 *    the old path.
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
        val sorted = out.sortedBy { it.number ?: Int.MAX_VALUE }
        if (sorted.isNotEmpty()) localCasesCache[tool.key] = sorted
        return sorted
    }

    /** 1.2.93 flicker fix: the last parsed local list of [tool]
     * this process, for first-frame seeding; null until parsed
     * once. The normal sync still runs and replaces it. */
    fun peekLocalCases(tool: NewToolKind): List<ToolCaseDto>? =
        localCasesCache[tool.key]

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
     * disk yet (or whose sha256 differs): case images only.
     * Narration MP3s are deliberately excluded
     * (audioDownloadOnFirstOpen, see the class doc) — they are
     * fetched per case by [audioFile]. Explicitly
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
        // No audio job here: audioDownloadOnFirstOpen (class doc).
        return jobs
    }

    private fun assetNeedsDownload(job: AssetJob): Boolean {
        val local = localFile(job.path)
        val sha = job.sha256
        return when {
            !local.exists() -> true
            sha == null -> false
            else -> fileSha256Hex(local) != sha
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
            val actual = fileSha256Hex(local)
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
     * Cheap presence check for list badges (200 cases): the
     * extracted narration file exists with the expected size.
     * No sha256 read — full verification happens in
     * [localAudioFile] when the case opens.
     */
    fun hasLocalAudio(audio: ToolAudioDto): Boolean {
        val local = audioLocalTarget(audio) ?: return false
        val expected = audio.packLength ?: audio.size
        return local.exists() && (expected == null || local.length() == expected)
    }

    /** Where this narration lives on disk once downloaded. */
    private fun audioLocalTarget(audio: ToolAudioDto): File? =
        (audio.extractedFile ?: audio.file)?.let { localFile(it) }

    internal fun fileShaMatches(file: File, sha256: String?): Boolean =
        file.exists() && (sha256 == null || fileSha256Hex(file) == sha256)

    /** Streaming sha256 of a file on disk (packs/bundles are
     * hashed in chunks, never read whole); null on any IO failure. */
    internal fun fileSha256Hex(file: File): String? = runCatching {
        file.inputStream().use { ToolsContent.sha256Hex(it) }
    }.getOrNull()

    /** Only the [offset, offset+length) slice of a pack/bundle
     * file — the whole pack is never read for one case's audio.
     * Null when the range is invalid or the file is truncated. */
    private fun readFileSlice(file: File, offset: Long, length: Long): ByteArray? {
        val end = offset + length
        val invalid = offset < 0 || length <= 0 ||
            length > Int.MAX_VALUE || end > file.length()
        if (invalid) return null
        return runCatching {
            java.io.RandomAccessFile(file, "r").use { raf ->
                val slice = ByteArray(length.toInt())
                raf.seek(offset)
                raf.readFully(slice)
                slice
            }
        }.getOrNull()
    }

    /**
     * The local narration file when present with a matching
     * sha256, else null. For pack content a missing extracted
     * slice is first re-extracted from the local pack (no
     * network) when the pack is already on disk.
     */
    // Guard-clause chain: each return is one verified-or-null
    // exit of the pack extraction protocol.
    @Suppress("ReturnCount")
    suspend fun localAudioFile(audio: ToolAudioDto): File? =
        withContext(Dispatchers.IO) {
            val target = audioLocalTarget(audio) ?: return@withContext null
            if (fileShaMatches(target, audio.sha256)) return@withContext target
            val offset = audio.packOffset ?: return@withContext null
            val length = audio.packLength ?: return@withContext null
            val packFile = audio.file?.let { localFile(it) }
                ?: return@withContext null
            if (!packFile.exists()) return@withContext null
            val rawSlice = readFileSlice(packFile, offset, length)
                ?: return@withContext null
            val slice = ToolsContent.extractPackSlice(
                rawSlice, 0L, length, audio.sha256
            ) ?: return@withContext null
            if (writeAtomically(target, slice)) target else null
        }

    /**
     * A case narration, on demand (audioCasesTool): the local
     * file when its sha256 matches, otherwise fetched through
     * the gateway and verified before it is kept. Pack content
     * downloads the pack once (pack sha256 verified, kept for
     * the pack's other cases) and extracts this case's slice
     * atomically (slice sha256 verified). Null means the audio
     * could not be fetched — the screen says so and offers
     * retry, never a dead player. The transcript stays
     * readable either way.
     */
    // One protocol: local, old separate MP3, or pack+slice.
    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    suspend fun audioFile(audio: ToolAudioDto): File? = withContext(Dispatchers.IO) {
        localAudioFile(audio)?.let { return@withContext it }
        val serverPath = audio.file ?: return@withContext null
        // Owner rule 2026-12-13: the whole English section
        // downloads on section entry; opening a case
        // mid-download waits for ITS pack and extracts
        // offline instead of fetching the pack a second time.
        if (audio.packOffset != null &&
            SectionAudioDownloads.isDownloading(AudioSection.ENGLISH)
        ) {
            val packFile = localFile(serverPath)
            awaitSectionAudio(AudioSection.ENGLISH) { packFile.exists() }
            localAudioFile(audio)?.let { return@withContext it }
        }
        val bytes = fetchBytes(serverPath, useContentToken = true)
            ?: return@withContext null
        if (audio.packOffset == null || audio.packLength == null) {
            // Old separate-MP3 content: behaviour unchanged.
            if (audio.sha256 != null &&
                ToolsContent.sha256Hex(bytes) != audio.sha256
            ) {
                return@withContext null
            }
            val local = localFile(serverPath)
            if (!writeAtomically(local, bytes)) return@withContext null
            return@withContext local
        }
        // Pack: verify the whole pack, keep it, extract the slice.
        if (audio.packSha256 != null &&
            ToolsContent.sha256Hex(bytes) != audio.packSha256
        ) {
            return@withContext null
        }
        if (audio.packSize != null && bytes.size.toLong() != audio.packSize) {
            return@withContext null
        }
        writeAtomically(localFile(serverPath), bytes)
        val slice = ToolsContent.extractPackSlice(
            bytes, audio.packOffset, audio.packLength, audio.sha256
        ) ?: return@withContext null
        val target = audioLocalTarget(audio) ?: return@withContext null
        if (!writeAtomically(target, slice)) return@withContext null
        target
    }

    /** One German case narration: local MP3 + spoken German text. */
    data class GermanNarration(val file: File, val transcript: String)

    /**
     * German narration for [caseId], on first open
     * (audioDownloadOnFirstOpen): the index is fetched once and
     * cached; the case's slice is requested with a Range header
     * (~0.4 MB) and, when the gateway answers with the whole
     * bundle instead (or Range fails), the bundle is downloaded
     * once, sha256-verified, kept, and the slice extracted
     * atomically — either way the slice sha256 is verified and
     * the case then works fully offline. Null = not fetched
     * (offline first open / unknown id); the case itself stays
     * fully playable without narration.
     */
    suspend fun germanNarration(caseId: String): GermanNarration? =
        withContext(Dispatchers.IO) {
            var index = germanAudioIndex() ?: return@withContext null
            var entry = index.cases.orEmpty().firstOrNull { it.id == caseId }
            if (entry == null) {
                // Cached index may predate this case: refresh once.
                index = germanAudioIndex(forceRefresh = true)
                    ?: return@withContext null
                entry = index.cases.orEmpty().firstOrNull { it.id == caseId }
                    ?: return@withContext null
            }
            val transcript = entry.narrationText.orEmpty()
            val target = File(
                toolsDir(), "cases_de_audio/audio/$caseId.mp3"
            )
            if (fileShaMatches(target, entry.sha256)) {
                return@withContext GermanNarration(target, transcript)
            }
            // Owner rule 2026-12-13: the whole section downloads
            // on section entry; opening a case mid-download
            // waits for ITS bundle (bundles land in order) and
            // extracts offline — no competing whole-bundle
            // fetch, no silent wait: the player card shows
            // «عم يتحمّل الصوت» with the section progress.
            val bundleFile = entry.bundle?.let {
                localFile("tools/cases_de_audio/$it")
            }
            if (bundleFile != null && !bundleFile.exists()) {
                SectionAudioDownloads.start(context, AudioSection.GERMAN)
                awaitSectionAudio(AudioSection.GERMAN) { bundleFile.exists() }
            }
            val slice = germanSliceBytes(index, entry)
                ?: return@withContext null
            if (!writeAtomically(target, slice)) return@withContext null
            GermanNarration(target, transcript)
        }

    /** Cached German index; fetched (and kept) when missing or stale for the id. */
    @Suppress("ReturnCount")
    internal suspend fun germanAudioIndex(
        forceRefresh: Boolean = false
    ): GermanAudioIndexDto? {
        val local = localFile(GERMAN_AUDIO_INDEX_PATH)
        if (!forceRefresh && local.exists()) {
            runCatching { ToolsContent.parseGermanAudioIndex(local.readText()) }
                .getOrNull()?.let { return it }
        }
        val bytes = fetchBytes(GERMAN_AUDIO_INDEX_PATH, useContentToken = true)
            ?: return null
        val parsed = ToolsContent.parseGermanAudioIndex(
            String(bytes, Charsets.UTF_8)
        ) ?: return null
        writeAtomically(local, bytes)
        return parsed
    }

    /**
     * The verified narration slice for one German case: local
     * bundle first, then a Range request, then the whole bundle
     * (kept locally so its other cases extract offline).
     */
    // Guard-clause chain: local bundle, Range slice, whole
    // bundle fallback — each exit sha256-verified or null.
    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    private suspend fun germanSliceBytes(
        index: GermanAudioIndexDto,
        entry: GermanAudioCaseDto
    ): ByteArray? {
        val bundleName = entry.bundle ?: return null
        val start = entry.byteStart ?: return null
        val length = entry.byteLength ?: return null
        val bundlePath = "tools/cases_de_audio/$bundleName"
        val bundleFile = localFile(bundlePath)
        if (bundleFile.exists()) {
            readFileSlice(bundleFile, start, length)?.let { rawSlice ->
                ToolsContent.extractPackSlice(
                    rawSlice, 0L, length, entry.sha256
                )?.let { return it }
            }
        }
        val bundleSha = index.bundles.orEmpty()
            .firstOrNull { it.file == bundleName }?.sha256
        // Range first: only this case's ~0.4 MB when honoured.
        val ranged = fetchBytes(
            bundlePath, useContentToken = true,
            rangeHeader = "bytes=$start-${start + length - 1}"
        )
        if (ranged != null) {
            if (ranged.size.toLong() == length &&
                (entry.sha256 == null ||
                    ToolsContent.sha256Hex(ranged) == entry.sha256)
            ) {
                return ranged
            }
            // Gateway ignored Range and sent the whole bundle:
            // keep it and extract — no second download.
            if (bundleSha == null ||
                ToolsContent.sha256Hex(ranged) == bundleSha
            ) {
                ToolsContent.extractPackSlice(
                    ranged, start, length, entry.sha256
                )?.let { slice ->
                    writeAtomically(bundleFile, ranged)
                    return slice
                }
            }
        }
        val bundle = fetchBytes(bundlePath, useContentToken = true)
            ?: return null
        if (bundleSha != null &&
            ToolsContent.sha256Hex(bundle) != bundleSha
        ) {
            return null
        }
        val slice = ToolsContent.extractPackSlice(
            bundle, start, length, entry.sha256
        ) ?: return null
        writeAtomically(bundleFile, bundle)
        return slice
    }

    /**
     * One content fetch through the gateway. Content token first
     * (§5); on 401 the token is invalidated and the request is
     * retried once through [WorkerContentGate.contentRequest]
     * (activation token, or the Firebase ID token for free paths —
     * radiology is free for any signed-in student, always).
     * 429 honours Retry-After with exponential back-off (max 3).
     */
    suspend fun fetchBytes(
        serverPath: String,
        useContentToken: Boolean,
        rangeHeader: String? = null
    ): ByteArray? {
        var attempt = 0
        var useToken = useContentToken
        var result: ByteArray? = null
        var retry = true
        while (attempt < MAX_FETCH_ATTEMPTS && retry) {
            attempt++
            val built = buildFetchRequest(serverPath, useToken, rangeHeader)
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

    internal data class BuiltRequest(val request: Request, val usedContentToken: Boolean)

    internal suspend fun buildFetchRequest(
        serverPath: String,
        useContentToken: Boolean,
        rangeHeader: String? = null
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
        val built = tokenRequest
            ?: WorkerContentGate.contentRequest(context, serverPath)
                ?.let { BuiltRequest(it, false) }
        if (built == null || rangeHeader == null) return built
        return BuiltRequest(
            built.request.newBuilder().header("Range", rangeHeader).build(),
            built.usedContentToken
        )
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
        // Process-wide parsed local lists (1.2.93): screens are
        // rebuilt per entry and listLocalCases re-reads+re-parses
        // the bundle every time, behind an empty first frame.
        private val localCasesCache =
            java.util.concurrent.ConcurrentHashMap<String, List<ToolCaseDto>>()

        /** German narration index under the restricted tools/ prefix. */
        const val GERMAN_AUDIO_INDEX_PATH = "tools/cases_de_audio/index.json"
        const val MAX_FETCH_ATTEMPTS = 3
        const val MIN_RETRY_WAIT_MS = 1_000L
        const val MAX_RETRY_WAIT_MS = 60_000L
        const val DEFAULT_RETRY_AFTER_SEC = 30L
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_FORBIDDEN = 403
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val MS_PER_SECOND = 1_000L
        const val STREAM_BUFFER_BYTES = 64 * 1024
        const val SECTION_POLL_MS = 500L
    }
}
