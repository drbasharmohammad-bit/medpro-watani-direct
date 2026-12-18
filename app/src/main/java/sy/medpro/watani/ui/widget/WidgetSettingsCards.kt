package sy.medpro.watani.ui.widget

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.WidgetBgMode
import sy.medpro.watani.data.WidgetCountdownStyle
import sy.medpro.watani.data.WidgetQuickAction
import sy.medpro.watani.data.WidgetSettings
import sy.medpro.watani.data.WidgetSettingsMath
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.WidgetGoldAccent
import sy.medpro.watani.ui.theme.brandInk

/**
 * The four settings cards of [WidgetSettingsScreen] (moved
 * verbatim — batch 5.8): background, visible units, countdown
 * style and quick actions. Every change flows back through the
 * screen's single apply() so save + widget refresh stay atomic.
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
    SettingsCard(title = "خلفية الويدجت") {
        RadioRow(
            label = "تدوير المعالم تلقائيًا (صورة جديدة كل يوم)",
            selected = settings.bgMode == WidgetBgMode.ROTATE,
            onClick = { onApply(settings.copy(bgMode = WidgetBgMode.ROTATE)) }
        )
        RadioRow(
            label = "معلم ثابت أختاره",
            selected = settings.bgMode == WidgetBgMode.FIXED,
            onClick = { onApply(settings.copy(bgMode = WidgetBgMode.FIXED)) }
        )
        RadioRow(
            label = "عنابي سادة (بلا صورة)",
            selected = settings.bgMode == WidgetBgMode.PLAIN,
            onClick = { onApply(settings.copy(bgMode = WidgetBgMode.PLAIN)) }
        )

        LandmarkPickerGrid(settings, onApply)


        Spacer(modifier = Modifier.height(8.dp))
        Text(
            if (currentIndex != null) {
                "المعلم المعروض حاليًا: ${LandmarkLibrary.all[currentIndex].name}"
            } else {
                "المعلم المعروض حاليًا: عنابي سادة"
            },
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("تعتيم الخلفية", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
                "${dimDraft.toInt()}%",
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
        Text(
            "تعتيم أعلى = نص أوضح فوق الصورة، وتعتيم أخف = صورة أبرز.",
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
        Text(
            landmark.name,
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
    SettingsCard(title = "الوحدات الظاهرة") {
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
        SwitchRow("الأزرار السريعة", settings.showButtons) {
            onApply(settings.copy(showButtons = it))
        }
    }
}

@Composable
internal fun WidgetCountdownStyleCard(
    settings: WidgetSettings,
    onApply: (WidgetSettings) -> Unit
) {
    SettingsCard(title = "نمط العدّاد") {
        RadioRow(
            label = "أيام وساعة (أيام + باقي اليوم بالساعة والدقيقة والثانية)",
            selected = settings.countdownStyle == WidgetCountdownStyle.DAYS_AND_TIME,
            onClick = { onApply(settings.copy(countdownStyle = WidgetCountdownStyle.DAYS_AND_TIME)) }
        )
        RadioRow(
            label = "أيام فقط",
            selected = settings.countdownStyle == WidgetCountdownStyle.DAYS_ONLY,
            onClick = { onApply(settings.copy(countdownStyle = WidgetCountdownStyle.DAYS_ONLY)) }
        )
        RadioRow(
            label = "رقمي كامل (إجمالي الساعات المتبقية بعدّاد واحد)",
            selected = settings.countdownStyle == WidgetCountdownStyle.FULL_DIGITAL,
            onClick = { onApply(settings.copy(countdownStyle = WidgetCountdownStyle.FULL_DIGITAL)) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun WidgetQuickActionsCard(
    settings: WidgetSettings,
    onApply: (WidgetSettings) -> Unit
) {
    SettingsCard(title = "الأزرار السريعة") {
        // 1.2.82 (إصلاح 3): الأزرار لا تُختار والويدجت مطفأ —
        // حين يكون صف «الأزرار السريعة» معطّلًا من «الوحدات
        // الظاهرة» تُرمَّد الرقائق مع سبب ظاهر، بدل اختيارٍ
        // يُحفظ ولا يظهر أبدًا على الويدجت.
        if (!settings.showButtons) {
            Text(
                "الأزرار السريعة معطّلة الآن — فعّل «الأزرار السريعة» " +
                    "من بطاقة «الوحدات الظاهرة» أعلاه لتظهر على الويدجت وتختارها من هنا.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        Text(
            "اختر حتى 4 أزرار تظهر على الويدجت — كل زر يفتح شاشته داخل التطبيق مباشرة. ترتيب الظهور هو ترتيب اختيارك.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
        Spacer(modifier = Modifier.height(10.dp))
        // 1.2.87: FlowRow — أزرار الويدجت الأربعة تلتف بدل الانضغاط.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WidgetQuickAction.entries.forEach { action ->
                val selected = action in settings.quickActions
                FilterChip(
                    selected = selected,
                    onClick = {
                        onApply(
                            settings.copy(
                                quickActions = WidgetSettingsMath.toggleQuickAction(
                                    settings.quickActions, action
                                )
                            )
                        )
                    },
                    enabled = settings.showButtons,
                    label = { Text(shortLabel(action), fontSize = 12.sp, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaroonPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }
        if (settings.quickActions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "الترتيب الحالي: " + settings.quickActions.joinToString(" ← ") { shortLabel(it) },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}
