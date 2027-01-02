@file:Suppress("MagicNumber", "ReturnCount", "TooGenericExceptionCaught")
@file:Suppress("SwallowedException", "LongMethod", "CyclomaticComplexMethod")
package sy.medpro.watani.ui.viewmodel

import androidx.lifecycle.viewModelScope
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * «ادرس مع MEDBOSS» offline book download (1.2.120), split from
 * MainViewModelMedBoss for the file function limit. A book's
 * offline copy is 12–95 referenced files totalling 27–148 MB;
 * they download three at a time with byte progress, and the job
 * lives in viewModelScope so navigating away never kills it.
 */

/** Real offline-download progress of one book: files and bytes,
 * so a 148 MB book shows movement instead of a frozen counter. */
data class MedBossDownloadProgress(
    val doneFiles: Int = 0,
    val totalFiles: Int = 0,
    val doneBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val failedFiles: Int = 0,
    val finished: Boolean = false
)

/** Download state survives leaving the book screen: the job
 * lives in viewModelScope and its progress here, so navigating
 * away and back shows the same download still running. */
object MedBossDownloadState {
    private val mutableStates =
        MutableStateFlow<Map<String, MedBossDownloadProgress>>(emptyMap())
    val states: StateFlow<Map<String, MedBossDownloadProgress>> =
        mutableStates.asStateFlow()
    internal val jobs = ConcurrentHashMap<String, Job>()

    internal fun put(bookFile: String, progress: MedBossDownloadProgress) {
        mutableStates.update { it + (bookFile to progress) }
    }
}

/** Starts (or joins) the offline download of one book. */
fun MainViewModel.startMedBossBookDownload(bookFile: String) {
    if (MedBossDownloadState.jobs[bookFile]?.isActive == true) return
    val job = viewModelScope.launch {
        val failed = downloadMedBossBookOffline(bookFile) { progress ->
            MedBossDownloadState.put(bookFile, progress)
        }
        val last = MedBossDownloadState.states.value[bookFile]
            ?: MedBossDownloadProgress()
        MedBossDownloadState.put(
            bookFile,
            last.copy(failedFiles = failed.coerceAtLeast(0), finished = true)
        )
    }
    MedBossDownloadState.jobs[bookFile] = job
}

/** Offline download of one book: its file plus every content
 * file its topics reference, through the same section download
 * system, three files at a time (the section gate's own limit).
 * Already-local files count instantly with no decrypt-read.
 * Returns how many files could NOT be landed (0 = complete
 * offline copy, -1 = the book itself could not load). */
suspend fun MainViewModel.downloadMedBossBookOffline(
    bookFile: String,
    onProgress: (MedBossDownloadProgress) -> Unit
): Int {
    val book = loadMedBossBook(bookFile) ?: return -1
    val paths = linkedSetOf(bookFile)
    book.topics.forEach { topic ->
        topic.refs.national.forEach { paths += it.file }
        topic.refs.damascus.forEach { paths += it.file }
        topic.refs.others.values.flatten().forEach { paths += it.file }
        topic.refs.board.forEach { paths += it.file }
    }
    // One manifest for the whole book, never one fetch per file —
    // and no fetch at all when every file is already local, so a
    // fully-downloaded book completes offline with no network.
    val anyMissing = paths.any { !medBossLocalExists(it) }
    val manifestFiles = if (!anyMissing) {
        uiStateFlow.value.files
    } else {
        uiStateFlow.value.files.takeIf { files ->
            paths.all { it in files }
        } ?: repository.fetchManifest().getOrNull()?.files
            ?: uiStateFlow.value.files
    }
    val sizes = paths.associateWith { path ->
        manifestFiles[path]?.size?.takeIf { it > 0L }
            ?: repository.sectionFileSizeBytes(path)
    }
    val totalBytes = sizes.values.sum()
    val landedBytes = ConcurrentHashMap<String, Long>()
    var doneFiles = 0
    var failedFiles = 0
    val emitLock = Any()
    var lastEmitMs = 0L
    fun emit(force: Boolean = false) {
        synchronized(emitLock) {
            val now = System.currentTimeMillis()
            if (!force && now - lastEmitMs < 200L) return
            lastEmitMs = now
            onProgress(
                MedBossDownloadProgress(
                    doneFiles = doneFiles,
                    totalFiles = paths.size,
                    doneBytes = landedBytes.values.sum().coerceAtMost(totalBytes),
                    totalBytes = totalBytes,
                    failedFiles = failedFiles
                )
            )
        }
    }
    val missing = mutableListOf<String>()
    for (path in paths) {
        if (medBossLocalExists(path)) {
            landedBytes[path] = sizes[path] ?: 0L
            doneFiles += 1
        } else {
            missing += path
        }
    }
    emit(force = true)
    if (missing.isEmpty()) return 0
    val gate = Semaphore(3)
    coroutineScope {
        missing.map { path ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val size = sizes[path] ?: 0L
                    val landed = ensureMedBossFile(
                        path,
                        onProgress = { fraction ->
                            landedBytes[path] = (size * fraction).toLong()
                            emit()
                        },
                        manifestFiles = manifestFiles
                    )
                    synchronized(emitLock) {
                        if (landed) {
                            landedBytes[path] = size
                            doneFiles += 1
                        } else {
                            landedBytes.remove(path)
                            failedFiles += 1
                        }
                    }
                    emit(force = true)
                }
            }
        }.awaitAll()
    }
    emit(force = true)
    return failedFiles
}

