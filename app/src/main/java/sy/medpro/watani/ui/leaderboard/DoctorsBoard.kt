@file:Suppress("MagicNumber")
// 1.2.78 — لوحة الصدارة: ألوان الفريقين وأحجام
// البطاقات رموز تصميم من النموذج المعتمد v3 (وردي/أزرق وذهبي)،
// فالأرقام السحرية هنا هي تعريف الرموز نفسها (نمط Color.kt).

package sy.medpro.watani.ui.leaderboard

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// ألوان الفريقين من النموذج المعتمد v3.
val DoctorsFemalePink = Color(0xFFE75480)
val DoctorsFemalePinkLight = Color(0xFFFDEEF3)
val DoctorsFemalePinkSoft = Color(0xFFFBD9E6)
val DoctorsFemaleName = Color(0xFFB3124F)
val DoctorsFemalePoints = Color(0xFF8F0F3D)
val DoctorsMaleBlue = Color(0xFF1E6FD9)
val DoctorsMaleBlueLight = Color(0xFFE9F1FC)
val DoctorsMaleBlueSoft = Color(0xFFD2E3F8)
val DoctorsMaleName = Color(0xFF0F4C9E)
val DoctorsMalePoints = Color(0xFF0A3A75)
// 1.2.78 — بدائل الوضع الليلي لحبتي الجنس في الملف الشخصي: الألوان
// الفاتحة أعلاه لا تقرأ على البطاقات الفحمية (وردي فاتح على
// #1F1F1F ساطع بلا تباين نص)، فهذه نسخ داكنة من نفس الهوية —
// خلفيات وردية/زرقاء كاتمة ونص فاتح. النص الفاتح يقيس 9.76 و7.68
// (وردي) و9.79 و7.17 (أزرق) على الخلفيتين الداكنتين — فوق حد
// WCAG AA ‏4.5:1 (مثبت باختبار ProfileRedesignTest). الحدود تبقى
// DoctorsFemalePink / DoctorsMaleBlue نفسها في كل الأوضاع.
val DoctorsFemalePinkLightDark = Color(0xFF3D222C)
val DoctorsFemalePinkSoftDark = Color(0xFF5A2C3C)
val DoctorsFemaleNameDark = Color(0xFFF7C9D6)
val DoctorsMaleBlueLightDark = Color(0xFF1D2A3D)
val DoctorsMaleBlueSoftDark = Color(0xFF27405E)
val DoctorsMaleNameDark = Color(0xFFBDD7F5)
val DoctorsCrownGold = Color(0xFFC9A227)
val DoctorsCrownBase = Color(0xFFA8841C)

private const val HTTP_OK = 200
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403

/** جنس الحساب الحالي من التفضيلات المحلية ("" = غير محدد، null = غير مسجل الدخول). */
fun localBoardGender(context: Context): String? {
    val user = FirebaseAuth.getInstance().currentUser ?: return null
    val prefs = context.getSharedPreferences("watani_profile_${user.uid}", Context.MODE_PRIVATE)
    return prefs.getString("gender", "") ?: ""
}

/**
 * حالة تحميل اللوحة: جلب GET /v1/board/weekly ونتائجه
 * (تحميل، خطأ وإعادة محاولة، يحتاج تسجيل دخول، غير مفعّل).
 */
internal class DoctorsBoardLoadState {
    var data by mutableStateOf<DoctorsBoardData?>(null)
    var isLoading by mutableStateOf(true)
    var errorMessage by mutableStateOf<String?>(null)
    var notActivated by mutableStateOf(false)
    var needsSignIn by mutableStateOf(false)

    suspend fun load() {
        // Spinner only when no board is shown yet (GermanCases
        // pattern): a refresh keeps the shown board on screen.
        if (data == null) isLoading = true
        errorMessage = null
        notActivated = false
        needsSignIn = false
        try {
            val user = FirebaseAuth.getInstance().currentUser
            if (user == null) {
                needsSignIn = true
                isLoading = false
                return
            }
            val result = WorkerActivationApi.getFromWorker(user, "/v1/board/weekly")
            when (result.code) {
                HTTP_OK -> {
                    // An unparsable refresh never blanks a shown board.
                    val parsed = parseDoctorsBoard(result.body)
                    if (parsed != null) {
                        data = parsed
                    } else if (data == null) {
                        errorMessage = "تعذر قراءة نتيجة الجولة — أعد المحاولة."
                    }
                    isLoading = false
                }
                HTTP_FORBIDDEN -> {
                    notActivated = true
                    isLoading = false
                }
                HTTP_UNAUTHORIZED -> {
                    needsSignIn = true
                    isLoading = false
                }
                else -> {
                    errorMessage = "تعذر الاتصال بالخادم. يرجى التحقق من اتصال الإنترنت والإعادة."
                    isLoading = false
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            errorMessage = "تعذر الاتصال بالخادم. يرجى التحقق من اتصال الإنترنت والإعادة."
        } finally {
            isLoading = false
        }
    }
}

/**
 * قسم اللوحة كاملًا: يوضع أعلى شاشة الصدارة، فوق قائمة
 * الأسماء وتحت بطاقة نقاطك. لا يعرض أبدًا اسم طالب أو نقاط
 * فردية — مجاميع الفريقين فقط (قاعدة خصوصية المالك).
 */
@Composable
internal fun DoctorsBoardSection(
    loadState: DoctorsBoardLoadState,
    userGender: String?,
    onRetry: () -> Unit,
    onOpenProfile: (() -> Unit)?
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        when {
            loadState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = brandInk())
                }
            }
            loadState.needsSignIn -> {
                DoctorsBoardNote("سجّل دخولك بحساب Google لعرض لوحة الصدارة")
            }
            loadState.notActivated -> {
                DoctorsBoardNote("لوحة الصدارة للمفعّلين فقط")
            }
            loadState.data == null -> {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        loadState.errorMessage ?: "تعذر تحميل اللوحة",
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                    ) {
                        Text(sy.medpro.watani.data.tr("إعادة المحاولة"))
                    }
                }
            }
            else -> {
                DoctorsBoardContent(data = loadState.data!!)
            }
        }
        // تلميح لطيف لمن لم يحدد جنسه بعد — لا يحجب اللوحة.
        if (userGender != null && userGender.isBlank() && loadState.data != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = sy.medpro.watani.data.tr("لم تحدد جنسك بعد — حدده من الملف الشخصي ليُحتسب فريقك"),
                color = brandInk(),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
                    .clickable(enabled = onOpenProfile != null) { onOpenProfile?.invoke() }
                    .padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun DoctorsBoardNote(text: String) {
    Text(text = sy.medpro.watani.data.tr(text),
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
    )
}

/** جسم اللوحة: الفريقان عموديًا، الشريط، ثم سطر الحالة. */
@Suppress("LongMethod")
@Composable
private fun DoctorsBoardContent(data: DoctorsBoardData) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DoctorsTeamCard(
                name = "الطبيبات",
                points = data.femalePoints,
                background = Brush.verticalGradient(
                    listOf(DoctorsFemalePinkLight, DoctorsFemalePinkSoft)
                ),
                nameColor = DoctorsFemaleName,
                pointsColor = DoctorsFemalePoints,
                showCrown = isBoardWinner(data, GENDER_FEMALE)
            )
            DoctorsTeamCard(
                name = "الأطباء",
                points = data.malePoints,
                background = Brush.verticalGradient(
                    listOf(DoctorsMaleBlueLight, DoctorsMaleBlueSoft)
                ),
                nameColor = DoctorsMaleName,
                pointsColor = DoctorsMalePoints,
                showCrown = isBoardWinner(data, GENDER_MALE)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        DoctorsSplitBar(femaleShare = data.femaleShare, maleShare = data.maleShare)
        Spacer(modifier = Modifier.height(8.dp))
        when (data.status) {
            DoctorsBoardStatus.IN_PROGRESS -> {
                val gapLine = boardGapLine(data)
                if (gapLine != null) {
                    Text(
                        text = gapLine,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = brandInk(),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text(
                    text = formatBoardCountdown(data.endsInSeconds),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            DoctorsBoardStatus.FINAL -> {
                Text(
                    text = boardResultTitle(data) ?: "",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = DoctorsCrownBase,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = boardResultSubtitle(data) ?: "",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            DoctorsBoardStatus.TIE -> {
                Text(text = sy.medpro.watani.data.tr("تعادل"),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = brandInk(),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    // خادم قديم: تعادل الأسبوع الماضي المعروض طوال
                    // الأحد — الجولة الجديدة بدأت فعلًا لا «تبدأ الأحد».
                    text = if (data.isPreviousWeek) {
                        "لا فائز الأسبوع الماضي — بدأت الجولة الجديدة"
                    } else {
                        "لا فائز هذا الأسبوع — الجولة القادمة تبدأ الأحد"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        // نتيجة الأسبوع الماضي سطرًا صغيرًا تحت الجولة الجارية —
        // لا تحجب جولة الأحد الجديدة ولا نقاطها من الصفر.
        val previousLine = boardPreviousWeekLine(data)
        if (previousLine != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = previousLine,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** بطاقة فريق: الاسم، مجموع النقاط، «نقطة» — والتاج فوق الفائز فقط. */
@Suppress("LongParameterList")
@Composable
private fun DoctorsTeamCard(
    name: String,
    points: Int,
    background: Brush,
    nameColor: Color,
    pointsColor: Color,
    showCrown: Boolean
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(background).padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(sy.medpro.watani.data.tr(name), fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = nameColor)
                    Text(
                        formatBoardPoints(points),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Black,
                        color = pointsColor,
                        lineHeight = 48.sp
                    )
                    Text(sy.medpro.watani.data.tr("نقطة"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = nameColor.copy(alpha = 0.7f))
                }
            }
        }
        if (showCrown) {
            DoctorsCrown(modifier = Modifier.align(Alignment.TopCenter).offset(y = (-14).dp))
        }
    }
}

/** تاج ذهبي مرسوم (بلا أيقونة جاهزة) فوق بطاقة الفريق الفائز. */
@Composable
private fun DoctorsCrown(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 46.dp, height = 36.dp)) {
        val w = size.width
        val h = size.height
        val crown = Path().apply {
            moveTo(w * 0.07f, h * 0.83f)
            lineTo(w * 0.0f, h * 0.25f)
            lineTo(w * 0.27f, h * 0.46f)
            lineTo(w * 0.5f, h * 0.08f)
            lineTo(w * 0.73f, h * 0.46f)
            lineTo(w * 1.0f, h * 0.25f)
            lineTo(w * 0.93f, h * 0.83f)
            close()
        }
        drawPath(crown, DoctorsCrownGold)
        drawRect(
            color = DoctorsCrownBase,
            topLeft = androidx.compose.ui.geometry.Offset(w * 0.07f, h * 0.83f),
            size = androidx.compose.ui.geometry.Size(w * 0.86f, h * 0.12f)
        )
    }
}

/** شريط التقسيم الوردي/الأزرق مع النسبتين تحته. */
@Composable
private fun DoctorsSplitBar(femaleShare: Int, maleShare: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50.dp))
    ) {
        for ((isFemale, weight) in splitBarSegments(femaleShare, maleShare)) {
            Box(
                modifier = Modifier.weight(weight).fillMaxHeight()
                    .background(if (isFemale) DoctorsFemalePink else DoctorsMaleBlue)
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(sy.medpro.watani.data.tr("$femaleShare%"),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.sp,
            color = DoctorsFemaleName
        )
        Text(sy.medpro.watani.data.tr("$maleShare%"),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.sp,
            color = DoctorsMaleName
        )
    }
}
