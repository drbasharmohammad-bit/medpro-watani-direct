package sy.medpro.watani.ui.leaderboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.theme.brandInk

// Wave5-C4 named constants (values unchanged).
private const val HTTP_OK = 200
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val XP_PER_CORRECT_ANSWER = 25

/**
 * The load state of [LeaderboardScreen], held in one remembered
 * object (the DosingLoadState pattern): the worker fetch and its
 * five outcomes live here so the screen body stays a flat dispatch.
 */
internal class LeaderboardLoadState {
    var users by mutableStateOf<List<LeaderboardUser>>(emptyList())
    var isLoading by mutableStateOf(true)
    var errorMessage by mutableStateOf<String?>(null)
    var notActivated by mutableStateOf(false)
    var needsSignIn by mutableStateOf(false)

    suspend fun load() {
        // Full-screen spinner only when nothing is shown yet
        // (GermanCases pattern): pull-to-refresh over shown rows
        // keeps them on screen.
        if (users.isEmpty()) isLoading = true
        errorMessage = null
        notActivated = false
        needsSignIn = false
        try {
            val user = FirebaseAuth.getInstance().currentUser
            if (user == null) {
                needsSignIn = true
                users = emptyList()
                isLoading = false
                return
            }
            // الصدارة الآن من الـWorker حصرًا (لا قراءة Firestore هنا أبدًا):
            // رمز Google ID للمصادقة، و403 تعني «للمفعّلين فقط».
            val result = WorkerActivationApi.getFromWorker(user, "/v1/leaderboard?limit=50")
            applyResult(result)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // A failed refresh keeps the shown rows; the error
            // state only replaces an empty list.
            errorMessage = "تعذر الاتصال بالخادم. يرجى التحقق من اتصال الإنترنت والإعادة."
        } finally {
            isLoading = false
        }
    }

    /** Settles the state from one worker response (the load's
     * outcome dispatch, verbatim). */
    private fun applyResult(result: WorkerActivationApi.WorkerIdResult) {
        when (result.code) {
            HTTP_OK -> {
                users = parseLeaderboardEntries(result.body)
                isLoading = false
            }
            HTTP_FORBIDDEN -> {
                notActivated = true
                users = emptyList()
                isLoading = false
            }
            HTTP_UNAUTHORIZED -> {
                needsSignIn = true
                users = emptyList()
                isLoading = false
            }
            -1 -> {
                // Signed in, but the Google ID token could not be
                // refreshed — NOT the same as signed out. A distinct
                // error keeps this from ever reading as "sign in".
                errorMessage = "تعذر تحديث جلسة الدخول — أعد فتح الصدارة، وإن استمرت سجّل دخولك من جديد."
                isLoading = false
            }
            else -> {
                errorMessage = "تعذر الاتصال بالخادم. يرجى التحقق من اتصال الإنترنت والإعادة."
                isLoading = false
            }
        }
    }

    /** The entries array of a leaderboard response body. */
    private fun parseLeaderboardEntries(body: String?): List<LeaderboardUser> {
        val entries = JSONObject(body ?: "{}").optJSONArray("entries")
        val parsed = mutableListOf<LeaderboardUser>()
        if (entries != null) {
            for (i in 0 until entries.length()) {
                val obj = entries.getJSONObject(i)
                parsed.add(
                    LeaderboardUser(
                        rank = obj.optInt("rank", i + 1),
                        name = obj.optString("name", "طبيب متميز").ifBlank { "طبيب متميز" },
                        score = obj.optInt("points", 0),
                        university = obj.optString("university", "")
                    )
                )
            }
        }
        return parsed
    }
}

/** The loaded leaderboard list: header, your-points card, the
 * board, then the «ترتيب الطلاب» section (empty state or one
 * row per user). The board shows team totals only — no names
 * or individual points on the board itself (owner privacy
 * rule); the ranking list below it is the old per-student
 * list, kept by owner order (2026-12-08 04:43 EST) beside
 * the new board, not instead of it. */
@Suppress("LongParameterList")
@Composable
internal fun LeaderboardList(
    loadState: LeaderboardLoadState,
    boardLoadState: DoctorsBoardLoadState,
    userGender: String?,
    onOpenProfile: (() -> Unit)?,
    totalCorrect: Int,
    onRetry: () -> Unit
) {
    // Tablet 1.2.75: the ranking list is capped at 720 dp and
    // centred — rows no longer stretch edge to edge on a tablet.
    CenteredContent(maxWidth = 720.dp) {
    // 1.2.80 — حشوة وتباعد أقل حتى يبدأ «ترتيب الطلاب»
    // ضمن أول شاشة (بطاقتا الفريقين نفسهما في DoctorsBoard.kt،
    // خارج نطاق هذا الملف — انظر تقرير التسليم).
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            LeaderboardHeader()
        }

        item {
            LeaderboardPointsCard(totalCorrect = totalCorrect)
        }

        // 1.2.78 — لوحة الصدارة: موضع واحد فقط،
        // أعلى الشاشة تحت بطاقة نقاطك وفوق قائمة الأسماء.
        item {
            DoctorsBoardSection(
                loadState = boardLoadState,
                userGender = userGender,
                onRetry = onRetry,
                onOpenProfile = onOpenProfile
            )
        }

        if (loadState.users.isEmpty()) {
            item {
                LeaderboardEmptyState(
                    notActivated = loadState.notActivated,
                    needsSignIn = loadState.needsSignIn,
                    errorMessage = loadState.errorMessage,
                    onRetry = onRetry
                )
            }
        } else {
            item {
                Text(sy.medpro.watani.data.tr("ترتيب الطلاب"),
                    style = MaterialTheme.typography.titleMedium,
                    color = brandInk(),
                    fontWeight = FontWeight.Bold
                )
            }
            itemsIndexed(loadState.users) { _, user ->
                LeaderboardUserRow(user)
            }
        }
    }
    }
}

@Composable
internal fun LeaderboardHeader() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = brandInk(), modifier = Modifier.size(28.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(sy.medpro.watani.data.tr("لوحة الصدارة"), style = MaterialTheme.typography.titleLarge, color = brandInk(), fontWeight = FontWeight.Bold)
    }
    Spacer(modifier = Modifier.height(6.dp))
    // 1.2.80 — توقيع ذهبي خفيف: شريط قصير بتدرّج الثيم
    // الموجود (LibColors.GoldBrush)، بلا إطار وبلا ألوان جديدة.
    Box(
        modifier = Modifier.width(56.dp).height(4.dp)
            .clip(RoundedCornerShape(50.dp)).background(LibColors.GoldBrush)
    )
    Spacer(modifier = Modifier.height(6.dp))
}

@Composable
internal fun LeaderboardPointsCard(totalCorrect: Int) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = brandInk().copy(alpha = 0.1f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(sy.medpro.watani.data.tr("نقاطك (على جهازك)"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            Text(sy.medpro.watani.data.tr("${totalCorrect * XP_PER_CORRECT_ANSWER} نقطة"),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = brandInk()
            )
        }
    }
}

@Composable
internal fun LeaderboardEmptyState(
    notActivated: Boolean,
    needsSignIn: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when {
            notActivated -> {
                Text(sy.medpro.watani.data.tr("لوحة الصدارة للمفعّلين فقط"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
                Text(sy.medpro.watani.data.tr("فعّل حسابك من «الاشتراك وتفعيل الحساب» باللوحة الجانبية لعرض ترتيبك بين زملائك."),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 14.sp
                )
            }
            needsSignIn -> {
                Text(sy.medpro.watani.data.tr("سجّل دخولك بحساب Google لعرض الصدارة"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
                Text(sy.medpro.watani.data.tr("الصدارة متاحة للطلاب المسجّلين بحساب Google."),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 14.sp
                )
            }
            else -> {
                Text(
                    text = errorMessage ?: "لا توجد بيانات حالياً في لوحة الصدارة",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 14.sp
                )
            }
        }
        Button(shape = MaterialTheme.shapes.medium,
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) {
            Text(sy.medpro.watani.data.tr("إعادة المحاولة"))
        }
    }
}

@Composable
internal fun LeaderboardRankBadge(user: LeaderboardUser) {
    Surface(
        shape = RoundedCornerShape(50.dp),
        color = when (user.rank) {
            1 -> MaroonPrimary
            2 -> MaroonPrimary.copy(alpha = 0.8f)
            3 -> MaroonPrimary.copy(alpha = 0.6f)
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(sy.medpro.watani.data.tr("${user.rank}"),
                color = if (user.rank <= 3) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun LeaderboardUserRow(user: LeaderboardUser) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LeaderboardRankBadge(user)
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(sy.medpro.watani.data.tr(user.name), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    if (user.university.isNotBlank()) {
                        Text(user.university, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Surface(
                color = brandInk().copy(alpha = 0.1f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(text = sy.medpro.watani.data.tr("${user.score} نقطة"),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontWeight = FontWeight.Bold,
                    color = brandInk(),
                    fontSize = 14.sp
                )
            }
        }
    }
}
