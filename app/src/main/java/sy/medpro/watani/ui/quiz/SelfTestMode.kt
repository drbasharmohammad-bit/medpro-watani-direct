@file:Suppress("MatchingDeclarationName") // prefs + toggle row share the file

package sy.medpro.watani.ui.quiz

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/** The visible switch at the top of every questions screen
 * (inside the stats header card, first thing on screen). */
@Composable
internal fun SelfTestToggleRow(session: QuizSessionState) {
    val context = session.core.context
    Surface(
        color = brandInk().copy(alpha = 0.08f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.VisibilityOff,
                contentDescription = null,
                tint = brandInk(),
                modifier = Modifier.padding(end = 2.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "اختبر نفسك",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = brandInk()
                )
                Text(
                    if (session.selfTestMode) {
                        "الحل والشرح لا يظهران مباشرة — أطفئه من هنا ليظهرا"
                    } else {
                        "الحل والشرح يظهران مباشرة بعد إجابتك"
                    },
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = session.selfTestMode,
                onCheckedChange = { enabled ->
                    session.selfTestMode = enabled
                    SelfTestModePrefs.setEnabled(context, enabled)
                },
                modifier = Modifier.semantics {
                    contentDescription = "مفتاح اختبر نفسك"
                }
            )
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
}
