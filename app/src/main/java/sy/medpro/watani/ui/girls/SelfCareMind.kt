@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.girls

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.brandInk

/**
 * Gratitude + nutrition + vitamins (self-care corner, 1.2.75).
 *
 * «شي حلو اليوم»: one good thing a day, saved on the phone. Then
 * short study-food tips and general vitamin notes — general wellness
 * only, no doses, and anything about supplements points to asking a
 * doctor.
 */
@Composable
internal fun SelfCareMindSection() {
    GratitudeSection()
    Spacer(modifier = Modifier.height(12.dp))
    SelfCareSection(title = sy.medpro.watani.data.tr("أكل صحي للدراسة والتركيز")) {
        Column {
            Text(sy.medpro.watani.data.tr("• فطور متوازن: بيض + خبز أسمر + فواكه — وقود بطيء لعقلك."), fontSize = 13.sp, lineHeight = 20.sp)
            Text(sy.medpro.watani.data.tr("• المكسرات والسمك والبقوليات أصدقاء الذاكرة."), fontSize = 13.sp, lineHeight = 20.sp)
            Text(sy.medpro.watani.data.tr("• قللي السكريات السريعة ومشروبات الطاقة؛ هبوط السكر يقتل التركيز."), fontSize = 13.sp, lineHeight = 20.sp)
            Text(sy.medpro.watani.data.tr("• لا تدرسي جائعة ولا متخمة — الشبع المعتدل هو التوازن."), fontSize = 13.sp, lineHeight = 20.sp)
            Text(sy.medpro.watani.data.tr("• تفاحة أو موزة قبل الامتحان أفضل من أي مشروب طاقة."), fontSize = 13.sp, lineHeight = 20.sp)
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    SelfCareSection(title = sy.medpro.watani.data.tr("فيتامينات ومعادن")) {
        Column {
            Text(sy.medpro.watani.data.tr("• فيتامين د مهم لعظامك ومزاجك — 15 دقيقة شمس صباحية تساعد."), fontSize = 13.sp, lineHeight = 20.sp)
            Text(sy.medpro.watani.data.tr("• الحديد من الطعام (عدس، سبانخ، لحوم) يمتصه جسمك جيداً."), fontSize = 13.sp, lineHeight = 20.sp)
            Text(sy.medpro.watani.data.tr("• لا تأخذي أي مكمل أو فيتامين دون سؤال طبيب أو صيدلي — الجرعة والحاجة تختلفان من شخص لآخر."), fontSize = 13.sp, lineHeight = 20.sp)
            Text(sy.medpro.watani.data.tr("• إذا شعرتِ بتعب مستمر رغم النوم الكافي، راجعي طبيبك ولا تهملي نفسك."), fontSize = 13.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun GratitudeSection() {
    val context = LocalContext.current
    val changes by SelfCareJournalStore.changes.collectAsStateWithLifecycle()
    val today = rememberTodayDate()
    val todayGratitude = remember(changes, today) { SelfCareJournalStore.gratitudeFor(context, today) }
    val entries = remember(changes) { SelfCareJournalStore.gratitudeEntries(context) }
    var draft by remember(changes, today) { mutableStateOf(todayGratitude) }

    SelfCareSection(title = sy.medpro.watani.data.tr("شي حلو اليوم")) {
        Text(text = sy.medpro.watani.data.tr("اكتبي شيئاً واحداً جميلاً حدث اليوم — صغيراً كان أو كبيراً. قراءته لاحقاً تذكّرك أن الأيام الصعبة تحمل شيئاً حلواً أيضاً."),
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it.take(SelfCareJournalStore.GRATITUDE_MAX_CHARS) },
            label = { Text(sy.medpro.watani.data.tr("اليوم كان حلواً لأن…")) },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 3
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = { SelfCareJournalStore.setGratitude(context, today, draft) },
            enabled = draft.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().height(46.dp)
        ) {
            Text(sy.medpro.watani.data.tr("احفظيها"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        if (entries.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = sy.medpro.watani.data.tr("أيام حلوة سابقة"),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk()
            )
            entries.forEach { (date, text) ->
                Text(text = sy.medpro.watani.data.tr("• ${date.dayOfMonth}/${date.monthValue}: $text"),
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
        }
    }
}
