package sy.medpro.watani.ui.cases

import sy.medpro.watani.data.OfflineStudyVault

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.activation.ActivationPromptDialog
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.icons.SubjectIcon
import sy.medpro.watani.ui.icons.subjectIconRes
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.studySurface
import sy.medpro.watani.ui.theme.successInk

// A case plays the upgraded (v2) flow only when it carries the full
// v2 payload: the schema flag, a non-empty history bank, AND an
// opening vignette. Requiring the vignette keeps a malformed future
// record from silently opening with the full presentation text; such
// a record degrades to the legacy player instead.
private fun ClinicalCaseDto.isUpgradedCase(): Boolean =
    schemaV2 == true && !historyBank.isNullOrEmpty() && !openingVignette.isNullOrBlank()

/**
 * Pure access rules for the case lists — kept free of Android so the
 * JVM tests pin them exactly.
 *
 * Activation gate (doctor's order): the first [FREE_CASES_PER_FAMILY]
 * cases of EACH family, in display order, are free for any signed-in
 * student; from the 11th case on, a case opens only for an activated
 * account (checked by the screens through the app's ONE unified
 * entitlement, WorkerActivationApi.isActivated — the same state First
 * Aid and every other paid surface read, stored token + expiry, so an
 * activated account stays activated offline). There is NO sequential
 * lock: any of the free ten opens in any order.
 *
 * Families in CasesScreen: the list mixes both kinds in ONE list, so
 * each case is ranked WITHIN ITS OWN FAMILY in display order — the
 * upgraded virtual-patient cases (schema v2, [isUpgradedCase]) form
 * one family and the legacy clinical cases the other. The German list
 * is a single family, so its ranks are simply its display indices
 * (all flags false here). Ranks are computed from the FULL unfiltered
 * list, never from a search-filtered subset, so searching can never
 * promote a locked case into the free ten.
 */
object CaseAccessRules {

    const val FREE_CASES_PER_FAMILY = 10

    /** True when a case at 0-based [rankInFamily] may open. */
    fun isFreeRank(rankInFamily: Int, activated: Boolean): Boolean =
        activated || rankInFamily in 0 until FREE_CASES_PER_FAMILY

    /** True when the case stays visible but locked (gold lock icon). */
    fun isLockedRank(rankInFamily: Int, activated: Boolean): Boolean =
        !isFreeRank(rankInFamily, activated)

    /**
     * The 0-based rank of every item WITHIN ITS OWN FAMILY, in
     * display order: [isUpgradedFlags] marks the family of each item
     * (true = upgraded virtual patient, false = legacy/German), and
     * the returned list is parallel to it.
     */
    fun familyRanks(isUpgradedFlags: List<Boolean>): List<Int> {
        var upgradedNext = 0
        var legacyNext = 0
        return isUpgradedFlags.map { upgraded ->
            if (upgraded) upgradedNext++ else legacyNext++
        }
    }
}

// Text shown for a case in lists and search: upgraded cases preview
// their opening vignette only — never the full presentation, which
// would hand the student the whole story before playing.
private fun ClinicalCaseDto.listPreviewText(): String =
    if (isUpgradedCase()) openingVignette ?: "" else presentation ?: ""

@Composable
fun CasesScreen(cases: List<ClinicalCaseDto>, onCaseClick: (ClinicalCaseDto) -> Unit) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }

    // ---- Unified activation gate (same pattern as FirstAidSectionScreen) ----
    // The ONLY entitlement check is WorkerActivationApi.isActivated —
    // the app's single unified activation state; it reads the stored
    // token + expiry from persistent prefs, so no network is involved
    // and an activated account stays activated offline.
    var activated by remember { mutableStateOf(WorkerActivationApi.isActivated(context)) }
    var showActivation by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Re-read on entry (the student may have activated elsewhere).
        activated = WorkerActivationApi.isActivated(context)
    }
    if (showActivation) {
        ActivationPromptDialog(
            onDismiss = { showActivation = false },
            onActivated = {
                activated = true
                showActivation = false
            }
        )
    }

    // Rank of every case within its own family (upgraded v2 vs
    // legacy), computed on the FULL list in display order — see
    // CaseAccessRules. Search filtering below never changes a rank.
    val familyRanks = remember(cases) {
        CaseAccessRules.familyRanks(cases.map { it.isUpgradedCase() })
    }
    val filteredCases = cases.withIndex().filter { (_, caseItem) ->
        caseItem.title?.contains(searchQuery, ignoreCase = true) == true ||
        caseItem.specialty?.contains(searchQuery, ignoreCase = true) == true ||
        caseItem.listPreviewText().contains(searchQuery, ignoreCase = true)
    }

    DrawerScreenScaffold(title = "المريض الافتراضي والحالات السريرية (${cases.size} حالة)", onBack = {}) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(studySurface())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("بحث في الحالات السريرية حسب الاختصاص أو القصة...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = brandInk()) },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filteredCases, key = { it.value.id ?: it.value.title ?: "" }) { indexed ->
                    val caseItem = indexed.value
                    val rankInFamily = familyRanks.getOrElse(indexed.index) { Int.MAX_VALUE }
                    val locked = CaseAccessRules.isLockedRank(rankInFamily, activated)
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        border = BorderStroke(1.dp, lineColor()),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                // Fresh read at the click: activation may
                                // have changed while this list was open.
                                val nowActivated = WorkerActivationApi.isActivated(context)
                                activated = nowActivated
                                if (CaseAccessRules.isFreeRank(rankInFamily, nowActivated)) {
                                    onCaseClick(caseItem)
                                } else {
                                    showActivation = true
                                }
                            }
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = brandInk().copy(alpha = 0.1f),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (subjectIconRes(caseItem.specialty) != null) {
                                            SubjectIcon(caseItem.specialty, Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = caseItem.specialty ?: "طب عام وباطنة",
                                            color = brandInk(),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Surface(
                                    color = goldInk().copy(alpha = 0.2f),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = "+${caseItem.xpReward ?: DEFAULT_COMPLETION_XP} XP",
                                        color = goldInk(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = caseItem.title ?: "حالة سريرية إسعافية",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = brandInk(),
                                    modifier = Modifier.weight(1f)
                                )
                                if (locked) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "حالة للمفعّلين",
                                        tint = GoldAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = caseItem.listPreviewText(),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Player chrome localization: Arabic (default) or German. */
private fun localized(de: Boolean, ar: String, deu: String): String = if (de) deu else ar

@Composable
fun CasePlayerScreen(caseItem: ClinicalCaseDto, onBack: () -> Unit, german: Boolean = false) {
    // Fix 1.2.2: inside a German case EVERYTHING is German and LTR —
    // direction and every chrome label (doctor's device report: the
    // list was fine, the player interior stayed Arabic/RTL). The
    // Arabic path keeps the old behavior exactly.
    if (german) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            CasePlayerContent(caseItem, onBack, german = true)
        }
    } else {
        CasePlayerContent(caseItem, onBack, german = false)
    }
}

@Composable
private fun CasePlayerContent(caseItem: ClinicalCaseDto, onBack: () -> Unit, german: Boolean) {
    val de = german
    BackHandler { onBack() }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Account binding: favorites live per account, never in one shared store.
    val favUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    val favPrefsName = if (favUid.isNullOrBlank()) "watani_favorites" else "watani_favorites_$favUid"
    val favPrefs = remember(favUid) { context.getSharedPreferences(favPrefsName, android.content.Context.MODE_PRIVATE) }
    var favList by remember(favUid) { mutableStateOf(favPrefs.getStringSet("fav_list", emptySet()) ?: emptySet()) }
    val cId = caseItem.id ?: caseItem.title ?: localized(de, "حالة", "Fall")
    val isFav = favList.contains(cId)

    var revealedHistory by remember { mutableStateOf(setOf<Int>()) }
    var revealedExams by remember { mutableStateOf(setOf<Int>()) }
    var revealedTests by remember { mutableStateOf(setOf<Int>()) }
    var selectedDiagnosis by remember { mutableStateOf<String?>(null) }
    var showExplanation by remember { mutableStateOf(false) }

    // ---- Virtual-patient upgrade (schema v2) state ----
    // A case is upgraded only when isUpgradedCase() holds: schemaV2
    // declared, a non-empty history bank, and an opening vignette;
    // every other case follows the legacy flow untouched.
    val isV2 = caseItem.isUpgradedCase()
    var askedQuestions by remember { mutableStateOf(setOf<String>()) }
    var earlyDiagnosis by remember { mutableStateOf(false) }
    var pendingDiagnosis by remember { mutableStateOf<String?>(null) }

    val correctDiagnosisText = caseItem.correctDiagnosis?.toString() ?: ""
    val diagnosisCorrectNow = selectedDiagnosis != null &&
        selectedDiagnosis!!.trim().equals(correctDiagnosisText.trim(), ignoreCase = true)
    val revealedExamIds = revealedExams.mapNotNull { caseItem.examinations.orEmpty().getOrNull(it)?.id }.toSet()
    val revealedTestIds = revealedTests.mapNotNull { caseItem.tests.orEmpty().getOrNull(it)?.id }.toSet()
    val v2Score = if (isV2 && selectedDiagnosis != null) {
        computeCaseScore(caseItem, askedQuestions, revealedExamIds, revealedTestIds, diagnosisCorrectNow)
    } else null

    // Soft diagnosis gate (v2 only): the diagnosis button is always
    // available, but choosing before asking at least one question in 3
    // different history domains asks for confirmation and flags the run
    // as an early diagnosis in the report. It never blocks.
    val chooseDiagnosis: (String) -> Unit = { option ->
        val askedDomains = caseItem.historyBank.orEmpty()
            .filter { it.id != null && askedQuestions.contains(it.id) }
            .mapNotNull { it.domain }
            .toSet()
        if (isV2 && !earlyDiagnosis && askedDomains.size < EARLY_DIAGNOSIS_MIN_DOMAINS) {
            pendingDiagnosis = option
        } else {
            selectedDiagnosis = option
            showExplanation = true
        }
    }

    LaunchedEffect(showExplanation) {
        if (showExplanation) {
            // Upgraded cases earn the score-based share of the reward;
            // legacy cases keep the full-reward grant exactly as before.
            val xpToGrant = if (isV2) {
                v2Score?.xpEarned ?: (caseItem.xpReward ?: DEFAULT_XP_REWARD)
            } else {
                caseItem.xpReward ?: DEFAULT_XP_REWARD
            }
            OfflineStudyVault.recordCaseCompletion(context, xpToGrant)
            // بوابة الأدوات (1.2.54): الحالات الألمانية أداة بقسم
            // الأدوات — إنهاء حالة (كشف التشخيص والشرح) = استخدام
            // واحد. الحالات العربية هنا قسم الحالات لا أداة، فلا عدّ.
            if (german) {
                sy.medpro.watani.data.ToolUsageStore.recordUse(context, "german_cases")
            }
        }
    }

    if (pendingDiagnosis != null) {
        AlertDialog(
            onDismissRequest = { pendingDiagnosis = null },
            title = { Text(localized(de, "تشخيص مبكر", "Frühe Diagnose")) },
            text = {
                Text(localized(
                        de,
                        "لم تسأل بعدُ سؤالًا واحدًا على الأقل في 3 مجالات مختلفة من القصة. التشخيص الآن ممكن، لكنه " +
                            "سيُسجَّل في تقريرك كتشخيص مبكر، وما لم تسأل عنه سيبقى غائبًا عن درجتك.",
                        "Sie haben noch nicht in mindestens 3 verschiedenen Anamnese-Bereichen je eine Frage " +
                            "gestellt. Eine Diagnose ist jetzt möglich, wird aber in Ihrem Bericht als frühe " +
                            "Diagnose vermerkt, und nicht Erfragtes fehlt in Ihrer Bewertung."
                    ))
            },
            confirmButton = {
                TextButton(onClick = {
                    earlyDiagnosis = true
                    selectedDiagnosis = pendingDiagnosis
                    showExplanation = true
                    pendingDiagnosis = null
                }) { Text(localized(de, "التشخيص الآن", "Jetzt diagnostizieren")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDiagnosis = null }) { Text(localized(de, "متابعة أخذ القصة", "Anamnese fortsetzen")) }
            }
        )
    }

    DrawerScreenScaffold(
        title = caseItem.title ?: localized(de, "محاكي المريض الافتراضي", "Virtueller Patient"),
        onBack = onBack
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(studySurface())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                caseItem.specialty ?: localized(de, "حالة سريرية", "Klinischer Fall"),
                                color = GoldAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    localized(
                                        de,
                                        "مكافأة الإنجاز: +${caseItem.xpReward ?: DEFAULT_COMPLETION_XP} XP",
                                        "Abschlussbelohnung: +${caseItem.xpReward ?: DEFAULT_COMPLETION_XP} XP"
                                    ),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                IconButton(
                                    onClick = {
                                        val next = if (isFav) favList - cId else favList + cId
                                        favPrefs.edit().putStringSet("fav_list", next).apply()
                                        favList = next
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = localized(de, "إضافة للمفضلة", "Zu Favoriten hinzufügen"),
                                        tint = if (isFav) Color.Red else Color.White.copy(alpha = 0.8f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isV2) localized(de, "المقدّمة السريرية (Opening):", "Einführung (Opening):")
                                    else localized(
                                        de,
                                        "القصة السريرية والعرض البدئي (Presentation):",
                                        "Krankengeschichte und Präsentation (Presentation):"
                                    ),
                            fontWeight = FontWeight.Bold,
                            color = GoldAccent,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isV2) {
                                caseItem.openingVignette ?:
                                    caseItem.presentation ?:
                                    caseItem.legacyPresentation ?:
                                    localized(de, "لا توجد قصة متاحة", "Keine Geschichte verfügbar")
                            } else {
                                caseItem.presentation ?: localized(de, "لا توجد قصة متاحة", "Keine Geschichte verfügbar")
                            },
                            color = Color.White,
                            fontSize = 15.sp,
                            lineHeight = 23.sp
                        )
                    }
                }
            }

            // History bank (v2): the student interviews the patient.
            // Questions are grouped by the six history domains; question
            // titles are visible, answers stay hidden until the question
            // is asked (recorded in askedQuestions). The tier and the
            // red-flag flag are never shown to the student.
            if (isV2) {
                val bank = caseItem.historyBank.orEmpty()
                val domainOrder = listOf("hpi", "associated", "red_flags", "past_medical", "meds_allergy", "social")
                val domainTitles = mapOf(
                    "hpi" to localized(de, "الشكاية الحالية وتطوّرها", "Aktuelle Beschwerden und Verlauf"),
                    "associated" to localized(de, "أعراض مرافقة ومراجعة أجهزة", "Begleitsymptome und Organsysteme"),
                    "red_flags" to localized(de, "أعلام حمراء", "Red Flags (Warnzeichen)"),
                    "past_medical" to localized(de, "سوابق مرضية وجراحية", "Vorerkrankungen und Operationen"),
                    "meds_allergy" to localized(de, "أدوية وحساسية", "Medikamente und Allergien"),
                    "social" to localized(de, "اجتماعي وعادات", "Soziales und Gewohnheiten")
                )
                val grouped = bank.groupBy { it.domain ?: "" }
                val orderedDomains = domainOrder.filter { grouped.containsKey(it) } +
                    grouped.keys.filter { it !in domainOrder }

                item {
                    Text(
                        localized(
                            de,
                            "القصة المرضية — اسأل المريض بنفسك (History):",
                            "Anamnese — Befragen Sie den Patienten selbst (History):"
                        ),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk()
                    )
                }
                orderedDomains.forEach { domain ->
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(domainTitles[domain] ?: domain, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = goldInk())
                    }
                    items(grouped[domain].orEmpty(), key = { it.id ?: it.text ?: "" }) { question ->
                        val qid = question.id ?: ""
                        val isAsked = qid.isNotEmpty() && askedQuestions.contains(qid)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = qid.isNotEmpty() && !(isV2 && showExplanation)) { askedQuestions = askedQuestions + qid },
                            shape = MaterialTheme.shapes.small
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = question.text ?: localized(de, "سؤال", "Frage"),
                                    fontSize = 14.sp,
                                    color = brandInk(),
                                    fontWeight = FontWeight.Bold
                                )
                                if (isAsked) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(
                                        color = brandInk().copy(alpha = 0.08f),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = localized(de, "جواب المريض: ", "Antwort des Patienten: ") + (
                                                question.answer ?: localized(
                                                    de,
                                                    "لا توجد معلومات إضافية",
                                                    "Keine weiteren Angaben"
                                                )
                                            ),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        localized(de, "اضغط لطرح السؤال على المريض...", "Tippen, um die Frage zu stellen..."),
                                        fontSize = 11.sp, color = goldInk()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // History (القصة المرضية والسوابق) — legacy cases only
            if (!isV2 && !caseItem.history.isNullOrEmpty()) {
                item {
                    Text(
                        localized(
                            de,
                            "القصة السريرية والسوابق الموجهة (History):",
                            "Krankengeschichte und Vorgeschichte (History):"
                        ),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk()
                    )
                }
                items(caseItem.history.size) { idx ->
                    val item = caseItem.history[idx]
                    val isRevealed = revealedHistory.contains(idx)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { revealedHistory = revealedHistory + idx },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = item.text ?: localized(de, "سؤال القصة ${idx + 1}", "Anamnesefrage ${idx + 1}"),
                                fontSize = 14.sp,
                                color = brandInk(),
                                fontWeight = FontWeight.Bold
                            )
                            if (isRevealed) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    color = brandInk().copy(alpha = 0.08f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = localized(de, "النتيجة / الإجابة: ", "Ergebnis / Antwort: ") + (
                                            item.answer ?: localized(
                                                de,
                                                "لا توجد معلومات إضافية",
                                                "Keine weiteren Angaben"
                                            )
                                        ),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(localized(de, "اضغط لكشف الجواب...", "Tippen, um die Antwort zu zeigen..."), fontSize = 11.sp, color = goldInk())
                            }
                        }
                    }
                }
            }

            // Examinations (الفحص السريري) - C1: Two lines (line 1 = text, line 2 = finding)
            if (!caseItem.examinations.isNullOrEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        localized(
                            de,
                            "الفحص السريري العضوي (Physical Examinations):",
                            "Körperliche Untersuchung (Physical Examinations):"
                        ),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk()
                    )
                }
                items(caseItem.examinations.size) { idx ->
                    val item = caseItem.examinations[idx]
                    val isRevealed = revealedExams.contains(idx)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !(isV2 && showExplanation)) { revealedExams = revealedExams + idx },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = item.text ?: localized(de, "الفحص ${idx + 1}", "Untersuchung ${idx + 1}"),
                                fontSize = 14.sp,
                                color = brandInk(),
                                fontWeight = FontWeight.Bold
                            )
                            if (isRevealed) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    color = successInk().copy(alpha = 0.1f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = localized(de, "الموجودات السريرية: ", "Klinische Befunde: ") + (
                                            item.finding ?: item.text ?: localized(
                                                de,
                                                "طبيعي / لا يوجد شذوذ",
                                                "Unauffällig / keine Abweichung"
                                            )
                                        ),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = successInk(),
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    localized(de, "اضغط لإجراء الفحص وكشف الموجودات...", "Tippen, um zu untersuchen und die Befunde zu zeigen..."),
                                    fontSize = 11.sp, color = goldInk()
                                )
                            }
                        }
                    }
                }
            }

            // Tests (الاستقصاءات والتحاليل)
            if (!caseItem.tests.isNullOrEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        localized(
                            de,
                            "الاستقصاءات المخبرية والشعاعية (Diagnostic Tests):",
                            "Labor und Bildgebung (Diagnostic Tests):"
                        ),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk()
                    )
                }
                items(caseItem.tests.size) { idx ->
                    val item = caseItem.tests[idx]
                    val isRevealed = revealedTests.contains(idx)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !(isV2 && showExplanation)) { revealedTests = revealedTests + idx },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = item.text ?: localized(de, "التحليل ${idx + 1}", "Test ${idx + 1}"),
                                fontSize = 14.sp,
                                color = brandInk(),
                                fontWeight = FontWeight.Bold
                            )
                            if (isRevealed) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    color = brandInk().copy(alpha = 0.08f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = localized(de, "نتيجة التحليل / الصورة: ", "Test-/Bildergebnis: ") + (
                                            item.result ?: localized(de, "متوفر", "Verfügbar")
                                        ),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    localized(de, "اضغط لطلب الاستقصاء وقراءة النتيجة...", "Tippen, um den Test anzufordern und das Ergebnis zu lesen..."),
                                    fontSize = 11.sp, color = goldInk()
                                )
                            }
                        }
                    }
                }
            }

            // Diagnosis Options
            if (!caseItem.diagnosisOptions.isNullOrEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        localized(
                            de,
                            "التشخيص التفريقي والتشخيص النهائي (Diagnosis):",
                            "Differenzialdiagnose und Enddiagnose (Diagnosis):"
                        ),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk()
                    )
                }
                items(caseItem.diagnosisOptions) { option ->
                    val isSelected = selectedDiagnosis == option
                    val correctDiag = caseItem.correctDiagnosis?.toString() ?: ""
                    val isCorrect = option.trim().equals(correctDiag.trim(), ignoreCase = true)
                    val borderColor = when {
                        showExplanation && isCorrect -> successInk()
                        showExplanation && isSelected && !isCorrect -> errorInk()
                        isSelected -> brandInk()
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    }
                    val bg = when {
                        showExplanation && isCorrect -> successInk().copy(alpha = 0.1f)
                        showExplanation && isSelected && !isCorrect -> errorInk().copy(alpha = 0.1f)
                        else -> MaterialTheme.colorScheme.surface
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = bg,
                        border = BorderStroke(1.5.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(enabled = !showExplanation) {
                                chooseDiagnosis(option)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = brandInk())
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = option,
                                modifier = Modifier.weight(1f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (showExplanation && isCorrect) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = successInk())
                            } else if (showExplanation && isSelected && !isCorrect) {
                                Icon(Icons.Default.Error, contentDescription = null, tint = errorInk())
                            }
                        }
                    }
                }
            }

            // C2: End-of-case Performance Report Card after Diagnosis answered
            if (showExplanation) {

                item {
                    val totalHistoryKey = caseItem.history.orEmpty().count { it.isKey == true }
                    val revealedHistoryKey = revealedHistory.count { idx -> caseItem.history.orEmpty().getOrNull(idx)?.isKey == true }
                    val historyPct = if (totalHistoryKey > 0) (revealedHistoryKey * PERCENT_FACTOR) / totalHistoryKey else PERCENT_FACTOR

                    val totalExamsKey = caseItem.examinations.orEmpty().count { it.isKey == true }
                    val revealedExamsKey = revealedExams.count { idx -> caseItem.examinations.orEmpty().getOrNull(idx)?.isKey == true }
                    val examsPct = if (totalExamsKey > 0) (revealedExamsKey * PERCENT_FACTOR) / totalExamsKey else PERCENT_FACTOR

                    val totalTestsKey = caseItem.tests.orEmpty().count { it.isKey == true }
                    val revealedTestsKey = revealedTests.count { idx -> caseItem.tests.orEmpty().getOrNull(idx)?.isKey == true }
                    val testsPct = if (totalTestsKey > 0) (revealedTestsKey * PERCENT_FACTOR) / totalTestsKey else PERCENT_FACTOR

                    val totalKeyAll = totalHistoryKey + totalExamsKey + totalTestsKey
                    val revealedKeyAll = revealedHistoryKey + revealedExamsKey + revealedTestsKey
                    val overallPct = if (totalKeyAll > 0) (revealedKeyAll * PERCENT_FACTOR) / totalKeyAll else PERCENT_FACTOR

                    // Id to display text for every possible revealer of a
                    // critical fact (history question, examination, test).
                    val revealerTexts = HashMap<String, String>()
                    caseItem.historyBank.orEmpty().forEach { q -> q.id?.let { revealerTexts[it] = q.text ?: it } }
                    caseItem.examinations.orEmpty().forEach { e -> e.id?.let { revealerTexts[it] = e.text ?: it } }
                    caseItem.tests.orEmpty().forEach { t -> t.id?.let { revealerTexts[it] = t.text ?: it } }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (isV2 && v2Score != null) {
                            val score = v2Score
                            val fmtScore: (Double) -> String = { v -> if (v % 1.0 == 0.0) v.toInt().toString() else v.toString() }

                            // Composite Score Report Card (v2)
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                                shape = MaterialTheme.shapes.large
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            localized(de, "تقرير أداء الحالة السريرية", "Leistungsbericht zum Fall"),
                                            color = GoldAccent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                        Surface(
                                            color = GoldAccent,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = "+${score.xpEarned} XP",
                                                color = MaroonDeep,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        localized(
                                            de,
                                            "الدرجة المركّبة: ${fmtScore(score.total)} / 100",
                                            "Gesamtpunktzahl: ${fmtScore(score.total)} / 100"
                                        ),
                                        color = GoldAccent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (score.historyMerged) {
                                        Text(
                                            localized(
                                                de,
                                                "• القصة — تغطية الجوهري (لا أسئلة أعلام حمراء موثّقة في هذه " +
                                                    "الحالة): ${fmtScore(score.historyEssentialPoints)} / 40 " +
                                                    "(${score.essentialAsked}/${score.essentialTotal})",
                                                "• Anamnese — Wesentliches abgedeckt (keine dokumentierten " +
                                                    "Red-Flag-Fragen in diesem Fall): " +
                                                    "${fmtScore(score.historyEssentialPoints)} / 40 " +
                                                    "(${score.essentialAsked}/${score.essentialTotal})"
                                            ),
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 12.sp
                                        )
                                    } else {
                                        Text(
                                            localized(
                                                de,
                                                "• القصة — تغطية الجوهري: ${fmtScore(score.historyEssentialPoints)} " +
                                                    "/ 25 (${score.essentialAsked}/${score.essentialTotal})",
                                                "• Anamnese — Wesentliches: " +
                                                    "${fmtScore(score.historyEssentialPoints)} / 25 " +
                                                    "(${score.essentialAsked}/${score.essentialTotal})"
                                            ),
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            localized(
                                                de,
                                                "• القصة — الأعلام الحمراء: ${fmtScore(score.historyRedFlagPoints)} " +
                                                    "/ 15 (${score.redFlagAsked}/${score.redFlagTotal})",
                                                "• Anamnese — Red Flags: ${fmtScore(score.historyRedFlagPoints)} / " +
                                                    "15 (${score.redFlagAsked}/${score.redFlagTotal})"
                                            ),
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 12.sp
                                        )
                                    }
                                    if (score.distractorsAsked > 0) {
                                        Text(
                                            localized(
                                                de,
                                                "• كفاءة القصة: سألت ${score.distractorsAsked} سؤالًا مشتّتًا " +
                                                    "(المجاني منها: ${score.freeDistractors}) — الخصم من مكوّن " +
                                                    "القصة: ${fmtScore(score.distractorPenalty)} نقطة",
                                                "• Anamnese-Effizienz: ${score.distractorsAsked} ablenkende Fragen " +
                                                    "gestellt (davon frei: ${score.freeDistractors}) — Abzug von der " +
                                                    "Anamnese-Komponente: ${fmtScore(score.distractorPenalty)} Punkte"
                                            ),
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 12.sp
                                        )
                                    }
                                    Text(
                                        localized(
                                            de,
                                            "• مكوّن القصة الإجمالي: ${fmtScore(score.historyTotal)} / 40",
                                            "• Anamnese gesamt: ${fmtScore(score.historyTotal)} / 40"
                                        ),
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        localized(
                                            de,
                                            "• الفحص والاستقصاءات — تغطية العناصر الأساسية: " +
                                                "${fmtScore(score.examCoveragePoints)} / 15 " +
                                                "(${score.examKeyRevealed}/${score.examKeyTotal})",
                                            "• Untersuchung und Tests — Kernelemente abgedeckt: " +
                                                "${fmtScore(score.examCoveragePoints)} / 15 " +
                                                "(${score.examKeyRevealed}/${score.examKeyTotal})"
                                        ),
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        localized(
                                            de,
                                            "• الفحص والاستقصاءات — الكفاءة: ${fmtScore(score.examEfficiencyPoints)} " +
                                                "/ 5",
                                            "• Untersuchung und Tests — Effizienz: " +
                                                "${fmtScore(score.examEfficiencyPoints)} / 5"
                                        ) +
                                            if (score.examEfficiencyPenalty > 0) localized(
                                                de,
                                                " (طُلب ${score.examDistractorsRequested} عنصرًا مشتّتًا — الخصم: " +
                                                    "${fmtScore(score.examEfficiencyPenalty)})",
                                                " (${score.examDistractorsRequested} ablenkende Elemente angefordert " +
                                                    "— Abzug: ${fmtScore(score.examEfficiencyPenalty)})"
                                            )
                                                else "",
                                        color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp
                                    )
                                    Text(
                                        localized(
                                            de,
                                            "• التشخيص: ${fmtScore(score.diagnosisPoints)} / 40 " +
                                                "(${if (score.diagnosisCorrect) "صحيح" else "غير صحيح"})",
                                            "• Diagnose: ${fmtScore(score.diagnosisPoints)} / 40 " +
                                                "(${if (score.diagnosisCorrect) "Richtig" else "Falsch"})"
                                        ),
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontSize = 12.sp
                                    )
                                    if (earlyDiagnosis) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            localized(
                                                de,
                                                "⚠ تشخيص مبكر: شخّصت قبل سؤال سؤال واحد على الأقل في 3 مجالات مختلفة " +
                                                    "من القصة.",
                                                "⚠ Frühe Diagnose: Sie haben diagnostiziert, bevor Sie in mindestens " +
                                                    "3 Anamnese-Bereichen je mindestens eine Frage gestellt hatten."
                                            ),
                                            color = GoldAccent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                    if (score.missedFacts.isEmpty()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            localized(
                                                de,
                                                "كشفتَ كل الوقائع الحاسمة في هذه الحالة. أحسنت.",
                                                "Sie haben alle entscheidenden Fakten dieses Falls aufgedeckt. Gut " +
                                                    "gemacht."
                                            ),
                                            color = successInk(),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }

                            // Safety alert: red-flag questions exist but none was asked.
                            // Documented interpretation: design section 5 ties this
                            // alert to cases whose options include a life-threatening
                            // diagnosis, but the data carries no such field; the
                            // adopted trigger is the broader factual one (red flags
                            // present and none asked), as specified for this build.
                            if (score.redFlagTotal > 0 && score.redFlagAsked == 0) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = ErrorRed),
                                    shape = MaterialTheme.shapes.large
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            localized(de, "⚠ تنبيه سلامة", "⚠ Sicherheitshinweis"),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            localized(
                                                de,
                                                "لم تسأل أيًّا من أسئلة الأعلام الحمراء في هذه الحالة " +
                                                    "(${score.redFlagTotal} سؤالًا متاحًا). استبعاد التشاخيص " +
                                                    "المهدِّدة للحياة بسؤال المريض جزء أساسي من التقييم الآمن.",
                                                "Sie haben keine der Red-Flag-Fragen in diesem Fall gestellt " +
                                                    "(${score.redFlagTotal} Fragen verfügbar). Lebensbedrohliche " +
                                                    "Diagnosen durch gezielte Befragung auszuschließen, ist ein " +
                                                    "wesentlicher Teil der sicheren Beurteilung."
                                            ),
                                            color = Color.White, fontSize = 13.sp, lineHeight = 20.sp
                                        )
                                    }
                                }
                            }

                            // Missed critical facts — the core lesson of the report
                            if (score.missedFacts.isNotEmpty()) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, errorInk().copy(alpha = 0.6f))
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            localized(
                                                de,
                                                "وقائع حاسمة لم تُكشف (${score.missedFacts.size}):",
                                                "Nicht aufgedeckte entscheidende Fakten (${score.missedFacts.size}):"
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = brandInk()
                                        )
                                        score.missedFacts.forEach { fact ->
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                "• " +
                                            "${fact.label ?: localized(de, "واقعة حاسمة", "Entscheidender Fakt")}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (!fact.whyCritical.isNullOrEmpty()) {
                                                Text(
                                                    localized(
                                                        de,
                                                        "لماذا هي حاسمة: ${fact.whyCritical}",
                                                        "Warum entscheidend: ${fact.whyCritical}"
                                                    ),
                                                    fontSize = 12.sp
                                                )
                                            }
                                            if (fact.revealerIds.isNotEmpty()) {
                                                val revealerNames = fact.revealerIds.joinToString(localized(de, "، ", ", ")) { revealerTexts[it] ?: it }
                                                Text(
                                                    localized(de, "كان يكشفها: $revealerNames", "Aufzudecken durch: $revealerNames"),
                                                    fontSize = 12.sp, color = goldInk(), fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                        // Performance Report Summary Card (legacy)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        localized(de, "تقرير أداء الحالة السريرية", "Leistungsbericht zum Fall"),
                                        color = GoldAccent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                    Surface(
                                        color = GoldAccent,
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = "+${caseItem.xpReward ?: DEFAULT_COMPLETION_XP} XP",
                                            color = MaroonDeep,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    localized(
                                        de,
                                        "كشف النقاط الحرجة (Key Items):",
                                        "Aufdeckung der Kernelemente (Key Items):"
                                    ),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    localized(
                                        de,
                                        "• القصة السريرية: $historyPct% ($revealedHistoryKey/$totalHistoryKey)",
                                        "• Anamnese: $historyPct% ($revealedHistoryKey/$totalHistoryKey)"
                                    ),
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 12.sp
                                )
                                Text(
                                    localized(
                                        de,
                                        "• الفحص العضوي: $examsPct% ($revealedExamsKey/$totalExamsKey)",
                                        "• Körperliche Untersuchung: $examsPct% ($revealedExamsKey/$totalExamsKey)"
                                    ),
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 12.sp
                                )
                                Text(
                                    localized(
                                        de,
                                        "• الاستقصاءات: $testsPct% ($revealedTestsKey/$totalTestsKey)",
                                        "• Tests: $testsPct% ($revealedTestsKey/$totalTestsKey)"
                                    ),
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 12.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    localized(
                                        de,
                                        "• الكفاءة الإجمالية لكشف النقاط المفتاحية: $overallPct%",
                                        "• Gesamteffizienz der Kernelemente: $overallPct%"
                                    ),
                                    color = GoldAccent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        }

                        // Full Explanation Card
                        if (!caseItem.explanation.isNullOrEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        localized(
                                            de,
                                            "الشرح العلمي والتدبير السريري:",
                                            "Wissenschaftliche Erklärung und klinisches Management:"
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = brandInk()
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(caseItem.explanation!!, fontSize = 14.sp, lineHeight = 21.sp)
                                }
                            }
                        }

                        // Learning Points Card
                        if (!caseItem.learningPoints.isNullOrEmpty()) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        localized(
                                            de,
                                            "نقاط التعلم السريرية الأساسية (Learning Points):",
                                            "Klinische Lernpunkte (Learning Points):"
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = brandInk()
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    caseItem.learningPoints.forEach { lp ->
                                        Text("• $lp", fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp))
                                    }
                                }
                            }
                        }

                        // Full original story (v2 only): after finishing, the
                        // student compares what they uncovered against the
                        // complete record. Converted cases carry the text in
                        // legacyPresentation when presentation is absent.
                        if (isV2) {
                            val fullStory = caseItem.presentation ?: caseItem.legacyPresentation
                            if (!fullStory.isNullOrEmpty()) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, lineColor())
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            localized(
                                                de,
                                                "القصة الكاملة كما في السجل:",
                                                "Die vollständige Geschichte laut Akte:"
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = brandInk()
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(fullStory, fontSize = 14.sp, lineHeight = 21.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
