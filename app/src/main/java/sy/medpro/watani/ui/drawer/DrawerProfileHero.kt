@file:Suppress("TooManyFunctions") // 1.2.78: وحدة الترويسة والإحصاءات المتماسكة (11 دالة صغيرة مقصودة) بعد قسمة C1.
package sy.medpro.watani.ui.drawer

// 1.2.78 — رأس الملف الشخصي وبطاقة الإحصاءات وشريط الدقة،
// منقولة من DrawerProfileParts.kt (بوابة C1: سقف 800 سطر
// للملف — بلغ الملف 945 سطرًا بعد إعادة تصميم الملف الشخصي).
// نفس الحزمة، فكل الواجهات الداخلية (ProfileHeroSection
// وprofileAccuracyPercent) تبقى مكشوفة للمتصلين والاختبارات
// دون أي تغيير في التوقيعات.

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import sy.medpro.watani.ui.theme.deepInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.wataniGirlTheme

/** حد النسبة المئوية — ثابت مسمّى بدل الرقم السحري. */
private const val PERCENT_MAX = 100

/** دقة الإجابة ٪ — صفر أسئلة مجابة يعطي 0٪ (بلا قسمة على صفر). */
internal fun profileAccuracyPercent(totalCorrect: Int, totalAnswered: Int): Int =
    if (totalAnswered <= 0) 0 else (totalCorrect * PERCENT_MAX / totalAnswered).coerceIn(0, PERCENT_MAX)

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
                Text(sy.medpro.watani.data.tr(userName), fontWeight = FontWeight.Black, fontSize = 25.sp, color = Color.White)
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
    val initial = userName.takeIf { it.isNotBlank() }?.firstOrNull()?.toString()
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
                label = sy.medpro.watani.data.tr("نقطة"),
                gold = true,
                modifier = Modifier.weight(1f)
            )
            ProfileStatDivider()
            ProfileStatCell(
                value = "$totalAnswered",
                label = sy.medpro.watani.data.tr("سؤال مجاب"),
                gold = false,
                modifier = Modifier.weight(1f)
            )
            ProfileStatDivider()
            ProfileStatCell(
                value = "$totalCorrect",
                label = sy.medpro.watani.data.tr("إجابة صحيحة"),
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
        Text(sy.medpro.watani.data.tr(label),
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
                    .fillMaxWidth(percent / PERCENT_MAX.toFloat())
                    .height(8.dp)
                    .background(
                        Brush.horizontalGradient(listOf(GoldAccent, GoldAccentDark)),
                        RoundedCornerShape(999.dp)
                    )
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(sy.medpro.watani.data.tr("دقة الإجابة"),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(sy.medpro.watani.data.tr("$percent%"),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
