package sy.medpro.watani.ui.quiz

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.SavedQuestion
import sy.medpro.watani.data.SavedQuestionsStore
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.data.safeOptionTexts
import sy.medpro.watani.data.safeText
import sy.medpro.watani.ui.theme.brandInk

/**
 * «حفظ السؤال» (1.2.76): a bookmark toggle on the question
 * card, next to the Favorite heart. One tap saves the question
 * (with its full re-askable payload) on this device only; the
 * student reviews it later from the drawer entry «أسئلتي
 * المحفوظة». The filled icon IS the indicator — no extra dot.
 *
 * This is deliberately NOT the heart: the heart («المفضلة»)
 * also covers clinical cases and is read by the gateway sync,
 * while a bookmark is question-only and strictly local — the
 * same privacy rule as the voice/text notes. The heart is
 * untouched.
 */

/** Builds the saved-question row for the card's question.
 * Returns null when the question cannot be saved (blank key
 * or blank stem) — the caller does nothing, it never crashes. */
fun buildSavedQuestion(
    question: QuestionDto,
    feedback: QuestionFeedbackContext,
    ltr: Boolean
): SavedQuestion? {
    val key = feedback.questionKey.trim()
    val stem = safeText(question.text).trim()
    if (key.isBlank() || stem.isBlank()) return null
    val options = safeOptionTexts(question.options ?: emptyList())
    return SavedQuestion(
        key = key,
        questionId = feedback.questionId.trim(),
        sourcePath = feedback.sourcePath.trim(),
        subject = feedback.subject.trim(),
        title = feedback.title.trim(),
        stem = stem,
        options = options,
        correctIndices = getCorrectIndices(question, options),
        explanation = safeText(question.explanation).trim(),
        whyCorrect = question.whyCorrect?.trim()?.ifBlank { null },
        whyWrong = question.whyWrong?.mapValues { (_, v) -> safeText(v) },
        summary = question.summary?.trim()?.ifBlank { null },
        zubda = question.zubda?.trim()?.ifBlank { null },
        ltr = ltr,
        savedAt = System.currentTimeMillis()
    )
}

@Composable
internal fun QuestionBookmarkButton(
    question: QuestionDto,
    feedback: QuestionFeedbackContext
) {
    val context = LocalContext.current
    val store = remember(feedback.questionKey) { SavedQuestionsStore(context) }
    var saved by remember(feedback.questionKey) { mutableStateOf(store.hasSaved(feedback.questionKey)) }
    IconButton(
        onClick = {
            if (saved) {
                store.delete(feedback.questionKey)
                saved = false
            } else {
                val entry = buildSavedQuestion(question, feedback, feedback.ltr) ?: return@IconButton
                store.save(entry)
                saved = true
            }
        },
        modifier = Modifier.size(32.dp)
    ) {
        Icon(
            imageVector = if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
            contentDescription = if (saved) "السؤال محفوظ — اضغط لإلغاء الحفظ" else "حفظ السؤال",
            tint = if (saved) brandInk() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/** Builds the favorites payload for the heart toggle (1.2.119).
 * The row key IS the heart key (question id, or stem when the
 * question carries no id) so the favorites list, the heart state
 * and the gateway fav_list always name the same question. */
fun buildFavoriteQuestion(
    question: QuestionDto,
    feedback: QuestionFeedbackContext?,
    subjectLabel: String,
    favKey: String
): SavedQuestion? {
    if (feedback != null) {
        return buildSavedQuestion(question, feedback, feedback.ltr)
            ?.copy(key = favKey)
    }
    val stem = safeText(question.text).trim()
    if (favKey.isBlank() || stem.isBlank()) return null
    val options = safeOptionTexts(question.options ?: emptyList())
    return SavedQuestion(
        key = favKey,
        questionId = question.id?.trim().orEmpty(),
        sourcePath = "",
        subject = subjectLabel,
        title = subjectLabel,
        stem = stem,
        options = options,
        correctIndices = getCorrectIndices(question, options),
        explanation = safeText(question.explanation).trim(),
        whyCorrect = question.whyCorrect?.trim()?.ifBlank { null },
        whyWrong = question.whyWrong?.mapValues { (_, v) -> safeText(v) },
        summary = question.summary?.trim()?.ifBlank { null },
        zubda = question.zubda?.trim()?.ifBlank { null },
        ltr = false,
        savedAt = System.currentTimeMillis()
    )
}

/** Keeps the favorites payload in step with the heart: adding a
 * favorite stores the full question, removing it deletes the
 * payload. The fav_list set itself stays the gateway-synced
 * record; this is the local half that makes the list open. */
internal fun syncFavoritePayload(
    context: Context,
    question: QuestionDto,
    feedback: QuestionFeedbackContext?,
    subjectLabel: String,
    favKey: String,
    isFavoriteAfterToggle: Boolean
) {
    val store = SavedQuestionsStore.favorites(context)
    if (isFavoriteAfterToggle) {
        buildFavoriteQuestion(question, feedback, subjectLabel, favKey)
            ?.let { store.save(it) }
    } else {
        store.delete(favKey)
    }
}
