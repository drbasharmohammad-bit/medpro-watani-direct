package sy.medpro.watani.ui.widget

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.WidgetBgMode
import sy.medpro.watani.data.WidgetCountdownStyle
import sy.medpro.watani.data.WidgetSettings
import sy.medpro.watani.ui.theme.WidgetGoldAccent
import sy.medpro.watani.ui.theme.brandInk

/**
 * The settings cards of [WidgetSettingsScreen]: background,
 * visible units and countdown style. The Rafiq buttons are the
 * fixed pair of the approved design, so there is no quick-action
 * picker any more (the stored choice is kept, not deleted).
 * Every change flows back through the screen's single apply()
 * so save + widget refresh stay atomic.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetBackgroundCard(
    settings: WidgetSettings,
    currentIndex: Int?,
    dimDraft: Float,
    onDimDraftChange: (Float) -> Unit,
    onApply: (WidgetSettings) -> Unit
) {
    SettingsCard(title = sy.medpro.watani.data.tr("خلفية الويدجت")) {
        RadioRow(
            label = sy.medpro.watani.data.tr("تدوير المعالم تلقائيًا (صورة جديدة كل يوم)"),
            selected = settings.bgMode == WidgetBgMode.ROTATE,
            onClick = { onApply(settings.copy(bgMode = WidgetBgMode.ROTATE)) }
        )
        RadioRow(
            label = sy.medpro.watani.data.tr("معلم ثابت أختاره"),
            selected = settings.bgMode == WidgetBgMode.FIXED,
            onClick = { onApply(settings.copy(bgMode = WidgetBgMode.FIXED)) }
        )
        RadioRow(
            label = sy.medpro.watani.data.tr("رفيق ميد برو (ورقي أو ليلي حسب وضع هاتفك)"),
            selected = settings.bgMode == WidgetBgMode.PLAIN,
            onClick = { onApply(settings.copy(bgMode = WidgetBgMode.PLAIN)) }
        )

        LandmarkPickerGrid(settings, onApply)


        Spacer(modifier = Modifier.height(8.dp))
        Text(sy.medpro.watani.data.tr(if (currentIndex != null) {
                "المعلم المعروض حاليًا: ${LandmarkLibrary.all[currentIndex].name}"
            } else {
                "الخلفية الحالية: رفيق ميد برو (ورقي/ليلي حسب وضع الهاتف)"
            }),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(sy.medpro.watani.data.tr("تعتيم الخلفية"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(sy.medpro.watani.data.tr("${dimDraft.toInt()}%"),
                fontSize = 13.sp,
                color = brandInk(),
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = dimDraft,
            onValueChange = onDimDraftChange,
            onValueChangeFinished = {
                onApply(settings.copy(dimPercent = dimDraft.toInt()))
            },
            valueRange = 0f..100f,
            modifier = Modifier.fillMaxWidth()
        )
        Text(sy.medpro.watani.data.tr("تعتيم أعلى = نص أوضح فوق الصورة، وتعتيم أخف = صورة أبرز."),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun LandmarkPickerGrid(
    settings: WidgetSettings,
    onApply: (WidgetSettings) -> Unit
) {
    if (settings.bgMode == WidgetBgMode.FIXED) {
        Spacer(modifier = Modifier.height(10.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(LANDMARK_GRID_COLUMNS),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
        ) {
            itemsIndexed(LandmarkLibrary.all) { index, landmark ->
                val chosen = settings.fixedLandmarkIndex == index
                LandmarkGridItem(landmark, chosen) {
                    onApply(settings.copy(fixedLandmarkIndex = index))
                }
            }
        }
    }
}

@Composable
private fun LandmarkGridItem(
    landmark: Landmark,
    chosen: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Box {
            Image(
                painter = painterResource(landmark.drawableRes),
                contentDescription = landmark.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .then(
                        if (chosen) {
                            Modifier.border(
                                2.dp, WidgetGoldAccent,
                                RoundedCornerShape(10.dp)
                            )
                        } else {
                            Modifier
                        }
                    )
            )
            if (chosen) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = WidgetGoldAccent,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(18.dp)
                )
            }
        }
        Text(sy.medpro.watani.data.tr(landmark.name),
            fontSize = 9.sp,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )
    }
}

@Composable
internal fun WidgetUnitsCard(
    settings: WidgetSettings,
    onApply: (WidgetSettings) -> Unit
) {
    SettingsCard(title = sy.medpro.watani.data.tr("الوحدات الظاهرة")) {
        SwitchRow("العدّ التنازلي", settings.showCountdown) {
            onApply(settings.copy(showCountdown = it))
        }
        SwitchRow("تقدم الأسئلة", settings.showQuestions) {
            onApply(settings.copy(showQuestions = it))
        }
        SwitchRow("أهداف اليوم", settings.showGoals) {
            onApply(settings.copy(showGoals = it))
        }
        SwitchRow("دقائق التركيز", settings.showFocus) {
            onApply(settings.copy(showFocus = it))
        }
        SwitchRow("زرّا الرفيق (سؤال سريع وتركيز)", settings.showButtons) {
            onApply(settings.copy(showButtons = it))
        }
    }
}

@Composable
internal fun WidgetCountdownStyleCard(
    settings: WidgetSettings,
    onApply: (WidgetSettings) -> Unit
) {
    SettingsCard(title = sy.medpro.watani.data.tr("نمط العدّاد")) {
        RadioRow(
            label = sy.medpro.watani.data.tr("أيام وساعة (أيام + باقي اليوم بالساعة والدقيقة والثانية)"),
            selected = settings.countdownStyle == WidgetCountdownStyle.DAYS_AND_TIME,
            onClick = { onApply(settings.copy(countdownStyle = WidgetCountdownStyle.DAYS_AND_TIME)) }
        )
        RadioRow(
            label = sy.medpro.watani.data.tr("أيام فقط"),
            selected = settings.countdownStyle == WidgetCountdownStyle.DAYS_ONLY,
            onClick = { onApply(settings.copy(countdownStyle = WidgetCountdownStyle.DAYS_ONLY)) }
        )
        RadioRow(
            label = sy.medpro.watani.data.tr("رقمي كامل (إجمالي الساعات المتبقية بعدّاد واحد)"),
            selected = settings.countdownStyle == WidgetCountdownStyle.FULL_DIGITAL,
            onClick = { onApply(settings.copy(countdownStyle = WidgetCountdownStyle.FULL_DIGITAL)) }
        )
    }
}
