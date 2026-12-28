@file:Suppress("MagicNumber") // 1.2.110 load timeout
@file:Suppress("ReturnCount", "TooGenericExceptionCaught", "SwallowedException", "LongMethod", "CyclomaticComplexMethod") // 1.2.109
package sy.medpro.watani.ui.viewmodel

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
 */

fun MainViewModel.openMedBoss() {
    navigateTo(ScreenState.MedBoss)
}

/** Downloads [path] when the manifest carries it and the local
 * copy is missing or stale; returns its text when present. */
suspend fun MainViewModel.ensureMedBossText(
    path: String,
    onProgress: (Float) -> Unit = {}
): String? =
    withContext(Dispatchers.IO) {
        // 1.2.110 stuck-section fix: local copy opens immediately;
        // a missing manifest entry is fetched instead of waiting
        // forever, the download reports its real progress, and the
        // whole load is bounded by a timeout with a clear failure.
        val local = repository.readSectionText(path)
        var entry = uiStateFlow.value.files[path]
        if (local != null && (entry == null || !medBossStale(path))) {
            return@withContext local
        }
        if (entry == null) {
            entry = repository.fetchManifest().getOrNull()?.files?.get(path)
        }
        if (entry != null && (local == null || medBossStale(path))) {
            repository.downloadSection(path, entry, onProgress)
        }
        repository.readSectionText(path) ?: local
    }

private fun MainViewModel.medBossStale(path: String): Boolean {
    val entry = uiStateFlow.value.files[path] ?: return false
    val downloaded = repository.downloadedSectionsState.value
        .firstOrNull { it.sectionPath == path }
    return !sy.medpro.watani.data.isSectionUpToDate(downloaded, entry)
}

suspend fun MainViewModel.loadMedBossIndex(
    onProgress: (Float) -> Unit = {}
): MedBossIndex? =
    kotlinx.coroutines.withTimeoutOrNull(45_000) {
        ensureMedBossText(MedBossPack.INDEX_PATH, onProgress)
    }?.let { parseMedBossIndex(it) }

suspend fun MainViewModel.loadMedBossBook(file: String): MedBossBook? =
    kotlinx.coroutines.withTimeoutOrNull(45_000) {
        ensureMedBossText(file)
    }?.let { parseMedBossBook(it) }

/** Offline download of one book: its file plus every content
 * file its topics reference, through the same section download
 * system. Reports real done/total counts. */
suspend fun MainViewModel.downloadMedBossBookOffline(
    bookFile: String,
    onProgress: (Int, Int) -> Unit
) {
    val book = loadMedBossBook(bookFile) ?: return
    val paths = linkedSetOf(bookFile)
    book.topics.forEach { topic ->
        topic.refs.national.forEach { paths += it.file }
        topic.refs.damascus.forEach { paths += it.file }
        topic.refs.others.values.flatten().forEach { paths += it.file }
        topic.refs.board.forEach { paths += it.file }
    }
    var done = 0
    onProgress(0, paths.size)
    for (path in paths) {
        ensureMedBossText(path)
        done += 1
        onProgress(done, paths.size)
    }
}

/** Resolves references into questions from their content files,
 * in reference order, duplicates removed. Missing files are
 * downloaded first (online-open, offline after download). */
suspend fun MainViewModel.resolveMedBossQuestions(
    refs: List<MedBossRef>
): List<QuestionDto> = withContext(Dispatchers.IO) {
    val byFile = refs.groupBy { it.file }
    val found = mutableMapOf<String, QuestionDto>()
    for ((file, fileRefs) in byFile) {
        val wanted = fileRefs.map { it.id }.toSet()
        val questions = medBossQuestionsInFile(file)
        for (question in questions) {
            val id = question.id ?: continue
            if (id in wanted) found["$file|$id"] = question
        }
    }
    refs.mapNotNull { found["${it.file}|${it.id}"] }
        .distinctBy { it.id }
}

private suspend fun MainViewModel.medBossQuestionsInFile(
    file: String
): List<QuestionDto> {
    if (file.startsWith("medboss/board/")) {
        val text = ensureMedBossText(file) ?: return emptyList()
        return parseMedBossBoard(text)?.questions ?: emptyList()
    }
    ensureMedBossText(file)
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
    refs: List<MedBossRef>
) {
    viewModelScope.launch {
        if (!quizEntryAllowed(sy.medpro.watani.data.ImportantPacks.GATE_PATH)) {
            return@launch
        }
        val questions = resolveMedBossQuestions(refs)
        if (questions.isEmpty()) return@launch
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
