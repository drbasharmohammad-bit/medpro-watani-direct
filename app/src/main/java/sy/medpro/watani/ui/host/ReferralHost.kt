package sy.medpro.watani.ui.host

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.DEFERRED_POST_ENTRY_MS

/** The one-time referral-claim fetch (1.2.54): deferred past
 * the first-interaction window; prompts only when the gateway
 * says this account can still claim a code. */
@Composable
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// referral fetch catch is the MainActivity class family cover, lost when
// this body left the class; a failure simply never shows the one-time
// claim prompt — best-effort, the permanent field lives on the invite
// screen.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
internal fun ReferralFetchEffect(
    context: Context,
    uid: String?,
    onPrompt: (String) -> Unit
) {
    LaunchedEffect(uid) {
        // 1.2.70 S4 (deferred): the referral fetch is
        // a one-time, non-critical trip — it waits
        // out the first-interaction window instead of
        // queueing behind the sign-in chain.
        if (uid != null) kotlinx.coroutines.delay(DEFERRED_POST_ENTRY_MS)
        if (uid != null &&
            !sy.medpro.watani.data.ReferralPromptStore.isDone(context, uid)
        ) {
            try {
                val reply = sy.medpro.watani.data.WorkerReferralGateway().fetchMine()
                if (reply.me?.canClaim == true && reply.me.referredByCode == null) {
                    onPrompt(uid)
                }
            } catch (_: Exception) { }
        }
    }
}

/** The referral claim dialog (1.2.54) — see ReferralPromptHost. */
@Composable
internal fun ReferralClaimDialog(state: ReferralDialogState, actions: ReferralDialogActions) {
AlertDialog(
    onDismissRequest = actions.onDismiss,
    title = { Text(sy.medpro.watani.data.tr("عندك رمز إحالة؟"), fontWeight = FontWeight.Bold) },
    text = {
        Column {
            Text(sy.medpro.watani.data.tr("إذا دعاك صديق إلى Med Pro، أدخل رمز الإحالة الخاص به — يُحتسب له عندما تُفعّل حسابك."))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = state.text,
                onValueChange = actions.onTextChange,
                singleLine = true,
                label = { Text(sy.medpro.watani.data.tr("رمز الإحالة")) },
                modifier = Modifier.fillMaxWidth()
            )
            state.error?.let { err ->
                Spacer(Modifier.height(6.dp))
                Text(err, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
        }
    },
    confirmButton = {
        TextButton(
            enabled = state.text.isNotBlank() && !state.busy,
            onClick = actions.onConfirm
) { Text(sy.medpro.watani.data.tr(if (state.busy) "جارٍ التسجيل…" else "تسجيل الرمز")) }
    },
    dismissButton = {
        TextButton(onClick = actions.onLater) { Text(sy.medpro.watani.data.tr("لاحقًا")) }
    }
)
}

// رمز الإحالة (1.2.54): مطالبة لمرة واحدة لكل
// حساب عند أول دخول على بناء فيه الميزة، وفقط
// إن قالت البوابة إن الحساب ما زال يستطيع إدخال
// رمز (جديد وبلا إسناد). أي إغلاق — تسجيل أو
// تخطٍّ — ينهي المطالبة نهائيًا؛ الحقل الدائم
// يعيش بشاشة «ادعُ أصدقاءك» طوال نافذة الإدخال.
@Composable
internal fun ReferralPromptHost(context: Context, uid: String?) {
    var referralPromptUid by remember { mutableStateOf<String?>(null) }
    var referralClaimText by remember { mutableStateOf("") }
    var referralClaimBusy by remember { mutableStateOf(false) }
    var referralClaimError by remember { mutableStateOf<String?>(null) }
    val referralPromptScope = rememberCoroutineScope()
    ReferralFetchEffect(context, uid) { referralPromptUid = it }
    referralPromptUid?.let { promptUid ->
        ReferralClaimDialog(
            state = ReferralDialogState(
                uid = promptUid,
                text = referralClaimText,
                busy = referralClaimBusy,
                error = referralClaimError
            ),
            actions = ReferralDialogActions(
                onTextChange = { referralClaimText = it },
                onDismiss = {
                    sy.medpro.watani.data.ReferralPromptStore.markDone(context, promptUid)
                    referralPromptUid = null
                },
                onConfirm = {
                    referralClaimBusy = true
                    referralClaimError = null
                    referralPromptScope.launch {
                        val reply = sy.medpro.watani.data.WorkerReferralGateway()
                            .claim(referralClaimText)
                        referralClaimBusy = false
                        if (reply.isSuccess) {
                            sy.medpro.watani.data.ReferralPromptStore
                                .markDone(context, promptUid)
                            referralPromptUid = null
                        } else {
                            referralClaimError = sy.medpro.watani.data
                                .referralClaimErrorMessage(reply.error)
                        }
                    }
                },
                onLater = {
                    sy.medpro.watani.data.ReferralPromptStore.markDone(context, promptUid)
                    referralPromptUid = null
                }
            )
        )
    }
}
