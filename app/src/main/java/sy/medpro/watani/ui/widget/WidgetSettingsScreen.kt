@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.widget

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.WidgetBackgroundMath
import sy.medpro.watani.data.WidgetBgMode
import sy.medpro.watani.data.WidgetCountdownStyle
import sy.medpro.watani.data.WidgetSettings
import sy.medpro.watani.data.WidgetSettingsStore
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.isWideWindow
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.WidgetGoldAccent
import sy.medpro.watani.ui.theme.lineColor
import java.time.LocalDate

// Wave5-C4 named constant (value unchanged).
internal const val LANDMARK_GRID_COLUMNS = 3
/** The widget preview card is wider than tall (2.2:1). */
private const val WIDGET_PREVIEW_ASPECT_RATIO: Float = 2.2f
private const val RAFIQ_PAPER_PREVIEW: Long = 0xFFF8F2E4
private const val RAFIQ_PAPER_INK: Long = 0xFF2E201D
private val RafiqPaperPreview = Color(RAFIQ_PAPER_PREVIEW)
private val RafiqPaperInk = Color(RAFIQ_PAPER_INK)

/**
 * شاشة «إعدادات الويدجت» (بناء 1.2.25 — كما بنموذج الإعدادات
 * المعتمد): خلفية بمعالم سورية (تدوير يومي/ثابت/سادة) مع
 * مصغّرات الاختيار، منزلق تعتيم، مفاتيح الوحدات الظاهرة، نمط
 * العدّاد، واختيار الأزرار السريعة.
 *
 * كل تغيير يُحفظ ويُطبَّق فورًا على الويدجتات الموضوعة
 * (Widgets.updateAll) — بلا زر حفظ، فالطالب يرى أثر اختياره
 * على شاشته الرئيسية مباشرة.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(WidgetSettingsStore.settings(context)) }
    var dimDraft by remember { mutableStateOf(settings.dimPercent.toFloat()) }

    fun apply(next: WidgetSettings) {
        settings = next
        WidgetSettingsStore.save(context, next)
        Widgets.updateAll(context)
    }

    val currentIndex = WidgetBackgroundMath.pickIndex(
        settings, LocalDate.now().toEpochDay(), LandmarkLibrary.all.size
    )

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("إعدادات الويدجت"), onBack = onBack) { padding ->
        // Tablet 1.2.75: at ≥840 dp the live preview sits beside
        // the settings instead of below them; phones keep the
        // single scrolling column, unchanged.
        if (isWideWindow()) { // tabletCardsRoomy: side-by-side only ≥840 dp window
            Row(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    WidgetSettingsColumn(settings, currentIndex, dimDraft, { dimDraft = it }, { next -> apply(next) })
                }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    WidgetPreviewCard(settings = settings, currentIndex = currentIndex)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                WidgetSettingsColumn(settings, currentIndex, dimDraft, { dimDraft = it }, { next -> apply(next) })
                // 1.2.82 (إصلاح 6): المعاينة الحيّة كانت للتابلت
                // فقط (بجانب الإعدادات)؛ على الهاتف لم يكن لها
                // وجود أصلًا، فيضبط الطالب ويدجته أعمى. الآن
                // تظهر تحت الإعدادات على الهاتف أيضًا.
                WidgetPreviewCard(settings = settings, currentIndex = currentIndex)
            }
        }
    }
}

/** The intro text + four settings cards, shared by both layouts. */
@Composable
private fun WidgetSettingsColumn(
    settings: WidgetSettings,
    currentIndex: Int?,
    dimDraft: Float,
    onDimDraftChange: (Float) -> Unit,
    onApply: (WidgetSettings) -> Unit
) {
    Text(sy.medpro.watani.data.tr("خصّص ويدجت الشاشة الرئيسية: الخلفية والوحدات والأزرار — كل تغيير يظهر على ويدجتك فورًا."),
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    )
    WidgetBackgroundCard(settings, currentIndex, dimDraft, onDimDraftChange, onApply)
    WidgetUnitsCard(settings, onApply)
    WidgetCountdownStyleCard(settings, onApply)
}

/**
 * A live miniature of the home-screen widget, driven by the
 * current settings: the chosen landmark (or plain maroon) with
 * the dim level applied, the enabled units as rows, and the
 * quick actions as pills. Not a pixel-faithful RemoteViews
 * render — the real widget is drawn by the system — but it
 * shows exactly what will appear and what will not.
 */
@Composable
private fun WidgetPreviewCard(settings: WidgetSettings, currentIndex: Int?) {
    SettingsCard(title = sy.medpro.watani.data.tr("معاينة الويدجت")) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(WIDGET_PREVIEW_ASPECT_RATIO)
                .clip(RoundedCornerShape(16.dp))
        ) {
            if (currentIndex != null) {
                Image(
                    painter = painterResource(LandmarkLibrary.all[currentIndex].drawableRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Rafiq plain surface preview (paper; night follows
                // the phone mode on the real widget).
                Box(modifier = Modifier.fillMaxSize().background(RafiqPaperPreview))
            }
            if (currentIndex != null) {
                Box(
                    modifier = Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = (settings.dimPercent / 100f).coerceIn(0f, 1f)))
                )
            }
            WidgetPreviewLabels(settings, onPhoto = currentIndex != null)
        }
        if (settings.showButtons) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf("سؤال سريع", "تركيز 25 دقيقة").forEach { label ->
                    Text(sy.medpro.watani.data.tr(label),
                        fontSize = 12.sp,
                        color = brandInk(),
                        modifier = Modifier
                            .border(1.dp, lineColor(), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
        Text(sy.medpro.watani.data.tr(if (currentIndex != null) "المعلم المعروض: ${LandmarkLibrary.all[currentIndex].name}" else "الخلفية: رفيق ميد برو (ورقي/ليلي حسب وضع الهاتف)"),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
    }
}

/** The preview's overlay labels: the title plus one line per
 * enabled widget element. */
@Composable
private fun WidgetPreviewLabels(settings: WidgetSettings, onPhoto: Boolean) {
    val labelColor = if (onPhoto) Color.White else RafiqPaperInk
    Column(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(sy.medpro.watani.data.tr("رفيق ميد برو"), color = labelColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        if (settings.showCountdown) {
            Text(sy.medpro.watani.data.tr("العدّ التنازلي للامتحان"), color = labelColor, fontSize = 12.sp)
        }
        if (settings.showQuestions) {
            Text(sy.medpro.watani.data.tr("تقدّم الأسئلة"), color = labelColor, fontSize = 12.sp)
        }
        if (settings.showGoals) {
            Text(sy.medpro.watani.data.tr("أهداف اليوم"), color = labelColor, fontSize = 12.sp)
        }
        if (settings.showFocus) {
            Text(sy.medpro.watani.data.tr("دقائق التركيز"), color = labelColor, fontSize = 12.sp)
        }
    }
}


@Composable
internal fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, lineColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr(title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
internal fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(sy.medpro.watani.data.tr(label), fontSize = 13.sp)
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(sy.medpro.watani.data.tr(label), fontSize = 14.sp)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
        )
    }
}
