package sy.medpro.watani.ui.whatsnew

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ReleaseNotes
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.brandInk

/**
 * شاشة «شو الجديد» (بناء 1.2.70، الحزمة A1): ملاحظات الإصدار
 * التي ضبطها المالك من لوحته لهذا البناء تحديدًا. تظهر مرة
 * واحدة فقط — قرار الظهور كله عند [sy.medpro.watani.data.ReleaseNotesStore.pendingToShow]
 * وهذه الشاشة تعرض ما قُرّر فقط؛ إغلاقها (الزر أو سهم الرجوع)
 * يوسم ملاحظات هذا البناء مرئية فلا تعود.
 */
@Composable
fun WhatsNewScreen(notes: ReleaseNotes, onDismiss: () -> Unit) {
    val heading = notes.title.ifBlank { "شو الجديد" }
    DrawerScreenScaffold(title = heading, onBack = onDismiss) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(sy.medpro.watani.data.tr("جديد هذا الإصدار"),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = brandInk()
            )
            for (note in notes.notes) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(sy.medpro.watani.data.tr("•"), fontSize = 15.sp, color = GoldAccent, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                    Text(
                        note,
                        fontSize = 15.sp,
                        lineHeight = 24.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(sy.medpro.watani.data.tr("حسنًا، فهمت"), fontSize = 15.sp)
            }
        }
    }
}
