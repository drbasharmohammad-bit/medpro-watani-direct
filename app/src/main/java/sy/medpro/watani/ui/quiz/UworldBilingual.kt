package sy.medpro.watani.ui.quiz
import sy.medpro.watani.data.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.UworldEnglishDto
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

/** Option labels for the English view (UWorld questions carry up
 * to ten options). */
internal val UWORLD_LABELS_EN = listOf("A", "B", "C", "D", "E", "F", "G", "H", "I", "J")

private const val TOGGLE_IDLE_ALPHA = 0.08f

/** The published bank's Arabic label set, for resolving a letter
 * key when a record's own labels are somehow absent. */
private val UWORLD_LABELS_AR = listOf("أ", "ب", "ج", "د", "هـ", "و", "ز", "ح", "ط", "ي")

/**
 * One published UWorld question in its English view (build 1.2.65,
 * the Step 1 bank pattern): stem, options and explanation come from
 * the proven English record; the correct key is re-expressed as a
 * 0-based index (the quiz key resolver accepts a number for every
 * label set), resolved from the Arabic record's own letter so both
 * languages mark the same option — the English options are stored
 * in our published order for exactly this. The Arabic-authored
 * structured explanation fields do not exist in English and are
 * cleared, so the English view shows the original explanation only.
 *
 * D-02 (Wave 1): the switch is ALL-OR-NOTHING per record. The
 * English view is produced ONLY when the sidecar record is
 * complete: stemEn non-blank AND optionsEn non-empty AND
 * explanationEn non-blank AND the English option count equals
 * this (Arabic) record's option count. Any partial record returns
 * the Arabic record EXACTLY as published — a hybrid question
 * (one language's stem over the other's options or explanation)
 * is never produced.
 */
internal fun QuestionDto.withUworldEnglish(en: UworldEnglishDto?): QuestionDto {
    // Each field is extracted nullable first; if ANY is missing
    // the record is partial and the Arabic original is returned.
    // (QuestionDto.options is itself nullable: a null Arabic option
    // list never matches a non-empty English count either.)
    val stem = en?.stemEn?.takeIf { it.isNotBlank() }
    val opts = en?.optionsEn?.takeIf { it.isNotEmpty() && it.size == options?.size }
    val expl = en?.explanationEn?.takeIf { it.isNotBlank() }
    return if (stem == null || opts == null || expl == null) {
        this
    } else {
        val idx = when (val c = correct) {
            is Number -> c.toInt()
            is String -> optionLabels?.indexOf(c)?.takeIf { it >= 0 }
                ?: UWORLD_LABELS_AR.indexOf(c).takeIf { it >= 0 } ?: 0
            else -> 0
        }
        copy(
            text = stem,
            options = opts,
            optionLabels = UWORLD_LABELS_EN.take(opts.size),
            correct = idx,
            correctIndices = null,
            explanation = expl,
            whyCorrect = null,
            whyWrong = null,
            summary = null,
            zubda = null
        )
    }
}

/** AR/EN display toggle for UWorld quizzes (build 1.2.65): the
 * Step 1 bank chip pattern in the quiz palette — the student reads
 * each question in the language they prefer. */
@Composable
internal fun UworldLangToggle(
    langAr: Boolean,
    onToggleLang: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(false to "English", true to "العربية").forEach { (ar, label) ->
            val selected = langAr == ar
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (selected) MaroonPrimary else brandInk().copy(alpha = TOGGLE_IDLE_ALPHA)
                    )
                    .clickable { onToggleLang(ar) }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(tr(label),
                    fontFamily = NotoSansArabicFontFamily,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 12.5.sp,
                    color = if (selected) GoldAccent else brandInk()
                )
            }
        }
    }
}
