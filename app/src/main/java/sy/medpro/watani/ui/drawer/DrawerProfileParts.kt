package sy.medpro.watani.ui.drawer

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.data.OfflineStudyStats
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.leaderboard.DoctorsFemaleName
import sy.medpro.watani.ui.leaderboard.DoctorsFemaleNameDark
import sy.medpro.watani.ui.leaderboard.DoctorsFemalePink
import sy.medpro.watani.ui.leaderboard.DoctorsFemalePinkLight
import sy.medpro.watani.ui.leaderboard.DoctorsFemalePinkLightDark
import sy.medpro.watani.ui.leaderboard.DoctorsFemalePinkSoft
import sy.medpro.watani.ui.leaderboard.DoctorsFemalePinkSoftDark
import sy.medpro.watani.ui.leaderboard.DoctorsMaleBlue
import sy.medpro.watani.ui.leaderboard.DoctorsMaleBlueLight
import sy.medpro.watani.ui.leaderboard.DoctorsMaleBlueLightDark
import sy.medpro.watani.ui.leaderboard.DoctorsMaleBlueSoft
import sy.medpro.watani.ui.leaderboard.DoctorsMaleBlueSoftDark
import sy.medpro.watani.ui.leaderboard.DoctorsMaleName
import sy.medpro.watani.ui.leaderboard.DoctorsMaleNameDark
import sy.medpro.watani.ui.leaderboard.GENDER_FEMALE
import sy.medpro.watani.ui.leaderboard.GENDER_MALE
import sy.medpro.watani.ui.theme.GirlAccent
import sy.medpro.watani.ui.theme.GirlInk
import sy.medpro.watani.ui.theme.GirlIvory
import sy.medpro.watani.ui.theme.GirlRose
import sy.medpro.watani.ui.theme.GirlRoseDeep
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.GoldAccentDark
import sy.medpro.watani.ui.theme.MaroonDark
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonLight
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.deepInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk
import sy.medpro.watani.ui.theme.wataniDarkTheme
import sy.medpro.watani.ui.theme.wataniGirlTheme


// Wave 5 cluster 5 batch 5.2 (cont.): ProfileScreen's remembered
// state grouped in one holder so the screen body itself stays
// small; the values and their initialisation are the screen's
// own, verbatim.
internal class ProfileScreenState(
    val firebaseUser: FirebaseUser?,
    val context: Context,
    val scope: CoroutineScope,
    val prefs: SharedPreferences,
    private val statsState: State<OfflineStudyStats>
) {
    val isSignedIn: Boolean = firebaseUser != null
    val userName: String = firebaseUser?.displayName ?: "زائر"
    // 1.2.78 (قرار المالك 19:30): الدخول بحساب Google فقط — لا دخول
    // زائر ولا تصفح مجاني؛ نص «الدخول اختياري» القديم حُذف.
    val email: String = firebaseUser?.email ?: "غير مسجل الدخول — سجّل دخولك بحساب Google"
    val stats: OfflineStudyStats get() = statsState.value
    var displayName by mutableStateOf(prefs.getString("display_name", firebaseUser?.displayName ?: "") ?: "")
    var university by mutableStateOf(prefs.getString("university", "") ?: "")
    // 1.2.78 — الجنس: «female»/«male» أو "" (غير محدد)، لكل حساب
    // على حدة في نفس تفضيلات الملف الشخصي.
    var gender by mutableStateOf(prefs.getString("gender", "") ?: "")
    var genderPromptDismissed by mutableStateOf(prefs.getBoolean("gender_prompt_dismissed", false))
    var isSavingProfile by mutableStateOf(false)
    var profileSaveMessage by mutableStateOf<String?>(null)
    var isSigningIn by mutableStateOf(false)
    var signInError by mutableStateOf<String?>(null)
}

@Composable
internal fun rememberProfileScreenState(): ProfileScreenState {
    val firebaseUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { OfflineStudyVault.ensureInitialized(context) }
    val statsState = OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()
    // Account binding: the leaderboard name/university live per account,
    // never in one shared store — that shared store is how the previous
    // account's edited name reappeared after switching accounts.
    val profileUid = firebaseUser?.uid
    val profilePrefsName = if (profileUid.isNullOrBlank()) "watani_profile" else "watani_profile_$profileUid"
    val profilePrefs = remember(profileUid) { context.getSharedPreferences(profilePrefsName, Context.MODE_PRIVATE) }
    return remember(firebaseUser, profilePrefs) {
        ProfileScreenState(firebaseUser, context, scope, profilePrefs, statsState)
    }
}

@Composable
internal fun ProfileContent(state: ProfileScreenState) {
    // 1.2.78 — مزامنة الجنس من الخادم عند فتح الملف (أجهزة
    // متعددة): جنس الخادم — إن وُجد — يُعتمد محليًا؛ وإن لم
    // يكن للخادم جنس، يبقى المحلي كما هو.
    LaunchedEffect(state.firebaseUser) {
        val user = state.firebaseUser
        if (user != null) {
            runCatching {
                val result = WorkerActivationApi.getFromWorker(user, "/v1/profile")
                if (result.code == HTTP_OK) {
                    val serverGender = JSONObject(result.body ?: "{}").optString("gender", "")
                    if (serverGender == GENDER_FEMALE || serverGender == GENDER_MALE) {
                        state.gender = serverGender
                        state.prefs.edit().putString("gender", serverGender).apply()
                    }
                }
            }
        }
    }
    // 1.2.78 — التصميم الجديد للملف الشخصي (مسجّل دخول فقط): بطاقة
    // التذكير لمرة واحدة (معاد تصميمها، نفس السلوك) ثم الترويسة
    // والبطاقات الجديدة. مسار «غير مسجل الدخول» أدناه لم يتغير
    // أبدًا (نفس المكونات والترتيب) — عدا تصحيح نصي الحالة (قرار
    // المالك 19:30: الدخول بحساب Google فقط).
    if (state.isSignedIn) {
        if (state.gender.isBlank() && !state.genderPromptDismissed) {
            GenderPromptCard(
                selectedGender = state.gender,
                isSavingProfile = state.isSavingProfile,
                profileSaveMessage = state.profileSaveMessage,
                onGenderChange = { state.gender = it },
                onSave = {
                    val u = state.firebaseUser
                    if (u != null) {
                        saveProfileToWorker(
                            state.scope,
                            ProfileSaveRequest(
                                user = u,
                                displayName = state.displayName,
                                university = state.university,
                                gender = state.gender,
                                prefs = state.prefs,
                                setSaving = { state.isSavingProfile = it },
                                setMessage = { state.profileSaveMessage = it }
                            )
                        )
                    }
                },
                onDismiss = {
                    state.genderPromptDismissed = true
                    state.prefs.edit().putBoolean("gender_prompt_dismissed", true).apply()
                }
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        ProfileHeroSection(
            userName = state.userName,
            email = state.email,
            university = state.university,
            totalAnswered = state.stats.totalAnswered,
            totalCorrect = state.stats.totalCorrect
        )
        Spacer(modifier = Modifier.height(16.dp))
        ProfileAccountDetailsCard(
            totalAnswered = state.stats.totalAnswered,
            totalCorrect = state.stats.totalCorrect
        )
        Spacer(modifier = Modifier.height(16.dp))
        ProfileLeaderboardCard(
            displayName = state.displayName,
            university = state.university,
            gender = state.gender,
            isSavingProfile = state.isSavingProfile,
            profileSaveMessage = state.profileSaveMessage,
            callbacks = ProfileEditCallbacks(
                onDisplayNameChange = { state.displayName = it },
                onUniversityChange = { state.university = it },
                onGenderChange = { state.gender = it },
                onSave = {
                    val u = state.firebaseUser
                    if (u != null) {
                        saveProfileToWorker(
                            state.scope,
                            ProfileSaveRequest(
                                user = u,
                                displayName = state.displayName,
                                university = state.university,
                                gender = state.gender,
                                prefs = state.prefs,
                                setSaving = { state.isSavingProfile = it },
                                setMessage = { state.profileSaveMessage = it }
                            )
                        )
                    }
                }
            )
        )
    } else {
        ProfileAvatarHeader(userName = state.userName, email = state.email)
        ProfileAccountCard(
            isSignedIn = state.isSignedIn,
            totalAnswered = state.stats.totalAnswered,
            totalCorrect = state.stats.totalCorrect
        )
        Spacer(modifier = Modifier.height(16.dp))
        ProfileSignInSection(
            isSigningIn = state.isSigningIn,
            signInError = state.signInError
        ) {
            state.isSigningIn = true
            state.signInError = null
            state.scope.launch {
                val result = sy.medpro.watani.ui.auth.GoogleSignInHelper.signInWithGoogle(state.context)
                state.isSigningIn = false
                result.onFailure { state.signInError = it.localizedMessage }
            }
        }
    }
}

// Wave 5 cluster 5 batch 5.2: ProfileScreen's avatar header,
// account card, leaderboard card and sign-in section, plus the
// profile-save worker — split out of AllDrawerScreens.kt (same
// package); verbatim moves; behaviour unchanged.

@Composable
internal fun ProfileAvatarHeader(userName: String, email: String) {
    Surface(shape = RoundedCornerShape(50.dp), color = brandInk().copy(alpha = 0.2f), modifier = Modifier.size(96.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Person, contentDescription = null, tint = brandInk(), modifier = Modifier.size(48.dp))
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(userName, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp)
    Text(email, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
    Spacer(modifier = Modifier.height(24.dp))
}

@Composable
internal fun ProfileAccountCard(isSignedIn: Boolean, totalAnswered: Int, totalCorrect: Int) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("حساب Google المرتبط (Firebase Auth)", fontWeight = FontWeight.Bold, color = brandInk())
            Spacer(modifier = Modifier.height(8.dp))
            if (isSignedIn) {
                Text("الحالة: متصل بنجاح ✓")
            } else {
                // 1.2.78 (قرار المالك 19:30): الدخول بحساب Google فقط —
                // لا دخول زائر ولا تصفح مجاني؛ النص القديم «اختياري —
                // التصفح المجاني متاح بدونه» حُذف.
                Text("الحالة: غير مسجل الدخول — تسجيل الدخول بحساب Google مطلوب")
            }
            Text("إجمالي النقاط المكتسبة: ${totalCorrect * XP_PER_CORRECT_ANSWER} XP")
            Text("الأسئلة المجابة محلياً: $totalAnswered ($totalCorrect صحيحة)")
        }
    }
}

/** دقة الإجابة ٪ — صفر أسئلة مجابة يعطي 0٪ (بلا قسمة على صفر). */
internal fun profileAccuracyPercent(totalCorrect: Int, totalAnswered: Int): Int =
    if (totalAnswered <= 0) 0 else (totalCorrect * 100 / totalAnswered).coerceIn(0, 100)

/**
 * 1.2.78 — تدرج الترويسة: عنابي داكن بطبيعته في الفاتح والليلي
 * (نص أبيض وذهبي يقرأ عليه)، وردي عميق في وضع البنات.
 */
@Composable
private fun profileHeroBrush(): Brush = if (wataniGirlTheme()) {
    Brush.verticalGradient(listOf(GirlRoseDeep, GirlAccent))
} else {
    Brush.verticalGradient(listOf(MaroonPrimary, MaroonDark, MaroonDeep))
}

/**
 * لون نصوص الترويسة الثانوية (البريد/الجامعة): ذهبي على العنابي
 * (5.33:1 فأعلى)، وعاجي على الوردي — الذهبي على الوردي 2.34:1
 * فلا يقرأ أبدًا.
 */
@Composable
private fun profileHeroMetaColor(): Color =
    if (wataniGirlTheme()) GirlIvory else GoldAccent

/** حلقة الصورة الرمزية وحرفها: ذهبي على العنابي، عاجي على الوردي لنفس سبب التباين. */
@Composable
private fun profileHeroAvatarAccent(): Color =
    if (wataniGirlTheme()) GirlIvory else GoldAccent

/** تدرج ملء الصورة الرمزية — أغمق من الترويسة درجة. */
@Composable
private fun profileAvatarBrush(): Brush = if (wataniGirlTheme()) {
    Brush.linearGradient(listOf(GirlRose, GirlInk))
} else {
    Brush.linearGradient(listOf(MaroonLight, MaroonDeep))
}

/**
 * 1.2.78 — رأس الملف الشخصي المعاد تصميمه (مسجّل دخول فقط):
 * ترويسة عنابية متدرجة بلا إطار ذهبي (المالك رفضه «قديم»)، صورة
 * رمزية بحلقة ذهبية وحرف أول، وبطاقة إحصاءات متداخلة على حافة
 * الترويسة ثم شريط دقة — نفس بيانات الشاشة الحالية، بلا حقول
 * مخترعة (بلا «السنة الخامسة» وبلا صف اشتراك: لا مصدر لهما).
 * الترويسة داخل عمود الشاشة المقيّد بـ 560dp فلا تمتد على التابلت.
 */
@Composable
internal fun ProfileHeroSection(
    userName: String,
    email: String,
    university: String,
    totalAnswered: Int,
    totalCorrect: Int
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(profileHeroBrush(), RoundedCornerShape(24.dp))
                    .padding(top = 36.dp, bottom = 72.dp, start = 24.dp, end = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ProfileHeroAvatar(userName = userName)
                Spacer(modifier = Modifier.height(14.dp))
                Text(userName, fontWeight = FontWeight.Black, fontSize = 25.sp, color = Color.White)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    email,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = profileHeroMetaColor()
                )
                if (university.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        university,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = profileHeroMetaColor()
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
            ProfileStatsCard(
                totalAnswered = totalAnswered,
                totalCorrect = totalCorrect,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 18.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        ProfileAccuracyBar(totalAnswered = totalAnswered, totalCorrect = totalCorrect)
    }
}

@Composable
private fun ProfileHeroAvatar(userName: String) {
    val initial = userName.takeIf { it.isNotBlank() && it != "زائر" }?.firstOrNull()?.toString()
    Box(
        modifier = Modifier
            .size(92.dp)
            .background(profileAvatarBrush(), CircleShape)
            .border(BorderStroke(3.dp, profileHeroAvatarAccent()), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (initial != null) {
            Text(initial, fontSize = 38.sp, fontWeight = FontWeight.Black, color = profileHeroAvatarAccent())
        } else {
            Icon(
                Icons.Default.Person,
                contentDescription = null,
                tint = profileHeroAvatarAccent(),
                modifier = Modifier.size(48.dp)
            )
        }
    }
}

@Composable
private fun ProfileStatsCard(
    totalAnswered: Int,
    totalCorrect: Int,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, lineColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileStatCell(
                value = "${totalCorrect * XP_PER_CORRECT_ANSWER}",
                label = "نقطة",
                gold = true,
                modifier = Modifier.weight(1f)
            )
            ProfileStatDivider()
            ProfileStatCell(
                value = "$totalAnswered",
                label = "سؤال مجاب",
                gold = false,
                modifier = Modifier.weight(1f)
            )
            ProfileStatDivider()
            ProfileStatCell(
                value = "$totalCorrect",
                label = "إجابة صحيحة",
                gold = false,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ProfileStatCell(value: String, label: String, gold: Boolean, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black,
            color = if (gold) goldInk() else deepInk()
        )
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ProfileStatDivider() {
    Box(modifier = Modifier.width(1.dp).height(44.dp).background(lineColor()))
}

@Composable
private fun ProfileAccuracyBar(totalAnswered: Int, totalCorrect: Int) {
    val percent = profileAccuracyPercent(totalCorrect, totalAnswered)
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(999.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(percent / 100f)
                    .height(8.dp)
                    .background(
                        Brush.horizontalGradient(listOf(GoldAccent, GoldAccentDark)),
                        RoundedCornerShape(999.dp)
                    )
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "دقة الإجابة",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "$percent%",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 1.2.78 — بطاقة «حسابي» (مسجّل دخول فقط): نفس محتوى
 * ProfileAccountCard الحالي معاد تصميمه — حساب Google + «متصل»
 * + النقاط + المجاب/الصحيح. بلا صف اشتراك (لا مصدر بيانات له).
 */
@Composable
internal fun ProfileAccountDetailsCard(totalAnswered: Int, totalCorrect: Int) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("حسابي", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = goldInk())
        Spacer(modifier = Modifier.height(10.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, lineColor()),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                ProfileDetailRow(label = "حساب Google المرتبط") { ConnectedPill() }
                ProfileDetailDivider()
                ProfileDetailRow(label = "إجمالي النقاط المكتسبة") {
                    Text(
                        "${totalCorrect * XP_PER_CORRECT_ANSWER} XP",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ProfileDetailDivider()
                ProfileDetailRow(label = "الأسئلة المجابة محلياً") {
                    Text(
                        "$totalAnswered ($totalCorrect صحيحة)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileDetailRow(label: String, value: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = deepInk())
        value()
    }
}

@Composable
private fun ProfileDetailDivider() {
    Spacer(modifier = Modifier.height(12.dp))
    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(lineColor()))
    Spacer(modifier = Modifier.height(12.dp))
}

@Composable
private fun ConnectedPill() {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = successInk().copy(alpha = 0.12f)
    ) {
        Text(
            "● متصل",
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = successInk(),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

internal class ProfileEditCallbacks(
    val onDisplayNameChange: (String) -> Unit,
    val onUniversityChange: (String) -> Unit,
    val onGenderChange: (String) -> Unit,
    val onSave: () -> Unit
)

/**
 * 1.2.78 — بطاقة «الاسم والجامعة بالصدارة» معاد تصميمها: نفس الحقول
 * والحفظ والرسائل، وزر الحفظ وملاحظة الخصوصية خارج البطاقة كما في
 * النموذج المعتمد (الملاحظة بنصها الحالي حرفيًا).
 */
@Composable
internal fun ProfileLeaderboardCard(
    displayName: String,
    university: String,
    gender: String,
    isSavingProfile: Boolean,
    profileSaveMessage: String?,
    callbacks: ProfileEditCallbacks
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("الاسم والجامعة بالصدارة", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = goldInk())
        Spacer(modifier = Modifier.height(10.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, lineColor()),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                ProfileEditFields(
                    displayName = displayName,
                    university = university,
                    onDisplayNameChange = callbacks.onDisplayNameChange,
                    onUniversityChange = callbacks.onUniversityChange
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text("الجنس", fontWeight = FontWeight.Bold, color = brandInk())
                Spacer(modifier = Modifier.height(8.dp))
                GenderPills(selectedGender = gender, onGenderChange = callbacks.onGenderChange)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "اختيارك يحدد فريقك في لوحة الطبيبات ضد الأطباء",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
        ProfileSaveArea(
            isSavingProfile = isSavingProfile,
            profileSaveMessage = profileSaveMessage,
            onSave = callbacks.onSave
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            "الاسم المعروض بالصدارة فقط — بريدك لا يظهر أبدًا لأي طالب.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * 1.2.78 — حبتا اختيار الجنس (الشاشة 4 من النموذج المعتمد):
 * «طبيبة» وردية (فريق الطبيبات) / «طبيب» زرقاء (فريق الأطباء)،
 * والمختارة بإطار ملوّن وظل خفيف. في الوضع الليلي تُستخدم بدائل
 * اللوحة الداكنة (نفس الهوية، نص فاتح) لأن الألوان الفاتحة لا
 * تقرأ على البطاقات الفحمية؛ في الفاتح ووضع البنات تبقى ألوان
 * اللوحة حرفيًا.
 */
@Composable
internal fun GenderPills(selectedGender: String, onGenderChange: (String) -> Unit) {
    val dark = wataniDarkTheme()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GenderPill(
            label = "طبيبة",
            subtitle = "فريق الطبيبات",
            selected = selectedGender == GENDER_FEMALE,
            selectedBackground = if (dark) DoctorsFemalePinkSoftDark else DoctorsFemalePinkSoft,
            unselectedBackground = if (dark) DoctorsFemalePinkLightDark else DoctorsFemalePinkLight,
            textColor = if (dark) DoctorsFemaleNameDark else DoctorsFemaleName,
            borderColor = DoctorsFemalePink,
            onClick = { onGenderChange(GENDER_FEMALE) },
            modifier = Modifier.weight(1f)
        )
        GenderPill(
            label = "طبيب",
            subtitle = "فريق الأطباء",
            selected = selectedGender == GENDER_MALE,
            selectedBackground = if (dark) DoctorsMaleBlueSoftDark else DoctorsMaleBlueSoft,
            unselectedBackground = if (dark) DoctorsMaleBlueLightDark else DoctorsMaleBlueLight,
            textColor = if (dark) DoctorsMaleNameDark else DoctorsMaleName,
            borderColor = DoctorsMaleBlue,
            onClick = { onGenderChange(GENDER_MALE) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GenderPill(
    label: String,
    subtitle: String,
    selected: Boolean,
    selectedBackground: Color,
    unselectedBackground: Color,
    textColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) selectedBackground else unselectedBackground,
        border = if (selected) BorderStroke(2.dp, borderColor) else null,
        shadowElevation = if (selected) 4.dp else 0.dp,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 20.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = textColor)
            Text(
                subtitle,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }
    }
}

/**
 * 1.2.78 — بطاقة التذكير لمرة واحدة أعلى الملف الشخصي لمن لم
 * يحدد جنسه بعد: نفس الحبتين + حفظ + «ليس الآن». بعد الحفظ
 * (جنس محدد) أو الرفض لا تظهر مجددًا أبدًا. معاد تصميمها بلغة
 * التصميم الجديدة (عنوان ذهبي خارج البطاقة) — السلوك والرسائل
 * كما هي حرفيًا. internal (لا private) حتى يصوّرها اختبار إثبات
 * السمة في كل الأوضاع الثلاثة.
 */
@Composable
internal fun GenderPromptCard(
    selectedGender: String,
    isSavingProfile: Boolean,
    profileSaveMessage: String?,
    onGenderChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("حدد جنسك ليُحتسب فريقك", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = goldInk())
        Spacer(modifier = Modifier.height(10.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, lineColor()),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    "اختيارك يحدد فريقك في لوحة الطبيبات ضد الأطباء",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                GenderPills(selectedGender = selectedGender, onGenderChange = onGenderChange)
                Spacer(modifier = Modifier.height(12.dp))
                if (isSavingProfile) {
                    CircularProgressIndicator(color = brandInk(), modifier = Modifier.size(28.dp))
                } else {
                    Button(
                        onClick = onSave,
                        enabled = selectedGender == GENDER_FEMALE || selectedGender == GENDER_MALE,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("حفظ", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (profileSaveMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        profileSaveMessage,
                        fontSize = 13.sp,
                        color = if (profileSaveMessage.startsWith("تم")) brandInk() else MaterialTheme.colorScheme.error
                    )
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("ليس الآن", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                }
            }
        }
    }
}

@Composable
internal fun ProfileEditFields(
    displayName: String,
    university: String,
    onDisplayNameChange: (String) -> Unit,
    onUniversityChange: (String) -> Unit
) {
    // 1.2.78 — تسميات الحقول بلون العلامة (brandInk) حسب جدول ألوان
    // التصميم الجديد؛ باقي ألوان الحقل افتراضيات السمة.
    val fieldLabelColors = OutlinedTextFieldDefaults.colors(
        focusedLabelColor = brandInk(),
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
    OutlinedTextField(
        value = displayName,
        onValueChange = { if (it.length <= 80) onDisplayNameChange(it) },
        label = { Text("الاسم المعروض") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = fieldLabelColors
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = university,
        onValueChange = { if (it.length <= 80) onUniversityChange(it) },
        label = { Text("الجامعة (نص حر)") },
        placeholder = { Text("مثال: جامعة حمص، جامعة دمشق، أو جامعتك الخاصة") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = fieldLabelColors
    )
}

@Composable
internal fun ProfileSaveArea(isSavingProfile: Boolean, profileSaveMessage: String?, onSave: () -> Unit) {
    if (isSavingProfile) {
        CircularProgressIndicator(color = brandInk(), modifier = Modifier.size(28.dp))
    } else {
        // 1.2.78 — زر الحفظ بتدرج عنابي (MaroonPrimary ← MaroonDark)
        // ونص ذهبي كما في النموذج المعتمد؛ أزرار العلامة الممتلئة
        // تبقى بحاويات عنابية صريحة في كل الأوضاع.
        Button(
            onClick = onSave,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .background(
                    Brush.horizontalGradient(listOf(MaroonPrimary, MaroonDark)),
                    RoundedCornerShape(16.dp)
                ),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = GoldAccent
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("حفظ الاسم والجامعة والجنس", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
    if (profileSaveMessage != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            profileSaveMessage,
            fontSize = 13.sp,
            color = if (profileSaveMessage.startsWith("تم")) brandInk() else MaterialTheme.colorScheme.error
        )
    }
}

internal class ProfileSaveRequest(
    val user: FirebaseUser,
    val displayName: String,
    val university: String,
    val gender: String = "",
    val prefs: SharedPreferences,
    val setSaving: (Boolean) -> Unit,
    val setMessage: (String?) -> Unit
)

// The leaderboard-profile save: the body of ProfileScreen's save
// button, verbatim.
internal fun saveProfileToWorker(scope: CoroutineScope, request: ProfileSaveRequest) {
    if (request.displayName.isBlank()) {
        request.setMessage("اكتب الاسم المعروض أولاً")
        return
    }
    request.setSaving(true)
    request.setMessage(null)
    scope.launch {
        // 1.2.78 — الجنس حقل اختياري: يُرسل فقط إن حُدد، حتى لا
        // يمسح قيمة محفوظة على الخادم بإرسال فارغ.
        val body = JSONObject()
            .put("name", request.displayName.trim())
            .put("university", request.university.trim())
        if (request.gender == GENDER_FEMALE || request.gender == GENDER_MALE) {
            body.put("gender", request.gender)
        }
        val result = WorkerActivationApi.postToWorker(request.user, "/v1/profile", body)
        request.setSaving(false)
        if (result.code == HTTP_OK) {
            val editor = request.prefs.edit()
                .putString("display_name", request.displayName.trim())
                .putString("university", request.university.trim())
            if (request.gender == GENDER_FEMALE || request.gender == GENDER_MALE) {
                editor.putString("gender", request.gender)
            }
            editor.apply()
            request.setMessage("تم الحفظ — سيظهر الاسم الجديد بالصدارة عند تحديثها")
        } else {
            request.setMessage("تعذر الحفظ — تحقق من الاتصال وحاول مجددًا")
        }
    }
}

@Composable
internal fun ProfileSignInSection(
    isSigningIn: Boolean,
    signInError: String?,
    onSignIn: () -> Unit
) {
    if (isSigningIn) {
        CircularProgressIndicator(color = brandInk(), modifier = Modifier.size(28.dp))
    } else {
        Button(
            onClick = onSignIn,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            shape = MaterialTheme.shapes.medium
        ) {
            // 1.2.78 (قرار المالك 19:43): الدخول بحساب Google فقط —
            // كلمة «(اختياري)» حُذفت من نص الزر.
            Text("تسجيل الدخول بحساب Google", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
    if (signInError != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(signInError, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
    }
}
