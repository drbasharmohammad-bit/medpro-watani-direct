package sy.medpro.watani.ui.newtools

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Suppress("CyclomaticComplexMethod") // 1.2.114 proximity/attempts wording branches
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

