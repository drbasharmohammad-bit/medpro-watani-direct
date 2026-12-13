@file:Suppress("LongMethod")

package sy.medpro.watani.ui.mascot

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.systemReduceMotion
import sy.medpro.watani.ui.theme.wataniGirlTheme

/**
 * Settings screen for «ميدو» — reached from the drawer «الأدوات»
 * group («ميدو»). ON by default from the update (owner order); the
 * student who does not like her turns her off here, picks one of
 * four colours with a live preview, and can reduce her motion.
 * No attribution text on this student screen; the CC BY credit
 * lives only in [CatMascotCredits].
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun CatMascotSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { CatMascotPrefs.ensureLoaded(context) }
    val enabled by CatMascotPrefs.enabled.collectAsState()
    val color by CatMascotPrefs.color.collectAsState()
    val reduceOverride by CatMascotPrefs.reduceMotionOverride.collectAsState()
    val reduceMotion = reduceOverride || systemReduceMotion(context)
    val girl = wataniGirlTheme()

    DrawerScreenScaffold(title = "ميدو", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("تشغيل ميدو", fontWeight = FontWeight.Bold)
                    Text(
                        "ميدو مفعّلة افتراضياً: تظهر مع الأسئلة والحل وفي الصفحة الرئيسية " +
                            "وتشجعك بفقاعتها، بلا ما تحجب السؤال أو الخيارات. " +
                            "وهي ذكية: إذا هززت الهاتف وهي ظاهرة تهتز وتقول «هزيتني حيل»، " +
                            "وتميل وتتشبّث بالحافة مع ميلانه، وتنقلب مع قلبه، وتنعس بمصباحها " +
                            "إذا خفت الضو، وتلاحظ الشحن والمشي والدراسة الطويلة. " +
                            "المسها مطولاً تحتضنك وتخرخر. حساساتها تعمل " +
                            "فقط وهي ظاهرة، بلا أي إذن وبلا تسجيل أو إرسال أي شيء. " +
                            "إذا ما حبيتها، أوقفها من هون وتتوقف حساساتها معها",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { CatMascotPrefs.setEnabled(context, it) }
                )
            }

            if (enabled) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CatFigure(
                        color = color,
                        state = CatState.CELEBRATE,
                        intensity = 0.9f,
                        girlMode = girl,
                        reduceMotion = reduceMotion,
                        modifier = Modifier.width(150.dp)
                    )
                }

                Text("لون ميدو", fontWeight = FontWeight.Bold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CatColor.entries.forEach { option ->
                        CatColorOption(
                            option = option,
                            selected = color == option,
                            onClick = { CatMascotPrefs.setColor(context, option) },
                            modifier = Modifier.width(76.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("تقليل الحركة", fontWeight = FontWeight.Bold)
                        Text(
                            "ميدو ثابتة بلا قفز ولا ميلان ولا انزلاق مع حساسات الهاتف، " +
                                "وتعابير وجهها وكلامها يبقيان. وإعداد تقليل الحركة بالنظام يُحترم دائماً",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = reduceOverride,
                        onCheckedChange = { CatMascotPrefs.setReduceMotionOverride(context, it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CatColorOption(
    option: CatColor,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    Surface(
        modifier = modifier
            .clickable(onClick = onClick)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
                contentDescription = "لون ميدو ${option.label}"
            },
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CatFigure(
                color = option,
                state = CatState.ENCOURAGE,
                reduceMotion = true,
                modifier = Modifier.width(64.dp)
            )
            Text(
                option.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

/**
 * CC BY attribution — for the About / credits page ONLY (the
 * privacy-and-terms screen until a dedicated About page exists).
 * Never place this in student-facing mascot UI.
 */
@Composable
fun CatMascotCredits(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("الاعتمادات", fontWeight = FontWeight.Bold)
        Text(
            "شخصية «ميدو» مقتبسة من عمل «Blue Cat» للمؤلفة marianna.rudakova " +
                "(Rive Marketplace: rive.app/marketplace/28394-53976-blue-cat)، " +
                "مرخّص بموجب رخصة المشاع الإبداعي CC BY 4.0 " +
                "(creativecommons.org/licenses/by/4.0). " +
                "أُجريت تعديلات: تغيير لون الجسم (بني وألوان بديلة)، قصّ الشخصية من مشهدها الأصلي، وإضافة تعابير وجه متحركة مرسومة فوقها.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
