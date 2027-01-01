package sy.medpro.watani.ui.quiz

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.TextNoteStore
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.data.VoiceNoteStore
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily
import sy.medpro.watani.ui.theme.brandInk

/**
 * Batch 5.4: QuestionCard children (header, stem, concept link)
 * extracted verbatim from the card; favorites state lives in the
 * header, exactly where the card kept it.
 */
@Composable
internal fun QuestionCardHeader(
    question: QuestionDto,
    questionNumber: Int,
    subjectLabel: String,
    timeSpentSeconds: Int?,
    // 1.2.74 «إبلاغ» + «ملاحظة صوتية» (+ 1.2.76 bookmark):
    // null hides all feedback buttons — the mistakes bank
    // re-uses the card without feedback.
    feedback: QuestionFeedbackContext? = null
) {
    val context = LocalContext.current
    // Account binding: favorites live per account, never in one shared store.
    val favUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    val favPrefsName = if (favUid.isNullOrBlank()) "watani_favorites" else "watani_favorites_$favUid"
    val favPrefs = remember(favUid) { context.getSharedPreferences(favPrefsName, android.content.Context.MODE_PRIVATE) }
    var favList by remember(favUid) { mutableStateOf(favPrefs.getStringSet("fav_list", emptySet()) ?: emptySet()) }
    val qId = question.id ?: question.text ?: "سؤال $questionNumber"
    val isFav = favList.contains(qId)
    // 1.2.76: the meta chips (time + session) moved to their own
    // row under the header — the header gained two 32dp buttons
    // (written note + bookmark) and the chips no longer fit on
    // one row with them on a narrow phone.
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = brandInk(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(text = sy.medpro.watani.data.tr("سؤال $questionNumber"),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                QuestionFavButton(isFav) {
                    val next = if (isFav) favList - qId else favList + qId
                    favPrefs.edit().putStringSet("fav_list", next).apply()
                    favList = next
                    // 1.2.119: the heart also stores/removes the
                    // full question payload, so «المفضلة» opens
                    // the question instead of listing a raw id.
                    syncFavoritePayload(
                        context,
                        buildFavoriteQuestion(
                            question, feedback, subjectLabel, qId
                        ),
                        qId,
                        !isFav
                    )
                }
                // 1.2.76: the bookmark toggle sits next to the
                // heart — the two one-tap saves stay visible.
                if (feedback != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    QuestionBookmarkButton(question, feedback)
                }
                // 1.2.80: share + report + notes moved into the
                // overflow menu — the header keeps two saves and
                // one menu button instead of six icons.
                Spacer(modifier = Modifier.width(4.dp))
                QuestionCardOverflowButton(question, subjectLabel, feedback)
            }
        }
        if (timeSpentSeconds != null || !question.session.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                QuestionMetaChips(question, timeSpentSeconds)
            }
        }
    }
}

/**
 * 1.2.80: the card's overflow menu — share + the feedback
 * cluster (report, voice note, written note) behind one
 * «خيارات إضافية» button, so the header shows two saves and
 * one menu instead of six icons. Same actions, same behaviour,
 * new place only: share still renders the image card.
 *
 * 1.2.80-fix: the feedback dialogs' state (which dialog is
 * open + the saved-note dots) lives HERE, above the menu —
 * never inside the DropdownMenu's Popup. In 1.2.80 it lived in
 * [QuestionFeedbackButtons] inside the menu, so tapping a
 * button closed the menu and destroyed the dialog state before
 * it opened — and composing an AlertDialog inside a Popup that
 * closes in the same frame crashed the app (BadTokenException).
 * The dialogs now render as siblings of the menu in
 * [QuestionFeedbackDialogs]; menu items only close the menu
 * and set which dialog opens. The dots re-read their stores
 * whenever a dialog closes or a note changes (dotsVersion).
 */
@Composable
internal fun QuestionCardOverflowButton(
    question: QuestionDto,
    subjectLabel: String,
    feedback: QuestionFeedbackContext?
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var visibleDialog by remember(feedback?.questionKey) { mutableStateOf<FeedbackDialog?>(null) }
    var dotsVersion by remember(feedback?.questionKey) { mutableIntStateOf(0) }
    val context = LocalContext.current
    val shareScope = rememberCoroutineScope()
    val voiceStore = remember(feedback?.questionKey) { VoiceNoteStore(context) }
    val textStore = remember(feedback?.questionKey) { TextNoteStore(context) }
    val hasNote = remember(feedback?.questionKey, dotsVersion) {
        feedback?.let { voiceStore.hasNote(it.questionKey) } == true
    }
    val hasTextNote = remember(feedback?.questionKey, dotsVersion) {
        feedback?.let { textStore.hasNote(it.questionKey) } == true
    }
    val onShare: () -> Unit = {
        menuExpanded = false
        shareScope.launch(Dispatchers.IO) {
            shareQuestionAsImage(context, question, subjectLabel)
        }
    }
    Box {
        IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = sy.medpro.watani.data.tr("خيارات إضافية"),
                tint = brandInk(),
                modifier = Modifier.size(20.dp)
            )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            QuestionOverflowMenuContent(
                hasFeedback = feedback != null,
                hasNote = hasNote,
                hasTextNote = hasTextNote,
                onFeedbackClick = { dialog -> menuExpanded = false; visibleDialog = dialog },
                onShare = onShare
            )
        }
        if (feedback != null) {
            QuestionFeedbackDialogs(
                feedback = feedback,
                visibleDialog = visibleDialog,
                onDialogDismiss = { visibleDialog = null; dotsVersion++ },
                onNoteChanged = { dotsVersion++ }
            )
        }
    }
}

/** 1.2.80-fix: the overflow menu's items, extracted so
 * [QuestionCardOverflowButton] stays under detekt's LongMethod
 * cap after the dialog state moved above the menu. The share
 * item and the feedback row behave exactly as before; the
 * feedback buttons only report taps — the dialogs live at
 * card level in [QuestionFeedbackDialogs]. */
@Composable
private fun QuestionOverflowMenuContent(
    hasFeedback: Boolean,
    hasNote: Boolean,
    hasTextNote: Boolean,
    onFeedbackClick: (FeedbackDialog) -> Unit,
    onShare: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(sy.medpro.watani.data.tr("مشاركة السؤال")) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = null,
                tint = brandInk()
            )
        },
        onClick = onShare
    )
    if (hasFeedback) {
        HorizontalDivider()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            QuestionFeedbackButtons(
                hasNote = hasNote,
                hasTextNote = hasTextNote,
                onReportClick = { onFeedbackClick(FeedbackDialog.REPORT) },
                onVoiceNoteClick = { onFeedbackClick(FeedbackDialog.VOICE_NOTE) },
                onTextNoteClick = { onFeedbackClick(FeedbackDialog.TEXT_NOTE) }
            )
        }
    }
}

@Composable
internal fun QuestionFavButton(isFav: Boolean, onToggle: () -> Unit) {
    IconButton(
        onClick = onToggle,
        // Tablet 1.2.75: 48 dp touch target (was 32 dp).
        modifier = Modifier.size(40.dp)
    ) {
        Icon(
            imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = sy.medpro.watani.data.tr("إضافة للمفضلة"),
            tint = if (isFav) Color.Red else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
internal fun QuestionMetaChips(question: QuestionDto, timeSpentSeconds: Int?) {
    if (timeSpentSeconds != null) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(text = sy.medpro.watani.data.tr("زمن الحل: ${timeSpentSeconds}ث"),
                fontSize = 11.sp,
                color = brandInk(),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
    }
    if (!question.session.isNullOrEmpty()) {
        Surface(
            color = brandInk().copy(alpha = 0.1f),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = question.session,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = brandInk()
            )
        }
    }
}

@Composable
internal fun QuestionStemBlock(
    rawStem: String,
    figureRepo: WataniRepository,
    enrichment: UworldEnrichDto?
) {
    Text(
        text = rawStem,
        fontFamily = NotoSansArabicFontFamily,
        fontSize = 16.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface
    )

    // Question figures (build 1.2.65, the doctor's rule): a
    // figure the question itself carries (stem/attached
    // positions) is part of the question — it renders here,
    // above the options, BEFORE any answer. Pure explanation
    // figures stay below, in the enrichment block under the
    // revealed answer (see QuestionFigures.kt).
    QuestionAreaFigures(figureRepo, enrichment)

    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
internal fun QuestionConceptLink(
    conceptUnitId: String?,
    onOpenConceptUnit: (String) -> Unit
) {
    // «شرح فكرة هالسؤال» (1.2.13): a plain text link under the
    // options, shown only when this question's topic matched a
    // downloaded «ادرس مع ميد برو» unit. Uncovered topics (and
    // devices with no concepts pack) render nothing here.
    if (!conceptUnitId.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { onOpenConceptUnit(conceptUnitId) }
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            Icon(
                Icons.Default.MenuBook,
                contentDescription = null,
                tint = brandInk(),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = sy.medpro.watani.data.tr("شرح فكرة هالسؤال"),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk(),
                style = androidx.compose.material3.LocalTextStyle.current.copy(
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
                )
            )
        }
    }
}

internal data class QuestionCardBodyData(
    val questionNumber: Int,
    val question: QuestionDto,
    val options: List<String>,
    val selectedOption: Int?,
    val correctIndices: List<Int>,
    val isAnswered: Boolean,
    val ruledOutIndices: Set<Int>,
    val ltr: Boolean,
    val timeSpentSeconds: Int?,
    val subjectLabel: String,
    val enrichment: UworldEnrichDto?,
    val conceptUnitId: String?,
    val structuredContent: sy.medpro.watani.ui.explanation.ExplanationContent?,
    val explanationState: sy.medpro.watani.ui.explanation.ExplanationUiState,
    val girl: Boolean,
    val dark: Boolean,
    val figureRepo: WataniRepository,
    // 1.2.74: null hides the report + voice-note buttons (1.2.76:
    // also the written note + bookmark).
    val feedback: QuestionFeedbackContext? = null,
    val solutionHidden: Boolean = false,
    val solutionRevealed: Boolean = false,
    val onRevealSolution: (() -> Unit)? = null,
    val allowChangeAnswer: Boolean = false
)

@Composable
internal fun QuestionCardBody(
    data: QuestionCardBodyData,
    optionCallbacks: QuestionOptionCallbacks,
    onOpenConceptUnit: (String) -> Unit
) {
    val question = data.question
    // «إظهار الشرح» (doctor's order, build 1.2.3): after answering,
    // NOTHING of the explanation shows automatically — a single button
    // reveals all of it (embedded text, structured fields, layer
    // content) inline in this card's natural scroll column: no text
    // clipping, no capped height, no nested scroll.
    // 1.2.71 companion fix (Morhaf investigation): the open state
    // was a plain remember inside a keyless lazy item — scrolling
    // the card off destroyed it and the explanation collapsed.
    // Saveable state + the caller's item keys keep it attached to
    // its question for the whole session.
    var showExplanation by androidx.compose.runtime.saveable.rememberSaveable(question.id) { mutableStateOf(false) }
    // «الزبدة» tabs (build 1.2.10, doctor's final order 13 Nov 2026):
    // when the question carries a zubda field — its existing تجميعة
    // block, split out of the merged explanation string by the content
    // builders with zero content change — the revealed explanation area
    // opens with a «الشرح» | «الزبدة» tab row side by side. الشرح is
    // the default and renders exactly what rendered before; الزبدة
    // swaps the zubda text into the same card area. A question with no
    // zubda shows NO tab row at all and behaves exactly as in 1.2.9
    // (the same no-content-no-card rule, one level up).
    var explanationTab by androidx.compose.runtime.saveable.rememberSaveable(question.id) { mutableStateOf(0) }
    val hasZubda = !question.zubda.isNullOrBlank()

    QuestionCardHeader(question, data.questionNumber, data.subjectLabel, data.timeSpentSeconds, data.feedback)

    Spacer(modifier = Modifier.height(4.dp))

    // English-bank mode (questions_en/): stems and options render
    // LTR; the card chrome and the (Arabic) explanation below
    // stay RTL.
    CompositionLocalProvider(LocalLayoutDirection provides if (data.ltr) LayoutDirection.Ltr else LocalLayoutDirection.current) {
        QuestionStemBlock(question.text ?: "", data.figureRepo, data.enrichment)
        QuestionOptionsColumn(
            options = data.options,
            state = QuestionOptionState(
                data.selectedOption, data.correctIndices,
                // Revealed-before-answering locks the options and
                // colours the correct one, without recording an
                // answer (stats/mistakes untouched).
                data.isAnswered || data.solutionRevealed,
                data.ruledOutIndices, data.girl,
                data.dark, data.solutionHidden, data.allowChangeAnswer
            ),
            enrichment = data.enrichment,
            callbacks = optionCallbacks
        )
    }

    QuestionConceptLink(data.conceptUnitId, onOpenConceptUnit)

    if (data.solutionHidden && data.onRevealSolution != null) {
        Spacer(modifier = Modifier.height(10.dp))
        androidx.compose.material3.OutlinedButton(
            onClick = data.onRevealSolution,
            modifier = Modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
        ) {
            Icon(
                Icons.Default.Visibility,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                sy.medpro.watani.data.tr("إظهار حل هذا السؤال فقط"),
                fontWeight = FontWeight.Bold
            )
        }
    }

    AnimatedVisibility(
        visible = (data.isAnswered || data.solutionRevealed) &&
            !data.solutionHidden,
        enter = expandVertically(animationSpec = tween(EXPLANATION_EXPAND_MS)) + fadeIn(),
        exit = shrinkVertically(animationSpec = tween(EXPLANATION_COLLAPSE_MS)) + fadeOut()
    ) {
        QuestionExplanationBody(
            content = QuestionContentBundle(question, data.structuredContent, data.enrichment),
            explanationState = data.explanationState,
            flags = QuestionExplanationFlags(showExplanation, explanationTab, hasZubda, data.dark),
            callbacks = QuestionExplanationCallbacks(
                onShow = { showExplanation = true },
                onTab = { explanationTab = it }
            )
        )
    }
}

// 1.2.80: the question screen's light signature — one thin gold
// gradient strip across the card's top edge (theme gold only,
// fading out; NOT a gold frame, and no second gold border
// anywhere). It marks the stem area apart from the options
// below it.
@Composable
internal fun QuestionCardGoldStrip() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(GoldAccent, GoldAccent.copy(alpha = 0.4f))
                )
            )
    )
}
