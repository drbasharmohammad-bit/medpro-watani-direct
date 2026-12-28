@file:Suppress("MagicNumber") // dp/sp literals of the chip layout

package sy.medpro.watani.ui
import sy.medpro.watani.data.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonPrimary

/**
 * شريحة اختيار بعرضها وارتفاعها الطبيعيين (1.2.89، صورة المالك):
 * FilterChip القياسية ارتفاعها ثابت 32dp وحشوها الداخلي ثابت،
 * فعلى خط كبير/جهاز المالك انقصّت حروف «متقدّم» عمودياً فوق
 * بعضها رغم FlowRow. هذه الشريحة تقيس النص نفسه: لا ارتفاع
 * ثابت، لا انضغاط، سطر واحد بلا التفاف — تكبر مع الخط وتلتف
 * بالصف بدل أن تنقصّ أبداً.
 */
@Composable
fun WrapChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) MaroonPrimary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .border(
                width = 1.dp,
                color = if (selected) MaroonPrimary
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = tr(label),
            maxLines = 1,
            softWrap = false,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface
        )
    }
}
