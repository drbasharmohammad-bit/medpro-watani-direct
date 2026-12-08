package sy.medpro.watani.ui.leaderboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.theme.brandInk

// Wave5-C4 named constants (values unchanged).
private const val XP_PER_CORRECT_ANSWER = 25

/** 1.2.78 — قسم الصدارة صار اللوحة: العنوان، بطاقة نقاطك،
 * ثم لوحة «الطبيبات ضد الأطباء». قائمة الأفراد المرتبة
 * أُلغيت بأمر المالك (2026-12-07 19:33 EST) ومعها جلب
 * GET /v1/leaderboard وحالة تحميله — لا أسماء ولا نقاط
 * فردية في الصدارة بعد الآن. */
@Composable
internal fun LeaderboardList(
    boardLoadState: DoctorsBoardLoadState,
    userGender: String?,
    onOpenProfile: (() -> Unit)?,
    totalCorrect: Int,
    onRetry: () -> Unit
) {
    // Tablet 1.2.75: القائمة محدودة بـ 720 dp وموسّطة — لا
    // تمتد من الحافة إلى الحافة على الجهاز اللوحي.
    CenteredContent(maxWidth = 720.dp) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            LeaderboardHeader()
        }

        item {
            LeaderboardPointsCard(totalCorrect = totalCorrect)
        }

        // 1.2.78 — لوحة «الطبيبات ضد الأطباء»: موضع واحد فقط،
        // أعلى الشاشة تحت بطاقة نقاطك.
        item {
            DoctorsBoardSection(
                loadState = boardLoadState,
                userGender = userGender,
                onRetry = onRetry,
                onOpenProfile = onOpenProfile
            )
        }
    }
    }
}

@Composable
internal fun LeaderboardHeader() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = brandInk(), modifier = Modifier.size(32.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("لوحة الصدارة", style = MaterialTheme.typography.titleLarge, color = brandInk(), fontWeight = FontWeight.Bold)
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text("تنافس مع زملائك الأطباء من مختلف الجامعات السورية", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
internal fun LeaderboardPointsCard(totalCorrect: Int) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = brandInk().copy(alpha = 0.1f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("نقاطك (على جهازك)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            Text(
                "${totalCorrect * XP_PER_CORRECT_ANSWER} نقطة",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = brandInk()
            )
        }
    }
}
