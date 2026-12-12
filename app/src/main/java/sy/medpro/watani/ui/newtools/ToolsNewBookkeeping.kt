package sy.medpro.watani.ui.newtools

import android.content.Context
import sy.medpro.watani.data.MistakeRecord
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolGate
import sy.medpro.watani.data.ToolUsageStore
import sy.medpro.watani.data.ToolsProgressStore

/**
 * 1.2.83 — bookkeeping for the four new server-driven tools:
 * wrong answers go to «أخطائي», finished cases count one gated
 * use (never for radiology) + first-solve points.
 *
 * Scoring (from the case JSON, never invented): a step is worth
 * its `points` (10); final cards carry their own points. Wrong
 * answers go to «أخطائي» ([MistakesBank]) with the correct «لماذا».
 */

// 1.2.83 detekt cleanup: the seven parameters ARE the mistake
// record (one per MistakeRecord field); the four tool screens
// call this with named arguments, so grouping them into a data
// class would change the public signature for no gain.
@Suppress("LongParameterList")
fun recordToolMistake(
    context: Context,
    tool: NewToolKind,
    case: ToolCaseDto,
    stem: String,
    options: List<String>,
    correctIndex: Int,
    why: String
) {
    MistakesBank.recordWrong(
        context,
        MistakeRecord(
            bank = "tools1283",
            file = tool.key,
            questionId = case.id,
            indexInFile = case.number ?: 0,
            subject = tool.titleAr,
            stem = stem,
            options = options,
            correctIndex = correctIndex,
            explanation = why,
            whyCorrect = why
        )
    )
}

/** A finished case: counts one gated use (never for radiology) + first-solve points. */
fun recordToolCompletion(
    context: Context,
    tool: NewToolKind,
    case: ToolCaseDto,
    points: Int,
    mistakes: Int
) {
    val def = ToolGate.byId(
        when (tool) {
            NewToolKind.FORENSIC -> "tool_forensic"
            NewToolKind.OUTBREAK -> "tool_outbreak"
            NewToolKind.POISON -> "tool_poison"
            NewToolKind.RADIOLOGY -> "tool_radiology"
            NewToolKind.AUDIO_CASES -> "tool_audio_cases"
        }
    )
    if (def != null && !def.freeForever) {
        ToolUsageStore.recordUse(context, def.id)
    }
    ToolsProgressStore.recordSolved(context, tool, case.id ?: "", points, mistakes)
}

/** Two-digit case number for dossier titles («ملف رقم 03»).
 * Locale.ROOT: digits must never localize (detekt
 * ImplicitDefaultLocale). */
fun toolCaseNumber(n: Int?): String =
    String.format(java.util.Locale.ROOT, "%02d", n ?: 0)
