package sy.medpro.watani.ui.davidson

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.RoseSurface
import sy.medpro.watani.ui.theme.RoseSurfaceVariant
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.successInk
import sy.medpro.watani.ui.theme.wataniDarkTheme
import sy.medpro.watani.ui.theme.TextOnDark

private const val CHIP_BG_ALPHA = 0.12f

/** A journey row's state: done (green check), current (the
 * gold-bordered row the journey points at), or to-do. */
enum class DavRowState { TODO, CURRENT, DONE }

data class DavJourneyRowData(
    val icon: ImageVector,
    val title: String,
    val sub: String,
    val chip: String?,
    val rowState: DavRowState
)

/** One row of the patient's journey (and of a chapter's
 * units list): icon disc, title, honest progress chip. */
@Composable
fun DavJourneyRow(data: DavJourneyRowData, onClick: () -> Unit) {
    val rowState = data.rowState
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = RoseSurface),
        border = if (rowState == DavRowState.CURRENT) BorderStroke(1.5.dp, GoldAccent) else null,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val circleBg = when (rowState) {
                DavRowState.DONE -> SuccessGreen.copy(alpha = CHIP_BG_ALPHA)
                DavRowState.CURRENT -> MaroonPrimary
                DavRowState.TODO -> RoseSurfaceVariant
            }
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(circleBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (rowState == DavRowState.DONE) Icons.Filled.Check else data.icon,
                    contentDescription = null,
                    tint = when (rowState) {
                        DavRowState.DONE -> SuccessGreen
                        DavRowState.CURRENT -> TextOnDark
                        DavRowState.TODO -> MaroonPrimary
                    },
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(data.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = davInk())
                if (data.sub.isNotBlank()) {
                    Text(data.sub, fontSize = 12.5.sp, color = davMuted(), maxLines = 1)
                }
            }
            val chip = data.chip
            if (chip != null) {
                DavPill(
                    chip,
                    if (rowState == DavRowState.DONE) {
                        successInk().copy(alpha = CHIP_BG_ALPHA)
                    } else if (wataniDarkTheme()) {
                        sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant
                    } else {
                        RoseSurfaceVariant
                    },
                    if (rowState == DavRowState.DONE) successInk() else davMuted()
                )
            }
        }
    }
}
