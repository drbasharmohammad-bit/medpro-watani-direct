@file:Suppress("MagicNumber", "LongMethod", "LongParameterList") // layout literals of the dashboard toolbar

package sy.medpro.watani.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.ThmanyahFontFamily

/** شريط واحد صغير عائم قابل للتمرير أفقياً — لا يأكل الشاشة. */
@Composable
internal fun DashFloatingToolbar(
    state: DashEditState,
    modifier: Modifier = Modifier,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onResetView: () -> Unit,
    onFullscreen: () -> Unit = {},
    onSave: () -> Unit,
    onExport: () -> Unit
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(MaroonPrimary)
            .border(1.dp, GoldAccent, RoundedCornerShape(50))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        DashToolButton("يد", state.tool == DashTool.HAND) {
            state.tool = DashTool.HAND
        }
        DashToolButton(
            "قلم",
            state.tool == DashTool.PEN && state.penType == DashPenType.FOUNTAIN
        ) { state.tool = DashTool.PEN; state.penType = DashPenType.FOUNTAIN }
        DashToolButton(
            "جاف",
            state.tool == DashTool.PEN && state.penType == DashPenType.BALL
        ) { state.tool = DashTool.PEN; state.penType = DashPenType.BALL }
        DashToolButton(
            "فرشاة",
            state.tool == DashTool.PEN && state.penType == DashPenType.BRUSH
        ) { state.tool = DashTool.PEN; state.penType = DashPenType.BRUSH }
        DashToolButton(
            "رصاص",
            state.tool == DashTool.PEN && state.penType == DashPenType.PENCIL
        ) { state.tool = DashTool.PEN; state.penType = DashPenType.PENCIL }
        DashToolButton("تظليل", state.tool == DashTool.HIGHLIGHT) {
            state.tool = DashTool.HIGHLIGHT
        }
        DashToolButton("تسطير", state.tool == DashTool.UNDERLINE) {
            state.tool = DashTool.UNDERLINE
        }
        DashToolButton("ممحاة", state.tool == DashTool.ERASER) {
            state.tool = DashTool.ERASER
        }
        DashToolButton("إخفاء إجابة", state.tool == DashTool.HIDE) {
            state.tool = DashTool.HIDE
        }
        DashToolButton("تحديد", state.tool == DashTool.LASSO) {
            state.tool = DashTool.LASSO
        }
        DashToolButton("إدراج مساحة", state.tool == DashTool.SPACE) {
            state.tool = DashTool.SPACE
        }
        for (color in DashInkColors) {
            Box(
                Modifier.size(26.dp).clip(CircleShape).background(color)
                    .border(
                        if (state.color == color) 3.dp else 1.dp,
                        if (state.color == color) GoldAccent else Color.White,
                        CircleShape
                    )
                    .clickable { state.color = color; state.tool = DashTool.PEN }
                    .semantics { contentDescription = sy.medpro.watani.data.tr("لون الحبر") }
            )
        }
        DashToolButton("سماكة", false) {
            val idx = DashWidths.indexOf(state.widthFrac)
            state.widthFrac = DashWidths[(idx + 1) % DashWidths.size]
        }
        DashToolButton("تراجع", false, onUndo)
        DashToolButton("إعادة", false, onRedo)
        DashToolButton("⛶ ملء الشاشة", false, onFullscreen)
        DashToolButton("إعادة العرض", false, onResetView)
        DashToolButton(
            "ورق: " + when (state.paperStyle) {
                DashPaperStyle.DOTTED -> "منقط"
                DashPaperStyle.GRID -> "مربعات"
                DashPaperStyle.LINED -> "مسطر"
                DashPaperStyle.BLANK -> "فارغ"
            },
            false
        ) {
            val all = DashPaperStyle.values()
            state.paperStyle =
                all[(state.paperStyle.ordinal + 1) % all.size]
        }
        DashToolButton("💾 حفظ التعديلات", false, onSave)
        DashToolButton("تصدير PDF", false, onExport)
    }
}

@Composable
private fun DashToolButton(label: String, active: Boolean, onClick: () -> Unit) {
    Text(sy.medpro.watani.data.tr(label),
        Modifier.clip(RoundedCornerShape(50))
            .background(if (active) GoldAccent else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        fontFamily = ThmanyahFontFamily, fontSize = 13.sp,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        color = if (active) MaroonPrimary else Color.White, maxLines = 1
    )
}
