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
    // Back navigation + exit confirmation: the app
    // used to have NO back handling at all, so the
    // system back button finished the activity from
    // anywhere — mid-quiz, mid-drawer-screen — and
    // the app "exited randomly". Chain: close the
    // drawer, close the drawer screen, leave the
    // detail screen, go to Home, and only at Home
    // ask "هل تريد تأكيد الخروج من التطبيق؟".
    var showExitConfirm by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler {
        when {
            // درج مفتوح: الرجوع يغلقه أولًا، ولا
            // يسقط أبدًا إلى مطالبة الخروج.
            drawerOpen -> actions.onCloseDrawer()
            drawerScreen != null -> actions.onCloseDrawerScreen()
            screenState != ScreenState.Home -> actions.onGoBack()
            currentTab != AppTab.HOME -> actions.onGoHomeTab()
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
