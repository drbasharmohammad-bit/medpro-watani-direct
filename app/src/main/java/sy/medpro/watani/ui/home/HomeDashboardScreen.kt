package sy.medpro.watani.ui.home

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.data.SupportMessage
import sy.medpro.watani.ui.girls.GirlsCardsHomeCard
import sy.medpro.watani.ui.girls.SelfCareHomeCard
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libGreenText

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import sy.medpro.watani.data.FocusTimerEngine
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.SupportFavorites
import sy.medpro.watani.data.SupportMessages
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.isExpandedWidth
import sy.medpro.watani.ui.share.shareTipAsImage
import androidx.compose.ui.draw.shadow
import sy.medpro.watani.ui.library.LibAppLogo
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.LibGoldBar
import sy.medpro.watani.ui.library.libScreenBackground
import sy.medpro.watani.ui.library.libHeading
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.theme.FallingPetals
import sy.medpro.watani.ui.theme.GirlAccent
import sy.medpro.watani.ui.theme.GirlIvory
import sy.medpro.watani.ui.theme.GirlSoftText
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.SmallRose
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.systemReduceMotion
import sy.medpro.watani.ui.theme.wataniGirlTheme

// Legacy home hub: one long declarative composition, kept as a
// single function by design (same scoped suppression as HomeScreen).
// Its seven parameters are the hub's wiring — the manifest version
// plus one callback per destination, all defaulted — grouping them
// would hide the call sites' intent.
@Suppress("LongMethod", "LongParameterList")
@Composable
fun HomeDashboardScreen(
    manifestVersion: String?,
    onOpenSupport: () -> Unit = {},
    onOpenFocusTimer: () -> Unit = {},
    onOpenReviewDue: () -> Unit = {},
    onOpenTips: () -> Unit = {},
    // Girls (1.2.75): wired by the tab host to the drawer screens
    // «بطاقات تحفيزية» / «ركن العناية»; no-op until then, so the
    // cards below never dead-tap from another entry point.
    onOpenGirlsCards: () -> Unit = {},
    onOpenSelfCare: () -> Unit = {}
) {
    val context = LocalContext.current
    // بطاقة الدعم: تقديم فهرس الرسالة اليومية بذاكرة الجلسة (يُصفَّر مع
    // إعادة إنشاء الشاشة، والأساس دائمًا فهرس اليوم الحقيقي).
    var supportOffset by remember { mutableStateOf(0) }
    val supportFavorites by SupportFavorites.favorites.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        OfflineStudyVault.ensureInitialized(context)
        FocusTimerEngine.init(context)
        SupportFavorites.init(context)
        // نشاط التطبيق يحدّث الويدجت بأرقام اليوم (1.2.23).
        sy.medpro.watani.ui.widget.Widgets.updateAll(context)
        // وبطاقة العدّاد الدائمة على القفل معها (1.2.30).
        sy.medpro.watani.notify.StudyNotifications.refreshCountdownCard(context)
    }

    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()
    // Readiness for the hero bar: with no answers yet the bar keeps
    // its small seed value and the percent label shows a dash.
    val totalAns = stats.totalAnswered
    val totalCor = stats.totalCorrect
    val accuracy = if (totalAns == 0) 0 else (totalCor * PERCENT_FACTOR) / totalAns
    val progressVal = if (totalAns == 0) PROGRESS_FLOOR_FRACTION else (totalCor.toFloat() / totalAns.toFloat()).coerceIn(PROGRESS_FLOOR_FRACTION, 1f)

    // Girl mode (1.2.66): the falling petals live ONLY on this home
    // dashboard (the doctor's scope — they stop on every study
    // screen because this composable exists nowhere else).
    val girl = wataniGirlTheme()
    // Research spec: petals stop at the first scroll and are fully
    // off when the system asks for reduced motion.
    val homeListState = rememberLazyListState()
    val reduceMotion = remember { systemReduceMotion(context) }
    // Tablet 1.2.75: the home cards as slots, so the ≥840 dp layout
    // can pair them two per row (countdown + readiness, tips +
    // support, focus + review) while phones keep the single column
    // — each card's body is written once, here.
    val expandedHome = isExpandedWidth()
    val hasReviewDue = stats.savedMistakes.size + stats.wrongFlashcardIds.size > 0
    val countdownSlot: @Composable () -> Unit = {
        ExamCountdownCard()
    
    }
    val tipsSlot: @Composable () -> Unit = {
        // «زوادة الطالب» (1.2.51): home entry card — tips from
        // fellow students, per subject and section.
        // 1.2.80: سطران + «اقرأ المزيد» يوسّع النص في مكانه
        // (بدون شاشة جديدة)؛ زر التوسيع الداخلي يستهلك النقرة
        // فلا يفتح شاشة النصائح.
        var tipsExpanded by remember { mutableStateOf(false) }
        LibCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = { onOpenTips() }
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = libGoldTint(),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Lightbulb,
                            contentDescription = null,
                            tint = brandInk(),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "زوادة الطالب",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = brandInk()
                    )
                    TipsDescription(girl, tipsExpanded)
                    TextButton(
                        onClick = { tipsExpanded = !tipsExpanded },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            if (tipsExpanded) "عرض أقل" else "اقرأ المزيد",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = brandInk()
                        )
                    }
                }
            }
        }
    
    }
    // Girls (1.2.75): the two Girl-mode cards — motivational surprise
    // cards and the self-care corner. The slots are defined for every
    // mode but only placed in the list when Girl mode is on.
    val girlsCardsSlot: @Composable () -> Unit = {
        GirlsCardsHomeCard(onClick = { onOpenGirlsCards() })
    }
    val selfCareSlot: @Composable () -> Unit = {
        SelfCareHomeCard(onClick = { onOpenSelfCare() })
    }
    val reviewSlot: @Composable () -> Unit = {
            val reviewAccent = LibColors.Maroon
            val reviewCount = stats.savedMistakes.size + stats.wrongFlashcardIds.size
            LibCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FactCheck, contentDescription = null, tint = brandInk(), modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("مراجعة مستحقة", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = girlText(
                            girl,
                            "لديكِ $reviewCount عنصرًا بانتظار المراجعة: " +
                                "${stats.savedMistakes.size} من الأخطاء المحفوظة و${stats.wrongFlashcardIds.size} من البطاقات الخاطئة.",
                            "لديك $reviewCount عنصرًا بانتظار المراجعة: " +
                                "${stats.savedMistakes.size} من الأخطاء المحفوظة و${stats.wrongFlashcardIds.size} من البطاقات الخاطئة."
                        ),
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onOpenReviewDue,
                        colors = ButtonDefaults.buttonColors(containerColor = reviewAccent),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Text(girlText(girl, "ابدئي المراجعة", "ابدأ المراجعة"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        
    }
    Box(modifier = Modifier.fillMaxSize()) {
    CenteredContent(maxWidth = WidthBreakpoints.CONTENT_MAX) {
    LazyColumn(
        state = homeListState,
        modifier = Modifier
            .fillMaxSize()
            .background(libScreenBackground())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Home header (doctor's device ruling, build 1.2.55):
        // the M logo with the student's name BESIDE it in the
        // same row, larger than before; the «Med Pro» word no
        // longer sits next to the logo in this block (the top
        // app-bar title is a different surface and is untouched);
        // and the study line below fits on ONE line, unbroken.
        // The name comes from the same profile store the gate
        // writes and the profile screen edits.
        item {
            val greetingName = sy.medpro.watani.data.ProfileNameStore.resolveName(
                sy.medpro.watani.data.ProfileNameStore.savedName(
                    context,
                    com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                ),
                com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.displayName
            )
            HomeBrandHeader(
                displayName = sy.medpro.watani.data.ProfileNameStore.greetingFor(greetingName)
            )
        }

        // ميدو on the home page with the study-day streak (owner
        // order 2026-12-13): consecutive days from the existing
        // local daily-activity record; her smile and excitement
        // grow with the run. Renders nothing when turned off.
        item {
            sy.medpro.watani.ui.mascot.MeedoStreakCard(dailyActivity = stats.dailyActivity)
        }

        if (expandedHome) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max) // tabletCardsRoomy: equal-height pair
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) { countdownSlot() }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) { HomeReadinessCard(girl, totalAns, accuracy, progressVal) }
                }
            }
        } else {
            item { countdownSlot() }
            item { HomeReadinessCard(girl, totalAns, accuracy, progressVal) }
        }

        roseDividerItem(girl)

item {
            MyDayGoalsCard()
        }

        if (expandedHome) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max) // tabletCardsRoomy: equal-height pair
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) { tipsSlot() }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        HomeSupportCard(
                            supportOffset, supportFavorites, onOpenSupport,
                            onNextMessage = { supportOffset++ }
                        )
                    }
                }
            }
        } else {
            item { tipsSlot() }
            item { HomeSupportCard(supportOffset, supportFavorites, onOpenSupport, onNextMessage = { supportOffset++ }) }
        }

        // Girls (1.2.75): the two Girl-mode cards, directly under the
        // tips/support row; phones keep the single column, tablets pair
        // them two per row like the other home rows.
        if (girl) {
            if (expandedHome) {
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)
                    ) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { girlsCardsSlot() }
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { selfCareSlot() }
                    }
                }
            } else {
                item { girlsCardsSlot() }
                item { selfCareSlot() }
            }
        }

        if (hasReviewDue) {
            if (expandedHome) {
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)
                    ) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { HomeFocusCard(onOpenFocusTimer) }
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { reviewSlot() }
                    }
                }
            } else {
                item { HomeFocusCard(onOpenFocusTimer) }
                item { reviewSlot() }
            }
        } else {
            item { HomeFocusCard(onOpenFocusTimer) }
        }

item {
            LibCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CloudDone, contentDescription = null,
                        tint = libGreenText(), modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "حالة المزامنة وقاعدة البيانات",
                            fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 14.sp
                        )
                        Text(
                            // User-facing sync status only: the raw manifest
                            // version is an internal timestamp and must never
                            // be shown to users (it also renders mangled RTL).
                            text = "الفهرس متزامن مع الخادم الرسمي للبنك",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
        // Student-set offline exam countdown — its own section directly
        // under the top bar. The student picks the date; it ticks
        // locally (days / hours / minutes / seconds) with no network.
        // بطاقة «أهدافي اليوم» (1.2.24): هدف الأسئلة برقم يختاره
        // الطالب بنفسه + أهدافه النصية لليوم، وسطر تركيز اليوم من
        // محرك المؤقت نفسه (لا قسم مكرر). تنعكس على الويدجت مباشرة.
        // بطاقة الدعم النفسي — أول عنصر بعد عدّاد الامتحان: رسالة اليوم
        // من بنك الدعم v2 بتدوير epochDay، مع تقديم يدوي وقلب مفضلة.
        // بطاقة البومودورو: العدّاد الحي من محرك المؤقت المشترك نفسه.
        // بطاقة المراجعة المستحقة — شرطية: لا تُرسم عند صفر العناصر.
}
    }
    if (girl && !reduceMotion && !homeListState.isScrollInProgress) {
        FallingPetals(modifier = Modifier.fillMaxSize())
    }
    }
}


/** «زوادة الطالب» (1.2.80): النص مختصر إلى سطرين افتراضيًا
 * مع «اقرأ المزيد» يوسّعه في مكانه — النص نفسه بلا تغيير. */
@Composable
private fun TipsDescription(girl: Boolean, expanded: Boolean) {
    Text(
        girlText(
            girl,
            "نصائح زميلاتك وزملائك في كل مادة — الأشيع، النقاط المهمة، ربطات الذاكرة وفخاخ الامتحان. أضيفي زوادتك أنتِ أيضًا.",
            "نصائح زملائك في كل مادة — الأشيع، النقاط المهمة، ربطات الذاكرة وفخاخ الامتحان. أضف زوادتك أنت أيضًا."
        ),
        fontSize = 12.sp,
        color = libMuted(),
        maxLines = if (expanded) Int.MAX_VALUE else 2,
        overflow = TextOverflow.Ellipsis
    )
}

/** The readiness home card: «continue where you stopped»,
 * the answered count and the progress bar with its percent. */
@Composable
private fun HomeReadinessCard(girl: Boolean, totalAns: Int, accuracy: Int, progressVal: Float) {
    // Readiness — compact card (1.2.51, doctor's device
    // report: the hero block shouted over the whole home).
    // SAME content as the old hero, proportional size:
    // the continue state («تابع من حيث توقفت» + play), the
    // answered-question count, and the progress bar with
    // its percent. The decorative gold chip is gone — one
    // accent moment per card, not three competing ones.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(20.dp), clip = false)
            .clip(RoundedCornerShape(20.dp))
            // Girl (models): a light translucent-white
            // card with maroon ink, not the maroon hero.
            .readinessBackground(girl)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column {
            HomeReadinessHeader(girl, totalAns)
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LibGoldBar(
                    fraction = progressVal,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (totalAns == 0) "—" else "$accuracy%",
                    color = girlColor(girl, LibColors.Maroon, LibColors.GoldSoft),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

/** The readiness card's header row: the «continue» texts and the play circle. */
@Composable
private fun HomeReadinessHeader(girl: Boolean, totalAns: Int) {
Row(verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = girlText(girl, "تابعي من حيث توقفتِ", "تابع من حيث توقفت"),
            color = girlColor(girl, GirlAccent, LibColors.GoldSoft),
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp
        )
        Text(
            text = girlText(girl, "جاهزيتكِ للامتحان الوطني", "جاهزيتك للامتحان الوطني"),
            fontFamily = NotoKufiFontFamily,
            color = girlColor(girl, LibColors.Maroon, Color.White),
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = readinessSubText(girl, totalAns),
            color = girlColor(girl, GirlSoftText, Color.White.copy(alpha = 0.85f)),
            fontSize = 12.sp
        )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .playCircleBackground(girl),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.PlayArrow,
            contentDescription = null,
            tint = girlColor(girl, GirlIvory, LibColors.MaroonDeep),
            modifier = Modifier.size(24.dp)
        )
    }
}
}

/** The «support message of the day» home card: today's message
 * with share, next-message and favorite. */
@Composable
private fun HomeSupportCard(
    supportOffset: Int,
    supportFavorites: Set<String>,
    onOpenSupport: () -> Unit,
    onNextMessage: () -> Unit
) {
    val context = LocalContext.current
    val supportMessage = SupportMessages.all[
        (SupportMessages.dailyIndex() + supportOffset) % SupportMessages.all.size
    ]
    val supportIsFavorite = supportFavorites.contains(supportMessage.id)
    LibCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { onOpenSupport() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = libGoldTint(),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = SupportMessages.categoryTitle(supportMessage.categoryId),
                        color = brandInk(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                HomeSupportActions(supportMessage, supportIsFavorite, onNextMessage)
            }
            Spacer(modifier = Modifier.height(8.dp))
            // ميدو says the support message herself, in her speech
            // bubble (owner order); plain text only when the
            // student turned her off in Settings.
            val meedoOn = sy.medpro.watani.ui.mascot.meedoEnabled()
            if (meedoOn) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sy.medpro.watani.ui.mascot.MeedoSupportFigure()
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sy.medpro.watani.ui.mascot.CatMascotBrain.supportHeader(
                                sy.medpro.watani.ui.mascot.meedoFeminine()
                            ),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = brandInk()
                        )
                        Text(
                            text = supportMessage.text,
                            fontFamily = ThmanyahFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            lineHeight = 24.sp
                        )
                    }
                }
            } else {
                Text(
                    text = supportMessage.text,
                    fontFamily = ThmanyahFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    lineHeight = 26.sp
                )
            }
        }
    }
}

/** The support card's action buttons: share as image, next message, favorite. */
@Composable
private fun HomeSupportActions(
    supportMessage: SupportMessage,
    supportIsFavorite: Boolean,
    onNextMessage: () -> Unit
) {
    val context = LocalContext.current
Row {
    IconButton(onClick = { shareTipAsImage(context, supportMessage) }) {
        Icon(
            Icons.Default.Share,
            contentDescription = "مشاركة الرسالة كصورة",
            tint = brandInk()
        )
    }
    IconButton(onClick = { onNextMessage() }) {
        Icon(Icons.Default.Refresh, contentDescription = "رسالة أخرى", tint = brandInk())
    }
    IconButton(onClick = { SupportFavorites.toggle(context, supportMessage.id) }) {
        Icon(
            imageVector = if (supportIsFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = if (supportIsFavorite) "إزالة من المفضلة" else "إضافة إلى المفضلة",
            tint = brandInk()
        )
    }
}
}

/** The focus-timer home card: the live countdown + today's sessions. */
@Composable
private fun HomeFocusCard(onOpenFocusTimer: () -> Unit) {
    val context = LocalContext.current
    val focusAccent = LibColors.Maroon
    val focusState by FocusTimerEngine.state.collectAsStateWithLifecycle()
    val focusTimeText = if (focusState.isIdle) {
        String.format("%02d:%02d", focusState.timeLeftSec / SECONDS_PER_MINUTE, focusState.timeLeftSec % SECONDS_PER_MINUTE) + " — جاهز"
    } else {
        String.format("%02d:%02d", focusState.timeLeftSec / SECONDS_PER_MINUTE, focusState.timeLeftSec % SECONDS_PER_MINUTE)
    }
    LibCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { onOpenFocusTimer() }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = libGoldTint(),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = brandInk(), modifier = Modifier.size(24.dp))
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("مؤقت التركيز", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(focusTimeText, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = brandInk())
                Text(
                    "جلسات اليوم: ${focusState.sessionsToday} · تركيز اليوم: ${focusState.minutesToday} دقيقة",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Button(
                onClick = { FocusTimerEngine.toggle(context) },
                colors = ButtonDefaults.buttonColors(containerColor = focusAccent),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(if (focusState.isRunning) "إيقاف مؤقت" else "بدء التركيز", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}
/**
 * Home header block (build 1.2.55, doctor's literal spec from his
 * device screenshot): the M logo alone in its row with the
 * student's name directly beside it — the name at 20.sp Kufi bold
 * (it was a 13.sp small line under the logo before, and the
 * «Med Pro» word that sat beside the logo in this block is gone;
 * the top app-bar title is a different surface, untouched) — and
 * below it the study line on exactly ONE line: 17.sp Kufi bold
 * with wrapping disabled, sized to fit the full sentence
 * unbroken at phone widths.
 */
@Composable
internal fun HomeBrandHeader(displayName: String) {
    val girl = wataniGirlTheme()
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LibAppLogo()
            if (girl) {
                // The doctor's symbol touch: a small pink rose
                // beside the logo in the app header, Girl mode only.
                // The official logo asset itself is never touched.
                Spacer(modifier = Modifier.width(6.dp))
                SmallRose(modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = displayName,
                fontFamily = NotoKufiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 30.sp,
                color = libHeading(),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "دراستك اليوم… خطوة أقرب للنجاح",
                fontFamily = NotoKufiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 26.sp,
                color = libHeading(),
                maxLines = 1,
                softWrap = false
            )
            if (girl) {
                // The models' small rose beside the tagline.
                Spacer(modifier = Modifier.width(7.dp))
                SmallRose(modifier = Modifier.size(21.dp))
            }
        }
    }
}

