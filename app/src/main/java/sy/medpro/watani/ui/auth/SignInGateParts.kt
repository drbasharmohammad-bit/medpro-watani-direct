package sy.medpro.watani.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch
import sy.medpro.watani.R
import sy.medpro.watani.data.PrivacyConsent
import sy.medpro.watani.data.ProfileNameStore
import sy.medpro.watani.ui.drawer.PrivacyPolicyScreen
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDark
import sy.medpro.watani.ui.theme.MaroonInk
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.TajawalFontFamily
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.lineColor

/** The name field (+ the signed-in email line) (batch 5.7
 * extraction, verbatim). */
@Composable
internal fun SignInNameField(
    state: SignInGateState,
    existingUser: FirebaseUser?,
    dark: Boolean
) {
    Text(
        "اسمك يا دكتور/ة",
        fontFamily = NotoKufiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        color = brandInk(),
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Start
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = state.nameInput,
        onValueChange = { if (it.length <= 80) state.nameInput = it },
        placeholder = { Text("الاسم الكامل") },
        supportingText = {
            Text("هيك رح نناديك جوّا التطبيق — وفيك تعدّله بأي وقت من ملفك الشخصي.")
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = lineColor(),
            focusedContainerColor = if (dark) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.background
            },
            unfocusedContainerColor = if (dark) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.background
            }
        )
    )
    if (existingUser != null) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "مسجّل الدخول: ${existingUser.email ?: ""}",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
    Spacer(modifier = Modifier.height(16.dp))
}

/** The error banner (batch 5.7 extraction, verbatim). */
@Composable
internal fun SignInErrorBanner(errorMessage: String?) {
    AnimatedVisibility(visible = errorMessage != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ErrorRed.copy(alpha = 0.08f))
                .border(
                    1.dp,
                    ErrorRed.copy(alpha = 0.28f),
                    RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = errorInk(),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                errorMessage
                    ?: "تعذّر تسجيل الدخول — تحقق من الاتصال وحاول مجددًا.",
                color = errorInk(),
                fontSize = 13.sp
            )
        }
    }
    if (errorMessage != null) {
        Spacer(modifier = Modifier.height(12.dp))
    }
}

/** The continue / Google actions under the form (batch 5.7
 * extraction, verbatim). */
@Composable
internal fun SignInActions(
    state: SignInGateState,
    env: SignInEnv,
    existingUser: FirebaseUser?
) {
    if (existingUser != null) {
        Button(
            onClick = { finishSignIn(state, env, existingUser) },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaroonPrimary
            ),
            shape = RoundedCornerShape(percent = 50)
        ) {
            Text(
                "متابعة",
                fontFamily = NotoKufiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = Color.White
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        PrivacyConsentLine(onOpenPolicy = { state.policyAnchor = it })
    } else {
        SignInGoogleBlock(state, env)
    }
}

/** The Google sign-in button + consent row (batch 5.7 extraction,
 * verbatim). */
@Composable
internal fun SignInGoogleBlock(state: SignInGateState, env: SignInEnv) {
    // Google's branding guidelines, literally:
    // white surface, neutral border, official
    // multicolour "G" at the start side, label
    // centred. The button owns the loading
    // state so its shell never changes shape.
    Button(
        onClick = { launchGoogleSignIn(state, env) },
        // Consent gate (1.2.29): the button
        // cannot start sign-in until the
        // policy checkbox under it is ticked;
        // it dims while unticked and works
        // the moment the box is checked.
        enabled = PrivacyConsent.isSignInEnabled(state.consentChecked, state.isLoading),
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .alpha(if (state.consentChecked) 1f else DIMMED_ALPHA),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White,
            contentColor = sy.medpro.watani.ui.theme.DarkMaroonSurface,
            disabledContainerColor = Color.White,
            disabledContentColor = sy.medpro.watani.ui.theme.DarkMaroonSurface
        ),
        border = BorderStroke(1.dp, sy.medpro.watani.ui.theme.GoogleButtonBorder),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp
        ),
        shape = RoundedCornerShape(percent = 50),
        contentPadding = PaddingValues(0.dp)
    ) {
        SignInGoogleButtonContent(state)
    }
    SignInGoogleConsentBlock(state, env)
}

/** The Google button's centred content: loading row or label +
 * "G" (batch 5.7 detekt cure: extracted verbatim from
 * [SignInGoogleBlock]). */
@Composable
private fun SignInGoogleButtonContent(state: SignInGateState) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        if (state.isLoading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaroonPrimary,
                    strokeWidth = 2.5.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    "جاري تسجيل الدخول...",
                    fontFamily = TajawalFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    color = sy.medpro.watani.ui.theme.DarkMaroonSurface
                )
            }
        } else {
            Text(
                "تسجيل الدخول عبر Google",
                fontFamily = TajawalFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                color = sy.medpro.watani.ui.theme.DarkMaroonSurface
            )
            Icon(
                painter = painterResource(R.drawable.ic_google_g),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 18.dp)
                    .size(21.dp)
            )
        }
    }
}

/** The consent row + explainer under the Google button (batch
 * 5.7 detekt cure: extracted verbatim from [SignInGoogleBlock]). */
@Composable
private fun SignInGoogleConsentBlock(state: SignInGateState, env: SignInEnv) {
    Spacer(modifier = Modifier.height(12.dp))
    ConsentCheckboxRow(
        checked = state.consentChecked,
        onCheckedChange = { ticked ->
            state.consentChecked = ticked
            if (ticked) PrivacyConsent.recordConsent(env.context)
        },
        onOpenPolicy = { state.policyAnchor = 0 }
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        "الدخول بحساب Google مطلوب لفتح التطبيق — وجلستك المحفوظة بتضل تدخّلك أوفلاين كل يوم بلا ما تنقفل.",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
}

/** The launcher-icon raster for the hero (batch 5.7 detekt
 * cure: extracted verbatim from [SignInHero]). */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S11/T22: sign-in logo decode, same pattern as S1.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
@Composable
internal fun rememberSignInAppIcon(context: android.content.Context): androidx.compose.ui.graphics.ImageBitmap? =
    remember(context) {
        try {
            val drawable = context.packageManager.getApplicationIcon(context.packageName)
            val bmp = android.graphics.Bitmap.createBitmap(
                ICON_RASTER_SIZE_PX, ICON_RASTER_SIZE_PX, android.graphics.Bitmap.Config.ARGB_8888
            )
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, ICON_RASTER_SIZE_PX, ICON_RASTER_SIZE_PX)
            drawable.draw(canvas)
            bmp.asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }

/** The hero's logo box: gold halo + icon (or fallback tile)
 * (batch 5.7 detekt cure: extracted verbatim from [SignInHero]). */
@Composable
internal fun SignInLogoBox(appIconBitmap: androidx.compose.ui.graphics.ImageBitmap?, compact: Boolean = false) {
    Box(contentAlignment = Alignment.Center) {
        // Premium-gold halo behind the logo (brand
        // accent only — never a yellow UI surface).
        Box(
            modifier = Modifier
                .size(if (compact) 140.dp else 300.dp)
                .background(
                    Brush.radialGradient(
                        listOf(
                            GoldAccent.copy(alpha = 0.20f),
                            Color.Transparent
                        )
                    ),
                    CircleShape
                )
        )
        if (appIconBitmap != null) {
            Image(
                bitmap = appIconBitmap,
                contentDescription = "شعار Med Pro",
                modifier = Modifier
                    .size(if (compact) 88.dp else 112.dp)
                    .shadow(18.dp, RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp))
                    .border(
                        1.dp,
                        GoldAccent.copy(alpha = DIMMED_ALPHA),
                        RoundedCornerShape(28.dp)
                    )
            )
        } else {
            SignInLogoFallbackBox(compact)
        }
    }
}

/** The hero logo's fallback tile when the launcher icon cannot
 * be rasterized (batch 5.7 detekt cure: extracted verbatim from
 * [SignInHero]). */
@Composable
internal fun SignInLogoFallbackBox(compact: Boolean = false) {
    Box(
        modifier = Modifier
            .size(if (compact) 88.dp else 112.dp)
            .shadow(18.dp, RoundedCornerShape(28.dp))
            .clip(RoundedCornerShape(28.dp))
            .background(MaroonInk)
            .border(
                1.dp,
                GoldAccent.copy(alpha = DIMMED_ALPHA),
                RoundedCornerShape(28.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "M",
            color = Color.White,
            fontSize = 52.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
