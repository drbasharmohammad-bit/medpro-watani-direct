@file:Suppress("LongParameterList") // 1.2.106 download system
package sy.medpro.watani.ui.host

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import sy.medpro.watani.ICON_RASTER_SIZE_PX
import sy.medpro.watani.Z_INDEX_LAYER_PANEL
import sy.medpro.watani.ui.drawerWidth
import sy.medpro.watani.ui.notify.rememberSensorSystemEnabled
import sy.medpro.watani.ui.theme.GirlAccent
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SmallRose
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.brandInk

/** The drawer sheet host: the sheet is composed only while
 * open (structural absence at cold start — see MainActivity). */
@Composable
internal fun BoxScope.DrawerHost(
    drawerOpen: Boolean,
    themeMode: ThemeMode,
    girlMode: Boolean,
    onCloseDrawer: () -> Unit,
    onDrawerAction: (String) -> Unit,
    downloadAll: sy.medpro.watani.ui.viewmodel.DownloadAllState =
        sy.medpro.watani.ui.viewmodel.DownloadAllState(),
    onDownloadAllCourseFiles: () -> Unit = {}
) {
    val context = LocalContext.current
    // Warm the audio-case + concepts parses on IO while the
    // drawer is open, before any tap (first-frame content).
    androidx.compose.runtime.LaunchedEffect(drawerOpen) {
        if (drawerOpen) sy.medpro.watani.data.AudioCasesWarm.warm(context)
    }
    // ورقة الدرج: لا تُركَّب أصلًا ما دامت مغلقة؛
    // تنزلق من حافة البداية عند فتحها بفعل مستخدم،
    // وسحبها نحو حافتها يغلقها.
    AnimatedVisibility(
        visible = drawerOpen,
        modifier = Modifier
            .zIndex(Z_INDEX_LAYER_PANEL)
            .align(Alignment.CenterStart),
        enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
        exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
    ) {
        Box(
            modifier = Modifier
                // Tablet 1.2.75: a wider sheet (360 dp) on
                // tablets and medium windows and up; 300 dp on phones.
                .width(drawerWidth())
                .fillMaxHeight()
                .shadow(12.dp)
                .background(MaterialTheme.colorScheme.surface)
                .pointerInput(Unit) {
                    var sheetDrag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { sheetDrag = 0f },
                        onDragEnd = {
                            if (sheetDrag > 96.dp.toPx()) onCloseDrawer()
                        },
                        onDragCancel = { sheetDrag = 0f },
                        onHorizontalDrag = { _, dragAmount -> sheetDrag += dragAmount }
                    )
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp)
            ) {
                DrawerSheetHeader(context)
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                DrawerDownloadAllButton(downloadAll, onDownloadAllCourseFiles)
                DrawerSheetList(themeMode, girlMode, onDrawerAction)
            }
        }
    }
}

@Composable
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// logo raster catch is the MainActivity class family cover (S1 pattern:
// the drawer logo is decorative), lost when this body left the class; a
// failure settles on the drawn fallback mark — no state is written.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
private fun DrawerLogo(context: Context) {
    val drawerLogoBitmap = remember(context) {
        try {
            val drawable = context.packageManager.getApplicationIcon(context.packageName)
            val bmp = android.graphics.Bitmap.createBitmap(
                ICON_RASTER_SIZE_PX, ICON_RASTER_SIZE_PX, android.graphics.Bitmap.Config.ARGB_8888
            )
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, ICON_RASTER_SIZE_PX, ICON_RASTER_SIZE_PX)
            drawable.draw(canvas)
            bmp.asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }
    if (drawerLogoBitmap != null) {
        Image(
            bitmap = drawerLogoBitmap,
            contentDescription = sy.medpro.watani.data.tr("شعار Med Pro"),
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
        )
    } else {
        Icon(
            Icons.Default.MedicalServices,
            contentDescription = null,
            tint = GoldAccent,
            modifier = Modifier.size(36.dp)
        )
    }
}

/**
 * «تحميل كل ملفات الدورات» (أمر المالك 2026-12-23): زر
 * بارز أعلى اللوحة الجانبية يحمّل كل ملفات الدورات
 * بضغطة واحدة، بتقدّم حيّ (ملف من ملف) وإيقاف بضغطة
 * ثانية أثناء الجري. المحدّث لا يُعاد تنزيله.
 */
@Composable
private fun DrawerDownloadAllButton(
    downloadAll: sy.medpro.watani.ui.viewmodel.DownloadAllState,
    onDownloadAllCourseFiles: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Button(
            onClick = onDownloadAllCourseFiles,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(
                if (downloadAll.running) Icons.Default.StopCircle
                else Icons.Default.CloudDownload,
                contentDescription = null,
                tint = Color.White
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr(when {
                    downloadAll.running && downloadAll.total > 0 ->
                        "تحميل الكل ${downloadAll.done}/${downloadAll.total} — إيقاف مؤقت"
                    downloadAll.running -> "جارٍ تجهيز التحميل… — إيقاف مؤقت"
                    downloadAll.paused -> "استئناف تحميل الكل ${downloadAll.done}/${downloadAll.total}"
                    else -> "تحميل كل ملفات الدورات"
                }),
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = Color.White
            )
        }
        if (downloadAll.running && downloadAll.total > 0) {
            LinearProgressIndicator(
                progress = {
                    (downloadAll.done.toFloat() / downloadAll.total).coerceIn(0f, 1f)
                },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(6.dp),
                color = GoldAccent,
                trackColor = MaroonPrimary.copy(alpha = 0.15f)
            )
        }
    }
}

@Composable
private fun DrawerSheetHeader(context: Context) {
    // Premium drawer header: a maroon
    // gradient band (primary -> deep)
    // carrying the logo + slogan as
    // before — same content, new skin.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(MaroonPrimary, MaroonDeep)
                )
            )
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        // شعار المنصة الرسمي مكان أيقونة الشنطة
        // (أمر الدكتور، بناء 1.2.17): أيقونة
        // التطبيق نفسها (M أبيض وذهبي على
        // عنابي) مرسّمة بنفس نمط SignInGate
        // المثبت — بلا رسم بديل.
        DrawerLogo(context)
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(sy.medpro.watani.data.tr("Med Pro"),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Color.White
            )
        }
    }
}

// 1.2.87 (أمر المالك بالصورة): بطاقات FSRS/Anki الذكية مستقلة
// تماماً — بند لحاله خارج أي مجموعة، لا داخل قسم يضم «أخطائي»
// أو غيرها. و«أخطائي» و«المراجعة المتباعدة» و«سجل الاختبارات»
// كلٌّ بندٌ مستقل لحاله أيضاً، ظاهر دائماً أعلى الدرج بلا مجموعة
// ولا تبويبات، وكل بند يفتح شاشته مباشرة.
internal val drawerStandaloneItems = listOf(
    "بحث الأسئلة",
    "ملفاتي",
    "بطاقات FSRS",
    "أخطائي",
    "المراجعة المتباعدة",
    "سجل الاختبارات"
)

// مجموعات الدرج الباقية (1.2.86): «الكلمات المتقاطعة» بقسم الأدوات، والدراسة مخففة
// لغير المكرر فقط. البنود المستقلة أعلاه ليست داخل أي مجموعة.
internal val drawerGroups = listOf(
    "الدراسة" to listOf(
        "نقاط الضعف",
        "الإنجازات والأوسمة",
        "المفضلة",
        "أسئلتي المحفوظة",
        "ملاحظاتي"
    ),
    "الأدوات" to listOf(
        "الكلمات المتقاطعة",
        "مركز الإعلانات",
        "الإشعارات والتذكير",
        "إعدادات الويدجت",
        "حماية العين والوضعية",
        "الوضع الليلي",
        "Girl"
    ),
    "الحساب والدعم" to listOf(
        "الملف الشخصي",
        "ربط التليجرام",
        "الاشتراك وتفعيل الحساب",
        "ادعُ أصدقاءك",
        "التواصل",
        "سياسة الخصوصية والشروط",
        "تسجيل الخروج"
    )
)

@Composable
private fun ColumnScope.DrawerSheetList(
    themeMode: ThemeMode,
    girlMode: Boolean,
    onDrawerAction: (String) -> Unit
) {
    var drawerQuery by remember { mutableStateOf("") }
    // 1.2.120: a stopped feature shows no entry at all — the
    // crossword item appears only while its server gate is on.
    val drawerContext = LocalContext.current
    val crosswordEnabled = remember {
        sy.medpro.watani.ui.crossword.CrosswordGate.cachedEnabled(drawerContext)
    }
    val visibleGroups = remember(crosswordEnabled) {
        if (crosswordEnabled) {
            drawerGroups
        } else {
            drawerGroups.map { (title, items) ->
                title to items.filter { it != "الكلمات المتقاطعة" }
            }
        }
    }
    // الدراسة مفتوحة افتراضياً، والبنود المستقلة الأربعة ظاهرة
    // دائماً فوق المجموعات فور فتح الدرج، بلا نقرة إضافية.
    var expandedGroup by remember { mutableStateOf<String?>("الدراسة") }
    OutlinedTextField(
        value = drawerQuery,
        onValueChange = { drawerQuery = it },
        singleLine = true,
        placeholder = { Text(sy.medpro.watani.data.tr("ابحث في الأقسام…"), fontSize = 13.sp) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = brandInk()) },
        trailingIcon = if (drawerQuery.isNotEmpty()) {
            { IconButton(onClick = { drawerQuery = "" }) { Icon(Icons.Default.Close, contentDescription = sy.medpro.watani.data.tr("مسح البحث")) } }
        } else null,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    )
    DrawerSheetItems(
        groups = visibleGroups,
        query = drawerQuery,
        expandedGroup = expandedGroup,
        onToggleGroup = { groupTitle -> expandedGroup = if (expandedGroup == groupTitle) null else groupTitle },
        destination = { title -> DrawerDestinationItem(title, themeMode, girlMode, onDrawerAction) }
    )
}

@Composable
private fun ColumnScope.DrawerSheetItems(
    groups: List<Pair<String, List<String>>>,
    query: String,
    expandedGroup: String?,
    onToggleGroup: (String) -> Unit,
    destination: @Composable (String) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.weight(1f)
    ) {
            if (query.isNotEmpty()) {
                val matches = (drawerStandaloneItems + groups.flatMap { it.second })
                    .filter { it.contains(query.trim()) }
                if (matches.isEmpty()) {
                    item {
                        Text(sy.medpro.watani.data.tr("لا توجد وجهة مطابقة لبحثك"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    items(matches) { title -> destination(title) }
                }
            } else {
            // البنود المستقلة أولاً، خارج أي مجموعة (1.2.87).
            items(drawerStandaloneItems) { title -> destination(title) }
            groups.forEach { (groupTitle, groupItems) ->
                item {
                    DrawerGroupHeader(
                        title = groupTitle,
                        count = groupItems.size,
                        expanded = expandedGroup == groupTitle,
                        onToggle = { onToggleGroup(groupTitle) }
                    )
                }
                if (expandedGroup == groupTitle) {
                    items(groupItems) { title -> destination(title) }
                }
            }
        }
    }
}

@Composable
private fun DrawerGroupHeader(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit
) {
            val chevronRotation by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                label = sy.medpro.watani.data.tr("drawerGroupChevron")
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        onToggle()
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(sy.medpro.watani.data.tr(title),
                    color = GoldAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(sy.medpro.watani.data.tr("($count)"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.rotate(chevronRotation)
                )
            }
}

private val DRAWER_ITEM_ICONS: Map<String, ImageVector> = mapOf(
    "الملف الشخصي" to Icons.Default.Person,
    "ربط التليجرام" to Icons.Default.Send,
    "ادعُ أصدقاءك" to Icons.Default.GroupAdd,
    "الاشتراك وتفعيل الحساب" to Icons.Default.VpnKey,
    // 1.2.87: أربعة بنود مستقلة، لكلٍّ أيقونته.
    "أخطائي" to Icons.Default.Quiz,
    // نفس أيقونة البطاقات داخل شاشة Anki نفسها.
    "بطاقات FSRS" to Icons.Default.Style,
    "المراجعة المتباعدة" to Icons.Default.Timer,
    "سجل الاختبارات" to Icons.Default.Assignment,
    "دليل الدراسة" to Icons.Default.Book,
    "المريض الافتراضي" to Icons.Default.LocalHospital,
    "نقاط الضعف" to Icons.Default.Assessment,
    "مؤقت التركيز" to Icons.Default.Timer,
    "الإنجازات والأوسمة" to Icons.Default.WorkspacePremium,
    "المفضلة" to Icons.Default.Favorite,
    "أسئلتي المحفوظة" to Icons.Default.Bookmark,
    "ملاحظاتي" to Icons.Default.NoteAlt,
    "بحث الأسئلة" to Icons.Default.Search,
    "ملفاتي" to Icons.Default.FolderOpen,
    "سجلّ حالاتي" to Icons.Default.Assignment,
    "زوادة الطالب" to Icons.Default.Lightbulb,
    "مركز الإعلانات" to Icons.Default.Campaign,
    "الإشعارات والتذكير" to Icons.Default.Notifications,
    "إعدادات الويدجت" to Icons.Default.Widgets,
    "الوضع الليلي" to Icons.Default.DarkMode,
    "حماية العين والوضعية" to Icons.Default.Visibility,
    "Girl" to Icons.Default.LocalFlorist,
    "التواصل" to Icons.Default.SupportAgent,
    "محطات OSCE" to Icons.Default.MedicalServices,
    "القلب والإصغاء" to Icons.Default.MonitorHeart,
    "غرفة الطوارئ" to Icons.Default.LocalHospital,
    "المختبرات وغازات الدم" to Icons.Default.Science,
    // 1.2.83 — the four new server-driven investigation tools.
    "المحقّق الشرعيّ" to Icons.Default.Search,
    "محقّق الأوبئة" to Icons.Default.Hub,
    "كاشف السموم" to Icons.Default.Biotech,
    "اعثر على الآفة" to Icons.Default.ZoomIn,
    "حالات سريرية صوتية" to Icons.Default.Headphones,
    "الكلمات المتقاطعة" to Icons.Default.Extension,
    "سياسة الخصوصية والشروط" to Icons.Default.Policy
)

internal fun drawerItemIcon(title: String): ImageVector {
    return DRAWER_ITEM_ICONS[title] ?: Icons.Default.Logout
}

/** The badge slot of a drawer item: the night-mode, eye-rest
 * and Girl switches ride three titles; every other title has no badge. */
@Composable
internal fun DrawerItemBadge(
    title: String,
    themeMode: ThemeMode,
    girlMode: Boolean,
    onDrawerAction: (String) -> Unit
): (@Composable () -> Unit)? {
    return when (title) {
        "الوضع الليلي" -> {
            {
                Switch(
                    checked = themeMode == ThemeMode.DARK,
                    onCheckedChange = { onDrawerAction("الوضع الليلي") },
                    colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                )
            }
        }
        "حماية العين والوضعية" -> {
            {
                val sensorEnabled = rememberSensorSystemEnabled()
                Switch(
                    checked = sensorEnabled,
                    onCheckedChange = { onDrawerAction("حماية العين والوضعية") },
                    colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                )
            }
        }
        "Girl" -> {
            {
                Switch(
                    checked = girlMode,
                    onCheckedChange = { onDrawerAction("Girl") },
                    colors = SwitchDefaults.colors(checkedThumbColor = GirlAccent)
                )
            }
        }
        else -> null
    }
}

@Composable
private fun DrawerDestinationItem(
    title: String,
    themeMode: ThemeMode,
    girlMode: Boolean,
    onDrawerAction: (String) -> Unit
) {
    // Direction-2 drawer icons (Nov 2026):
    // every drawer title has a custom
    // drawing; the vector below remains
    // only as a fallback for unmapped titles.
    val drawerIconRes = sy.medpro.watani.ui.DrawerIcons.forTitle(title)
    val icon = drawerItemIcon(title)
    NavigationDrawerItem(
        icon = {
            if (title == "Girl") {
                // The mode's symbol
                // (doctor's order): a
                // drawn pink rose —
                // never a stock icon.
                SmallRose(Modifier.size(26.dp))
            } else if (drawerIconRes != null) {
                Image(
                    painter = painterResource(drawerIconRes),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp)
                )
            } else {
                Icon(icon, contentDescription = null, tint = brandInk())
            }
        },
        label = { Text(sy.medpro.watani.data.tr(title), fontWeight = FontWeight.Medium, fontSize = 13.sp) },
        selected = false,
        badge = DrawerItemBadge(title, themeMode, girlMode, onDrawerAction),
        onClick = { onDrawerAction(title) }
    )
}

/** The drawer title action chain (the drawer item onClick body
 * of MainActivity, verbatim): theme toggles first, then the
 * routed titles. All state writes go through [deps]. */
