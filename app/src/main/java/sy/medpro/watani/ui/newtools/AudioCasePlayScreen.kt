package sy.medpro.watani.ui.newtools

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints

/**
 * حالات سريرية صوتية — one case, four stages (سرد ← استقصاءات
 * ← سؤال ← نتيجة) on a gold thread. The session ([AudioCaseGame])
 * and its player live above the scroll and the stage switch, so
 * the narration keeps playing while scrolling and through the
 * investigations and the question (audioKeepsPlayingOnScroll);
 * a pinned mini-player dock keeps it controllable on phones.
 * Back — the header pill and the system button alike — walks
 * one stage earlier with progress kept, and only leaves the
 * case from the narration stage or the finished result.
 * Tablet (≥840dp): two panes, player + transcript pinned on
 * the left (LTR), stage content on the right; reading width
 * capped at READING_MAX on phones.
 */
@Composable
@Suppress("LongParameterList")
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongMethod")
internal fun AudioCasePlayScreen(
    theme: NewToolTheme,
    game: AudioCaseGame,
    onExitToList: () -> Unit,
    onOpenMistakes: () -> Unit
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(game.case.id) { game.loadAudio() }
    AudioPositionPoller(controller = game.controller)

    fun handleBack() {
        if (game.goBack()) onExitToList()
    }
    BackHandler { handleBack() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val expanded = maxWidth >= WidthBreakpoints.EXPANDED
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(theme.background)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
                AudioHeader(
                    theme = theme,
                    title = "حالة صوتية ${toolCaseNumber(game.case.number)}",
                    backLabel = when (game.stage) {
                        AudioStage.NARRATION, AudioStage.RESULT -> "القائمة"
                        else -> "المرحلة السابقة"
                    },
                    points = game.shownPoints,
                    onBack = { handleBack() }
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
                AudioStageThread(theme = theme, game = game)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (expanded) {
                    TabletPanes(theme = theme, game = game, onExitToList, onOpenMistakes) {
                        scope.launch { game.loadAudio() }
                    }
                } else {
                    PhoneStage(theme = theme, game = game, onExitToList, onOpenMistakes) {
                        scope.launch { game.loadAudio() }
                    }
                }
            }
            // The pinned dock: the narration stays one tap away
            // under every stage while the content scrolls above
            // it. On tablet the player is pinned in its pane;
            // the dock is the phone equivalent.
            if (audioKeepsPlayingOnScroll && !expanded) {
                Spacer(modifier = Modifier.height(12.dp))
                CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
                    AudioMiniDock(
                        theme = theme,
                        controller = game.controller,
                        statusText = dockStatusText(game),
                        onOpenNarration = { game.goToStage(AudioStage.NARRATION) }
                    )
                }
            }
        }
    }
}

private fun dockStatusText(game: AudioCaseGame): String {
    val controller = game.controller
    return when {
        controller != null ->
            "${formatPlayerTime(controller.positionMs)} / " +
                formatPlayerTime(controller.durationMs) +
                if (controller.playing) " — يُشغَّل أثناء التمرير والاستقصاءات" else ""
        game.audioLoading -> "جارٍ تجهيز الصوت…"
        else -> game.audioError ?: "الصوت غير متاح"
    }
}

/** Phone: one scrolling stage at a time, points bar on top. */
@Composable
@Suppress("LongParameterList")
private fun PhoneStage(
    theme: NewToolTheme,
    game: AudioCaseGame,
    onExitToList: () -> Unit,
    onOpenMistakes: () -> Unit,
    onRetryAudio: () -> Unit
) {
    CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
        StageContent(
            theme = theme, game = game, tablet = false,
            onExitToList = onExitToList, onOpenMistakes = onOpenMistakes,
            onRetryAudio = onRetryAudio
        )
    }
}

/**
 * Tablet two panes (≥840dp): stage content on the right,
 * player + transcript pinned on the left — the narration is
 * always visible and never scrolls away.
 */
@Composable
@Suppress("LongParameterList")
private fun TabletPanes(
    theme: NewToolTheme,
    game: AudioCaseGame,
    onExitToList: () -> Unit,
    onOpenMistakes: () -> Unit,
    onRetryAudio: () -> Unit
) {
    CenteredContent(maxWidth = WidthBreakpoints.CONTENT_MAX) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            StageContent(
                theme = theme, game = game, tablet = true,
                onExitToList = onExitToList, onOpenMistakes = onOpenMistakes,
                onRetryAudio = onRetryAudio
            )
        }
        LazyColumn(
            modifier = Modifier.width(400.dp).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { AudioSection(theme = theme, game = game, onRetryAudio = onRetryAudio) }
            item { AudioTranscriptSection(theme = theme, game = game) }
            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
    }
}

/** The animated stage body shared by phone and tablet. */
@Composable
@Suppress("LongParameterList")
private fun StageContent(
    theme: NewToolTheme,
    game: AudioCaseGame,
    tablet: Boolean,
    onExitToList: () -> Unit,
    onOpenMistakes: () -> Unit,
    onRetryAudio: () -> Unit
) {
    AnimatedContent(
        targetState = game.stage,
        transitionSpec = {
            val forward = targetState.ordinal > initialState.ordinal
            val enter = fadeIn() + slideInHorizontally { width ->
                if (forward) -width / SLIDE_DIVISOR else width / SLIDE_DIVISOR
            }
            val exit = fadeOut() + slideOutHorizontally { width ->
                if (forward) width / SLIDE_DIVISOR else -width / SLIDE_DIVISOR
            }
            enter togetherWith exit
        },
        label = "audioStage"
    ) { stage ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { AudioPointsBar(theme = theme, game = game) }
            when (stage) {
                AudioStage.NARRATION -> narrationItems(theme, game, tablet, onRetryAudio)
                AudioStage.INVESTIGATIONS -> item {
                    AudioInvestigationsSection(theme = theme, game = game)
                }
                AudioStage.QUESTION -> item {
                    AudioQuestionSection(theme = theme, game = game)
                }
                AudioStage.RESULT -> item {
                    AudioResultSection(
                        theme = theme,
                        game = game,
                        onAnother = onExitToList,
                        onMistakes = onOpenMistakes,
                        onReplay = { game.resetForReplay() }
                    )
                }
            }
            if (stage != AudioStage.RESULT) {
                item { StageNav(theme = theme, game = game, stage = stage) }
            }
            item { Spacer(modifier = Modifier.height(10.dp)) }
        }
    }
}

private const val SLIDE_DIVISOR = 6

/** Narration stage items (player/transcript only on phones — pinned on tablet). */
private fun androidx.compose.foundation.lazy.LazyListScope.narrationItems(
    theme: NewToolTheme,
    game: AudioCaseGame,
    tablet: Boolean,
    onRetryAudio: () -> Unit
) {
    item { AudioCaseHeaderCard(theme = theme, game = game) }
    if (!tablet) {
        item { AudioSection(theme = theme, game = game, onRetryAudio = onRetryAudio) }
        item { AudioTranscriptSection(theme = theme, game = game) }
    } else {
        item { NarrationGuideCard(theme = theme, game = game) }
    }
}

/** Tablet narration pane guide (player + transcript are pinned beside it). */
@Composable
private fun NarrationGuideCard(theme: NewToolTheme, game: AudioCaseGame) {
    AudioCard(theme = theme) {
        Column {
            Text(
                text = "استمع أولاً، ثم قرّر",
                color = theme.paperText,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "شغّل السرد من المشغّل المجاور واقرأ النص إن أردت. " +
                    "الصوت يكمل أثناء تنقّلك بين المراحل وتمرير الشاشة، " +
                    "ولا يتوقف إلا إذا أوقفته أنت أو غادرت الحالة. " +
                    "بعدها اطلب الاستقصاءات التي تحتاجها — كل واحد يخصم " +
                    "${game.investigationCost} نقاط — ثم أجب عن السؤال.",
                color = theme.mutedOnDark,
                fontSize = 14.sp,
                lineHeight = 21.sp
            )
        }
    }
}

/** Previous/next buttons with the destination named, per stage. */
@Composable
private fun StageNav(theme: NewToolTheme, game: AudioCaseGame, stage: AudioStage) {
    val (previousLabel, nextLabel, nextEnabled) = when (stage) {
        AudioStage.NARRATION -> Triple(null, "الاستقصاءات", true)
        AudioStage.INVESTIGATIONS -> Triple("السرد", "السؤال", true)
        AudioStage.QUESTION -> Triple(
            "الاستقصاءات",
            if (game.answered) "عرض النتيجة" else "أجب أولاً لعرض النتيجة",
            game.answered
        )
        AudioStage.RESULT -> Triple(null, null, false)
    }
    AudioStageNavButtons(
        theme = theme,
        previousLabel = previousLabel,
        nextLabel = nextLabel,
        nextEnabled = nextEnabled,
        onPrevious = { game.goBack() },
        onNext = { game.goNext() }
    )
}

/** Player, or its loading / download-retry state — never a dead player. */
@Composable
private fun AudioSection(
    theme: NewToolTheme,
    game: AudioCaseGame,
    onRetryAudio: () -> Unit
) {
    val controller = game.controller
    when {
        controller != null -> AudioPlayerCard(theme = theme, controller = controller)
        game.audioLoading -> AudioCard(theme = theme) {
            Column {
                Text(
                    text = "جارٍ تجهيز الصوت…",
                    color = theme.paperText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "يُنزَّل صوت هذه الحالة عند أول فتح فقط، ثم يعمل دون اتصال.",
                    color = theme.mutedOnDark,
                    fontSize = 13.sp
                )
            }
        }
        else -> AudioCard(theme = theme) {
            Column {
                Text(
                    text = game.audioError ?: "الصوت غير متاح",
                    color = theme.danger,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "يمكنك قراءة النص ومتابعة الحالة، أو تنزيل الصوت الآن.",
                    color = theme.mutedOnDark,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onRetryAudio,
                    modifier = Modifier.height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(
                        text = "تنزيل الصوت",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}
