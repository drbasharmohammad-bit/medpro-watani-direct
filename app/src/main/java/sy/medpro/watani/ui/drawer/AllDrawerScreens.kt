@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.drawer

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.data.ContactLinksStore
import sy.medpro.watani.data.GuideEnvelope
import sy.medpro.watani.data.GuideGroupDto
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.simulator.ExamSimulatorScreen
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.WidthBreakpoints

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawerScreenScaffold(title: String, onBack: (() -> Unit)?, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = onBack) {
                SlimBarTitle(title)
            }
        },
        content = { padding ->
            // Tablet pass (1.2.5): every drawer screen's content is
            // centered under a governed max width on wide windows
            // instead of stretching edge to edge; at phone widths the
            // cap never binds and layouts are byte-identical. Screens
            // keep consuming the Scaffold padding themselves, exactly
            // as before.
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(modifier = Modifier.widthIn(max = WidthBreakpoints.CONTENT_MAX).fillMaxSize()) {
                    content(padding)
                }
            }
        }
    )
}

// 1. Profile — Team 1: must NOT crash when signed out. Signed-out users
// see a signed-out state with an optional Google sign-in button; sign-in
// never blocks entry or free sections (MainActivity no longer gates).
@Composable
fun ProfileScreen(onBack: () -> Unit, onOpenRateCalc: () -> Unit = {}) {
    val state = rememberProfileScreenState()
    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("الملف الشخصي"), onBack = onBack) { padding ->
        // Tablet 1.2.75: the profile form is capped at 560 dp and
        // centred instead of stretching across a tablet.
        Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier =
                Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).padding(
                    bottom = 16.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ProfileContent(state = state, onOpenRateCalc = onOpenRateCalc)
        }
        }
    }
}


// 2. Subscription & Activation — Team 1: Worker activation API.
// Firestore code validation was replaced (see WorkerActivationApi).
// Device list display was removed: the Worker contract has no
// list-devices endpoint, so bound devices can no longer be shown here.
@Composable
fun ActivationScreen(onBack: () -> Unit, onActivationChanged: () -> Unit = {}) {
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }
    var statusMessage by remember {
        mutableStateOf(WorkerActivationApi.activatedCode(context)?.let { "الحساب مفعل بالكود: $it" }
            ?: "الحساب غير مفعل. يرجى إدخال كود تفعيل صحيح.")
    }
    var isActivated by remember { mutableStateOf(WorkerActivationApi.isActivated(context)) }
    var isLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("الاشتراك وتفعيل الحساب"), onBack = onBack) { padding ->
        // Tablet 1.2.75: the activation form is capped at 560 dp
        // and centred instead of stretching across a tablet.
        Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(16.dp)) {
            ActivationStatusCard(isActivated = isActivated, statusMessage = statusMessage)
            Spacer(modifier = Modifier.height(20.dp))
            if (!isActivated) {
                ActivationCodeForm(
                    code = code,
                    isLoading = isLoading,
                    onCodeChange = { code = it },
                    onActivate = {
                        activateWithCode(scope, context, code, ActivationUiCallbacks(
                            { isLoading = it }, { statusMessage = it }, { isActivated = it }
                        ))
                    }
                )
            } else {
                ActivationRevokeButton(isLoading = isLoading) {
                    revokeActivation(scope, context, ActivationUiCallbacks(
                        { isLoading = it }, { statusMessage = it }, { isActivated = it }
                    ), onActivationChanged)
                }
            }
        }
        }
    }
}

@Composable
fun StudyGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var guideEnvelope by remember { mutableStateOf<GuideEnvelope?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedGroup by remember { mutableStateOf<GuideGroupDto?>(null) }

    // Disk-only reload (cache audit fix F6, 1.2.45): reads the
    // installed guide + silent refresh; NEVER starts a download —
    // the first download belongs to PackDownloadManager (below),
    // so it survives leaving this screen (and cannot loop on the
    // manager's completion signal).
    fun reloadGuide() {
        scope.launch {
            isLoading = true
            guideEnvelope = loadGuideEnvelopeFromDisk(context)
            isLoading = false
        }
    }

    fun loadGuide() {
        scope.launch {
            val repo = WataniRepository(context)
            if (repo.getGuideEnvelope() == null) {
                // F6: the manager owns the first download; the
                // observers below reload from disk when it lands.
                isLoading = true
                PackDownloadManager.startDownload(context, "guide.json")
            } else reloadGuide()
        }
    }

    LaunchedEffect(Unit) { loadGuide() }

    GuidePackObservers(
        envelopeLoaded = guideEnvelope != null,
        onReload = { reloadGuide() },
        onFailure = { isLoading = false }
    )

    // 1.2.115: رجوع النظام من مجموعة يعود لقائمة المجموعات
    // مثل زر الواجهة — كان يغلق الدليل كله.
    androidx.activity.compose.BackHandler(enabled = selectedGroup != null) {
        selectedGroup = null
    }
    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("دليل الدراسة"), onBack = { if (selectedGroup != null) selectedGroup = null else onBack() }) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                isLoading -> StudyGuideLoading()
                guideEnvelope == null || guideEnvelope?.groups.isNullOrEmpty() -> StudyGuideEmpty { loadGuide() }
                selectedGroup == null -> StudyGuideGroupList(groups = guideEnvelope!!.groups!!) { selectedGroup = it }
                else -> StudyGuideGroupContent(group = selectedGroup!!)
            }
        }
    }
}

@Composable
fun WrongAnswersScreen(onBack: () -> Unit, onOpenAnkiWrong: (() -> Unit)? = null) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { OfflineStudyVault.ensureInitialized(context) }
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("سجل الاختبارات"), onBack = onBack) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (stats.wrongFlashcardIds.isNotEmpty() && onOpenAnkiWrong != null) {
                WrongAnswersAnkiCard(count = stats.wrongFlashcardIds.size) { onOpenAnkiWrong() }
            }
            if (stats.savedMistakes.isEmpty()) {
                WrongAnswersEmpty(onBack = onBack, modifier = Modifier.weight(1f))
            } else {
                WrongAnswersList(
                    savedMistakes = stats.savedMistakes,
                    onRemove = { mistake -> OfflineStudyVault.removeMistake(context, mistake.id) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// 9. Exam Simulation
@Composable
fun ExamSimulationScreen(onBack: () -> Unit) {
    ExamSimulatorScreen(onBack = onBack)
}

// هذه الشاشة قارئ/متحكم فقط، بلا أي حالة عدّ محلية.
@Composable
fun FocusTimerScreen(onBack: () -> Unit) {
    // ترقية 1.2.23: الشاشة الغامرة الكاملة (أنماط، وسم مادة، إحصاءات)
    // تعيش في ui/focus/FocusScreen — هذا المدخل يبقى عنوان الدرج نفسه.
    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("مؤقت التركيز"), onBack = onBack) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            sy.medpro.watani.ui.focus.FocusScreen()
        }
    }
}

// 15. Favorites
@Composable
fun FavoritesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // Account binding: favorites live per account, never in one shared store.
    val favUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    val favPrefsName = if (favUid.isNullOrBlank()) "watani_favorites" else "watani_favorites_$favUid"
    val prefs = remember(favUid) { context.getSharedPreferences(favPrefsName, Context.MODE_PRIVATE) }
    val payloadStore = remember(favUid) {
        sy.medpro.watani.data.SavedQuestionsStore.favorites(context)
    }
    var favs by remember(favUid) { mutableStateOf(prefs.getStringSet("fav_list", emptySet()) ?: emptySet()) }
    var payloads by remember(favUid) { mutableStateOf(payloadStore.list()) }
    var reviewing by remember(favUid) {
        mutableStateOf<sy.medpro.watani.data.SavedQuestion?>(null)
    }
    val refresh = {
        favs = prefs.getStringSet("fav_list", emptySet()) ?: emptySet()
        payloads = payloadStore.list()
    }
    val removeFavorite = { key: String ->
        val next = favs - key
        prefs.edit().putStringSet("fav_list", next).apply()
        payloadStore.delete(key)
        favs = next
        payloads = payloadStore.list()
    }

    // 1.2.119 legacy heal: favorites saved before payloads existed
    // hold only the heart key; resolve them against the offline
    // index so old favorites open too (see healLegacyFavorites).
    LaunchedEffect(favUid) {
        val payloadKeys = payloadStore.list().map { it.key }.toSet()
        val legacy = favs.filter { it !in payloadKeys }
        if (legacy.isNotEmpty() && healLegacyFavorites(context, payloadStore, legacy)) {
            refresh()
        }
    }

    androidx.activity.compose.BackHandler(enabled = reviewing != null) {
        reviewing = null
        refresh()
    }
    val entry = reviewing
    if (entry != null) {
        sy.medpro.watani.ui.saved.SavedQuestionReview(
            entry = entry,
            onBack = {
                reviewing = null
                refresh()
            }
        )
    } else {
        FavoritesList(
            payloads = payloads,
            legacy = favs.filter { key -> payloads.none { it.key == key } },
            onBack = onBack,
            onOpen = { reviewing = it },
            onRemove = removeFavorite
        )
    }
}

@Composable
private fun FavoritesList(
    payloads: List<sy.medpro.watani.data.SavedQuestion>,
    legacy: List<String>,
    onBack: () -> Unit,
    onOpen: (sy.medpro.watani.data.SavedQuestion) -> Unit,
    onRemove: (String) -> Unit
) {
    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("المفضلة"), onBack = onBack) { padding ->
        if (payloads.isEmpty() && legacy.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                FavoritesEmpty(onBack = onBack)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(payloads, key = { it.key }) { item ->
                    sy.medpro.watani.ui.saved.SavedQuestionRow(
                        entry = item,
                        hasNote = false,
                        onOpen = { onOpen(item) },
                        onDelete = { onRemove(item.key) }
                    )
                }
                items(legacy) { item ->
                    FavoriteRow(item = legacyFavoriteLabel(item)) {
                        onRemove(item)
                    }
                }
            }
        }
    }
}

/** Resolves legacy heart keys against the offline question
 * index (downloaded sections) and stores each payload. Returns
 * true when the store may have changed. Failure is silent: the
 * legacy row stays readable with a delete action. */
@Suppress("TooGenericExceptionCaught")
private suspend fun healLegacyFavorites(
    context: Context,
    payloadStore: sy.medpro.watani.data.SavedQuestionsStore,
    legacy: List<String>
): Boolean {
    return try {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val repo = WataniRepository(context)
            val index = sy.medpro.watani.data.QuestionSearchIndex(context)
            try {
                sy.medpro.watani.data.ensureQuestionSearchIndex(repo, index)
                legacy.forEach { key ->
                    index.findByQidOrText(key)?.let { doc ->
                        payloadStore.save(legacyPayload(key, doc))
                    }
                }
            } finally {
                index.close()
            }
        }
        true
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}

private fun legacyPayload(
    key: String,
    doc: sy.medpro.watani.data.SearchDoc
): sy.medpro.watani.data.SavedQuestion {
    return sy.medpro.watani.data.SavedQuestion(
        key = key,
        questionId = doc.qid,
        sourcePath = doc.sectionPath,
        subject = doc.subject,
        title = doc.topic.ifBlank { doc.subject },
        stem = doc.text,
        options = doc.options,
        correctIndices = if (doc.correctIndex >= 0) {
            listOf(doc.correctIndex)
        } else {
            emptyList()
        },
        explanation = doc.explanation,
        whyCorrect = null,
        whyWrong = null,
        summary = null,
        zubda = null,
        ltr = false,
        savedAt = System.currentTimeMillis()
    )
}

/** A legacy favorite with no resolvable payload: show its stem
 * when the key is the stem itself, otherwise a plain label —
 * never the raw question id. */
private fun legacyFavoriteLabel(item: String): String {
    val looksLikeStem = item.contains(' ') && item.length > LEGACY_STEM_MIN_CHARS
    return if (looksLikeStem) {
        item
    } else {
        sy.medpro.watani.data.tr(
            "عنصر محفوظ سابقاً — أعد إضافته من بطاقته ليفتح من هنا"
        )
    }
}

private const val LEGACY_STEM_MIN_CHARS = 24

// 16. My Notes
@Composable
fun MyNotesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // Account binding: notes live per account, never in one shared store.
    val notesUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    val notesPrefsName = if (notesUid.isNullOrBlank()) "watani_notes" else "watani_notes_$notesUid"
    val prefs = remember(notesUid) { context.getSharedPreferences(notesPrefsName, Context.MODE_PRIVATE) }
    var noteText by remember(notesUid) { mutableStateOf("") }
    var notesList by remember(notesUid) { mutableStateOf(loadNotesJson(prefs)) }

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("ملاحظاتي الشخصية"), onBack = onBack) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text(sy.medpro.watani.data.tr("أضف ملاحظة جديدة...")) },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(shape = MaterialTheme.shapes.medium,
                onClick = {
                    if (noteText.isNotBlank()) {
                        val next = listOf(noteText) + notesList
                        notesList = next
                        saveNotesJson(prefs, next)
                        noteText = ""
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
            ) {
                Text(sy.medpro.watani.data.tr("حفظ الملاحظة محلياً"))
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (notesList.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(sy.medpro.watani.data.tr("لا توجد ملاحظات محفوظة حالياً."))
                }
            } else {
                MyNotesList(
                    notes = notesList,
                    onDelete = { note ->
                        val next = notesList - note
                        notesList = next
                        saveNotesJson(prefs, next)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// 17. (حُذفت شاشة الإعدادات بنقل 9 نوفمبر: لم يكن فيها سوى مفتاح
// الوضع الليلي، وهو الآن مدخل مباشر بمفتاح Switch في الدرج نفسه.)

// 19. Contact Admin — روابط التواصل من بوابة /v1/config/contact-links
// (ContactLinksStore: تُرسم فورًا من الكاش/الافتراضيات وتتحدث بالخلفية)،
