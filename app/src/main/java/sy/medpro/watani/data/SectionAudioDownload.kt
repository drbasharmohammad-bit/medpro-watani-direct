package sy.medpro.watani.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sy.medpro.watani.security.NetworkFactory

/**
 * Owner rule 2026-12-13 — section audio is ONE download:
 * entering the German section or the English audio-cases
 * section starts downloading ALL of that section's narration
 * in the background, kept on the device, so every case then
 * plays offline with no per-case wait.
 *
 * German: 9 bundles (~171 MB) under tools/cases_de_audio/.
 * English: 8 packs (~70 MB) under tools/audio_cases/audio/.
 * The bundles/packs are the permanent cache; a case's slice
 * is extracted from its local bundle/pack on open (no
 * network), exactly as before.
 *
 * Resumable, never from zero: a completed bundle/pack is
 * sha256-verified and skipped forever; an interrupted file
 * keeps its `.part` and resumes with a Range request when
 * the server honours it (206). The content server currently
 * IGNORES Range (verified live 2026-12-13: Range bytes=0-1023
 * on bundle-01.mp3 answered 200 with the whole 19 MB), so an
 * interrupted file restarts that ONE file only — the rest of
 * the section is already on disk and is never re-fetched.
 *
 * Process-level: leaving the section (or opening a case)
 * never cancels the download; the state flow drives the
 * progress banner in the list and the fixed player card in
 * the case («عم يتحمّل الصوت»).
 */
enum class AudioSection { GERMAN, ENGLISH }

/** One bundle/pack file of a section download. */
data class SectionAudioFile(
    val serverPath: String,
    val sha256: String?,
    val sizeBytes: Long?
)

/** Live state of one section's download, for banner + player. */
data class SectionAudioState(
    val downloading: Boolean = false,
    val complete: Boolean = false,
    val failed: Boolean = false,
    val doneFiles: Int = 0,
    val totalFiles: Int = 0,
    val doneBytes: Long = 0L,
    val totalBytes: Long = 0L
) {
    val fraction: Float
        get() = sectionProgressFraction(doneBytes, totalBytes)
}

/** What an interrupted `.part` file should do with a reply. */
enum class ResumeAction { APPEND, RESTART, FAIL }

/**
 * Pure resume decision — unit-tested without a network.
 * 206 + existing bytes = append; 200 = the server ignored
 * Range and sent the whole file, restart this file only;
 * anything else keeps the `.part` for the next attempt.
 */
fun resumeAction(partBytes: Long, httpCode: Int): ResumeAction = when {
    httpCode == HTTP_PARTIAL_CONTENT && partBytes > 0L -> ResumeAction.APPEND
    httpCode == HTTP_OK -> ResumeAction.RESTART
    else -> ResumeAction.FAIL
}

/** Pure progress fraction, clamped; unknown total = 0. */
fun sectionProgressFraction(doneBytes: Long, totalBytes: Long): Float =
    if (totalBytes <= 0L) {
        0f
    } else {
        (doneBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    }

/**
 * Pure remaining-work plan — unit-tested: files already
 * complete (sha256-verified on disk) are never planned again,
 * so a re-entry after an interruption downloads only what is
 * missing. [completedPaths] are the verified files.
 */
fun sectionRemainingFiles(
    files: List<SectionAudioFile>,
    completedPaths: Set<String>
): List<SectionAudioFile> = files.filter { it.serverPath !in completedPaths }

/** Total bytes of a section's files (unknown sizes count 0). */
fun sectionTotalBytes(files: List<SectionAudioFile>): Long =
    files.sumOf { it.sizeBytes ?: 0L }

private const val HTTP_OK = 200
private const val HTTP_PARTIAL_CONTENT = 206
private const val PROGRESS_STEP_BYTES = 256L * 1024L

object SectionAudioDownloads {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val states = MutableStateFlow<Map<AudioSection, SectionAudioState>>(
        emptyMap()
    )
    val state: StateFlow<Map<AudioSection, SectionAudioState>> = states.asStateFlow()

    fun stateOf(section: AudioSection): SectionAudioState =
        states.value[section] ?: SectionAudioState()

    fun isDownloading(section: AudioSection): Boolean =
        stateOf(section).downloading

    /**
     * Start (or resume) the section download. Idempotent:
     * a running or verified-complete section is left alone.
     * Safe to call on every section entry — completed files
     * are skipped by sha256, so a finished section costs one
     * local index read and no network.
     */
    fun start(context: Context, section: AudioSection) {
        val current = stateOf(section)
        if (current.downloading || current.complete) return
        update(section) { it.copy(downloading = true, failed = false) }
        val appContext = context.applicationContext
        scope.launch { runDownload(appContext, section) }
    }

    /** Explicit retry after a failure (banner / player button). */
    fun retry(context: Context, section: AudioSection) {
        update(section) { it.copy(complete = false, failed = false) }
        start(context, section)
    }

    private suspend fun runDownload(context: Context, section: AudioSection) {
        val repository = ToolsContentRepository(context)
        val files = repository.sectionAudioFiles(section)
        if (files.isEmpty()) {
            // English before its cases bundle synced, or the
            // German index unreachable: not a failure of the
            // section — the next entry (after sync) retries.
            update(section) { it.copy(downloading = false) }
            return
        }
        val totalBytes = sectionTotalBytes(files)
        var doneFiles = 0
        var doneBytes = 0L
        update(section) {
            it.copy(
                totalFiles = files.size, totalBytes = totalBytes,
                doneFiles = 0, doneBytes = 0L
            )
        }
        for (file in files) {
            val fileBytes = file.sizeBytes ?: 0L
            var lastReported = 0L
            val ok = repository.downloadSectionFile(file) { partBytes ->
                if (partBytes - lastReported >= PROGRESS_STEP_BYTES ||
                    partBytes >= fileBytes
                ) {
                    lastReported = partBytes
                    val done = doneBytes + partBytes.coerceAtMost(fileBytes)
                    update(section) { it.copy(doneBytes = done) }
                }
            }
            if (!ok) {
                update(section) {
                    it.copy(
                        downloading = false, failed = true,
                        doneFiles = doneFiles, doneBytes = doneBytes
                    )
                }
                return
            }
            doneFiles++
            doneBytes += fileBytes
            update(section) {
                it.copy(doneFiles = doneFiles, doneBytes = doneBytes)
            }
        }
        update(section) {
            it.copy(
                downloading = false, complete = true, failed = false,
                doneFiles = files.size, doneBytes = totalBytes
            )
        }
    }

    private fun update(
        section: AudioSection,
        change: (SectionAudioState) -> SectionAudioState
    ) {
        states.update { map ->
            map + (section to change(map[section] ?: SectionAudioState()))
        }
    }
}

/**
 * Every bundle/pack file of a section (owner rule
 * 2026-12-13: one section download on first entry).
 * German reads its index (fetched once, cached); English
 * reads the packs referenced by the synced cases bundle —
 * empty until that sync lands, and the caller retries on
 * the next entry. Order is display order, so the first
 * cases' audio lands first.
 */
suspend fun ToolsContentRepository.sectionAudioFiles(
    section: AudioSection
): List<SectionAudioFile> = withContext(Dispatchers.IO) {
    when (section) {
        AudioSection.GERMAN -> {
            val index = germanAudioIndex()
                ?: return@withContext emptyList()
            index.bundles.orEmpty().mapNotNull { bundle ->
                bundle.file?.let { name ->
                    SectionAudioFile(
                        serverPath = "tools/cases_de_audio/$name",
                        sha256 = bundle.sha256,
                        sizeBytes = bundle.bytes
                    )
                }
            }
        }
        AudioSection.ENGLISH ->
            listLocalCases(NewToolKind.AUDIO_CASES)
                .mapNotNull { it.audio }
                .filter { it.packOffset != null }
                .distinctBy { it.file }
                .mapNotNull { audio ->
                    audio.file?.let { path ->
                        SectionAudioFile(
                            serverPath = path,
                            sha256 = audio.packSha256,
                            sizeBytes = audio.packSize
                        )
                    }
                }
                .sortedBy { it.serverPath }
    }
}

/**
 * One section bundle/pack, streamed to disk (never held
 * whole in memory), resumable and sha256-verified:
 * - already complete on disk = instant true, no network;
 * - an interrupted `.part` resumes with Range when the
 *   server honours it (206 append); when it ignores Range
 *   (200, the live behaviour verified 2026-12-13) only
 *   this file restarts — completed section files are
 *   never re-fetched;
 * - [onProgress] reports this file's bytes on disk.
 * False keeps the `.part` for the next attempt.
 */
// One protocol: skip-complete, resume, verify, rename.
@Suppress("CyclomaticComplexMethod", "ReturnCount", "LongMethod")
suspend fun ToolsContentRepository.downloadSectionFile(
    file: SectionAudioFile,
    onProgress: (Long) -> Unit = {}
): Boolean = withContext(Dispatchers.IO) {
    val local = localFile(file.serverPath)
    if (fileShaMatches(local, file.sha256) &&
        (file.sizeBytes == null || local.length() == file.sizeBytes)
    ) {
        onProgress(file.sizeBytes ?: local.length())
        return@withContext true
    }
    local.parentFile?.mkdirs()
    val part = File(local.parentFile, "${local.name}.part")
    if (file.sizeBytes != null && part.length() > file.sizeBytes) {
        part.delete()
    }
    var attempt = 0
    var useToken = true
    while (attempt < ToolsContentRepository.MAX_FETCH_ATTEMPTS) {
        attempt++
        val partBytes = if (part.exists()) part.length() else 0L
        val range = if (partBytes > 0L) "bytes=$partBytes-" else null
        val built = buildFetchRequest(file.serverPath, useToken, range)
            ?: return@withContext false
        val client = NetworkFactory.client(NetworkFactory.Profile.GENERAL)
        val outcome = try {
            client.newCall(built.request).execute().use { response ->
                when {
                    response.code == ToolsContentRepository.HTTP_UNAUTHORIZED ||
                        response.code == ToolsContentRepository.HTTP_FORBIDDEN -> {
                        if (built.usedContentToken) {
                            ToolsContentToken.invalidate()
                            useToken = false
                            SectionFetch.RETRY
                        } else {
                            SectionFetch.FAILED
                        }
                    }
                    response.code == ToolsContentRepository.HTTP_TOO_MANY_REQUESTS -> {
                        val waitSec = response.header("Retry-After")
                            ?.toLongOrNull() ?: ToolsContentRepository.DEFAULT_RETRY_AFTER_SEC
                        kotlinx.coroutines.delay(
                            (waitSec * ToolsContentRepository.MS_PER_SECOND)
                                .coerceIn(ToolsContentRepository.MIN_RETRY_WAIT_MS, ToolsContentRepository.MAX_RETRY_WAIT_MS) *
                                attempt
                        )
                        SectionFetch.RETRY
                    }
                    else -> when (resumeAction(partBytes, response.code)) {
                        ResumeAction.FAIL -> SectionFetch.FAILED
                        ResumeAction.APPEND, ResumeAction.RESTART -> {
                            val append =
                                resumeAction(partBytes, response.code) ==
                                    ResumeAction.APPEND
                            val body = response.body
                                ?: return@use SectionFetch.FAILED
                            java.io.FileOutputStream(part, append).use { out ->
                                body.byteStream().use { input ->
                                    val buffer = ByteArray(ToolsContentRepository.STREAM_BUFFER_BYTES)
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read < 0) break
                                        out.write(buffer, 0, read)
                                        onProgress(part.length())
                                    }
                                }
                            }
                            SectionFetch.DONE
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Interruption: the .part stays for resume.
            SectionFetch.FAILED
        }
        when (outcome) {
            SectionFetch.RETRY -> Unit
            SectionFetch.FAILED -> return@withContext false
            SectionFetch.DONE -> {
                if (file.sizeBytes != null &&
                    part.length() != file.sizeBytes
                ) {
                    if (part.length() > file.sizeBytes) part.delete()
                    return@withContext false
                }
                if (file.sha256 != null &&
                    runCatching {
                        ToolsContent.sha256Hex(part.readBytes())
                    }.getOrNull() != file.sha256
                ) {
                    part.delete()
                    return@withContext false
                }
                if (local.exists()) local.delete()
                return@withContext part.renameTo(local)
            }
        }
    }
    false
}

private enum class SectionFetch { DONE, RETRY, FAILED }

/**
 * Wait (poll) while the section download runs, until
 * [ready] holds — e.g. this case's bundle/pack landed —
 * or the download stops. The case screen shows the fixed
 * player card with «عم يتحمّل الصوت» meanwhile; leaving
 * the case cancels the wait, never the download.
 */
suspend fun ToolsContentRepository.awaitSectionAudio(
    section: AudioSection,
    ready: () -> Boolean
) {
    while (!ready() && SectionAudioDownloads.isDownloading(section)) {
        kotlinx.coroutines.delay(ToolsContentRepository.SECTION_POLL_MS)
    }
}

