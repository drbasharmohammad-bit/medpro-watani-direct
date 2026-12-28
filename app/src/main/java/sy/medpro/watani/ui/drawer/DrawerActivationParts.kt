@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.drawer

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: ActivationScreen's status card,
// code form, revoke button and the activate/revoke workers,
// split out of AllDrawerScreens.kt (same package); verbatim
// moves; behaviour unchanged.

@Composable
internal fun ActivationStatusCard(isActivated: Boolean, statusMessage: String) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isActivated) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr(if (isActivated) "حالة الباقة: مفعلة ✓" else "حالة الباقة: غير مفعلة"), fontWeight = FontWeight.Bold, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr(statusMessage), fontSize = 13.sp)
        }
    }
}

@Composable
internal fun ActivationCodeForm(
    code: String,
    isLoading: Boolean,
    onCodeChange: (String) -> Unit,
    onActivate: () -> Unit
) {
    OutlinedTextField(
        value = code,
        onValueChange = onCodeChange,
        label = { Text(sy.medpro.watani.data.tr("أدخل كود التفعيل الرسمي")) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = MaterialTheme.shapes.medium
    )
    Spacer(modifier = Modifier.height(16.dp))
    Button(
        onClick = onActivate,
        enabled = !isLoading,
        modifier = Modifier.fillMaxWidth().height(50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary)
        } else {
            Text(sy.medpro.watani.data.tr("التحقق والتفعيل"), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun ActivationRevokeButton(isLoading: Boolean, onRevoke: () -> Unit) {
    Button(
        onClick = onRevoke,
        enabled = !isLoading,
        modifier = Modifier.fillMaxWidth().height(50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary)
        } else {
            // M12: honest label — this device only, not a
            // server-side cancellation (no such endpoint).
            Text(sy.medpro.watani.data.tr("إزالة التفعيل من هذا الجهاز فقط"), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// The activation attempt: the body of ActivationScreen's activate
// button, verbatim.
internal fun activateWithCode(
    scope: CoroutineScope,
    context: Context,
    rawCode: String,
    callbacks: ActivationUiCallbacks
) {
    val trimmed = rawCode.trim()
    if (trimmed.isBlank()) {
        callbacks.setStatus("يرجى إدخال كود تفعيل صالح أولاً.")
        return
    }
    callbacks.setLoading(true)
    callbacks.setStatus("جاري التحقق من الكود عبر الخادم...")
    scope.launch {
        val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (user == null) {
            callbacks.setStatus("يرجى تسجيل الدخول أولاً لتفعيل الحساب.")
            callbacks.setLoading(false)
            return@launch
        }
        // Exact server error text is returned verbatim on failure.
        val (success, msg) = WorkerActivationApi.activate(context, user, trimmed)
        callbacks.setActivated(success)
        callbacks.setStatus(msg)
        callbacks.setLoading(false)
    }
}

// The revoke attempt: the body of ActivationScreen's revoke
// button, verbatim.
internal fun revokeActivation(
    scope: CoroutineScope,
    context: Context,
    callbacks: ActivationUiCallbacks,
    onActivationChanged: () -> Unit
) {
    callbacks.setLoading(true)
    scope.launch {
        // M12 (honest label, see button text): no user-facing revoke
        // endpoint exists in the Worker contract — only the admin
        // reset-device endpoint — so this removes the activation from
        // THIS DEVICE only: local state cleared + restricted downloads
        // wiped (M4). The server-side binding stays, and the same code
        // can re-activate this device later.
        WorkerActivationApi.clearActivationAndWipe(context)
        callbacks.setActivated(false)
        callbacks.setStatus(
            "تمت إزالة التفعيل من هذا الجهاز وحُذف المحتوى المقيّد المنزّل. ملاحظة: خانة الجهاز " +
                "على الخادم تبقى محجوزة حتى يعيد الإداري ضبطها من اللوحة."
        )
        callbacks.setLoading(false)
        // Refresh download badges elsewhere (the wipe removed prefs
        // entries behind the flow).
        onActivationChanged()
    }
}
