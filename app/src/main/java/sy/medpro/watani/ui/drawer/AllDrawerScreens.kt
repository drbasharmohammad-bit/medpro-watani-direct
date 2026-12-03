package sy.medpro.watani.ui.drawer

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import sy.medpro.watani.data.ContactLinksStore
import sy.medpro.watani.data.GuideEnvelope
import sy.medpro.watani.data.GuideGroupDto
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.explanation.ExplanationSection
import sy.medpro.watani.ui.explanation.GatedExplanationSection
import sy.medpro.watani.ui.explanation.ExplanationUiState
import sy.medpro.watani.ui.explanation.explanationKeyOf
import sy.medpro.watani.ui.explanation.rememberExplanationState
import sy.medpro.watani.ui.simulator.ExamSimulatorScreen
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.WidthBreakpoints

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawerScreenScaffold(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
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
                Box(modifier = Modifier.fillMaxSize().widthIn(max = WidthBreakpoints.CONTENT_MAX)) {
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
fun ProfileScreen(onBack: () -> Unit) {
    val firebaseUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
    val isSignedIn = firebaseUser != null
    val userName = firebaseUser?.displayName ?: "زائر"
    val email = firebaseUser?.email ?: "غير مسجل الدخول — الدخول اختياري"
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSigningIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { OfflineStudyVault.ensureInitialized(context) }
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()

    // حقول الملف المعروض بالصدارة (تُحفظ محليًا بعد نجاح الحفظ بالـWorker).
    // Account binding: the leaderboard name/university live per account,
    // never in one shared store — that shared store is how the previous
    // account's edited name reappeared after switching accounts.
    val profileUid = firebaseUser?.uid
    val profilePrefsName = if (profileUid.isNullOrBlank()) "watani_profile" else "watani_profile_$profileUid"
    val profilePrefs = remember(profileUid) { context.getSharedPreferences(profilePrefsName, Context.MODE_PRIVATE) }
    var displayName by remember(profileUid) { mutableStateOf(profilePrefs.getString("display_name", firebaseUser?.displayName ?: "") ?: "") }
    var university by remember(profileUid) { mutableStateOf(profilePrefs.getString("university", "") ?: "") }
    var isSavingProfile by remember { mutableStateOf(false) }
    var profileSaveMessage by remember { mutableStateOf<String?>(null) }

    DrawerScreenScaffold(title = "الملف الشخصي", onBack = onBack) { padding ->
        Column(
            modifier =
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp).padding(
                    bottom = 16.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(shape = RoundedCornerShape(50.dp), color = brandInk().copy(alpha = 0.2f), modifier = Modifier.size(96.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = brandInk(), modifier = Modifier.size(48.dp))
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(userName, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp)
            Text(email, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(24.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("حساب Google المرتبط (Firebase Auth)", fontWeight = FontWeight.Bold, color = brandInk())
                    Spacer(modifier = Modifier.height(8.dp))
                    if (isSignedIn) {
                        Text("الحالة: متصل بنجاح ✓")
                    } else {
                        Text("الحالة: غير مسجل الدخول (اختياري — التصفح المجاني متاح بدونه)")
                    }
                    Text("إجمالي النقاط المكتسبة: ${stats.totalCorrect * XP_PER_CORRECT_ANSWER} XP")
                    Text("الأسئلة المجابة محلياً: ${stats.totalAnswered} (${stats.totalCorrect} صحيحة)")
                }
            }
            if (isSignedIn) {
                Spacer(modifier = Modifier.height(16.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("الاسم والجامعة بالصدارة", fontWeight = FontWeight.Bold, color = brandInk())
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "الاسم المعروض بالصدارة فقط — بريدك لا يظهر أبدًا لأي طالب.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { if (it.length <= 80) displayName = it },
                            label = { Text("الاسم المعروض") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = university,
                            onValueChange = { if (it.length <= 80) university = it },
                            label = { Text("الجامعة (نص حر)") },
                            placeholder = { Text("مثال: جامعة حمص، جامعة دمشق، أو جامعتك الخاصة") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (isSavingProfile) {
                            CircularProgressIndicator(color = brandInk(), modifier = Modifier.size(28.dp))
                        } else {
                            Button(
                                onClick = {
                                    val u = firebaseUser ?: return@Button
                                    if (displayName.isBlank()) {
                                        profileSaveMessage = "اكتب الاسم المعروض أولاً"
                                        return@Button
                                    }
                                    isSavingProfile = true
                                    profileSaveMessage = null
                                    scope.launch {
                                        val result = WorkerActivationApi.postToWorker(
                                            u, "/v1/profile",
                                            JSONObject().put("name", displayName.trim()).put("university", university.trim())
                                        )
                                        isSavingProfile = false
                                        profileSaveMessage = if (result.code == HTTP_OK) {
                                            profilePrefs.edit()
                                                .putString("display_name", displayName.trim())
                                                .putString("university", university.trim())
                                                .apply()
                                            "تم الحفظ — سيظهر الاسم الجديد بالصدارة عند تحديثها"
                                        } else {
                                            "تعذر الحفظ — تحقق من الاتصال وحاول مجددًا"
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Text("حفظ الاسم والجامعة", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (profileSaveMessage != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                profileSaveMessage!!,
                                fontSize = 13.sp,
                                color = if (profileSaveMessage!!.startsWith("تم")) brandInk() else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
            if (!isSignedIn) {
                Spacer(modifier = Modifier.height(16.dp))
                if (isSigningIn) {
                    CircularProgressIndicator(color = brandInk(), modifier = Modifier.size(28.dp))
                } else {
                    Button(
                        onClick = {
                            isSigningIn = true
                            signInError = null
                            scope.launch {
                                val result = sy.medpro.watani.ui.auth.GoogleSignInHelper.signInWithGoogle(context)
                                isSigningIn = false
                                result.onFailure { signInError = it.localizedMessage }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("تسجيل الدخول بحساب Google (اختياري)", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (signInError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(signInError!!, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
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

    DrawerScreenScaffold(title = "الاشتراك وتفعيل الحساب", onBack = onBack) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isActivated) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(if (isActivated) "حالة الباقة: مفعلة ✓" else "حالة الباقة: غير مفعلة", fontWeight = FontWeight.Bold, color = brandInk())
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(statusMessage, fontSize = 13.sp)
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            if (!isActivated) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("أدخل كود التفعيل الرسمي") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        val trimmed = code.trim()
                        if (trimmed.isBlank()) {
                            statusMessage = "يرجى إدخال كود تفعيل صالح أولاً."
                            return@Button
                        }
                        isLoading = true
                        statusMessage = "جاري التحقق من الكود عبر الخادم..."
                        scope.launch {
                            val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                            if (user == null) {
                                statusMessage = "يرجى تسجيل الدخول أولاً لتفعيل الحساب."
                                isLoading = false
                                return@launch
                            }
                            // Exact server error text is returned verbatim on failure.
                            val (success, msg) = WorkerActivationApi.activate(context, user, trimmed)
                            isActivated = success
                            statusMessage = msg
                            isLoading = false
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    shape = MaterialTheme.shapes.medium
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text("التحقق والتفعيل", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Button(
                    onClick = {
                        isLoading = true
                        scope.launch {
                            // M12 (honest label, see button text below): no
                            // user-facing revoke endpoint exists in the Worker
                            // contract — only the admin reset-device endpoint —
                            // so this removes the activation from THIS DEVICE
                            // only: local state cleared + restricted downloads
                            // wiped (M4). The server-side binding stays, and
                            // the same code can re-activate this device later.
                            WorkerActivationApi.clearActivationAndWipe(context)
                            isActivated = false
                            statusMessage =
                                "تمت إزالة التفعيل من هذا الجهاز وحُذف المحتوى المقيّد المنزّل. ملاحظة: خانة الجهاز " +
                                    "على الخادم تبقى محجوزة حتى يعيد الإداري ضبطها من اللوحة."
                            isLoading = false
                            // Refresh download badges elsewhere (the wipe
                            // removed prefs entries behind the flow).
                            onActivationChanged()
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    shape = MaterialTheme.shapes.medium
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        // M12: honest label — this device only, not a
                        // server-side cancellation (no such endpoint).
                        Text("إزالة التفعيل من هذا الجهاز فقط", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// 4. Daily Challenge (dynamic from downloaded sections)
@Composable
fun DailyChallengeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var allQuestions by remember { mutableStateOf<List<Pair<String, QuestionDto>>>(emptyList()) }
    var selectedQuestion by remember { mutableStateOf<Pair<String, QuestionDto>?>(null) }
    var selectedOptionIndex by remember { mutableStateOf<Int?>(null) }
    var submitted by remember { mutableStateOf(false) }
    // «إظهار الشرح» gate for the daily question's embedded explanation
    // (build 1.2.3) — same rule as the quiz card.
    var dailyShowExplanation by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // 1.2.30: التحميل واختيار سؤال اليوم صارا بالمصدر الموحّد
        // DailyChallengeSource — فيطابق سؤال الشاشة سؤالَ إشعار
        // «سؤال اليوم صباحًا» في اليوم نفسه دائمًا.
        // 1.2.31: the sweep (decrypt + parse of every downloaded
        // bank) ran on the main thread here — opening this screen
        // froze the UI for seconds on a big install. IO now.
        val list = withContext(Dispatchers.IO) {
            sy.medpro.watani.data.DailyChallengeSource.loadPool(context)
        }
        allQuestions = list
        selectedQuestion = sy.medpro.watani.data.DailyChallengeSource
            .pickForDay(list, System.currentTimeMillis())
    }

    DrawerScreenScaffold(title = "التحدي اليومي", onBack = onBack) { padding ->
        if (selectedQuestion == null) {
            Box(modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = brandInk(), modifier = Modifier.size(64.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("لا توجد بنوك أسئلة محملة حالياً.", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "يرجى تحميل بعض الأقسام من الشاشة الرئيسية لتوليد التحدي اليومي من البنوك الحقيقية.",
                        fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else {
            val (subj, q) = selectedQuestion!!
            val options = q.options ?: emptyList()
            val correctIndices = getCorrectIndices(q, options)
            val correctIdx = correctIndices.firstOrNull() ?: 0
            // Unified explanation rule (Nov 2026): an embedded explanation
            // (displayed below on submit) disables the layer lookup.
            val dailyExplanationState = rememberExplanationState(
                explanationKeyOf(q.id, q.qid),
                enabled = q.explanation.isNullOrBlank()
            )

            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Whatshot, contentDescription = null, tint = brandInk(), modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("سؤال التحدي اليومي • مادة: $subj", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                            Text("مستخرج من بنوك الأسئلة المعتمدة", fontSize = 12.sp)
                        }
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(q.text ?: "", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 22.sp)
                    }
                }
                options.forEachIndexed { idx, opt ->
                    val isSelected = selectedOptionIndex == idx
                    val bg = when {
                        submitted && idx == correctIdx -> MaterialTheme.colorScheme.primaryContainer
                        submitted && isSelected && idx != correctIdx -> MaterialTheme.colorScheme.errorContainer
                        isSelected -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surface
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable(enabled = !submitted) { selectedOptionIndex = idx },
                        colors = CardDefaults.cardColors(containerColor = bg)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = isSelected, onClick = { if (!submitted) selectedOptionIndex = idx })
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(opt, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Button(shape = MaterialTheme.shapes.medium,
                    onClick = {
                        if (selectedOptionIndex != null) {
                            submitted = true
                            val isCorrect = selectedOptionIndex == correctIdx
                            OfflineStudyVault.recordQuestionAttempt(
                                context = context,
                                subjectTitle = subj,
                                questionId = q.id ?: "daily_${System.currentTimeMillis()}",
                                questionText = q.text ?: "",
                                selectedOptionText = options[selectedOptionIndex!!],
                                correctOptionText = options[correctIdx],
                                explanation = q.explanation ?: "لا توجد تفاصيل إضافية.",
                                isCorrect = isCorrect
                            )
                            // بنك أخطائي (1.2.5): a missed daily question
                            // joins the mistakes bank too. The daily pool
                            // loses each question's source file, so the
                            // bank is "daily" and id-less questions fall
                            // back to the stem-hash key. Invalid keys
                            // (F-08: empty correctIndices) are not filed.
                            if (!isCorrect && correctIndices.isNotEmpty()) {
                                MistakesBank.recordWrong(
                                    context = context,
                                    bank = "daily",
                                    file = "",
                                    questionId = q.id,
                                    indexInFile = -1,
                                    subject = subj,
                                    stem = q.text ?: "",
                                    options = options,
                                    correctIndex = correctIdx,
                                    explanation = q.explanation ?: "",
                                    whyCorrect = q.whyCorrect,
                                    whyWrong = q.whyWrong,
                                    summary = q.summary,
                                    ltr = false
                                )
                            }
                        }
                    },
                    enabled = selectedOptionIndex != null && !submitted,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                ) {
                    Text("تأكيد الإجابة", fontWeight = FontWeight.Bold)
                }
                if (submitted) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                if (selectedOptionIndex == correctIdx) "إجابة صحيحة!"
                                    else "إجابة غير صحيحة. الجواب الصحيح: ${options.getOrNull(correctIdx)}",
                                fontWeight = FontWeight.Bold,
                                color = brandInk()
                            )
                            if (!q.explanation.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                if (!dailyShowExplanation) {
                                    OutlinedButton(
                                        onClick = { dailyShowExplanation = true },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.medium,
                                        border = BorderStroke(1.dp, brandInk()),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = brandInk())
                                    ) {
                                        Text("إظهار الشرح", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Text("الشرح: ${q.explanation}", fontSize = 13.sp)
                                }
                            }
                            when (val ex = dailyExplanationState) {
                                is ExplanationUiState.Present -> GatedExplanationSection(content = ex.content)
                                ExplanationUiState.Loading -> Box(
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = brandInk()
                                    )
                                }
                                is ExplanationUiState.Failed -> Column(
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        "تعذر تحميل الشرح — تحقق من الاتصال وحاول مجددًا.",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedButton(
                                        border = BorderStroke(1.dp, brandInk()),
                                        shape = MaterialTheme.shapes.medium,
                                        onClick = ex.retry
                                    ) {
                                        Text("إعادة تحميل الشرح", fontSize = 13.sp)
                                    }
                                }
                                ExplanationUiState.Idle, ExplanationUiState.Absent -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

// 6. Study Guide (loaded from guide.json)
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
            val repo = WataniRepository(context)
            var env = repo.getGuideEnvelope()
            // 1.2.6: silently refresh a stale local pack (see
            // WataniRepository.refreshSectionIfStale).
            if (env != null && repo.refreshSectionIfStale("guide.json")) {
                env = repo.getGuideEnvelope() ?: env
            }
            guideEnvelope = env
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

    // F6: the manager announces the pack's fate.
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["guide.json"]) {
        if (guideEnvelope == null && (packState.completedRuns["guide.json"] ?: 0) > 0) reloadGuide()
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("guide.json" in packState.failed && "guide.json" !in packState.downloading && guideEnvelope == null) {
            isLoading = false
        }
    }

    DrawerScreenScaffold(title = "دليل الدراسة", onBack = { if (selectedGroup != null) selectedGroup = null else onBack() }) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = brandInk())
                    }
                }
                guideEnvelope == null || guideEnvelope?.groups.isNullOrEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.MenuBook, contentDescription = null, tint = brandInk(), modifier = Modifier.size(64.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "لم يتم تحميل دليل الدراسة (guide.json) بعد.",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            shape = MaterialTheme.shapes.medium,
                            onClick = { loadGuide() },
                            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                        ) {
                            Text("تحميل دليل الدراسة")
                        }
                    }
                }
                selectedGroup == null -> {
                    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(guideEnvelope!!.groups!!) { group ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { selectedGroup = group },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        group.title ?: "موضوع",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = brandInk(),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.Default.ArrowForwardIos, contentDescription = null, tint = brandInk(), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
                else -> {
                    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                        Text(selectedGroup!!.title ?: "", fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp, color = brandInk())
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(selectedGroup!!.content ?: selectedGroup!!.items?.joinToString("\n• ") ?: "", fontSize = 15.sp, lineHeight = 24.sp)
                    }
                }
            }
        }
    }
}

// 7. Wrong Answers
@Composable
fun WrongAnswersScreen(onBack: () -> Unit, onOpenAnkiWrong: (() -> Unit)? = null) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { OfflineStudyVault.ensureInitialized(context) }
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()

    DrawerScreenScaffold(title = "سجل أخطائي والاختبارات", onBack = onBack) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (stats.wrongFlashcardIds.isNotEmpty() && onOpenAnkiWrong != null) {
                Card(
                    onClick = onOpenAnkiWrong,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("بطاقات Anki الخاطئة", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                            Text(
                                "${stats.wrongFlashcardIds.size} بطاقة بانتظار المراجعة",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        Text("راجعها الآن", color = brandInk(), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            if (stats.savedMistakes.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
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
                                    Icons.Default.CheckCircle, contentDescription = null,
                                    tint = brandInk(),
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        }
                        Text(
                            "لا توجد أخطاء مسجلة حالياً.",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Text(
                            "أي سؤال تخطئ في حله سيُحفظ هنا تلقائياً للمراجعة بدون إنترنت.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = onBack,
                            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("عودة")
                        }
                    }
                }
        } else {
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaroonPrimary)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "إجمالي الأخطاء المحفوظة للمراجعة: ${stats.savedMistakes.size}",
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
                items(stats.savedMistakes, key = { it.id }) { mistake ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = brandInk().copy(alpha = 0.1f), shape = MaterialTheme.shapes.extraSmall) {
                                    Text(
                                        mistake.subjectTitle,
                                        color = brandInk(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                TextButton(onClick = { OfflineStudyVault.removeMistake(context, mistake.id) }) {
                                    Text("حذف", color = brandInk(), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(mistake.questionText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("الجواب الصحيح: ${mistake.correctAnswer}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = brandInk())
                        }
                    }
                }
            }
        }
        }
    }
}

// 9. Exam Simulation
@Composable
fun ExamSimulationScreen(onBack: () -> Unit) {
    ExamSimulatorScreen(onBack = onBack)
}

// 11. Weak Points
@Composable
fun WeakPointsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { OfflineStudyVault.ensureInitialized(context) }
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()

    DrawerScreenScaffold(title = "نقاط الضعف والتحليل", onBack = onBack) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("إجمالي الأسئلة المجابة: ${stats.totalAnswered} | الصحيحة: ${stats.totalCorrect}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
            val specs = listOf("الباطنة", "الجراحة", "الأطفال", "النسائية والتوليد", "الجلدية والعينية والأذنية")
            items(specs) { spec ->
                val ans = stats.specialtyAnswered[spec] ?: 0
                val cor = stats.specialtyCorrect[spec] ?: 0
                val ratio = if (ans > 0) (cor * PERCENT_FACTOR / ans) else 0
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(spec, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("$ratio% دقة ($cor / $ans)", fontWeight = FontWeight.Bold, color = brandInk())
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (ratio.toFloat() / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = brandInk()
                        )
                    }
                }
            }
        }
    }
}

// 12. Focus Timer — الحالة كلها بمحرك FocusTimerEngine المشترك الوحيد؛
// هذه الشاشة قارئ/متحكم فقط، بلا أي حالة عدّ محلية.
@Composable
fun FocusTimerScreen(onBack: () -> Unit) {
    // ترقية 1.2.23: الشاشة الغامرة الكاملة (أنماط، وسم مادة، إحصاءات)
    // تعيش في ui/focus/FocusScreen — هذا المدخل يبقى عنوان الدرج نفسه.
    DrawerScreenScaffold(title = "مؤقت التركيز", onBack = onBack) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            sy.medpro.watani.ui.focus.FocusScreen()
        }
    }
}

// 13. Badges (Computed from real stats)
@Composable
fun BadgesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { OfflineStudyVault.ensureInitialized(context) }
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()

    DrawerScreenScaffold(title = "الأوسمة ونقاط الخبرة", onBack = onBack) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaroonPrimary)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "إجمالي النقاط: ${stats.totalCorrect * XP_PER_CORRECT_ANSWER} XP",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text("الأسئلة المحلولة: ${stats.totalAnswered}", color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f), fontSize = 13.sp)
                    }
                }
            }
            val badges = listOf(
                Triple("طبيب نشط", "حل 10 أسئلة على الأقل", stats.totalAnswered >= BADGE_ACTIVE_SOLVE_THRESHOLD),
                Triple("مثابر متقدم", "حل 50 سؤالاً على الأقل", stats.totalAnswered >= BADGE_ADVANCED_SOLVE_THRESHOLD),
                Triple("خبير البنوك", "حل 200 سؤال على الأقل", stats.totalAnswered >= BADGE_EXPERT_SOLVE_THRESHOLD),
                Triple("مستوى البورد", "تجاوز 500 نقطة XP", (stats.totalCorrect * XP_PER_CORRECT_ANSWER) >= BADGE_BOARD_XP_THRESHOLD)
            )
            items(badges) { (title, desc, unlocked) ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (unlocked) Icons.Default.WorkspacePremium else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (unlocked) brandInk() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = if (unlocked) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                            Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    }
                }
            }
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
    var favs by remember(favUid) { mutableStateOf(prefs.getStringSet("fav_list", emptySet()) ?: emptySet()) }

    DrawerScreenScaffold(title = "المفضلة", onBack = onBack) { padding ->
        if (favs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), contentAlignment = Alignment.Center) {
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
                                Icons.Default.Favorite, contentDescription = null,
                                tint = brandInk(),
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                    Text(
                        "لا توجد عناصر مضافة للمفضلة حالياً.",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(
                        "يمكنك إضافة الأسئلة أو الحالات إلى المفضلة بالضغط على أيقونة القلب في بطاقة السؤال أو شاشة " +
                            "الحالة السريرية.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("تصفح الأقسام")
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(favs.toList()) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item, fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            IconButton(onClick = {
                                val next = favs - item
                                prefs.edit().putStringSet("fav_list", next).apply()
                                favs = next
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

// 16. My Notes
@Composable
fun MyNotesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // Account binding: notes live per account, never in one shared store.
    val notesUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    val notesPrefsName = if (notesUid.isNullOrBlank()) "watani_notes" else "watani_notes_$notesUid"
    val prefs = remember(notesUid) { context.getSharedPreferences(notesPrefsName, Context.MODE_PRIVATE) }
    var noteText by remember(notesUid) { mutableStateOf("") }
    var notesList by remember(notesUid) { mutableStateOf(prefs.getString("notes_json", "[]")?.let { json ->
        try {
            val arr = JSONArray(json)
            buildList { for (i in 0 until arr.length()) add(arr.getString(i)) }
        } catch (_: Exception) { emptyList<String>() }
    } ?: emptyList<String>()) }

    DrawerScreenScaffold(title = "ملاحظاتي الشخصية", onBack = onBack) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("أضف ملاحظة جديدة...") },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(shape = MaterialTheme.shapes.medium,
                onClick = {
                    if (noteText.isNotBlank()) {
                        val next = listOf(noteText) + notesList
                        notesList = next
                        val arr = JSONArray()
                        next.forEach { arr.put(it) }
                        prefs.edit().putString("notes_json", arr.toString()).apply()
                        noteText = ""
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
            ) {
                Text("حفظ الملاحظة محلياً")
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (notesList.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("لا توجد ملاحظات محفوظة حالياً.")
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    items(notesList) { note ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(note, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                IconButton(onClick = {
                                    val next = notesList - note
                                    notesList = next
                                    val arr = JSONArray()
                                    next.forEach { arr.put(it) }
                                    prefs.edit().putString("notes_json", arr.toString()).apply()
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// 17. (حُذفت شاشة الإعدادات بنقل 9 نوفمبر: لم يكن فيها سوى مفتاح
// الوضع الليلي، وهو الآن مدخل مباشر بمفتاح Switch في الدرج نفسه.)

// 19. Contact Admin — روابط التواصل من بوابة /v1/config/contact-links
// (ContactLinksStore: تُرسم فورًا من الكاش/الافتراضيات وتتحدث بالخلفية)،
// وبطاقة الدليل (رسالة الدعم + البريد) أسفلها كما هي إن توفرت.
@Composable
fun ContactScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val contactLinks by ContactLinksStore.links.collectAsStateWithLifecycle()
    var guideEnvelope by remember { mutableStateOf<GuideEnvelope?>(null) }
    // Sweep fixes M-4/M-5: link failures and guide-load failures are
    // surfaced to the student instead of being swallowed silently.
    var linkError by remember { mutableStateOf<String?>(null) }
    var guideLoadFailed by remember { mutableStateOf(false) }
    // Split in two so the empty-links check stays a simple condition.
    val noPrimaryLinks = contactLinks.supportBot.isBlank() && contactLinks.wataniChannel.isBlank()
    val noSocialLinks = contactLinks.medproChannel.isBlank() && contactLinks.instagram.isBlank()

    // Disk-only reload (cache audit fix F6, 1.2.45): reads the
    // installed guide, silently refreshes it if stale, and settles
    // the card state. NEVER starts a download — the first download
    // belongs to PackDownloadManager (below), so it survives
    // leaving this screen; a reload that itself started downloads
    // would loop on the manager's completion signal.
    fun reloadGuide() {
        scope.launch {
            val repo = WataniRepository(context)
            var env = repo.getGuideEnvelope()
            // 1.2.6: silently refresh a stale local pack (see
            // WataniRepository.refreshSectionIfStale).
            if (env != null && repo.refreshSectionIfStale("guide.json")) {
                env = repo.getGuideEnvelope() ?: env
            }
            guideEnvelope = env
            guideLoadFailed = env == null
        }
    }

    fun loadGuide() {
        scope.launch {
            val repo = WataniRepository(context)
            if (repo.getGuideEnvelope() == null) {
                // F6: hand the first download to the process-level
                // manager — the observers below reload the card
                // from disk the moment it lands (or settle the
                // failure flag), and leaving this screen no longer
                // kills the transfer.
                PackDownloadManager.startDownload(context, "guide.json")
            } else {
                reloadGuide()
            }
        }
    }

    LaunchedEffect(Unit) {
        ContactLinksStore.refresh(context)
        loadGuide()
    }

    // F6: the manager announces the pack's fate.
    val guidePackState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(guidePackState.completedRuns["guide.json"]) {
        if (guideEnvelope == null && (guidePackState.completedRuns["guide.json"] ?: 0) > 0) {
            reloadGuide()
        }
    }
    LaunchedEffect(guidePackState.failed, guidePackState.downloading) {
        if ("guide.json" in guidePackState.failed &&
            "guide.json" !in guidePackState.downloading && guideEnvelope == null
        ) {
            guideLoadFailed = true
        }
    }

    fun openLink(url: String) {
        // Audit fix (21 Nov 2026, SEC-P2): gateway-supplied contact
        // links are opened only through the ExternalLinkPolicy
        // allowlist (https + Telegram hosts) — a poisoned config
        // value can no longer push an arbitrary scheme/deep link
        // out of the app. Sweep fix M-4: a refused or failed link now
        // shows a visible message instead of looking like a dead button
        // (same behaviour as TelegramLinkScreen).
        if (!sy.medpro.watani.data.ExternalLinkPolicy.isAllowed(url)) {
            linkError = "تعذّر فتح الرابط — تحقق من الاتصال وحاول مجددًا."
            return
        }
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            linkError = null
        } catch (_: Exception) {
            linkError = "تعذّر فتح الرابط — تحقق من الاتصال وحاول مجددًا."
        }
    }

    DrawerScreenScaffold(title = "التواصل مع الإدارة والدعم الفني", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("قنوات التواصل الرسمية", fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(16.dp))
                        if (contactLinks.supportBot.isNotBlank()) {
                            Button(
                                shape = MaterialTheme.shapes.medium,
                                onClick = { openLink(contactLinks.supportBot) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.SupportAgent, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("بوت الدعم الفني")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        if (contactLinks.wataniChannel.isNotBlank()) {
                            OutlinedButton(
                                border = BorderStroke(1.dp, brandInk()),
                                shape = MaterialTheme.shapes.medium,
                                onClick = { openLink(contactLinks.wataniChannel) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("القناة الرسمية")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        if (contactLinks.medproChannel.isNotBlank()) {
                            OutlinedButton(
                                border = BorderStroke(1.dp, brandInk()),
                                shape = MaterialTheme.shapes.medium,
                                onClick = { openLink(contactLinks.medproChannel) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("منصة Med Pro SY")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        if (contactLinks.instagram.isNotBlank()) {
                            OutlinedButton(
                                border = BorderStroke(1.dp, brandInk()),
                                shape = MaterialTheme.shapes.medium,
                                onClick = { openLink(contactLinks.instagram) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("إنستغرام")
                            }
                        }
                        if (noPrimaryLinks && noSocialLinks) {
                            // Sweep fix M-5: never render an unexplained
                            // empty channels card.
                            Text("لا توجد روابط تواصل متاحة حاليًا — تُحدَّث الروابط من إدارة التطبيق.", fontSize = 13.sp)
                        }
                    }
                }
            }
            if (linkError != null) {
                item {
                    Text(linkError!!, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
            }
            val info = guideEnvelope?.info
            if (info != null) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("قنوات الدعم الرسمي", fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 16.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(info.supportMessage ?: "تواصل معنا عبر القنوات الرسمية أدناه:", fontSize = 13.sp)
                            if (!info.adminEmail.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                OutlinedButton(border = BorderStroke(1.dp, brandInk()),
                                    shape = MaterialTheme.shapes.medium, onClick = {
                                    // Sweep fix M-4: the mailto intent was the
                                    // only unguarded startActivity on this
                                    // screen — on a device with no mail app it
                                    // threw ActivityNotFoundException.
                                    try {
                                        val uriStr = "mailto:${info.adminEmail}"
                                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(uriStr))
                                        context.startActivity(intent)
                                        linkError = null
                                    } catch (_: Exception) {
                                        linkError = "تعذّر فتح تطبيق البريد — لا يوجد تطبيق بريد مُثبَّت على هذا الجهاز."
                                    }
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Default.Email, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("راسلنا عبر البريد الإلكتروني")
                                }
                            }
                        }
                    }
                }
            }
            if (info == null && guideLoadFailed) {
                item {
                    // Sweep fix M-5: a failed guide load used to make the
                    // support card vanish with no explanation.
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("تعذّر تحميل قنوات الدعم الرسمي — تحقق من الاتصال.", fontSize = 13.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                border = BorderStroke(1.dp, brandInk()),
                                shape = MaterialTheme.shapes.medium,
                                onClick = { guideLoadFailed = false; loadGuide() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("إعادة المحاولة")
                            }
                        }
                    }
                }
            }
        }
    }
}
