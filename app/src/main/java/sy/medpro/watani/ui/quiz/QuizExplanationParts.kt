package sy.medpro.watani.ui.quiz

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.ui.explanation.ExplanationContent
import sy.medpro.watani.ui.explanation.ExplanationSection
import sy.medpro.watani.ui.explanation.ExplanationUiState
import sy.medpro.watani.ui.theme.DarkPrimaryLift
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

/**
 * Batch 5.4: QuestionCard's revealed-explanation area, extracted
 * verbatim from the card (button, «الشرح»|«الزبدة» tabs, cards
 * and load states keep their exact original structure).
 */
internal class QuestionContentBundle(
    val question: QuestionDto,
    val structuredContent: ExplanationContent?,
    val enrichment: UworldEnrichDto?
)

internal class QuestionExplanationFlags(
    val showExplanation: Boolean,
    val explanationTab: Int,
    val hasZubda: Boolean,
    val dark: Boolean
)

internal class QuestionExplanationCallbacks(
    val onShow: () -> Unit,
    val onTab: (Int) -> Unit
)

@Composable
internal fun QuestionExplanationBody(
    content: QuestionContentBundle,
    explanationState: ExplanationUiState,
    flags: QuestionExplanationFlags,
    callbacks: QuestionExplanationCallbacks
) {
    Column {
        Spacer(modifier = Modifier.height(12.dp))
        val layerPresent = explanationState as? ExplanationUiState.Present
        val hasExplanation = !content.question.explanation.isNullOrBlank() ||
            content.structuredContent != null || layerPresent != null
        if (hasExplanation && !flags.showExplanation) {
            // «إظهار الشرح» — the only explanation element
            // shown until the student taps it. A question
            // with NO explanation never reaches this branch
            // (hasExplanation false): no button, and the
            // card below keeps its fallback line as before.
            OutlinedButton(
                onClick = callbacks.onShow,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (flags.dark) DarkPrimaryLift else MaroonPrimary),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = if (flags.dark) DarkPrimaryLift else MaroonPrimary)
            ) {
                Text(sy.medpro.watani.data.tr("إظهار الشرح"), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            QuestionExplanationCards(content, flags, callbacks, layerPresent)
        }
        QuestionExplanationLoadState(explanationState, hasExplanation, flags.dark)
        // UWorld enrichment (1.2.63): responder statistics
        // and the source's original figures, revealed with
        // the explanation (or at once when the question has
        // no explanation to reveal).
        if (flags.showExplanation || !hasExplanation) {
            content.enrichment?.let { UworldEnrichmentBlock(enrichment = it) }
        }
    }
}

@Composable
internal fun QuestionExplanationCards(
    content: QuestionContentBundle,
    flags: QuestionExplanationFlags,
    callbacks: QuestionExplanationCallbacks,
    layerPresent: ExplanationUiState.Present?
) {
    // «الشرح» | «الزبدة» tab row (1.2.10): rendered only
    // when this question actually carries a zubda text.
    // Both contents live in this same natural scroll
    // column — no capped heights, no nested scroll — so
    // swapping tabs can never clip or trap the text.
    if (flags.hasZubda) {
        QuestionExplanationTabs(flags, callbacks)
        Spacer(modifier = Modifier.height(10.dp))
    }
    if (flags.explanationTab == 1 && flags.hasZubda) {
        QuestionZubdaCard(content.question)
    } else {
        // Dr. Bashar's rule (13 Nov 2026): a question with NO
        // explanation shows NO explanation card at all — the
        // old generic fallback line («الإجابة المعتمدة موضحة…»)
        // is gone. The card renders only with real text.
        // 1.2.109: explanation ONCE. The plain card and the
        // structured section carry the same explanation text;
        // rendering both duplicated it on the owner's phone.
        // Structured wins when present, plain card otherwise.
        if (!content.question.explanation.isNullOrBlank() &&
            content.structuredContent == null && layerPresent == null
        ) {
            QuestionExplanationCard(content.question)
        }
        if (flags.showExplanation) {
            content.structuredContent?.let { ExplanationSection(content = it) }
            layerPresent?.let { ExplanationSection(content = it.content) }
        }
    }
}

@Composable
internal fun QuestionExplanationTabs(
    flags: QuestionExplanationFlags,
    callbacks: QuestionExplanationCallbacks
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExplanationTabChip(
            text = "الشرح",
            selected = flags.explanationTab == 0,
            modifier = Modifier.weight(1f)
        ) { callbacks.onTab(0) }
        ExplanationTabChip(
            text = "الزبدة",
            selected = flags.explanationTab == 1,
            modifier = Modifier.weight(1f)
        ) { callbacks.onTab(1) }
    }
}

@Composable
internal fun QuestionZubdaCard(question: QuestionDto) {
    // The zubda card: the question's تجميعة text verbatim
    // (it arrives in the zubda field), in the same card
    // chrome as the explanation card.
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = EXPLANATION_CARD_TINT_ALPHA),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = sy.medpro.watani.data.tr("الزبدة:"),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(8.dp))
            ExplanationParagraphs(question.zubda ?: "")
        }
    }
}

@Composable
internal fun QuestionExplanationCard(question: QuestionDto) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = EXPLANATION_CARD_TINT_ALPHA),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MenuBook, contentDescription = null, tint = brandInk(), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = sy.medpro.watani.data.tr("الشرح السريري والتوضيح المرجعي:"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = brandInk()
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            ExplanationParagraphs(question.explanation ?: "")
        }
    }
}

@Composable
internal fun QuestionExplanationLoadState(
    explanationState: ExplanationUiState,
    hasExplanation: Boolean,
    dark: Boolean
) {
    when (val ex = explanationState) {
        // Present is rendered above, behind the
        // «إظهار الشرح» button; only the load states
        // remain here.
        is ExplanationUiState.Present -> Unit
        // Spinner only when this question actually HAS an
        // explanation (13 Nov rule): explanation-less
        // questions never show a loading arrow.
        ExplanationUiState.Loading -> if (hasExplanation) Box(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = brandInk()
            )
        } else Unit
        is ExplanationUiState.Failed -> Column(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(sy.medpro.watani.data.tr("تعذر تحميل الشرح — تحقق من الاتصال وحاول مجددًا."),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                border = BorderStroke(1.dp, if (dark) DarkPrimaryLift else MaroonPrimary),
                shape = MaterialTheme.shapes.medium,
                onClick = ex.retry
            ) {
                Text(sy.medpro.watani.data.tr("إعادة تحميل الشرح"), fontSize = 13.sp)
            }
        }
        ExplanationUiState.Absent, ExplanationUiState.Idle -> Unit
    }
}

/**
 * 1.2.109: explanation text as separated paragraphs — blank
 * lines and option markers each start a new paragraph, wide
 * line height and spacing, never one crowded block.
 */
@Composable
internal fun ExplanationParagraphs(text: String) {
    val paragraphs = rememberExplanationParagraphs(text)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        paragraphs.forEach { paragraph ->
            Text(
                text = paragraph,
                fontSize = 15.sp,
                lineHeight = 26.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun rememberExplanationParagraphs(text: String): List<String> =
    androidx.compose.runtime.remember(text) { explanationParagraphsOf(text) }

/** Pure paragraph splitter (unit-tested): blank-line blocks,
 * then a new paragraph before each option marker line. */
internal fun explanationParagraphsOf(text: String): List<String> {
    val optionStart = Regex(
        """(?m)^\s*(?:\([أبجدهوزح]\)|[أبجدهوزح][\).:-]|[A-E][\).:-])\s"""
    )
    return text.replace("\r\n", "\n")
        .split(Regex("""\n\s*\n"""))
        .flatMap { block ->
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val out = mutableListOf<String>()
            var current = StringBuilder()
            for (line in lines) {
                if (optionStart.containsMatchIn(line) && current.isNotEmpty()) {
                    out += current.toString().trim()
                    current = StringBuilder()
                }
                if (current.isNotEmpty()) current.append(' ')
                current.append(line)
            }
            if (current.isNotEmpty()) out += current.toString().trim()
            out
        }
        .filter { it.isNotBlank() }
}
