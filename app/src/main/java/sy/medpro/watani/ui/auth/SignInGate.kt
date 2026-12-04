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

// Wave5-C4: named constants (values byte-identical).
private const val ICON_RASTER_SIZE_PX = 240
private const val GRADIENT_STOP_MID = 0.48f
private const val ENTRANCE_INITIAL_SCALE = 0.22f
private const val ENTRANCE_INITIAL_SCALE_SMALL = 0.10f
private const val ENTRANCE_DELAY_1_MS = 140
private const val ENTRANCE_DELAY_2_MS = 220
internal const val DIMMED_ALPHA = 0.55f
private const val ROTATE_DIAMOND_DEGREES = 45f


/**
 * Entry gate (gate logic from build 1.2.3, presentation + name
 * capture from build 1.2.5, doctor's orders): MainActivity shows
 * this screen after the splash whenever there is NO locally
 * persisted Google session. A saved session never reaches it — the
 * gate checks local session presence only, never the network — so
 * daily offline entry for signed-in users is untouched. After
 * sign-in, free sections open at once; Questions/Library keep their
 * activation gate as before.
 *
 * Two modes, one screen:
 *  - Full mode ([existingUser] == null): a prominent name field on
 *    top of the card, then «المتابعة عبر Google». The name comes
 *    FIRST; an empty name never blocks entry — the Google account's
 *    displayName is stored instead (see ProfileNameStore).
 *  - Name-only mode ([existingUser] != null): a later sign-in whose
 *    account has no saved name yet sees the same card once, asking
 *    for the name only — no Google step, no network.
 *
 * The Google flow delegates to [GoogleSignInHelper], the same helper
 * used by the profile screen and the activation prompt.
 *
 * Luxury redesign (doctor's order, Nov 2026 — «فخمة مثل التطبيقات
 * العالمية»): the gate logic above is byte-for-byte the old one;
 * only the presentation changed. A deep-maroon immersive hero in the
 * splash's own dark family (#2D1015 ← #42091A ← #5E1224, with a
 * Premium-gold glow behind the logo) carries the official app icon
 * as the hero, the «وطني» wordmark and the official slogan; an ivory
 * sheet with 32dp top corners holds the form. The Google button now
 * follows Google's branding guidelines literally (white surface,
 * neutral border, the official multicolour "G" at the start side,
 * «تسجيل الدخول عبر Google» centred) and owns the loading state;
 * errors arrive as a soft banner inside the sheet, never raw text.
 * Entrance is a short staggered fade/rise (alpha + translation
 * only, cheap on weak devices).
 *
 * Privacy consent (build 1.2.29, doctor's correction — the global
 * apps' pattern): NO separate consent screen. In full mode a
 * consent row sits directly under the Google button — a checkbox
 * plus «أوافق على سياسة الخصوصية», the policy phrase itself a link
 * opening the full document — and the Google button stays disabled
 * until the box is ticked. The tick is stored per policy version
 * (data/PrivacyConsent): already accepted → pre-ticked; a material
 * policy update → unticked again. Name-only mode keeps the 1.2.19
 * consent line: its user already holds a session, and a saved
 * session is never gated or touched.
 */
/** The sign-in gate's snapshot state (batch 5.7 extraction: the
 * gate's remembered form/consent state, grouped so the section
 * children stay within the parameter budget; initial values and
 * mutation sites are the gate's own, verbatim). */
internal class SignInGateState(
    nameInput: String,
    consentChecked: Boolean
) {
    var isLoading by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var nameInput by mutableStateOf(nameInput)
    var consentChecked by mutableStateOf(consentChecked)
    var policyAnchor by mutableStateOf<Int?>(null)
    var shown by mutableStateOf(false)
}

/** The gate's environment: context, scope and the signed-in
 * callback the section children act through (batch 5.7 holder). */
internal class SignInEnv(
    val context: android.content.Context,
    val scope: kotlinx.coroutines.CoroutineScope,
    val onSignedIn: () -> Unit
)

internal fun finishSignIn(state: SignInGateState, env: SignInEnv, user: FirebaseUser?) {
    val resolved = ProfileNameStore.resolveName(state.nameInput, user?.displayName)
    if (user != null) {
        if (resolved != null) {
            ProfileNameStore.saveName(env.context, user.uid, resolved)
        }
        ProfileNameStore.markNamePromptDone(env.context, user.uid)
    }
    env.onSignedIn()
}

internal fun launchGoogleSignIn(state: SignInGateState, env: SignInEnv) {
    env.scope.launch {
        state.isLoading = true
        state.errorMessage = null
        val result = GoogleSignInHelper.signInWithGoogle(env.context)
        state.isLoading = false
        result.fold(
            onSuccess = { finishSignIn(state, env, FirebaseAuth.getInstance().currentUser) },
            onFailure = { state.errorMessage = it.localizedMessage }
        )
    }
}

// Entrance choreography: one trigger, staggered fades/rises.
private fun signInEntrance(delayMs: Int, riseFraction: Float) = fadeIn(
    animationSpec = tween(durationMillis = 550, delayMillis = delayMs)
) + slideInVertically(
    animationSpec = tween(durationMillis = 550, delayMillis = delayMs)
) { (it * riseFraction).toInt() }

@Composable
fun SignInGate(
    onSignedIn: () -> Unit,
    existingUser: FirebaseUser? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = sy.medpro.watani.ui.theme.wataniDarkTheme()
    val env = SignInEnv(context, scope, onSignedIn)
    // Privacy/terms screen (build 1.2.19): opened from the consent
    // links under the sign-in button, scrolled to the tapped part
    // (0 privacy / 1 terms / 2 medical disclaimer); a local swap
    // because the gate lives outside the main navigation, and back
    // returns here.
    // Consent checkbox (build 1.2.29): starts ticked when this
    // device already accepted the current policy version, unticked
    // otherwise; ticking records the acceptance immediately, keyed
    // by the document version (data/PrivacyConsent).
    val state = remember(existingUser?.uid) {
        SignInGateState(
            nameInput = existingUser?.let {
                ProfileNameStore.savedName(context, it.uid) ?: (it.displayName ?: "")
            } ?: "",
            consentChecked = PrivacyConsent.initialCheckboxChecked(PrivacyConsent.acceptedVersion(context))
        )
    }
    state.policyAnchor?.let { anchor ->
        PrivacyPolicyScreen(onBack = { state.policyAnchor = null }, anchorPart = anchor)
        return
    }

    LaunchedEffect(Unit) { state.shown = true }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to MaroonInk,
                    GRADIENT_STOP_MID to MaroonDark,
                    1.0f to MaroonPrimary
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SignInHero(state.shown, context)
            SignInDivider(state.shown)
            SignInSheet(state, env, existingUser, dark)
        }
    }
}

/** The hero: logo, wordmark, slogan (batch 5.7 extraction,
 * verbatim). */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S11/T22: sign-in logo decode, same pattern as S1.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
@Composable
private fun SignInHero(shown: Boolean, context: android.content.Context) {
    AnimatedVisibility(visible = shown, enter = signInEntrance(0, ENTRANCE_INITIAL_SCALE)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(48.dp))
            // The official app logo (the launcher icon itself —
            // the fixed white M + gold plus on maroon).
            // Rasterized from the installed application icon so
            // adaptive-icon resources render correctly;
            // painterResource on a mipmap can resolve to the
            // anydpi XML.
            val appIconBitmap = rememberSignInAppIcon(context)
            SignInLogoBox(appIconBitmap)
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                "Med Pro",
                fontFamily = ThmanyahFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 40.sp, lineHeight = 60.sp,
                color = TextOnDark
            )
        }
    }
}

/** The launcher-icon raster for the hero (batch 5.7 detekt
 * cure: extracted verbatim from [SignInHero]). */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S11/T22: sign-in logo decode, same pattern as S1.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
@Composable
private fun rememberSignInAppIcon(context: android.content.Context): androidx.compose.ui.graphics.ImageBitmap? =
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
private fun SignInLogoBox(appIconBitmap: androidx.compose.ui.graphics.ImageBitmap?) {
    Box(contentAlignment = Alignment.Center) {
        // Premium-gold halo behind the logo (brand
        // accent only — never a yellow UI surface).
        Box(
            modifier = Modifier
                .size(300.dp)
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
                    .size(112.dp)
                    .shadow(18.dp, RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp))
                    .border(
                        1.dp,
                        GoldAccent.copy(alpha = DIMMED_ALPHA),
                        RoundedCornerShape(28.dp)
                    )
            )
        } else {
            SignInLogoFallbackBox()
        }
    }
}

/** The hero logo's fallback tile when the launcher icon cannot
 * be rasterized (batch 5.7 detekt cure: extracted verbatim from
 * [SignInHero]). */
@Composable
private fun SignInLogoFallbackBox() {
    Box(
        modifier = Modifier
            .size(112.dp)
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

/** The hairline divider with a centre diamond (batch 5.7
 * extraction, verbatim). */
@Composable
private fun SignInDivider(shown: Boolean) {
    AnimatedVisibility(visible = shown, enter = signInEntrance(ENTRANCE_DELAY_1_MS, ENTRANCE_INITIAL_SCALE)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(18.dp))
            // Hairline divider with a centre diamond.
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .width(74.dp)
                        .height(1.5.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    GoldAccent,
                                    Color.Transparent
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .rotate(ROTATE_DIAMOND_DEGREES)
                        .background(GoldAccent)
                )
            }
            Spacer(modifier = Modifier.height(26.dp))
        }
    }
}

/** The form sheet (batch 5.7 extraction, verbatim). */
@Composable
private fun SignInSheet(
    state: SignInGateState,
    env: SignInEnv,
    existingUser: FirebaseUser?,
    dark: Boolean
) {
    AnimatedVisibility(visible = state.shown, enter = signInEntrance(ENTRANCE_DELAY_2_MS, ENTRANCE_INITIAL_SCALE_SMALL)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 452.dp),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 16.dp
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "أهلاً بك",
                        fontFamily = NotoKufiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp, lineHeight = 33.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Start
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "سجّل دخولك بحساب Google لفتح التطبيق ومتابعة دراستك",
                        fontFamily = TajawalFontFamily,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Start
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    SignInNameField(state, existingUser, dark)
                    SignInErrorBanner(state.errorMessage)
                    SignInActions(state, env, existingUser)
                }
            }
        }
    }
}





/**
 * سطر الموافقة بمربّع الصحّ تحت زرّ Google (بناء 1.2.29، تصحيح
 * الدكتور — نمط التطبيقات العالمية): مربّع صحّ + «أوافق على» +
 * «سياسة الخصوصية» رابطًا يفتح النص الكامل بشاشة السياسة الداخلية.
 * التأشير يُحفظ فورًا برقم نسخة السياسة (data/PrivacyConsent)،
 * وزرّ Google لا يعمل قبل التأشير (انظر isSignInEnabled).
 */
@Composable
internal fun ConsentCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onOpenPolicy: () -> Unit
) {
    // 1.2.68 theme audit: the link sits on the theme sheet — raw
    // maroon measured 1.25:1 on the dark sheet (invisible at
    // night); brandInk() keeps light byte-identical.
    val linkInk = brandInk()
    val annotated = remember {
        buildAnnotatedString {
            append("أوافق على ")
            pushStringAnnotation(tag = "policyLink", annotation = "open")
            withStyle(
                SpanStyle(
                    color = linkInk,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                )
            ) { append("سياسة الخصوصية") }
            pop()
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(checkedColor = MaroonPrimary)
        )
        ClickableText(
            text = annotated,
            style = TextStyle(
                fontFamily = TajawalFontFamily,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            ),
            onClick = { offset ->
                annotated.getStringAnnotations("policyLink", offset, offset)
                    .firstOrNull()?.let { onOpenPolicy() }
            }
        )
    }
}

/**
 * صيغة الموافقة أسفل زرّ تسجيل الدخول (بناء 1.2.19) — نصّها حرفيًا
 * من القسم الرابع من وثيقة السياسة المعتمدة (POLICY_TEXT.md):
 * «بالمتابعة وتسجيل الدخول، أنت توافق على سياسة الخصوصية وشروط
 * الاستخدام وإخلاء المسؤولية الطبية الخاصة بتطبيق Med Pro.»
 * عبارات الأقسام الثلاثة روابط تفتح شاشة السياسة عند قسمها،
 * والمتابعة بالدخول نفسه إقرار بها (بلا خطوة تأكيد إضافية).
 */
@Composable
internal fun PrivacyConsentLine(onOpenPolicy: (Int) -> Unit) {
    // 1.2.68 theme audit: same sheet/link fix as ConsentCheckboxRow.
    val linkInk = brandInk()
    val annotated = remember {
        buildAnnotatedString {
            append("بالمتابعة وتسجيل الدخول، أنت توافق على ")
            pushStringAnnotation(tag = "policyPart", annotation = "0")
            withStyle(
                SpanStyle(
                    color = linkInk,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                )
            ) { append("سياسة الخصوصية") }
            pop()
            append(" و")
            pushStringAnnotation(tag = "policyPart", annotation = "1")
            withStyle(
                SpanStyle(
                    color = linkInk,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                )
            ) { append("شروط الاستخدام") }
            pop()
            append(" و")
            pushStringAnnotation(tag = "policyPart", annotation = "2")
            withStyle(
                SpanStyle(
                    color = linkInk,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                )
            ) { append("إخلاء المسؤولية الطبية") }
            pop()
            append(" الخاصة بتطبيق Med Pro.")
        }
    }
    ClickableText(
        text = annotated,
        style = TextStyle(
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        ),
        onClick = { offset ->
            annotated.getStringAnnotations("policyPart", offset, offset)
                .firstOrNull()?.item?.toIntOrNull()?.let { onOpenPolicy(it) }
        },
        modifier = Modifier.fillMaxWidth()
    )
}
