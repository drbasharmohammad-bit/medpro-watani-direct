package sy.medpro.watani.ui.activation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ActivationPrice
import sy.medpro.watani.data.ActivationPrices
import sy.medpro.watani.data.WorkerActivationApi
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.LibIconButton
import sy.medpro.watani.ui.library.libHeading
import sy.medpro.watani.ui.library.libInk
import sy.medpro.watani.ui.library.libLine
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.library.libSurface
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

/** Batch 5.6 extraction from ActivationPromptDialog.kt: the sheet's
 * header, hero, price card and activation areas, verbatim. All state
 * and activation logic stay in the host. */

@Composable
internal fun ActivationSheetHeader(onClose: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        ActivationLogo(size = 46.dp, radius = 14.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(sy.medpro.watani.data.tr("Med Pro"),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 21.sp, color = libHeading(), lineHeight = 31.sp
            )
        }
        LibIconButton(
            Icons.Filled.Close, "إغلاق",
            onClick = onClose
        )
    }
}

@Composable
internal fun ActivationHero() {
    ActivationLogo(size = 92.dp, radius = 24.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(sy.medpro.watani.data.tr("الاشتراك الكامل"),
            fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
            fontSize = 26.sp, lineHeight = 39.sp, color = libHeading(), textAlign = TextAlign.Center
        )
        Text(sy.medpro.watani.data.tr("كل المحتوى... باشتراك واحد"),
            fontFamily = NotoSansArabicFontFamily,
            fontSize = 14.sp, color = libMuted(), textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun ActivationPriceCard(priceInfo: ActivationPrice) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(22.dp), clip = false)
            .clip(RoundedCornerShape(22.dp))
            .background(LibColors.MaroonBrush)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                ActivationPrices.durationLine(priceInfo),
                fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 14.sp, color = LibColors.GoldSoft,
                textAlign = TextAlign.Center
            )
            Text(
                ActivationPrices.formatGrouped(priceInfo.price),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
                fontSize = 56.sp, color = LibColors.Bg,
                textAlign = TextAlign.Center
            )
            Text(sy.medpro.watani.data.tr("ليرة جديدة — دفعة واحدة"),
                fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 16.sp, color = LibColors.GoldSoft,
                textAlign = TextAlign.Center
            )
            Text(sy.medpro.watani.data.tr("بلا أي رسوم إضافية"),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f),
                textAlign = TextAlign.Center
            )
            Text(
                ActivationPrices.monthlyLine(priceInfo),
                fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 13.sp, color = LibColors.GoldSoft,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
internal fun ActivationSignInArea(isLoading: Boolean, onSignIn: () -> Unit) {
    Text(sy.medpro.watani.data.tr("سجّل الدخول بحساب Google أولاً، ثم أدخل كود التفعيل."),
        fontFamily = NotoSansArabicFontFamily,
        fontSize = 13.sp, color = libMuted(),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    ActivationGoldButton(
        text = "تسجيل الدخول بحساب Google",
        enabled = !isLoading,
        showSpinner = false,
        onClick = onSignIn
    )
}

@Composable
internal fun ActivationCodeArea(
    code: String,
    onCodeChange: (String) -> Unit,
    isLoading: Boolean,
    onActivate: () -> Unit
) {
    OutlinedTextField(
        value = code,
        onValueChange = onCodeChange,
        placeholder = {
            Text(sy.medpro.watani.data.tr("أدخل كود التفعيل"),
                fontFamily = NotoSansArabicFontFamily, color = libMuted()
            )
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = libSurface(),
            unfocusedContainerColor = libSurface(),
            focusedBorderColor = LibColors.Gold,
            unfocusedBorderColor = libLine(),
            focusedTextColor = libInk(),
            unfocusedTextColor = libInk()
        )
    )
    ActivationGoldButton(
        text = "تفعيل الاشتراك",
        enabled = !isLoading,
        showSpinner = isLoading,
        onClick = onActivate
    )
}

/** The dialog's state + activation logic (extracted from the host
 * composable verbatim; the host keeps only effects + layout). */
internal class ActivationPromptState(context: android.content.Context) {
    var user by mutableStateOf(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser)
    var code by mutableStateOf("")
    var isLoading by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var isError by mutableStateOf(false)
    var priceInfo by mutableStateOf(WorkerActivationApi.knownActivationPrice(context))

    suspend fun loadPrice(context: android.content.Context) {
        val learned = ActivationPrices.parse(WorkerActivationApi.fetchAppConfig())
        if (learned != null) {
            WorkerActivationApi.saveKnownActivationPrice(context, learned)
            priceInfo = learned
        }
    }

    /** Visible refresh attempt for an expired token before asking
     * for the code again (status message shown, not silent). */
    suspend fun refreshIfExpired(context: android.content.Context, onActivated: () -> Unit) {
        if (WorkerActivationApi.hasExpiredToken(context)) {
            isLoading = true
            message = "جاري تجديد التفعيل..."
            isError = false
            when (WorkerActivationApi.tryRefresh(context)) {
                sy.medpro.watani.data.RefreshOutcome.REFRESHED -> {
                    isLoading = false
                    onActivated()
                }
                sy.medpro.watani.data.RefreshOutcome.REVOKED -> {
                    // Activation is lost (M4): clear + wipe + ask code.
                    WorkerActivationApi.notifyActivationLost(context)
                    isLoading = false
                    message = "انتهى التفعيل السابق — أدخل كود تفعيل لتجديده. " +
                        "(حُذف المحتوى المقيّد المنزّل من الجهاز.)"
                }
                sy.medpro.watani.data.RefreshOutcome.UNAVAILABLE -> {
                    isLoading = false
                    message = "تعذر الاتصال بخادم التفعيل — تحقق من الشبكة ثم أعد المحاولة."
                }
            }
        }
    }

    fun signIn(context: android.content.Context, scope: kotlinx.coroutines.CoroutineScope, onActivated: () -> Unit) {
        isLoading = true
        message = null
        isError = false
        scope.launch {
            val result = sy.medpro.watani.ui.auth.GoogleSignInHelper.signInWithGoogle(context)
            isLoading = false
            result.fold(
                onSuccess = {
                    user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                    if (WorkerActivationApi.isActivated(context)) {
                        onActivated()
                    }
                },
                onFailure = {
                    message = it.localizedMessage
                    isError = true
                }
            )
        }
    }

    fun activate(context: android.content.Context, scope: kotlinx.coroutines.CoroutineScope, onActivated: () -> Unit) {
        val trimmed = code.trim()
        if (trimmed.isBlank()) {
            message = "يرجى إدخال كود تفعيل صالح أولاً."
            isError = true
            return
        }
        val currentUser = user ?: return
        isLoading = true
        message = "جاري التحقق من الكود عبر الخادم..."
        isError = false
        scope.launch {
            val (success, msg) = WorkerActivationApi.activate(
                context, currentUser, trimmed
            )
            isLoading = false
            if (success) {
                onActivated()
            } else {
                // Arabic user text from arabicActivationError
                // (the raw server string is only logged).
                message = msg
                isError = true
            }
        }
    }
}

@Composable
internal fun ActivationMessageText(message: String, isError: Boolean) {
    Text(sy.medpro.watani.data.tr(message),
        color = if (isError) MaterialTheme.colorScheme.error else libMuted(),
        fontFamily = NotoSansArabicFontFamily,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun ActivationFooter() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(sy.medpro.watani.data.tr("الدفع عبر شام كاش لدى إدارة ميد برو"),
            fontFamily = NotoSansArabicFontFamily,
            fontSize = 13.sp, color = libMuted(), textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun ActivationPromptBody(
    state: ActivationPromptState,
    onSignIn: () -> Unit,
    onActivate: () -> Unit
) {
    // Feature rows: white LibCards with a gold check disc.
    ActivationFeatureRow("البنك كاملًا بشروحاته — 8,513 سؤالًا")
    ActivationFeatureRow("كورس First Aid التفاعلي بمساريه")
    ActivationFeatureRow("المكتبة والكتيّبات — 581 فيديو · 245 كتيّبًا")
    ActivationFeatureRow("يعمل بلا إنترنت بعد التنزيل")

    // Activation area — same logic as the old dialog, fed by
    // the new field and the gold button.
    if (state.user == null) {
        ActivationSignInArea(
            isLoading = state.isLoading,
            onSignIn = onSignIn
        )
    } else {
        ActivationCodeArea(
            code = state.code,
            onCodeChange = { state.code = it },
            isLoading = state.isLoading,
            onActivate = onActivate
        )
    }
    if (state.message != null) {
        ActivationMessageText(state.message!!, state.isError)
    }

    // Footer: the payment line only (the slogan was
    // removed app-wide in 1.2.49).
    ActivationFooter()
}
