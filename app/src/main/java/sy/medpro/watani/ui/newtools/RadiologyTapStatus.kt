package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolTargetDto
import sy.medpro.watani.data.ToolsContent
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.data.withIo
import sy.medpro.watani.ui.theme.MaroonInk

@Composable
internal fun TapStatusText(theme: NewToolTheme, game: RadiologyGameState) {
    when {
        game.tap == null -> Text(text = sy.medpro.watani.data.tr("لم تنقر بعد"),
            color = theme.mutedOnDark,
            fontSize = 13.sp
        )
        game.pinned && game.tapHit == true -> Text(text = sy.medpro.watani.data.tr("أصبتَ الآفة! +${game.tapPoints}"),
            color = theme.good,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        game.pinned && game.tapHit == false && game.tapAttempts < 2 -> Text(text = sy.medpro.watani.data.tr(
                when (game.tapProximity) {
                    sy.medpro.watani.data.RadiologyProximity.VERY_CLOSE ->
                        "قريب جداً — جرّب مرة أخرى (محاولة واحدة متبقية)"
                    sy.medpro.watani.data.RadiologyProximity.CLOSE ->
                        "قريب — جرّب مرة أخرى (محاولة واحدة متبقية)"
                    else -> "ليست هنا — جرّب مرة أخرى (محاولة واحدة متبقية)"
                }
            ),
            color = theme.danger,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        game.pinned && game.tapHit == false -> Text(text = sy.medpro.watani.data.tr(
                when (game.tapProximity) {
                    sy.medpro.watani.data.RadiologyProximity.VERY_CLOSE ->
                        "قريب جداً — انتهت المحاولتان، أكمل بالتشخيص"
                    sy.medpro.watani.data.RadiologyProximity.CLOSE ->
                        "قريب — انتهت المحاولتان، أكمل بالتشخيص"
                    else -> "انتهت المحاولتان — أكمل بالتشخيص"
                }
            ),
            color = theme.mutedOnDark,
            fontSize = 13.sp
        )
        else -> Text(text = sy.medpro.watani.data.tr("نقرتك مسجلة — تُقارن بالصورة المشروحة في الكشف"),
            color = theme.gold,
            fontSize = 13.sp
        )
    }
}

