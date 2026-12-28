package sy.medpro.watani.ui.girls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.theme.brandInk

/**
 * The two Girl-mode home cards (1.2.75), rendered ONLY when Girl
 * mode is on — the caller gates on [wataniGirlTheme()]. Same shape
 * as the «زوادة الطالب» home card: a [LibCard] with a tinted icon
 * circle, a title and a one-line description.
 */

/** «بطاقات تحفيزية»: opens the surprise share cards. */
@Composable
fun GirlsCardsHomeCard(onClick: () -> Unit) {
    GirlsHomeCard(
        icon = Icons.Default.Favorite,
        title = sy.medpro.watani.data.tr("بطاقات تحفيزية"),
        subtitle = sy.medpro.watani.data.tr("بطاقة مفاجئة كل مرة — عبارة جديدة لم تريها من قبل، شاركيها مع صديقاتك."),
        onClick = onClick
    )
}

/** «ركن العناية»: opens the self-care corner. */
@Composable
fun SelfCareHomeCard(onClick: () -> Unit) {
    GirlsHomeCard(
        icon = Icons.Default.Spa,
        title = sy.medpro.watani.data.tr("ركن العناية"),
        subtitle = sy.medpro.watani.data.tr("مزاجك، ماؤك، تنفسك، نومك — عناية صغيرة كل يوم لطالبة الطب."),
        onClick = onClick
    )
}

@Composable
private fun GirlsHomeCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    LibCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = libGoldTint(),
                modifier = Modifier.size(50.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = brandInk(),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr(title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = brandInk()
                )
                Text(sy.medpro.watani.data.tr(subtitle),
                    fontSize = 12.sp,
                    color = libMuted()
                )
            }
        }
    }
}
