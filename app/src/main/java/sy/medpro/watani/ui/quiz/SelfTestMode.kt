@file:Suppress("MatchingDeclarationName") // prefs + toggle row share the file

package sy.medpro.watani.ui.quiz

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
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

/** المفتاح الظاهر أعلى كل شاشة أسئلة — بصيغة مدمجة منذ
 * 1.2.99 داخل سطر الإحصاءات الواحد، حتى يأخذ السؤال
 * الشاشة. المعنى ثابت: مفعّل = الحل مخفي، مطفأ = يظهر
 * مباشرة؛ ووصفه الصوتي يقول ذلك كاملاً. */
@Composable
internal fun SelfTestToggleRow(session: QuizSessionState) {
    val context = session.core.context
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics {
            contentDescription = if (session.selfTestMode) {
                "اختبر نفسك مفعّل: الحل والشرح مخفيان"
            } else {
                "اختبر نفسك مطفأ: الحل والشرح يظهران مباشرة"
            }
        }
    ) {
        Icon(
            Icons.Default.VisibilityOff,
            contentDescription = null,
            tint = brandInk(),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            "اختبر نفسك",
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            color = brandInk()
        )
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
