package sy.medpro.watani.ui.tools
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.gridColumns
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libAccentText
import sy.medpro.watani.ui.library.libGoldText
import sy.medpro.watani.ui.library.libGreenText

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Schema
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libScreenBackground

/**
 * Tools hub — grid redesign (Nov 2026, doctor's approved mockup):
 * a two-per-row grid of large tiles grouped under three headers
 * (the fixed global-search bar that sat on top was removed with the
 * «البحث الشامل» feature, 1.2.45, doctor's order). Every tile is a shortcut to an
 * existing screen — no content is duplicated here. Tool titles route
 * through MainActivity drawer-screen titles, so tapping a tile behaves
 * exactly like the matching route (including the activation gate for
 * the Anki tile, applied by the caller).
 *
 * Changes vs the old flat list:
 * - The golden-pearls tool was removed entirely (doctor's order, Nov 2026).
 * - The four scattered calculator entries merged into one
 *   «الحاسبات الطبية» tile (unified calculators screen), and
 *   «المختبرات وغازات الدم» became its own tile (values + ABG only).
 * - Every tile has its OWN icon and its OWN accent color — no icon is
 *   repeated (the old list repeated Assessment/LocalHospital/
 *   MedicalServices/Timer/Book/EmojiEvents across different tools).
 */
internal data class ToolEntry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val target: String
)

internal data class ToolGroup(
    val header: String,
    val tools: List<ToolEntry>
)

internal val TOOL_GROUPS = listOf(
    // 1.2.83 — the four new server-driven investigation tools.
    // Content lives as JSON on the gateway (never hard-coded);
    // radiology is free forever and never shows a lock.
    ToolGroup(
        header = "تحقيق وتشخيص تفاعلي",
        tools = listOf(
            ToolEntry("المحقّق الشرعيّ", "قضايا طب شرعي حقيقية — افحص الأدلة وأغلق الملف",
                Icons.Default.Search, LibColors.MaroonDeep, "المحقّق الشرعيّ"),
            ToolEntry("محقّق الأوبئة", "تفشّيات حقيقية — ارسم المنحنى وحدّد المصدر على الخريطة",
                Icons.Default.Hub, LibColors.Green, "محقّق الأوبئة"),
            ToolEntry("كاشف السموم", "مرضى مسمومون في الطوارئ — أنقذ المريض قبل أن يتدهور",
                Icons.Default.Biotech, LibColors.GoldText, "كاشف السموم"),
            ToolEntry("اعثر على الآفة", "انقر على الآفة في الصورة — مجانية للأبد",
                Icons.Default.ZoomIn, LibColors.Maroon, "اعثر على الآفة"),
            ToolEntry("حالات سريرية صوتية", "استمع للحالة بالإنجليزية، اطلب الاستقصاءات، ثم أجب",
                Icons.Default.Headphones, LibColors.Green, "حالات سريرية صوتية")
        )
    ),
    ToolGroup(
        header = "تدرّب ومهارات سريرية",
        tools = listOf(
            ToolEntry("مدرّب التشخيص التفريقي", "رتّب التشخيصات التفريقية واكشف مراحل الحالة تدريجيًا",
                Icons.Default.AccountTree, LibColors.Maroon, "مدرّب التشخيص التفريقي"),
            ToolEntry("اقلبها", "ابنِ الصورة السريرية للتشخيص، ميّز العنصر الدخيل، وأكمل العبارة الناقصة",
                Icons.Default.FlipCameraAndroid, LibColors.Green, "اقلبها"),
            ToolEntry("الحالات الألمانية", "حالات مريض افتراضي بالألمانية (Deutsche Fälle)",
                Icons.Default.Language, LibColors.GoldText, "الحالات الألمانية"),
            ToolEntry("غرفة الطوارئ", "مناوبة إسعافية تفاعلية بحالات متغيرة",
                Icons.Default.Emergency, LibColors.MaroonDeep, "غرفة الطوارئ"),
            ToolEntry(
                "محاكاة الامتحان", "محاكاة كاملة للامتحان الوطني: كتلتان × 120 سؤالاً بساعتين لكل كتلة ونتيجة فورية",
                Icons.Default.AssignmentTurnedIn, LibColors.Maroon, "محاكاة الامتحان"
            ),
            ToolEntry("محطات OSCE", "محطات فحص سريري تفاعلية", Icons.Default.FactCheck, LibColors.Green, "محطات OSCE"),
            ToolEntry("مدرب الجرعات", "سيناريوهات جرعات وأدوية بجرعات موثّقة بمصادرها",
                Icons.Default.MedicalServices, LibColors.GoldText, "مدرب الجرعات"),
            // Fix 1.2.2 (doctor's order): ONE tools entry — «القلب والإصغاء».
            // The ECG atlas lives inside that same screen as its own tab;
            // a separate «أطلس تخطيط القلب» entry duplicated the content.
            ToolEntry("القلب والإصغاء", "كورس القلب المصغّر: قراءة ECG تفاعلية وفرجار قياس ومدرب إصغاء",
                Icons.Default.Favorite, LibColors.Maroon, "القلب والإصغاء")
        )
    ),
    ToolGroup(
        header = "حاسبات ومراجع سريعة",
        tools = listOf(
            ToolEntry("الحاسبات الطبية", "الحاسبات السريرية الموسعة والجرعات والعناية والسوائل بمكان واحد",
                Icons.Default.Calculate, LibColors.Green, "الحاسبات الطبية"),
            // 1.2.99 — معدل السنوات والخمس والوطني والمصدقة،
            // العلامة المطلوبة، والاختصاصات بحدود سابقة محلية.
            ToolEntry("حاسبة المعدل والمفاضلة", "معدلك سنة بسنة، علامة الوطني المطلوبة، والاختصاصات التي يفتحها معدلك",
                Icons.Default.Percent, LibColors.Maroon, "حاسبة المعدل والمفاضلة"),
            ToolEntry("المختبرات وغازات الدم", "قيم مخبرية مرجعية ومفسّر غازات الدم",
                Icons.Default.Science, LibColors.MaroonDeep, "المختبرات وغازات الدم"),
            ToolEntry("خوارزميات التدبير", "خطوات التدبير الإسعافي والسريري المتسلسلة",
                Icons.Default.Schema, LibColors.Green, "خوارزميات التدبير"),
            ToolEntry("الخطوط العلاجية الأولى", "خط العلاج الأول لكل مرض والبديل في الحمل والحساسية",
                Icons.Default.Medication, LibColors.GoldText, "الخطوط العلاجية الأولى"),
            ToolEntry("موسوعة المتلازمات", "العلامات الجراحية والباطنية والثلاثيات المسماة",
                Icons.Default.MenuBook, LibColors.Maroon, "موسوعة المتلازمات")
        )
    ),
    ToolGroup(
        header = "دراستي وتنظيمي",
        tools = listOf(
            // 1.2.87 (أمر المالك): فُكّ الجمع — كلٌّ مدخلٌ مستقل
            // يفتح شاشته مباشرة، بلا مكان واحد ولا تبويبات.
            ToolEntry("بطاقات FSRS", "البطاقات الذكية بالمجموعة الجاهزة وبطاقاتي، بجدولة FSRS",
                Icons.Default.Style, LibColors.GoldText, "بطاقات FSRS"),
            ToolEntry("أخطائي", "أخطاؤك من كل البنوك في بنك أخطائي",
                Icons.Default.Quiz, LibColors.GoldText, "أخطائي"),
            ToolEntry("المراجعة المتباعدة", "جلسة مراجعة أخطائك المستحقة الآن",
                Icons.Default.Timer, LibColors.Maroon, "المراجعة المتباعدة"),
            ToolEntry("سجل الاختبارات", "سجل أخطائك واختباراتك السابقة",
                Icons.Default.Assignment, LibColors.Green, "سجل الاختبارات"),
            ToolEntry("دليل الدراسة", "خطة دراسة منظمة للامتحان الوطني", Icons.Default.Book, LibColors.GoldText, "دليل الدراسة"),
            ToolEntry("مخطط جدول الدراسة", "توزيع الأيام المتبقية حسب ثقل المواد",
                Icons.Default.CalendarMonth, LibColors.Maroon, "مخطط جدول الدراسة"),
            ToolEntry("سجلّ حالاتي", "وثّق حالات مناوبتك — محفوظة بجهازك ومزامَنة مع حسابك",
                Icons.Default.Assignment, LibColors.Green, "سجلّ حالاتي"),
            ToolEntry("مؤقت التركيز", "جلسات تركيز بأسلوب بومودورو",
                Icons.Default.Timer, LibColors.Maroon, "مؤقت التركيز")
        )
    )
)

/** Tools-gate view state (1.2.54): activation flag + per-tool use counts + the server-set free limit, bundled for the tiles. */
data class ToolGateUiState(
    val activated: Boolean = false,
    val counts: Map<String, Int> = emptyMap(),
    val freeLimit: Int = sy.medpro.watani.data.ToolGate.DEFAULT_FREE_LIMIT
)

@Composable
fun ToolsScreen(
    onToolClick: (String) -> Unit,
    toolsActivated: Boolean = false,
    toolCounts: Map<String, Int> = emptyMap(),
    toolsFreeLimit: Int = sy.medpro.watani.data.ToolGate.DEFAULT_FREE_LIMIT
) {
    val gate = ToolGateUiState(toolsActivated, toolCounts, toolsFreeLimit)
    // Tablet pass (1.2.68): 2 columns on phones, 3/4 on wider
    // windows — tiles never stretch into a widened phone layout.
    val toolColumns = gridColumns()
    Column(modifier = Modifier.fillMaxSize().background(libScreenBackground())) {
        // 1.2.80: توقيع ذهبي خفيف أعلى الشاشة — شريط رفيع بتدرّج
        // الذهبي الموجود في الثيم فقط، بلا إطار وبلا ألوان جديدة.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(LibColors.GoldBrush)
        )
        // Tablet 1.2.75: the tools grid is centred under CONTENT_MAX
        // instead of stretching across a tablet.
        CenteredContent(maxWidth = WidthBreakpoints.CONTENT_MAX) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1.2.80: حدّ الاستخدام المجاني يظهر مرة واحدة هنا،
            // أعلى الشاشة — بدل تكرار «متبقّي N» في كل بلاطة.
            // الحد نفسه ومنطقه بلا أي تغيير؛ للمفعّلين لا يظهر شيء.
            if (!gate.activated) {
                item(key = "free_limit_banner") {
                    FreeLimitBanner(gate.freeLimit)
                }
            }
            TOOL_GROUPS.forEach { group ->
                item(key = "header_${group.header}") {
                    Text(
                        text = group.header,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = libAccentText(),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                val rows = group.tools.chunked(toolColumns)
                rows.forEachIndexed { rowIndex, pair ->
                    item(key = "row_${group.header}_$rowIndex") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { tool ->
                                ToolTile(tool, onToolClick, Modifier.weight(1f), gate)
                            }
                            repeat(toolColumns - pair.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(4.dp)) }
        }
    }
    }
}


/** Tile accents are raw design tokens in the static TOOL_GROUPS data;
 * resolve them to the theme-following ink at the use site (raw
 * maroon/gold-text/green are unreadable on dark surfaces). */
@Composable
private fun toolAccentInk(accent: Color): Color = when (accent) {
    LibColors.Maroon, LibColors.MaroonDeep -> libAccentText()
    LibColors.GoldText -> libGoldText()
    LibColors.Green -> libGreenText()
    else -> accent
}

/** شريط حدّ الاستخدام المجاني (1.2.80): يذكر الحد مرة واحدة فقط
 * أعلى شاشة الأدوات — القيمة من البوابة نفسها (قد يعدّلها المالك
 * من لوحة التحكم بلا تحديث)، والمنطق كله بلا تغيير. */
@Composable
private fun FreeLimitBanner(freeLimit: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(libGoldTint(), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = "التجربة المجانية: $freeLimit استخدامات لكل أداة — فعّل اشتراكك للمتابعة بلا حدود",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = libGoldText()
        )
    }
}

@Composable
private fun ToolTile(
    tool: ToolEntry,
    onToolClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    gate: ToolGateUiState = ToolGateUiState()
) {
    // بوابة الأدوات (1.2.54): لغير المفعّل تعرض البلاطة قفلًا ذهبيًا
    // عند نفاد استخداماتها المجانية فقط (النقر نفسه يوجّه لشاشة
    // التفعيل من المعالج)؛ حدّ الاستخدامات يظهر مرة واحدة في شريط
    // أعلى الشاشة (1.2.80) بدل تكرار «متبقّي N» في كل بلاطة.
    // المفعّل لا يرى أي شارة.
    val def = sy.medpro.watani.data.ToolGate.byTitle(tool.target)
    val decision = def?.let {
        sy.medpro.watani.data.ToolGate.decideFor(it, gate.counts[it.id] ?: 0, gate.freeLimit, gate.activated)
    }
    val locked = decision?.access == sy.medpro.watani.data.ToolGate.Access.LOCKED
    val accentInk = toolAccentInk(tool.accent)
    LibCard(
        onClick = { onToolClick(tool.target) },
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(libGoldTint(), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(tool.icon, contentDescription = null, tint = accentInk, modifier = Modifier.size(26.dp))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(tool.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 19.sp)
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                tool.subtitle,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                // 1.2.80: وصف البلاطة بلون النص الكامل بدل المتغير
                // الخافت (#8A7A6E ≈ 4:1 على الأبيض، دون حد 4.5:1)؛
                // التسلسل يبقى بالحجم والوزن لا بالخفوت.
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!gate.activated && locked) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = libGoldText(),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "للمفعّلين — فعّل اشتراكك للمتابعة",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = libGoldText()
                    )
                }
            }
        }
        }
    }
