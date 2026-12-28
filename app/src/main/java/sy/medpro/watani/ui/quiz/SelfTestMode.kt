@file:Suppress("MatchingDeclarationName") // prefs + mini switch share the file

package sy.medpro.watani.ui.quiz

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk

/**
 * «اختبر نفسك» (1.2.93, owner's order): on every question
 * screen the solution must not appear the moment the student taps an
 * option — he tests himself first. While the mode is ON, the
 * correct/wrong colours, the check/error marks, the explanation
 * block, the live accuracy and the end-of-dawra result all stay
 * hidden; the student's choice is still recorded exactly as
 * before. Turning the switch OFF at the top of the questions
 * screen reveals everything immediately. The student's choice
 * is saved on the device and restored next sitting; the first
 * time, the mode starts OFF — the normal immediate solution —
 * and the student turns it ON when he wants to test himself.
 */
internal object SelfTestModePrefs {
    private const val PREFS_NAME = "self_test_mode"
    private const val KEY_ENABLED = "self_test_enabled"

    fun isEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }
}

/**
 * 1.2.100: the compact switch inside the slim stats strip —
 * label + small switch, no card, no explanation line (the strip
 * itself says «الدقة: مخفية» while it is on). Same saved choice,
 * same semantics description as the old big row.
 */
private const val SELF_TEST_SWITCH_SCALE = 0.78f

@Composable
internal fun SelfTestMiniSwitch(session: QuizSessionState) {
    val context = session.core.context
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(sy.medpro.watani.data.tr("اختبر نفسك"),
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            color = brandInk(),
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(2.dp))
        Switch(
            checked = session.selfTestMode,
            onCheckedChange = { enabled ->
                session.selfTestMode = enabled
                SelfTestModePrefs.setEnabled(context, enabled)
            },
            modifier = Modifier
                .scale(SELF_TEST_SWITCH_SCALE)
                .semantics {
                    contentDescription = sy.medpro.watani.data.tr("مفتاح اختبر نفسك")
                }
        )
    }
}
