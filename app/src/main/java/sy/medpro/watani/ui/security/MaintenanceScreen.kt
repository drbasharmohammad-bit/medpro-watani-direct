package sy.medpro.watani.ui.security

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.brandInk

// Layout constants (mirror UpdateRequiredScreen's geometry).
private const val SCREEN_PADDING_DP = 32
private const val ICON_SIZE_DP = 72
private const val ICON_TITLE_GAP_DP = 24
private const val TITLE_BODY_GAP_DP = 12
private const val BODY_BUTTON_GAP_DP = 28
private const val BUTTON_HEIGHT_DP = 54
private const val BUTTON_FOOTNOTE_GAP_DP = 16
private const val TITLE_FONT_SP = 24
private const val TITLE_LINE_HEIGHT_SP = 36
private const val BODY_FONT_SP = 15
private const val FOOTNOTE_FONT_SP = 12.5f
private const val BUTTON_CORNER_PERCENT = 50
private const val BODY_TEXT_ALPHA = 0.75f

/**
 * Build 1.2.79 — the maintenance block screen. Shown instead of
 * the whole app UI while the gateway's `maintenance` flag is true
 * (see data/MaintenanceStore for the offline semantics: never
 * learned → never blocked). Arabic, explicit, and with no path
 * around it — while maintenance is on, nobody reaches content.
 * The «إعادة المحاولة» button re-runs the config fetch: flipping
 * the switch back to '0' in the admin panel restores entry at
 * the next connected open, and this button is the way back
 * without restarting the app.
 */
@Composable
fun MaintenanceScreen(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(SCREEN_PADDING_DP.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Default.Build,
            contentDescription = null,
            tint = brandInk(),
            modifier = Modifier.size(ICON_SIZE_DP.dp)
        )
        Spacer(modifier = Modifier.height(ICON_TITLE_GAP_DP.dp))
        Text(sy.medpro.watani.data.tr("التطبيق تحت الصيانة"),
            fontWeight = FontWeight.Bold,
            fontSize = TITLE_FONT_SP.sp, lineHeight = TITLE_LINE_HEIGHT_SP.sp,
            color = brandInk(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(TITLE_BODY_GAP_DP.dp))
        Text(sy.medpro.watani.data.tr("نعمل حاليًا على تحسين التطبيق، وسيعود للعمل قريبًا. " +
                "لا تفقد أيًّا من بياناتك أو تقدّمك — كل شيء محفوظ كما هو."),
            fontSize = BODY_FONT_SP.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = BODY_TEXT_ALPHA),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(BODY_BUTTON_GAP_DP.dp))
        Button(
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth().height(BUTTON_HEIGHT_DP.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            shape = RoundedCornerShape(percent = BUTTON_CORNER_PERCENT)
        ) {
            Text(sy.medpro.watani.data.tr("إعادة المحاولة"),
                fontFamily = NotoKufiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = BODY_FONT_SP.sp,
                color = Color.White
            )
        }
        Spacer(modifier = Modifier.height(BUTTON_FOOTNOTE_GAP_DP.dp))
        Text(sy.medpro.watani.data.tr("إذا استمرت الصيانة طويلًا، تابع قناة Med Pro الرسمية على تيليجرام لآخر المستجدات."),
            fontSize = FOOTNOTE_FONT_SP.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
