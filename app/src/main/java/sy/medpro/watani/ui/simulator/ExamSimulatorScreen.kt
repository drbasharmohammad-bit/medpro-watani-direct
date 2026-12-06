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
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.SubjectEnvelope
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.data.safeOptionTexts
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.reference.QuickMedicalReferenceModal
import sy.medpro.watani.ui.theme.GoldAccent
import java.io.File

// Wave5-C4 named constants (values unchanged).
internal const val DEFAULT_TIMER_MINUTES = 15
internal const val TIMER_OPTION_MINUTES_SHORT = 10
internal const val TIMER_OPTION_MINUTES_LONG = 30
internal const val SECONDS_PER_MINUTE = 60
internal const val TICK_MILLIS = 1000L
internal const val PERCENT_FACTOR = 100
internal const val RULED_OUT_ALPHA = 0.45f

/**
 * Builds one sitting (1.2.71, diagnosis items B-1/B-2/B-3/B-6):
 * reads the downloaded section cache, maps every envelope
 * question to an [ExamPoolQuestion] candidate, then lets
 * [ExamPoolBuilder] apply the chip's EXPLICIT scope, dedupe and
 * the exam-size sample — or the option-shuffled built-in
 * fallback when nothing relevant is downloaded. Runs on IO
 * (called inside withContext): the old code did this whole read
 * + Moshi parse synchronously inside the Start button's onClick
 * on the main thread — with the full banks downloaded that froze
 * the tap for seconds.
 */
// 1.2.71 detekt pass: the pool walk is one cohesive IO pass
// over every downloaded envelope (per-family parse branches in
// a single loop by design — splitting it would scatter the
// B-1/B-2 fix across files); complexity + nesting are accepted
// here and recorded as debt in RELEASE_1_2_71.md.
// C3: a question-bank file is a JSON envelope that belongs to none of
// the excluded families (cases / guide / osce ride their own sections).
private fun isQuestionBankFile(name: String): Boolean =
    name.endsWith(".json") && !name.contains("cases") &&
        !name.contains("guide") && !name.contains("osce")

@Suppress("CyclomaticComplexMethod", "NestedBlockDepth")
internal fun buildExamQuestions(
    context: android.content.Context,
    scope: ExamScope
): List<ExamPoolQuestion> {
    val candidates = mutableListOf<ExamPoolQuestion>()
    val dir = File(context.filesDir, "sections_cache")
    if (dir.exists() && dir.isDirectory) {
        val moshi = sy.medpro.watani.security.NetworkFactory.moshi
        val adapter = moshi.adapter(SubjectEnvelope::class.java)
        dir.listFiles()?.forEach { file ->
            if (!isQuestionBankFile(file.name)) return@forEach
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
                // A file that is not a subject envelope (e.g. the
                // «دورة كاملة» arrays) contributes nothing — the
                // same skip the old inline parser applied.
            }
        }
    }
    val pool = ExamPoolBuilder.buildPool(candidates, scope)
    return if (pool.isEmpty()) {
        ExamPoolBuilder.fallbackExam(kotlin.random.Random.Default)
    } else {
        ExamPoolBuilder.takeExam(pool, kotlin.random.Random.Default)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamSimulatorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = remember { ExamSessionState(context) }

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
