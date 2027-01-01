@file:Suppress("MagicNumber", "ReturnCount", "TooGenericExceptionCaught", "SwallowedException", "LongMethod", "CyclomaticComplexMethod", "UncheckedCast") // 1.2.110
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
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.MedBossBook
import sy.medpro.watani.data.MedBossIndex
import sy.medpro.watani.data.MedBossPack
import sy.medpro.watani.data.MedBossRef
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.parseMedBossBoard
import sy.medpro.watani.data.parseMedBossBook
import sy.medpro.watani.data.parseMedBossIndex

/**
 * «ادرس مع MEDBOSS» (1.2.109): server-only section. The index,
 * book files and board files are manifest sections downloaded
 * through the same download system as every bank (real counter,
 * resume, «حمّل الجديد» on update); question references resolve
 * into the existing content files, and the quiz itself is the
 * bank's own QuizScreen — no second question UI.
 *
 * 1.2.120 (owner: download not working + slow navigation):
 * a book's offline copy is 12–95 referenced files totalling
 * 27–148 MB. The old path fetched them one by one, decrypted
 * every already-local file into a String just to prove it
 * exists, capped each file at 120 s (a 9 MB board file on a
 * slow line died and counted as failed), showed only a file
 * counter, and died with the screen when the student navigated
 * away. Book/board JSON was also parsed on the main thread on
 * every open, and board files (up to 9.6 MB) were re-decrypted
 * and re-parsed on every quiz open. Now: existence is a stat,
 * downloads run 3-wide with byte progress in viewModelScope,
 * and parsed index/book/board values are cached by file stamp
 * and parsed off the main thread.
 */

fun MainViewModel.openMedBoss() {
    navigateTo(ScreenState.MedBoss)
}

/** Parsed index/book/board cache keyed by section path; the
 * stamp (size + mtime of the encrypted section file) drops the
 * entry the moment a re-download installs new bytes. */
private object MedBossParseCache {
    private data class Entry(val stamp: String, val value: Any)

    private val entries = ConcurrentHashMap<String, Entry>()

    fun <T> get(path: String, stamp: String): T? =
        entries[path]?.takeIf { it.stamp == stamp }?.value as T?

    fun put(path: String, stamp: String, value: Any) {
        entries[path] = Entry(stamp, value)
    }
}

private fun MainViewModel.medBossStamp(path: String): String {
    val file = repository.getSectionFile(path)
    return if (file.exists()) "${file.length()}:${file.lastModified()}" else ""
}

private fun MainViewModel.medBossLocalExists(path: String): Boolean {
    val file = repository.getSectionFile(path)
    return file.exists() && file.length() > 0L
}

/** Makes sure [path] is landed locally, downloading it through
 * the standard section system when missing (or when
 * [forceFresh] proves the local copy unparseable). A local copy
 * is never re-downloaded just for being stale — updates stay
 * optional. Returns true when a usable local file is present. */
suspend fun MainViewModel.ensureMedBossFile(
    path: String,
    onProgress: (Float) -> Unit = {},
    forceFresh: Boolean = false,
    manifestFiles: Map<String, ManifestFileEntry>? = null
): Boolean = withContext(Dispatchers.IO) {
    if (!forceFresh && medBossLocalExists(path)) return@withContext true
    val entry = manifestFiles?.get(path)
        ?: uiStateFlow.value.files[path]
        ?: repository.fetchManifest().getOrNull()?.files?.get(path)
    if (entry == null) return@withContext medBossLocalExists(path)
    val result = repository.downloadSection(path, entry, onProgress)
    result.isSuccess || medBossLocalExists(path)
}

/** Downloads [path] when the manifest carries it and the local
 * copy is missing or stale; returns its text when present. */
suspend fun MainViewModel.ensureMedBossText(
    path: String,
    onProgress: (Float) -> Unit = {},
    forceFresh: Boolean = false
): String? = withContext(Dispatchers.IO) {
    val landed = ensureMedBossFile(path, onProgress, forceFresh)
    if (landed) repository.readSectionText(path) else null
}

suspend fun MainViewModel.loadMedBossIndex(
    onProgress: (Float) -> Unit = {}
): MedBossIndex? = withContext(Dispatchers.IO) {
    val path = MedBossPack.INDEX_PATH
    val hadLocal = medBossLocalExists(path)
    if (hadLocal) {
        MedBossParseCache.get<MedBossIndex>(path, medBossStamp(path))
            ?.takeIf { it.series.isNotEmpty() }?.let { return@withContext it }
    }
    val first = kotlinx.coroutines.withTimeoutOrNull(30_000) {
        ensureMedBossText(path, onProgress)
    }?.let { parseMedBossIndex(it) }
    if (first != null && first.series.isNotEmpty()) {
        MedBossParseCache.put(path, medBossStamp(path), first)
        return@withContext first
    }
    // 1.2.116: الجلبة الطازجة فقط لكاش محلي فاسد التحليل.
    // غياب المحلي وفشل الجلب = خطأ يُعرض فوراً مع إعادة
    // محاولة، لا جولة ثانية صامتة تضاعف زمن «جارٍ التجهيز».
    if (!hadLocal) return@withContext null
    val fresh = kotlinx.coroutines.withTimeoutOrNull(30_000) {
        ensureMedBossText(path, onProgress, forceFresh = true)
    }?.let { parseMedBossIndex(it) }
    fresh?.takeIf { it.series.isNotEmpty() }?.also {
        MedBossParseCache.put(path, medBossStamp(path), it)
    }
}

suspend fun MainViewModel.loadMedBossBook(file: String): MedBossBook? =
    withContext(Dispatchers.IO) {
        val hadLocal = medBossLocalExists(file)
        if (hadLocal) {
            MedBossParseCache.get<MedBossBook>(file, medBossStamp(file))
                ?.let { return@withContext it }
        }
        val first = kotlinx.coroutines.withTimeoutOrNull(60_000) {
            ensureMedBossText(file)
        }?.let { parseMedBossBook(it) }
        if (first != null) {
            MedBossParseCache.put(file, medBossStamp(file), first)
            return@withContext first
        }
        if (!hadLocal) return@withContext null
        val fresh = kotlinx.coroutines.withTimeoutOrNull(60_000) {
            ensureMedBossText(file, forceFresh = true)
        }?.let { parseMedBossBook(it) }
        fresh?.also { MedBossParseCache.put(file, medBossStamp(file), it) }
    }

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

/** Resolves references into questions from their content files,
 * in reference order, duplicates removed. Missing files are
 * downloaded first (online-open, offline after download).
 * Files resolve three at a time; board files come from the
 * parsed cache instead of a fresh 9 MB decrypt+parse per open. */
suspend fun MainViewModel.resolveMedBossQuestions(
    refs: List<MedBossRef>
): List<QuestionDto> = withContext(Dispatchers.IO) {
    val byFile = refs.groupBy { it.file }
    val gate = Semaphore(3)
    val found = ConcurrentHashMap<String, QuestionDto>()
    coroutineScope {
        byFile.entries.map { (file, fileRefs) ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val wanted = fileRefs.map { it.id }.toSet()
                    for (question in medBossQuestionsInFile(file)) {
                        val id = question.id ?: continue
                        if (id in wanted) found["$file|$id"] = question
                    }
                }
            }
        }.awaitAll()
    }
    refs.mapNotNull { found["${it.file}|${it.id}"] }
        .distinctBy { it.id }
}

private suspend fun MainViewModel.medBossQuestionsInFile(
    file: String
): List<QuestionDto> {
    if (file.startsWith("medboss/board/")) {
        if (medBossLocalExists(file)) {
            MedBossParseCache.get<List<QuestionDto>>(file, medBossStamp(file))
                ?.let { return it }
        }
        val text = ensureMedBossText(file) ?: return emptyList()
        val questions = withContext(Dispatchers.Default) {
            parseMedBossBoard(text)?.questions
        } ?: return emptyList()
        MedBossParseCache.put(file, medBossStamp(file), questions)
        return questions
    }
    ensureMedBossFile(file)
    val envelope = repository.getSubjectEnvelope(file)
    if (envelope != null) {
        val fromTopics = envelope.topics.orEmpty()
            .flatMap { it.questions.orEmpty() }
        if (fromTopics.isNotEmpty()) return fromTopics
        return envelope.sessions.orEmpty()
            .flatMap { it.questions.orEmpty() }
    }
    val years = repository.getYearsEnvelope(file)
    return years?.years.orEmpty().flatMap { it.questions.orEmpty() }
}

/** Opens one topic source tab as an ordinary bank quiz. */
fun MainViewModel.openMedBossQuiz(
    title: String,
    subjectName: String,
    refs: List<MedBossRef>,
    onResult: (Boolean) -> Unit = {}
) {
    viewModelScope.launch {
        if (!quizEntryAllowed(sy.medpro.watani.data.ImportantPacks.GATE_PATH)) {
            onResult(false)
            return@launch
        }
        // 1.2.116: مهلة حاسمة وحالة ظاهرة — الضغطة لا تموت
        // صامتة ولا تعلّق بلا نهاية إن فشل جلب ملف أسئلة.
        val questions = kotlinx.coroutines.withTimeoutOrNull(120_000) {
            resolveMedBossQuestions(refs)
        }.orEmpty()
        if (questions.isEmpty()) {
            onResult(false)
            return@launch
        }
        onResult(true)
        navigateTo(
            ScreenState.Quiz(
                title = title,
                questions = questions,
                sourcePath = MedBossPack.INDEX_PATH,
                subjectName = subjectName
            )
        )
    }
}
