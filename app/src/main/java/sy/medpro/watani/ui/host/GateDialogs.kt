package sy.medpro.watani.ui.host

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.activation.ActivationPromptDialog

/** Device-gate block dialog (M8): from requestTab or from the
 * ViewModel quiz-entry check. Dismissing clears both sources so
 * it cannot stick (the clear itself is the action). */
@Composable
internal fun GateDialogHost(gateMessage: String?, actions: GateDialogActions) {
    if (gateMessage != null) {
        AlertDialog(
            onDismissRequest = {
                actions.onDismissGate()
            },
            title = { Text(sy.medpro.watani.data.tr("المحتوى المحمي غير متاح"), fontWeight = FontWeight.Bold) },
            text = { Text(sy.medpro.watani.data.tr(gateMessage), fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = {
                    actions.onDismissGate()
                }) {
                    Text(sy.medpro.watani.data.tr("حسنًا"))
                }
            }
        )
    }
}

/** Activation prompt overlay (Team 1 gating point): shown
 * instead of switching to a restricted tab. */
@Composable
internal fun ActivationPromptHost(show: Boolean, actions: GateDialogActions) {
    if (show) {
        ActivationPromptDialog(
            onDismiss = actions.onDismissPrompt,
            onActivated = actions.onActivated
        )
    }
}
