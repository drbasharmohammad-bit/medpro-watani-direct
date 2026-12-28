@file:Suppress("LongParameterList", "MagicNumber") // 1.2.85 new-feature UI/logic bundles; reviewed against detekt report.

package sy.medpro.watani.ui.anki

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.ui.icons.SubjectIcon
import sy.medpro.watani.ui.icons.subjectIconRes
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.goldInk

/**
 * «بطاقاتي» home (build 1.2.54, doctor's order): the student authors
 * their own flashcards by hand — front filled separately from back,
 * no voice anywhere — stored locally per account, listed in the same
 * list shape as the built-in deck's cards, and studied with the same
 * mechanism and the same FSRS scheduler/store (the card id is its
 * FSRS key): front only, tap to flip, back only, four grade buttons.
 * 1.2.85 reshapes only the fill-in entry and the review chrome to
 * the approved mockup (kitchen-ui-mockups/mockup-fsrs-v4): face
 * panels with «الوجه»/«الخلف» chips, a gold-edged card, a pill flip
 * button and the «كيف كان تذكّرك؟» grade prompt. Three internal
 * states — list, editor (create/edit), study session — with
 * sequential back navigation (session/editor step back to the list
 * first).
 */
@Suppress("LongMethod", "CyclomaticComplexMethod")
// One cohesive screen state machine (list/editor/study switching
// with sequential back) — same accepted pattern as the other
// multi-state section screens in this codebase.
@Composable
fun UserCardsHome(subjectNames: List<String> = emptyList()) {
    val context = LocalContext.current
    val cardsChange by UserCards.changes.collectAsStateWithLifecycle()
    val srsChange by FsrsStore.changes.collectAsStateWithLifecycle()
    val cards = remember(cardsChange) { UserCards.list(context) }
    val dueCount = remember(cards, srsChange) {
        FsrsStore.dueCount(context, cards.map { it.id })
    }

    var editing by remember { mutableStateOf<UserCard?>(null) }
    var creating by remember { mutableStateOf(false) }
    var sessionQueue by remember { mutableStateOf<List<UserCard>?>(null) }

    val inSubState = editing != null || creating || sessionQueue != null
    BackHandler(enabled = inSubState) {
        editing = null
        creating = false
        sessionQueue = null
    }

    when {
        creating || editing != null -> {
            UserCardEditor(
                initial = editing,
                subjectNames = subjectNames,
                onSave = { front, back, subject ->
                    if (editing != null) {
                        UserCards.update(context, editing!!.id, front, back, subject)
                    } else {
                        UserCards.add(context, front, back, subject)
                    }
                    editing = null
                    creating = false
                },
                onSaveAndAddAnother = if (editing == null) {
                    { front, back, subject -> UserCards.add(context, front, back, subject) }
                } else {
                    null
                },
                onCancel = {
                    editing = null
                    creating = false
                }
            )
        }
        sessionQueue != null -> {
            UserCardStudySession(
                queue = sessionQueue!!,
                onExit = { sessionQueue = null }
            )
        }
        else -> {
            UserCardsList(
                cards = cards,
                dueCount = dueCount,
                subjectNames = subjectNames,
                onCreate = { creating = true },
                onEdit = { editing = it },
                onStudyDue = { sessionQueue = dueQueue(context, cards) },
                onStudyAll = { sessionQueue = cards },
                // دراسة حسب المادة (1.2.87): نفس FSRS وجدولته،
                // مقصورة على بطاقات المادة المختارة.
                onStudySubject = { subjectCards, dueOnly ->
                    sessionQueue = if (dueOnly) {
                        dueQueue(context, subjectCards)
                    } else {
                        subjectCards
                    }
                }
            )
        }
    }
}

@Suppress("LongMethod") // one list surface: header, study actions, cards/empty state
@Composable
private fun UserCardsList(
    cards: List<UserCard>,
    dueCount: Int,
    subjectNames: List<String>,
    onCreate: () -> Unit,
    onEdit: (UserCard) -> Unit,
    onStudyDue: () -> Unit,
    onStudyAll: () -> Unit,
    onStudySubject: (List<UserCard>, Boolean) -> Unit
) {
    val context = LocalContext.current
    val hasFresh = remember(cards) {
        cards.any { FsrsStore.state(context, it.id) == null }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("بطاقاتي"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = brandInk())
                Text(sy.medpro.watani.data.tr(when {
                        cards.isEmpty() -> "لم تنشئ أي بطاقة بعد — اكتب بطاقاتك بنفسك وادرسها بتكرار متباعد ذكي (FSRS)."
                        dueCount > 0 -> "لديك ${cards.size} بطاقة، منها $dueCount مستحقة اليوم."
                        else -> "لديك ${cards.size} بطاقة، ولا مستحقات اليوم."
                    }),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Button(
                onClick = onCreate,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(sy.medpro.watani.data.tr("بطاقة جديدة"), fontSize = 13.sp)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (cards.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onStudyDue,
                    enabled = dueCount > 0 || hasFresh,
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.medium
                ) { Text(sy.medpro.watani.data.tr("دراسة المستحقة ($dueCount)"), fontSize = 13.sp) }
                OutlinedButton(
                    onClick = onStudyAll,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.medium
                ) { Text(sy.medpro.watani.data.tr("دراسة الكل"), fontSize = 13.sp) }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
        if (cards.isEmpty()) {
            UserCardsEmptyState()
        } else {
            // 1.2.87 (أمر المالك): «بطاقاتي» مجمعة حسب المواد مثل
            // المجموعة الجاهزة — قسم لكل مادة ببطاقاتها، والقديمة
            // بلا مادة بقسم «عام / غير مصنفة» أخيراً، لا تضيع.
            val groups = UserCardLogic.groupBySubject(cards, subjectNames)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                groups.forEach { (subject, subjectCards) ->
                    item(key = "subject:$subject") {
                        UserCardSubjectHeader(
                            subject = subject,
                            subjectCards = subjectCards,
                            onStudySubject = { dueOnly ->
                                onStudySubject(subjectCards, dueOnly)
                            }
                        )
                    }
                    items(subjectCards, key = { it.id }) { card ->
                        UserCardRow(card = card, onEdit = { onEdit(card) })
                    }
                }
            }
        }
    }
}

/**
 * One subject section header of «بطاقاتي» (1.2.87), shaped like
 * the ready deck's subject rows: subject icon + name, card/due
 * counts, and study-this-subject actions (all of it, or its
 * due+fresh queue) under the same FSRS scheduler.
 */
@Composable
private fun UserCardSubjectHeader(
    subject: String,
    subjectCards: List<UserCard>,
    onStudySubject: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val dueCount = FsrsStore.dueCount(context, subjectCards.map { it.id })
    val hasFresh = subjectCards.any { FsrsStore.state(context, it.id) == null }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = brandInk().copy(alpha = 0.08f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (subjectIconRes(subject) != null) {
                    SubjectIcon(subject, Modifier.size(30.dp))
                    Spacer(modifier = Modifier.size(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        subject,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk()
                    )
                    Text(sy.medpro.watani.data.tr("${subjectCards.size} بطاقة" +
                            if (dueCount > 0) " • $dueCount مستحقة اليوم" else ""),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onStudySubject(false) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.medium
                ) { Text(sy.medpro.watani.data.tr("دراسة المادة"), fontSize = 13.sp, maxLines = 1) }
                OutlinedButton(
                    onClick = { onStudySubject(true) },
                    enabled = dueCount > 0 || hasFresh,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.medium
                ) { Text(sy.medpro.watani.data.tr("مستحقة المادة ($dueCount)"), fontSize = 13.sp, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun UserCardsEmptyState() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Style, contentDescription = null, tint = brandInk(), modifier = Modifier.size(56.dp))
            Spacer(modifier = Modifier.height(10.dp))
            Text(sy.medpro.watani.data.tr("بطاقة جيدة = معلومة واحدة: الوجه يطلبها والخلف يعطيها."),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun UserCardRow(card: UserCard, onEdit: () -> Unit) {
    val context = LocalContext.current
    val state = FsrsStore.state(context, card.id)
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(card.front, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2)
                Text(
                    card.back,
                    fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                card.sourceLabel()?.let { source ->
                    Text(source, fontSize = 11.sp, color = goldInk(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(sy.medpro.watani.data.tr(when {
                        state == null -> "جديدة — لم تُدرس بعد"
                        state.dueAtMillis <= System.currentTimeMillis() -> "مستحقة الآن"
                        else -> "مراجعتها القادمة مجدولة"
                    }),
                    fontSize = 11.sp,
                    color = brandInk()
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = sy.medpro.watani.data.tr("تعديل"), tint = brandInk())
            }
            IconButton(onClick = { UserCards.delete(context, card.id) }) {
                Icon(Icons.Default.Delete, contentDescription = sy.medpro.watani.data.tr("حذف"), tint = errorInk())
            }
        }
    }
}

/** Small «الوجه»/«الخلف» chip of the approved mockup. */
@Composable
private fun FaceChip(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(sy.medpro.watani.data.tr(label),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = goldInk(),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
        )
    }
}

/**
 * One face of the manual fill-in: a spacious gold-edged panel in the
 * review card's own shape, the face chip on top and the student's
 * own text inside — front and back are filled separately, by hand.
 */
@Composable
private fun UserCardFaceField(
    chip: String,
    hint: String,
    value: String,
    minLines: Int,
    onValueChange: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.65f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            FaceChip(chip)
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = {
                    Text(
                        hint,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                    )
                },
                textStyle = TextStyle(fontSize = 17.sp, lineHeight = 26.sp),
                modifier = Modifier.fillMaxWidth(),
                minLines = minLines,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent
                )
            )
        }
    }
}

@Suppress("LongMethod") // one editor surface: title, two face panels, actions
@Composable
private fun UserCardEditor(
    initial: UserCard?,
    subjectNames: List<String>,
    onSave: (String, String, String) -> Unit,
    onSaveAndAddAnother: ((String, String, String) -> Unit)?,
    onCancel: () -> Unit
) {
    var front by remember(initial) { mutableStateOf(initial?.front ?: "") }
    var back by remember(initial) { mutableStateOf(initial?.back ?: "") }
    // 1.2.87: المادة تُختار عند الإضافة (نفس مواد المجموعة
    // الجاهزة) فتنزل البطاقة بمادتها؛ «عام» خيار صريح أخير.
    var subject by remember(initial) {
        mutableStateOf(initial?.subjectLabel() ?: USER_CARD_GENERAL_SUBJECT)
    }
    val subjectOptions = subjectNames.distinct() + USER_CARD_GENERAL_SUBJECT
    val savable = UserCardLogic.isSavable(front, back)
    // Tablet 1.2.75: the card editor form is capped at 560 dp and
    // centred instead of stretching across a tablet.
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(sy.medpro.watani.data.tr(if (initial == null) "بطاقة جديدة" else "تعديل البطاقة"),
                fontWeight = FontWeight.Bold, fontSize = 20.sp, color = brandInk()
            )
            Text(sy.medpro.watani.data.tr("عبّئ الوجه والخلف بنفسك: الوجه يطلب معلومة واحدة محددة، " +
                    "والخلف يعطي المعلومة نفسها بصياغة نظيفة."),
                fontSize = 13.sp, lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
            AnkiDropdown(
                label = sy.medpro.watani.data.tr("المادة"),
                options = subjectOptions,
                selected = subject,
                onSelected = { subject = it },
                modifier = Modifier.fillMaxWidth()
            )
            UserCardFaceField(
                chip = "الوجه",
                hint = "ماذا تطلب البطاقة؟ اكتب السؤال أو المعلومة المطلوبة…",
                value = front,
                minLines = 3,
                onValueChange = { front = it }
            )
            UserCardFaceField(
                chip = "الخلف",
                hint = "المعلومة نفسها بصياغة نظيفة…",
                value = back,
                minLines = 4,
                onValueChange = { back = it }
            )
            if (!savable) {
                Text(sy.medpro.watani.data.tr("املأ الوجه والخلف معاً ليُفعَّل الحفظ."),
                    fontSize = 12.sp,
                    color = goldInk()
                )
            }
            Button(
                onClick = { onSave(front, back, subject) },
                enabled = savable,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(50)
            ) { Text(sy.medpro.watani.data.tr("حفظ البطاقة"), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            if (onSaveAndAddAnother != null) {
                OutlinedButton(
                    onClick = {
                        onSaveAndAddAnother(front, back, subject)
                        front = ""
                        back = ""
                    },
                    enabled = savable,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(50)
                ) { Text(sy.medpro.watani.data.tr("حفظ وإضافة بطاقة أخرى"), fontSize = 14.sp) }
            }
            Text(sy.medpro.watani.data.tr("بعد الحفظ تظهر بطاقتك في «بطاقاتي» تحت مادتها وتُراجع بنفس جدولة FSRS لباقي البطاقات."),
                fontSize = 12.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            )
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(sy.medpro.watani.data.tr("إلغاء"))
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun UserCardSessionDone(reviewed: Int, onExit: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.Style, contentDescription = null, tint = brandInk(), modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(sy.medpro.watani.data.tr("أنهيت الجلسة"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = brandInk())
        Text(sy.medpro.watani.data.tr("راجعت $reviewed بطاقة — ستعود إليك كل بطاقة في موعدها المجدول بـFSRS."),
            fontSize = 13.sp, textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onExit,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            shape = MaterialTheme.shapes.medium
        ) { Text(sy.medpro.watani.data.tr("عودة لبطاقاتي")) }
    }
}

/**
 * The review itself — the base card's mechanism exactly, nothing
 * else: front only, tap (or the pill button) flips to back only,
 * then the same four FSRS grade buttons grade through the same
 * FsrsStore under the card's own id.
 */
@Suppress("LongMethod") // one study-session flow: progress, card, flip, grade row
@Composable
private fun UserCardStudySession(queue: List<UserCard>, onExit: () -> Unit) {
    val context = LocalContext.current
    var index by remember(queue) { mutableStateOf(0) }
    var showAnswer by remember(queue) { mutableStateOf(false) }
    var reviewed by remember(queue) { mutableStateOf(0) }

    if (index >= queue.size) {
        UserCardSessionDone(reviewed = reviewed, onExit = onExit)
        return
    }

    val card = queue[index]
    Column(modifier = Modifier.fillMaxSize()) {
        LinearProgressIndicator(
            progress = { ((index + 1).toFloat() / queue.size.toFloat()).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = GoldAccent,
            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        )
        Text(sy.medpro.watani.data.tr("بطاقة ${index + 1} من ${queue.size}"),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.65f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier.fillMaxWidth().weight(1f).clickable { showAnswer = !showAnswer }
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                FaceChip(if (!showAnswer) "الوجه" else "الخلف")
                Spacer(modifier = Modifier.height(20.dp))
                FlashcardFaceText(text = if (!showAnswer) card.front else card.back)
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        if (showAnswer) {
            Text(sy.medpro.watani.data.tr("كيف كان تذكّرك؟"),
                fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk()
            )
            Spacer(modifier = Modifier.height(8.dp))
            FsrsGradeButtons(
                intervals = AnkiGrade.values().associateWith { g ->
                    formatFsrsInterval(FsrsStore.previewIntervalDays(context, card.id, g))
                },
                onGrade = { grade ->
                    FsrsStore.grade(context, card.id, grade)
                    showAnswer = false
                    reviewed++
                    index++
                }
            )
        } else {
            Button(
                onClick = { showAnswer = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(50)
            ) { Text(sy.medpro.watani.data.tr("اضغط البطاقة لقلبها"), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            Spacer(modifier = Modifier.height(8.dp))
            Text(sy.medpro.watani.data.tr("تذكّر الجواب بنفسك قبل القلب — الخلف مخفي تماماً حتى تضغط."),
                fontSize = 12.sp, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            )
        }
        TextButton(onClick = onExit, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(sy.medpro.watani.data.tr("إنهاء الجلسة"))
        }
    }
}
