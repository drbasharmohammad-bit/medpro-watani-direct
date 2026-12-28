package sy.medpro.watani.ui.girls

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Notification-permission gating for the Girls self-care
 * reminders (1.2.75 fix).
 *
 * The bug: the water + bedtime alarms were planted, but the
 * notification was silently dropped when POST_NOTIFICATIONS was
 * not granted — and the permission is asked exactly once after
 * sign-in, so a single denial left the toggles promising a
 * reminder that could never arrive. The toggles now go through
 * the same permission state machine as the study reminders
 * ([sy.medpro.watani.ui.notify.NotificationSettingsState]);
 * this file holds the small shared pieces: the effective-state
 * rule, the blocked warning, and the system-settings shortcut.
 */

/**
 * The toggle shows the REAL state: on only when the reminder is
 * stored AND the system permission actually lets it arrive. A
 * stored reminder with a denied permission is blocked, never on.
 */
fun isSelfCareReminderBlocked(storedEnabled: Boolean, permissionGranted: Boolean): Boolean =
    storedEnabled && !permissionGranted

/** Opens the app's notification settings in the system app. */
fun openAppNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        // The settings screen may not resolve on some ROMs — say
        // so instead of leaving a seemingly dead button.
        Toast.makeText(
            context,
            "تعذّرت فتح إعدادات النظام — أعد المحاولة.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

/**
 * Warning shown instead of a false promise: the reminder is
 * wanted but the system blocks it, with a shortcut to the
 * settings that unblock it.
 */
@Composable
internal fun SelfCarePermissionBlockedNote(message: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Text(text = sy.medpro.watani.data.tr(message),
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.error
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedButton(
        onClick = { openAppNotificationSettings(context) },
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Text(sy.medpro.watani.data.tr("فتح إعدادات الإشعارات"), fontSize = 14.sp)
    }
}
