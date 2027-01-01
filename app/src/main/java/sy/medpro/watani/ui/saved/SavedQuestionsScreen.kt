package sy.medpro.watani.ui.saved

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.QUESTION_REPORT_SNIPPET_MAX_CHARS
import sy.medpro.watani.data.SavedQuestion
import sy.medpro.watani.data.SavedQuestionsStore
import sy.medpro.watani.data.TextNoteStore
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.data.safeOptionTexts
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.quiz.QuestionCard
import sy.medpro.watani.ui.quiz.QuestionFeedbackContext
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk

/**
 * «أسئلتي المحفوظة» (1.2.76): the saved-questions list.
 *
 * The student taps the bookmark on any question card; the
 * question (with its full re-askable payload) is saved on this
 * device only. This screen lists the saved questions — subject,
 * stem, saved date, and a marker when the question also has a
 * written note — and tapping a row opens the full question for
 * review (answerable, with its explanation, exactly like the
 * quiz card). Unsaving is the delete button on the row, or the
 * bookmark toggle inside the review itself.
 *
 * Everything here is local: no network, no sync, no upload.
 * A saved question opens from its stored snapshot, so the list
 * works even offline and even if the section is not downloaded.
 */
@Composable
fun SavedQuestionsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { SavedQuestionsStore(context) }
    val noteStore = remember { TextNoteStore(context) }
    var saved by remember { mutableStateOf(store.list()) }
    var reviewing by remember { mutableStateOf<SavedQuestion?>(null) }
    val refresh = { saved = store.list() }

    // 1.2.115: رجوع النظام من مراجعة سؤال يعود لقائمة
    // الأسئلة المحفوظة مثل زر الواجهة.
    androidx.activity.compose.BackHandler(enabled = reviewing != null) {
        reviewing = null
        refresh()
    }
    val entry = reviewing
    if (entry != null) {
        SavedQuestionReview(
            entry = entry,
            onBack = {
                reviewing = null
                refresh()
            }
        )
        return
    }

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("أسئلتي المحفوظة"), onBack = onBack) { padding ->
        if (saved.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                SavedQuestionsEmpty(onBack = onBack)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(saved, key = { it.key }) { item ->
                    SavedQuestionRow(
                        entry = item,
                        hasNote = noteStore.hasNote(item.key),
                        onOpen = { reviewing = item },
                        onDelete = {
                            store.delete(item.key)
                            refresh()
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun SavedQuestionRow(
    entry: SavedQuestion,
    hasNote: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (entry.subject.isNotBlank()) {
                    Surface(
                        color = brandInk().copy(alpha = 0.1f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = entry.subject,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = brandInk()
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = savedDateLabel(entry.savedAt),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = sy.medpro.watani.data.tr("إلغاء الحفظ"),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = entry.stem,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (hasNote) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = sy.medpro.watani.data.tr("لديك ملاحظة كتابية على هذا السؤال"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = brandInk()
                )
            }
        }
    }
}

@Composable
private fun SavedQuestionsEmpty(onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = goldInk().copy(alpha = 0.18f),
                modifier = Modifier.size(96.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Bookmark, contentDescription = null,
                        tint = brandInk(),
                        modifier = Modifier.size(48.dp)
                    )
                }
            }
            Text(sy.medpro.watani.data.tr("لا توجد أسئلة محفوظة حالياً."),
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                textAlign = TextAlign.Center
            )
            Text(sy.medpro.watani.data.tr("احفظ أي سؤال بالضغط على أيقونة الإشارة المرجعية في بطاقة السؤال، وستجده هنا لتراجعه متى شئت."),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(sy.medpro.watani.data.tr("تصفح الأقسام"))
            }
        }
    }
}

/** One saved question, opened for review: the same shared
 * QuestionCard as the quiz (answerable, explanation revealed
 * after answering), with the feedback buttons so the student
 * can edit the written note or unsave from here too. */
@Composable
internal fun SavedQuestionReview(entry: SavedQuestion, onBack: () -> Unit) {
    val dto = remember(entry.key) { entry.toDto() }
    val options = remember(entry.key) { safeOptionTexts(dto.options ?: emptyList()) }
    val correctIndices = remember(entry.key) { getCorrectIndices(dto, options) }
    var selected by rememberSaveable(entry.key) {
        mutableStateOf<Int?>(null)
    }
    // Rule-out («شطب الخيار») strikes for this review, same rule as
    // the quiz: toggleable only before answering.
    var ruledOut by remember(entry.key) {
        mutableStateOf<Set<Int>>(emptySet())
    }
    val feedback = remember(entry.key) {
        QuestionFeedbackContext(
            questionKey = entry.key,
            questionId = entry.questionId,
            sourcePath = entry.sourcePath,
            subject = entry.subject,
            title = entry.title,
            questionTextSnippet = entry.stem.take(QUESTION_REPORT_SNIPPET_MAX_CHARS),
            ltr = entry.ltr
        )
    }
    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("مراجعة السؤال"), onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                QuestionCard(
                    questionNumber = 1,
                    question = dto,
                    options = options,
                    ltr = entry.ltr,
                    selectedOption = selected,
                    correctIndices = correctIndices,
                    isAnswered = selected != null,
                    ruledOutIndices = ruledOut,
                    subjectLabel = entry.subject,
                    feedback = feedback,
                    onToggleRuleOut = { optIdx ->
                        if (selected == null) {
                            ruledOut = if (optIdx in ruledOut) ruledOut - optIdx else ruledOut + optIdx
                        }
                    },
                    onOptionSelected = { selected = it }
                )
            }
        }
    }
}

/** Day/month/year of the save, in the device locale. */
private fun savedDateLabel(savedAt: Long): String {
    return try {
        android.text.format.DateFormat.format("dd/MM/yyyy", java.util.Date(savedAt)).toString()
    } catch (_: Exception) {
        ""
    }
}
