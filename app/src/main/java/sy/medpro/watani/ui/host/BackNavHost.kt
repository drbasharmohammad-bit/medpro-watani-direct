package sy.medpro.watani.ui.host

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.viewmodel.ScreenState

/** The MainActivity back chain + exit confirmation host. */
@Composable
internal fun BackNavHost(
    drawerOpen: Boolean,
    drawerScreen: String?,
    screenState: ScreenState,
    currentTab: AppTab,
    actions: BackNavActions
) {
    // Back navigation + exit confirmation (1.2.115):
    // every layer steps back ONE screen — close the
    // drawer, pop one drawer screen, pop one detail
    // screen, then one bank-section/tab step — and
    // only at the true root (Home, nothing behind it)
    // ask "هل تريد تأكيد الخروج من التطبيق؟". Back
    // never jumps to Home unless Home is genuinely
    // the previous screen.
    var showExitConfirm by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler {
        when {
            // درج مفتوح: الرجوع يغلقه أولًا، ولا
            // يسقط أبدًا إلى مطالبة الخروج.
            drawerOpen -> actions.onCloseDrawer()
            drawerScreen != null -> actions.onCloseDrawerScreen()
            screenState != ScreenState.Home -> actions.onGoBack()
            actions.onGoBackSection() -> Unit
            currentTab != AppTab.HOME -> Unit
            else -> showExitConfirm = true
        }
    }
    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text(sy.medpro.watani.data.tr("الخروج من التطبيق"), fontWeight = FontWeight.Bold) },
            text = { Text(sy.medpro.watani.data.tr("هل تريد تأكيد الخروج من التطبيق؟")) },
            confirmButton = {
                TextButton(onClick = {
                    showExitConfirm = false
                    actions.onFinish()
                }) {
                    Text(sy.medpro.watani.data.tr("خروج"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text(sy.medpro.watani.data.tr("إلغاء"))
                }
            }
        )
    }
}
