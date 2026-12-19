package sy.medpro.watani.ui.simulator

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DawraSessionQuestionDto
import sy.medpro.watani.data.SubjectEnvelope
import sy.medpro.watani.data.dawraYear
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.data.isNamedDawra
import sy.medpro.watani.data.mergedDawraExplanation
import sy.medpro.watani.data.safeOptionTexts
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.reference.QuickMedicalReferenceModal
import sy.medpro.watani.ui.theme.GoldAccent
import java.io.File

// Wave5-C4 named constants (values unchanged where kept).
// 1.2.78: the 10/15/30-minute timer options are gone — the real
// exam runs 120 minutes per block (240 for the full exam), so the
// timer is derived from the exam kind, never picked by the student.
internal const val SECONDS_PER_MINUTE = 60
internal const val TICK_MILLIS = 1000L
internal const val PERCENT_FACTOR = 100
internal const val RULED_OUT_ALPHA = 0.45f

/** One downloaded past session, replayable as a real exam. */
data class DownloadedSession(val name: String, val count: Int)

/**
 * The cache-file prefix of a standalone dawra session file:
 * [sy.medpro.watani.data.WataniSectionDownloadRepository.getSectionFile]
 * stores manifest path `dawrat_sessions/<session>.json` as
 * `dawrat_sessions_<session>.json.json` in sections_cache.
 */
private const val DAWRA_CACHE_PREFIX = "dawrat_sessions_"
private const val DAWRA_CACHE_SUFFIX = ".json.json"

/**
 * Builds one sitting from the downloaded shards (1.2.71,
 * diagnosis items B-1/B-2/B-3/B-6):
 * reads the downloaded section cache, maps every envelope
 * question to an [ExamPoolQuestion] candidate, then lets
 * [ExamPoolBuilder] apply the block's EXPLICIT scope, dedupe and
 * the real exam size — or the option-shuffled built-in
 * fallback when nothing relevant is downloaded. Runs on IO
 * (called inside withContext): the old code did this whole read
 * + Moshi parse synchronously inside the Start button's onClick
 * on the main thread — with the full banks downloaded that froze
 * the tap for seconds.
 *
 * 1.2.78: [size] is the REAL size (120 for one block, 240 for
 * the full exam) — the old hard 15-question cap is gone. A
 * full exam is built as 120 block-1 + 120 block-2 questions
 * (see [ExamSessionState.startExam]), never as 240 from one
 * mixed pool, so the two real blocks keep their real weights.
 */
// 1.2.71 detekt pass: the pool walk is one cohesive IO pass
// over every downloaded envelope (per-family parse branches in
// a single loop by design — splitting it would scatter the
// B-1/B-2 fix across files); complexity + nesting are accepted
// here and recorded as debt in RELEASE_1_2_71.md.
// C3: a question-bank file is a JSON envelope that belongs to none of
// the excluded families (cases / guide / osce ride their own sections).
// 1.2.78: standalone dawra files are bare lists, not envelopes —
// they are excluded here (the replay path reads them directly).
private fun isQuestionBankFile(name: String): Boolean =
    name.endsWith(".json") && !name.contains("cases") &&
        !name.contains("guide") && !name.contains("osce") &&
        !name.startsWith(DAWRA_CACHE_PREFIX)

/** 1.2.89: a sections_cache file holding dawrat questions
 * (`dawrat_…`, `dawrat_jami3at_…`, `dawrat_sessions_…` — the
 * sanitized cache names of the locked dawrat paths). The
 * simulator pool must not become a side door around the dawrat
 * lock: for a non-activated student these files contribute no
 * questions and no replayable sessions. */
internal fun isDawratCacheFile(name: String): Boolean =
    name.startsWith("dawrat_") || name.startsWith("dawrat_jami3at_") ||
        name.startsWith(DAWRA_CACHE_PREFIX)

private fun dawratLockedFor(context: android.content.Context): Boolean =
    !sy.medpro.watani.data.WorkerActivationApi.isActivated(context)

@Suppress("CyclomaticComplexMethod", "NestedBlockDepth")
internal fun buildExamQuestions(
    context: android.content.Context,
    scope: ExamScope,
    size: Int
): List<ExamPoolQuestion> {
    val pool = ExamPoolBuilder.buildPool(readShardCandidates(context), scope)
    return if (pool.isEmpty()) {
        ExamPoolBuilder.fallbackExam(kotlin.random.Random.Default)
    } else {
        ExamPoolBuilder.takeExam(pool, size, kotlin.random.Random.Default)
    }
}

/**
 * The full exam from the downloaded shards (1.2.78): one
 * cache scan, then 120 block-1 + 120 block-2 questions, so
 * the two real blocks keep their real weights instead of one
 * mixed 240 draw. The fallback fires only when BOTH blocks
 * are empty; a half-downloaded bank serves the block that is
 * there and the report tells the student the exam is
 * incomplete.
 */
internal fun buildFullExamQuestions(
    context: android.content.Context
): List<ExamPoolQuestion> {
    val candidates = readShardCandidates(context)
    val first = ExamPoolBuilder.takeExam(
        ExamPoolBuilder.buildPool(candidates, ExamScope.BLOCK_1),
        ExamPoolBuilder.BLOCK_QUESTIONS, kotlin.random.Random.Default
    )
    val second = ExamPoolBuilder.takeExam(
        ExamPoolBuilder.buildPool(candidates, ExamScope.BLOCK_2),
        ExamPoolBuilder.BLOCK_QUESTIONS, kotlin.random.Random.Default
    )
    val combined = first + second
    return if (combined.isEmpty()) {
        ExamPoolBuilder.fallbackExam(kotlin.random.Random.Default)
    } else {
        combined
    }
}

/** The shard candidates: every usable question of every
 * downloaded subject envelope, before scope and dedup. */
@Suppress("NestedBlockDepth")
private fun readShardCandidates(
    context: android.content.Context
): List<ExamPoolQuestion> {
    val candidates = mutableListOf<ExamPoolQuestion>()
    val dir = File(context.filesDir, "sections_cache")
    if (dir.exists() && dir.isDirectory) {
        val moshi = sy.medpro.watani.security.NetworkFactory.moshi
        val adapter = moshi.adapter(SubjectEnvelope::class.java)
        val dawratLocked = dawratLockedFor(context)
        dir.listFiles()?.forEach { file ->
            if (!isQuestionBankFile(file.name)) return@forEach
            if (dawratLocked && isDawratCacheFile(file.name)) return@forEach
            try {
                val text = sy.medpro.watani.data.SectionCacheCrypto.readText(context, file)
                    ?: return@forEach
                val env = adapter.fromJson(text) ?: return@forEach
                val subjName = env.subjectName ?: file.name.substringBefore(".json")
                env.topics?.forEach { topic ->
                    topic.questions?.forEach { q ->
                        // Crash fix 1.2.75 (Bug 1): null option
                        // elements injected by Moshi would crash
                        // the exam report's Text() — null -> "".
                        val opts = safeOptionTexts(q.options)
                        // F-08: an invalid key excludes the question
                        // from the simulation entirely (unchanged).
                        val correctIdx = getCorrectIndices(q, opts).firstOrNull()
                        if (correctIdx != null) {
                            candidates += ExamPoolQuestion(
                                id = q.id,
                                specialty = subjName,
                                stem = q.text ?: "",
                                options = opts,
                                correctIndex = correctIdx,
                                explanation = q.explanation ?: ""
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // A file that is not a subject envelope contributes
                // nothing — the same skip the old inline parser
                // applied.
            }
        }
    }
    return candidates
}

/**
 * One past session's exam (1.2.78, the replay path): reads the
 * downloaded standalone file `dawrat_sessions/<session>.json`
 * from the section cache, converts its unified records to pool
 * questions, and serves them in the file's own order — the real
 * exam order, never shuffled. [block] null serves the whole
 * session (240 questions); 1 or 2 serves that block alone
 * (120). Empty when the file is absent or unreadable.
 */
internal fun buildSessionExam(
    context: android.content.Context,
    sessionName: String,
    block: Int?
): List<ExamPoolQuestion> {
    // 1.2.89: a past-session replay is dawrat questions — locked
    // for a non-activated student even when already downloaded.
    if (dawratLockedFor(context)) return emptyList()
    val file = File(
        File(context.filesDir, "sections_cache"),
        DAWRA_CACHE_PREFIX + sessionName.trim() + DAWRA_CACHE_SUFFIX
    )
    val records = readDawraSessionRecords(context, file) ?: return emptyList()
    val questions = records.map { it.toExamPoolQuestion() }
    return ExamPoolBuilder.sessionExam(questions, block)
}

/** The downloaded past sessions replayable as a real exam:
 * named dawrat (see [isNamedDawra]) whose standalone file
 * holds a single session's worth of questions (200–300 —
 * the archival bundles are excluded by count). Newest first. */
internal fun listDownloadedSessions(
    context: android.content.Context
): List<DownloadedSession> {
    // 1.2.89: no replayable sessions are offered while dawrat
    // questions are locked for this student.
    if (dawratLockedFor(context)) return emptyList()
    val dir = File(context.filesDir, "sections_cache")
    if (!dir.exists() || !dir.isDirectory) return emptyList()
    val sessions = mutableListOf<DownloadedSession>()
    dir.listFiles()?.forEach { file ->
        val name = file.name
        if (!name.startsWith(DAWRA_CACHE_PREFIX) || !name.endsWith(DAWRA_CACHE_SUFFIX)) {
            return@forEach
        }
        val sessionName = name
            .removePrefix(DAWRA_CACHE_PREFIX)
            .removeSuffix(DAWRA_CACHE_SUFFIX)
            .trim()
        if (!isNamedDawra(sessionName)) return@forEach
        val count = readDawraSessionRecords(context, file)?.size ?: return@forEach
        if (count in ExamPoolBuilder.MIN_REPLAYABLE_SESSION_QUESTIONS..
            ExamPoolBuilder.MAX_REPLAYABLE_SESSION_QUESTIONS
        ) {
            sessions += DownloadedSession(sessionName, count)
        }
    }
    return sessions.sortedWith(
        compareByDescending<DownloadedSession> { dawraYear(it.name) ?: 0 }
            .thenByDescending { it.name }
    )
}

/** Parses one standalone dawra file's records (the same
 * Moshi list adapter [sy.medpro.watani.data.WataniPackRepository]
 * uses for [DawraSessionQuestionDto]); null when absent or
 * unreadable. */
private fun readDawraSessionRecords(
    context: android.content.Context,
    file: File
): List<DawraSessionQuestionDto>? {
    return try {
        val text = sy.medpro.watani.data.SectionCacheCrypto.readText(context, file)
            ?: return null
        val moshi = sy.medpro.watani.security.NetworkFactory.moshi
        val listType = com.squareup.moshi.Types.newParameterizedType(
            List::class.java, DawraSessionQuestionDto::class.java
        )
        moshi.adapter<List<DawraSessionQuestionDto>>(listType).fromJson(text)
    } catch (_: Exception) {
        null
    }
}

/** Converts one unified dawra record to a pool question — the
 * pipeline's own mapping (see [sy.medpro.watani.data.DawraSessionQuestionDto.toQuestionDto]):
 * text = question, correct = correct_index, explanation = the
 * merged explanation string. A record with no usable key gets
 * correctIndex -1 and is dropped by the F-08 filter. */
private fun DawraSessionQuestionDto.toExamPoolQuestion(): ExamPoolQuestion {
    val opts = safeOptionTexts(options)
    return ExamPoolQuestion(
        id = id,
        specialty = subject?.trim().orEmpty(),
        stem = question ?: "",
        options = opts,
        correctIndex = correctIndex ?: -1,
        explanation = mergedDawraExplanation(this)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamSimulatorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = remember { ExamSessionState(context) }
    val scope = rememberCoroutineScope()

    // 1.2.78: refresh the replayable-session list every time
    // the setup screen is entered, so a session downloaded
    // from «الدورات» appears without restarting the screen.
    LaunchedEffect(state.mode) {
        if (state.mode == "SETUP") state.loadSessions(scope)
    }

    // Back-navigation fix (1.2.22): the system back button steps
    // exactly like the top-bar back — from RUNNING/REPORT it returns
    // to SETUP, and only from SETUP does it leave the section. The
    // old handler exited immediately, even mid-exam.
    BackHandler { if (state.mode == "SETUP") onBack() else state.mode = "SETUP" }

    ExamModeEffects(state)

    if (state.showLabModal) {
        QuickMedicalReferenceModal(onDismiss = { state.showLabModal = false })
    }

    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar; same title/timer lines
            // and the same conditional lab-values action, tighter type.
            SlimSubBar(
                onBack = { if (state.mode == "SETUP") onBack() else state.mode = "SETUP" },
                actions = {
                    if (state.mode == "RUNNING") {
                        IconButton(onClick = { state.showLabModal = true }) {
                            Icon(Icons.Default.Science, contentDescription = "القيم المخبرية", tint = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            ) {
                Column {
                    SlimBarTitle("محاكاة الامتحان الوطني الموحد", maxFontSize = 15.sp, minFontSize = 11.sp)
                    if (state.mode == "RUNNING") {
                        val mm = state.remainingSeconds / SECONDS_PER_MINUTE
                        val ss = state.remainingSeconds % SECONDS_PER_MINUTE
                        val currentIndex = state.currentIndex
                        val activeQuestions = state.activeQuestions
                        Text(
                            text = String.format("الزمن المتبقي: %02d:%02d • سؤال %d من %d", mm, ss, currentIndex + 1, activeQuestions.size),
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            color = GoldAccent,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    ) { padding ->
        ExamModeContent(state = state, padding = padding)
    }
}
