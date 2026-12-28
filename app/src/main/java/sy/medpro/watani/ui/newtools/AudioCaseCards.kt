package sy.medpro.watani.ui.newtools

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.ui.WidthBreakpoints

/**
 * حالات سريرية صوتية — the lazy case cards (one column on
 * phones, two on tablet), split from AudioCasesToolScreen for
 * file length. LazyColumn/LazyVerticalGrid with stable keys:
 * 200 cases compose only what is on screen.
 */

/**
 * The lazy cards: one column on phones, two on tablet (≥840dp).
 * Owner order 2026-12-13 (collapsingAudioHeader): the WHOLE screen
 * scrolls — hero/status are list items that scroll away, and only
 * the compact search/filter bar sticks to the top.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongParameterList", "LongMethod")
internal fun AudioCaseCards(
    theme: NewToolTheme,
    repository: ToolsContentRepository,
    cases: List<ToolCaseDto>,
    filtered: List<ToolCaseDto>,
    bestPoints: Map<String, Int>,
    syncing: Boolean,
    syncError: String?,
    onOpen: (ToolCaseDto) -> Unit,
    onRetrySync: () -> Unit,
    onClearFilters: () -> Unit,
    header: @Composable () -> Unit = {},
    stickyBar: @Composable () -> Unit = {}
) {
    when {
        cases.isEmpty() -> Column {
            header(); stickyBar()
            AudioListEmpty(
            theme = theme,
            text = if (syncing) {
                "جارٍ تنزيل الحالات…"
            } else {
                syncError ?: "لا توجد حالات بعد"
            },
            showRetry = !syncing,
            onRetrySync = onRetrySync
            )
        }
        filtered.isEmpty() -> Column {
            header(); stickyBar()
            AudioListEmpty(
            theme = theme,
            text = "لا حالة تطابق البحث أو التصفية",
            showRetry = false,
            onRetrySync = onClearFilters,
            retryLabel = "إظهار كل الحالات"
            )
        }
        else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            if (maxWidth >= WidthBreakpoints.EXPANDED) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column { header(); stickyBar() }
                    }
                    gridItems(filtered, key = { it.id ?: it.number.toString() }) { case ->
                        AudioCaseCard(
                            theme, repository, case,
                            bestPoints[case.id], onOpen
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    item(key = "audio-header") { header() }
                    stickyHeader(key = "audio-sticky-bar") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(theme.background)
                                .padding(vertical = 6.dp)
                        ) { stickyBar() }
                    }
                    items(filtered, key = { it.id ?: it.number.toString() }) { case ->
                        AudioCaseCard(
                            theme, repository, case,
                            bestPoints[case.id], onOpen
                        )
                    }
                }
            }
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun AudioListEmpty(
    theme: NewToolTheme,
    text: String,
    showRetry: Boolean,
    onRetrySync: () -> Unit,
    retryLabel: String = "إعادة المحاولة"
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.GraphicEq,
            contentDescription = null,
            tint = theme.mutedOnDark,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = sy.medpro.watani.data.tr(text), color = theme.onDark, fontSize = 15.sp)
        if (showRetry || retryLabel != "إعادة المحاولة") {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(theme.accent)
                    .clickable { onRetrySync() }
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(text = sy.medpro.watani.data.tr(retryLabel),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

/** One case card: number medallion, title, specialty, meta, solved badge. */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongMethod")
private fun AudioCaseCard(
    theme: NewToolTheme,
    repository: ToolsContentRepository,
    case: ToolCaseDto,
    bestPoints: Int?,
    onOpen: (ToolCaseDto) -> Unit
) {
    val audioDownloaded = remember(case.id) {
        case.audio?.let { repository.hasLocalAudio(it) } == true
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(AUDIO_CARD_RADIUS), clip = false)
            .clip(RoundedCornerShape(AUDIO_CARD_RADIUS))
            .background(theme.paper)
            .border(
                1.dp, theme.outline.copy(alpha = 0.35f),
                RoundedCornerShape(AUDIO_CARD_RADIUS)
            )
            .clickable { onOpen(case) }
            .padding(18.dp)
    ) {
        Row {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(theme.accent, theme.accent.copy(alpha = 0.75f))
                        )
                    )
                    .border(1.dp, theme.gold.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = toolCaseNumber(case.number),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr
                ) {
                    Column {
                        Text(
                            text = case.title ?: "",
                            color = theme.paperText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            // Owner screenshot 2026-12-13: title
                            // tops were shaved («Vomiting, Thirst
                            // and Deep Breathing») — generous line
                            // height + a breath of top padding.
                            lineHeight = 25.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        case.specialty?.let { specialty ->
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = specialty,
                                color = theme.accent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                AudioCaseMetaRow(theme, case, audioDownloaded)
                if (bestPoints != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(theme.good.copy(alpha = 0.15f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = theme.good,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = sy.medpro.watani.data.tr("محلولة — أفضل نقاطك $bestPoints"),
                            color = theme.paperText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.Default.KeyboardArrowLeft,
                contentDescription = sy.medpro.watani.data.tr("فتح الحالة"),
                tint = theme.mutedOnDark,
                modifier = Modifier.size(26.dp).align(Alignment.CenterVertically)
            )
        }
    }
}

/** Duration · investigations · points · audio-on-device, as quiet meta. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudioCaseMetaRow(
    theme: NewToolTheme,
    case: ToolCaseDto,
    audioDownloaded: Boolean
) {
    // FlowRow, never a squeezing Row (owner screenshot
    // 2026-12-13): «100 نقطة» broke letter-by-letter vertically
    // when the row ran out of width. Each meta item now wraps
    // whole to the next line instead of being crushed.
    Column {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val duration = AudioCaseLogic.formatDurationSec(case.audio?.durationSec)
            if (duration.isNotEmpty()) {
                MetaItem(theme, Icons.Default.Timer, duration)
            }
            MetaItem(
                theme, Icons.Default.Science,
                "${case.investigations.orEmpty().size} استقصاءات"
            )
            MetaItem(
                theme, Icons.Default.WorkspacePremium,
                "${case.maxPoints ?: AudioCaseLogic.DEFAULT_MAX_POINTS} نقطة"
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        MetaItem(
            theme,
            if (audioDownloaded) Icons.Default.CheckCircle else Icons.Default.Download,
            if (audioDownloaded) {
                "الصوت على الجهاز — يعمل دون اتصال"
            } else {
                "الصوت يُنزَّل عند أول فتح"
            }
        )
    }
}

@Composable
private fun MetaItem(
    theme: NewToolTheme,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = theme.gold,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(text = sy.medpro.watani.data.tr(label), color = theme.mutedOnDark, fontSize = 12.sp, lineHeight = 18.sp)
    }
}
