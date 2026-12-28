@file:Suppress("ReturnCount") // 1.2.109 phone landscape
package sy.medpro.watani.ui.host

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.zIndex
import sy.medpro.watani.Z_INDEX_LAYER_BADGE
import sy.medpro.watani.Z_INDEX_LAYER_CARD
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.BADGE_COUNT_CAP
import sy.medpro.watani.ui.SlimMainBar
import sy.medpro.watani.ui.isExpandedWidth
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.GirlAccent
import sy.medpro.watani.ui.theme.GirlBarGlass
import sy.medpro.watani.ui.theme.GirlPetalDeep
import sy.medpro.watani.ui.theme.GirlRoseDeep
import sy.medpro.watani.ui.theme.GirlSoftText
import sy.medpro.watani.ui.theme.GirlSurfaceVariant
import sy.medpro.watani.ui.theme.RoseSprig
import sy.medpro.watani.ui.theme.RoseSprigCornerSize
import sy.medpro.watani.ui.theme.RoseSprigMiniSize
import sy.medpro.watani.ui.theme.SPRIG_CORNER_ALPHA
import sy.medpro.watani.ui.theme.SPRIG_MINI_ALPHA
import sy.medpro.watani.ui.theme.SmallRose
import sy.medpro.watani.ui.theme.girlBackgroundBrush
import sy.medpro.watani.ui.viewmodel.AppTab

/** The MainActivity scaffold chrome host: slim top bar, the
 * caller-provided bottom bar, and the padded content box with
 * the Girl-mode corner sprigs behind the content. */
@Composable
internal fun ChromeHost(
    state: ChromeState,
    onMenuClick: () -> Unit,
    bottomBar: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    // Tablet 1.2.75: on expanded (≥840 dp) windows the bottom bar
    // is replaced by a side NavigationRail (see BottomBarHost) and
    // the top bar hides to save vertical space — both keyed on
    // WIDTH, never on orientation.
    // 1.2.109: the rail is a tablet surface; a landscape phone
    // keeps the full window for content (owner's photo).
    val expandedNav = sy.medpro.watani.ui.isTablet()
    Scaffold(
        // Girl mode: the Scaffold itself
        // carries the models' pink gradient
        // and a transparent container, so
        // every screen whose root fill is
        // transparent (screenBackdrop /
        // libScreenBackground /
        // faScreenBackground) floats over
        // it exactly as in the models. Other
        // modes: the default scheme background,
        // passed explicitly — unchanged.
        modifier = if (state.girlMode) {
            Modifier.background(girlBackgroundBrush())
        } else {
            Modifier
        },
        containerColor = if (state.girlMode) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.background
        },
        topBar = {
            // Slim chrome (1.2.7): one 52dp row —
            // drawer icon + tab title only. The
            // slogan left the bar for good (it
            // lives on the sign-in screen only);
            // the old two-line 64dp block is gone.
            if (!state.readerFullscreen && !state.hideTopBar)
            SlimMainBar(
                title = state.topBarTitle,
                onMenuClick = onMenuClick
            )
        },
        bottomBar = { if (!expandedNav) bottomBar() },
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            GirlSprigs(state.girlMode)
            if (expandedNav) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // The rail (80 dp, start edge) carries the
                    // same seven tabs; the content takes the rest.
                    Box(
                        modifier = Modifier
                            .width(80.dp)
                            .fillMaxHeight()
                    ) { bottomBar() }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        content()
                    }
                }
            } else {
                content()
            }
        }
    }
}

@Composable
private fun BoxScope.GirlSprigs(girlMode: Boolean) {
            // Girl mode corner bouquets (the
            // models' unified rose sprig):
            // the full sprig at the top corner
            // and its faint mirrored twin at
            // the opposite bottom corner,
            // behind all content.
            if (girlMode) {
                RoseSprig(
                    modifier = Modifier
                        .align(androidx.compose.ui.AbsoluteAlignment.TopLeft)
                        .offset(x = (-24).dp, y = (-16).dp)
                        .size(RoseSprigCornerSize)
                        .alpha(SPRIG_CORNER_ALPHA)
                )
                RoseSprig(
                    mirrored = true,
                    modifier = Modifier
                        .align(androidx.compose.ui.AbsoluteAlignment.BottomRight)
                        .offset(x = 16.dp, y = 10.dp)
                        .size(RoseSprigMiniSize)
                        .alpha(SPRIG_MINI_ALPHA)
                )
            }
}

/** The floating bottom bar host (proposal 10 + the 1.2.67
 * Girl bars package). Tablet 1.2.75: on expanded (≥840 dp)
 * windows this becomes a side NavigationRail (80 dp) instead —
 * ChromeHost places it at the start edge and leaves the bottom
 * slot empty. On narrower windows the bar stays floating, but
 * capped at ~640 dp and centred, so its seven cells stop
 * stretching across a tablet. */
@Composable
internal fun BottomBarHost(
    state: BottomBarState,
    onSelectTab: (AppTab) -> Unit
) {
    if (state.readerFullscreen) return
    if (sy.medpro.watani.ui.isPhoneLandscape()) return
    if (sy.medpro.watani.ui.isTablet()) {
        BottomBarRail(state, onSelectTab)
        return
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                // 1.2.67 Girl bars package: in
                // Girl mode the floating bar is
                // pink GLASS (GirlBarGlass) with
                // a soft PINK shadow (the Surface
                // shadow is switched off and the
                // tinted modifier shadow replaces
                // it); other modes unchanged.
                .then(
                    if (state.girlMode) {
                        Modifier.shadow(
                            elevation = 10.dp,
                            shape = MaterialTheme.shapes.extraLarge,
                            ambientColor = GirlPetalDeep.copy(alpha = 0.35f),
                            spotColor = GirlPetalDeep.copy(alpha = 0.35f)
                        )
                    } else {
                        Modifier
                    }
                ),
            shape = MaterialTheme.shapes.extraLarge,
            color = if (state.girlMode) GirlBarGlass else MaterialTheme.colorScheme.surface,
            shadowElevation = if (state.girlMode) 0.dp else 4.dp
        ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(72.dp)) {
            // Direction-2 tab icons (Nov 2026): custom
            // two-tone drawings per tab (TabIcons);
            // selection is signalled by the sliding gold
            // indicator at the top of the bar plus the
            // bold maroon label (the old gold dot under
            // the label is gone).
            // Build 1.2.66 — Davidson has NO
            // bottom-bar tab anymore (the
            // doctor's order): the bar is the
            // fixed seven tabs for EVERY
            // account, and the course's only
            // entry is the card inside the
            // Library (DavidsonLibraryEntry,
            // gated by the same DavidsonAccess
            // visibility — owner-only while
            // HIDDEN). While the student is
            // inside Davidson (entered from
            // the Library) no bar tab is
            // selected and the indicator is
            // not drawn.
            val tabs = bottomBarTabsList()
            val cellWidth = maxWidth / tabs.size
            BottomBarTabs(tabs, cellWidth, state, onSelectTab)
        }
        }
    }
}

/** The expanded-window navigation rail: the same tabs + badges
 * as the floating bottom bar, in a rail. */
@Composable
private fun BottomBarRail(state: BottomBarState, onSelectTab: (AppTab) -> Unit) {
    NavigationRail(
        modifier = Modifier.fillMaxHeight(),
        containerColor = if (state.girlMode) GirlBarGlass
            else MaterialTheme.colorScheme.surface
    ) {
        val tabs = bottomBarTabsList()
        tabs.forEach { (tab, label) ->
            val selected = state.currentTab == tab
            val badgeCount = when (tab) {
                AppTab.BANK -> state.savedMistakesCount
                AppTab.FIRSTAID -> state.faDueCount
                else -> 0
            }
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Box {
                        Image(
                            painter = painterResource(sy.medpro.watani.ui.TabIcons.forTab(tab)),
                            contentDescription = label,
                            modifier = Modifier.size(24.dp)
                        )
                        BottomBarBadge(badgeCount, state.girlMode, tab)
                    }
                },
                label = {
                    Text(sy.medpro.watani.data.tr(label),
                        color = when {
                            state.girlMode && selected -> GirlAccent
                            // 1.2.80: التسمية غير المختارة بلون نص
                            // كامل (GirlSoftText بدل الوردي الباهت
                            // GirlTabInactive) حتى تُقرأ لا أن تُلمَّح.
                            state.girlMode -> GirlSoftText
                            selected -> LibColors.Maroon
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                },
                alwaysShowLabel = true
            )
        }
    }
}

/** The fixed seven bottom-bar tabs (1.2.66).
 * 1.2.80: كل التبويبات لها تسمية عربية قصيرة — «الإسعاف» هي
 * التسمية العربية لقسم First Aid (اسمه التجاري داخل التطبيق)؛
 * باقي التسميات هي الموجودة أصلًا في التطبيق. */
private fun bottomBarTabsList(): List<Pair<AppTab, String>> = listOf(
    AppTab.HOME to "الرئيسية",
    AppTab.BANK to "بنك",
    AppTab.CASES to "المريض",
    AppTab.LIBRARY to "المكتبة",
    AppTab.FIRSTAID to "الإسعاف",
    AppTab.LEADERBOARD to "الصدارة",
    AppTab.TOOLS to "أدوات"
)

@Composable
private fun BottomBarTabs(
    tabs: List<Pair<AppTab, String>>,
    cellWidth: Dp,
    state: BottomBarState,
    onSelectTab: (AppTab) -> Unit
) {
        val selectedIndex = tabs.indexOfFirst { it.first == state.currentTab }
        val indicatorOffset by animateDpAsState(
            targetValue = cellWidth * selectedIndex.coerceAtLeast(0) +
                (cellWidth - 28.dp) / 2,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = sy.medpro.watani.data.tr("bottomBarIndicator")
        )
        // 1.2.67 Girl bars package: the gold
        // indicator line is the LIGHT/DARK
        // selection language; in Girl mode
        // selection is carried by the pink
        // capsule + small rose inside the
        // selected cell (below), so the
        // line is not drawn.
        if (selectedIndex >= 0 && !state.girlMode) {
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset, y = 6.dp)
                    .width(28.dp)
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(LibColors.Gold)
            )
        }
        Row(modifier = Modifier.fillMaxSize()) {
            tabs.forEach { (tab, label) ->
                val selected = state.currentTab == tab
                val badgeCount = when (tab) {
                    AppTab.BANK -> state.savedMistakesCount
                    AppTab.FIRSTAID -> state.faDueCount
                    else -> 0
                }
                // Bottom-bar fix: tapping a tab while a
                // drawer screen is open used to change
                // the tab state but leave the drawer
                // screen on top, so the bar looked dead.
                // On a successful switch, close the
                // drawer screen too; on a gate failure
                // (prompt shown) keep it, so the user
                // does not lose their place.
                BottomBarCell(BottomBarCellState(tab, label, selected, badgeCount, state.girlMode)) { onSelectTab(tab) }
            }
        }
    }

private data class BottomBarCellState(
    val tab: AppTab,
    val label: String,
    val selected: Boolean,
    val badgeCount: Int,
    val girlMode: Boolean
)

@Composable
private fun RowScope.BottomBarCell(
    cell: BottomBarCellState,
    onSelect: () -> Unit
) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(selected = cell.selected, role = Role.Tab) { onSelect() },
        contentAlignment = Alignment.Center
    ) {
        // 1.2.67 Girl bars package:
        // the selected tab sits in a
        // soft pink capsule with a
        // small rose above it — the
        // mode's selection language,
        // Girl mode only.
        if (cell.girlMode && cell.selected) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 5.dp, vertical = 7.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(GirlSurfaceVariant)
            )
            SmallRose(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = 1.dp)
                    .size(13.dp)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                Image(
                    painter = painterResource(sy.medpro.watani.ui.TabIcons.forTab(cell.tab)),
                    contentDescription = cell.label,
                    modifier = Modifier.size(24.dp)
                )
                BottomBarBadge(cell.badgeCount, cell.girlMode, cell.tab)
            }
            Text(sy.medpro.watani.data.tr(cell.label),
                color = when {
                    // Girl (models): rose
                    // active, soft
                    // rose-grey idle.
                    cell.girlMode && cell.selected -> GirlAccent
                    // 1.2.80: التسمية غير المختارة بلون نص كامل
                    // (GirlSoftText بدل GirlTabInactive الباهت؛
                    // وonSurface بدل onSurfaceVariant) + وزن Medium،
                    // حتى تُقرأ التسميات السبع لا أن تُلمَّح.
                    cell.girlMode -> GirlSoftText
                    cell.selected -> LibColors.Maroon
                    else -> MaterialTheme.colorScheme.onSurface
                },
                fontWeight = if (cell.selected) FontWeight.Bold else FontWeight.Medium,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}

/** شارة عدّاد الشريط السفلي (1.2.80): الرقم وحده لا يفسّر نفسه،
 * فالوصف الصوتي يسمّي ما يعدّه — بنك: أخطاء محفوظة للمراجعة
 * (OfflineStudyVault.savedMistakes، بحد أقصى 50 سؤالًا محفوظًا)؛
 * First Aid: بطاقات SRS مستحقة للمراجعة اليوم. منطق العدّ بلا
 * أي تغيير؛ التوضيح عرضي/صوتي فقط. */
@Composable
private fun BoxScope.BottomBarBadge(count: Int, girlMode: Boolean, tab: AppTab) {
    if (count > 0) {
        val description = when (tab) {
            AppTab.BANK -> "أخطاء محفوظة للمراجعة: $count"
            AppTab.FIRSTAID -> "مراجعات مستحقة اليوم: $count"
            else -> ""
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 8.dp, y = (-3).dp)
                .clip(CircleShape)
                // 1.2.67: in Girl mode the
                // count badge wears the
                // mode's deep-rose pink
                // (GirlRoseDeep — clearly
                // pink, white text 5.9:1),
                // not the red-leaning
                // accent.
                .background(if (girlMode) GirlRoseDeep else LibColors.Maroon)
                .semantics(mergeDescendants = true) { contentDescription = description }
                .padding(horizontal = 4.dp, vertical = 1.dp)
        ) {
            Text(sy.medpro.watani.data.tr(if (count > BADGE_COUNT_CAP) "99+" else count.toString()),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp
            )
        }
    }
}

/** The drawer scrim host: composed only while the drawer is
 * open; a tap closes it. */
@Composable
internal fun DrawerScrimHost(drawerOpen: Boolean, onClose: () -> Unit) {
    // ستارة الدرج: مركَّبة فقط حين الفتح، وضغطها يغلق.
    AnimatedVisibility(
        visible = drawerOpen,
        modifier = Modifier.zIndex(Z_INDEX_LAYER_BADGE),
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.32f))
                .clickable { onClose() }
        )
    }
    // ورقة الدرج: لا تُركَّب أصلًا ما دامت مغلقة؛
    // تنزلق من حافة البداية عند فتحها بفعل مستخدم،
    // وسحبها نحو حافتها يغلقها.
}

/** The start-edge strip host (24dp): an inward drag opens
 * the drawer — the edge gesture for landscape, where there is
 * no top bar or menu button. Not composed while open. */
@Composable
internal fun BoxScope.DrawerEdgeHost(drawerOpen: Boolean, onOpen: () -> Unit) {
    // شريط حافة البداية (24dp): سحب نحو الداخل
    // يفتح الدرج — إيماءة الحافة المطلوبة في الوضع
    // الأفقي حيث لا شريط علوي ولا زر قائمة. لا
    // يُركَّب والدرج مفتوح (الستارة/الورقة أولى باللمس).
    if (!drawerOpen) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(24.dp)
                .zIndex(Z_INDEX_LAYER_CARD)
                .pointerInput(Unit) {
                    var edgeDrag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { edgeDrag = 0f },
                        onDragEnd = {
                            if (edgeDrag < -56.dp.toPx()) onOpen()
                        },
                        onDragCancel = { edgeDrag = 0f },
                        onHorizontalDrag = { _, dragAmount -> edgeDrag += dragAmount }
                    )
                }
        )
    }

}
