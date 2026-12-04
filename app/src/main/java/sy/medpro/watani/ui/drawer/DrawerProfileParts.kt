package sy.medpro.watani.ui.drawer

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk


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
    val email: String = firebaseUser?.email ?: "غير مسجل الدخول — الدخول اختياري"
    val stats: OfflineStudyStats get() = statsState.value
    var displayName by mutableStateOf(prefs.getString("display_name", firebaseUser?.displayName ?: "") ?: "")
    var university by mutableStateOf(prefs.getString("university", "") ?: "")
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
    ProfileAvatarHeader(userName = state.userName, email = state.email)
    ProfileAccountCard(
        isSignedIn = state.isSignedIn,
        totalAnswered = state.stats.totalAnswered,
        totalCorrect = state.stats.totalCorrect
    )
    if (state.isSignedIn) {
        Spacer(modifier = Modifier.height(16.dp))
        ProfileLeaderboardCard(
            displayName = state.displayName,
            university = state.university,
            isSavingProfile = state.isSavingProfile,
            profileSaveMessage = state.profileSaveMessage,
            callbacks = ProfileEditCallbacks(
                onDisplayNameChange = { state.displayName = it },
                onUniversityChange = { state.university = it },
                onSave = {
                    val u = state.firebaseUser
                    if (u != null) {
                        saveProfileToWorker(
                            state.scope,
                            ProfileSaveRequest(
                                user = u,
                                displayName = state.displayName,
                                university = state.university,
                                prefs = state.prefs,
                                setSaving = { state.isSavingProfile = it },
                                setMessage = { state.profileSaveMessage = it }
                            )
                        )
                    }
                }
            )
        )
    }
    if (!state.isSignedIn) {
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
                Text("الحالة: غير مسجل الدخول (اختياري — التصفح المجاني متاح بدونه)")
            }
            Text("إجمالي النقاط المكتسبة: ${totalCorrect * XP_PER_CORRECT_ANSWER} XP")
            Text("الأسئلة المجابة محلياً: $totalAnswered ($totalCorrect صحيحة)")
        }
    }
}

internal class ProfileEditCallbacks(
    val onDisplayNameChange: (String) -> Unit,
    val onUniversityChange: (String) -> Unit,
    val onSave: () -> Unit
)

@Composable
internal fun ProfileLeaderboardCard(
    displayName: String,
    university: String,
    isSavingProfile: Boolean,
    profileSaveMessage: String?,
    callbacks: ProfileEditCallbacks
) {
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
            ProfileEditFields(
                displayName = displayName,
                university = university,
                onDisplayNameChange = callbacks.onDisplayNameChange,
                onUniversityChange = callbacks.onUniversityChange
            )
            Spacer(modifier = Modifier.height(12.dp))
            ProfileSaveArea(
                isSavingProfile = isSavingProfile,
                profileSaveMessage = profileSaveMessage,
                onSave = callbacks.onSave
            )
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
    OutlinedTextField(
        value = displayName,
        onValueChange = { if (it.length <= 80) onDisplayNameChange(it) },
        label = { Text("الاسم المعروض") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = MaterialTheme.shapes.medium
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = university,
        onValueChange = { if (it.length <= 80) onUniversityChange(it) },
        label = { Text("الجامعة (نص حر)") },
        placeholder = { Text("مثال: جامعة حمص، جامعة دمشق، أو جامعتك الخاصة") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = MaterialTheme.shapes.medium
    )
}

@Composable
internal fun ProfileSaveArea(isSavingProfile: Boolean, profileSaveMessage: String?, onSave: () -> Unit) {
    if (isSavingProfile) {
        CircularProgressIndicator(color = brandInk(), modifier = Modifier.size(28.dp))
    } else {
        Button(
            onClick = onSave,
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
        val result = WorkerActivationApi.postToWorker(
            request.user, "/v1/profile",
            JSONObject().put("name", request.displayName.trim()).put("university", request.university.trim())
        )
        request.setSaving(false)
        if (result.code == HTTP_OK) {
            request.prefs.edit()
                .putString("display_name", request.displayName.trim())
                .putString("university", request.university.trim())
                .apply()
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
            Text("تسجيل الدخول بحساب Google (اختياري)", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
    if (signInError != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(signInError, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
    }
}
