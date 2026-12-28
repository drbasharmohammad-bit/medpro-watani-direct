// Design-token literals (paddings, heights) are named by their
// use site here, like Color.kt's palette definitions.
@file:Suppress("MagicNumber")

package sy.medpro.watani.ui.crossword

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * الكلمات المتقاطعة — THE entry screen. The coordinator wires
 * navigation to this one public composable; everything else in
 * the package is internal. Isolated by design: it touches no
 * study code, no activation, no other progress — if the game
 * misbehaves on a phone it closes alone, and the server kill
 * switch ([CrosswordGate]) can stop it for everyone.
 */
@Composable
fun CrosswordScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(CrosswordGate.cachedEnabled(context)) }
    var destination by remember { mutableStateOf<CrosswordDestination>(CrosswordDestination.Subjects) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { enabled = CrosswordGate.refresh(context) }
    BackHandler {
        destination = when (val current = destination) {
            is CrosswordDestination.Play -> CrosswordDestination.Boards(current.subject)
            is CrosswordDestination.Boards -> CrosswordDestination.Subjects
            CrosswordDestination.Subjects -> {
                onBack()
                current
            }
        }
        refreshTick++
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (!enabled) {
                CrosswordHeader("الكلمات المتقاطعة", "ميد برو", points = null, onBack = onBack)
                CrosswordMessage(
                    title = sy.medpro.watani.data.tr("متوقفة مؤقتاً"),
                    body = "الكلمات المتقاطعة متوقفة حالياً، ترجع قريباً إن شاء الله",
                    actionLabel = "رجوع",
                    onAction = onBack
                )
            } else {
                CrosswordDestinationContent(
                    destination = destination,
                    refreshTick = refreshTick,
                    onBack = onBack,
                    onNavigate = { destination = it }
                )
            }
        }
    }
}

private sealed interface CrosswordDestination {
    data object Subjects : CrosswordDestination
    data class Boards(val subject: CrosswordSubject) : CrosswordDestination
    data class Play(val subject: CrosswordSubject, val boardIndex: Int) : CrosswordDestination
}

@Composable
private fun CrosswordDestinationContent(
    destination: CrosswordDestination,
    refreshTick: Int,
    onBack: () -> Unit,
    onNavigate: (CrosswordDestination) -> Unit
) {
    val context = LocalContext.current
    when (destination) {
        CrosswordDestination.Subjects -> {
            val completed = remember(refreshTick) {
                CrosswordSubjects.ALL.associate {
                    it.id to CrosswordProgressStore.completedBoards(context, it.id).size
                }
            }
            CrosswordHeader(
                title = sy.medpro.watani.data.tr("الكلمات المتقاطعة"),
                subtitle = sy.medpro.watani.data.tr("اختر المادة وحلّ على كيفك"),
                points = remember(refreshTick) { CrosswordProgressStore.pointsBalance(context) },
                onBack = onBack
            )
            CrosswordSubjectList(
                completedBySubject = completed,
                onDaily = {
                    val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
                    onNavigate(
                        CrosswordDestination.Play(
                            CrosswordSubjects.mixed(),
                            CrosswordSubjects.dailyBoardIndex(day)
                        )
                    )
                },
                onSubject = { onNavigate(CrosswordDestination.Boards(it)) }
            )
        }
        is CrosswordDestination.Boards -> {
            val completed = remember(destination, refreshTick) {
                CrosswordProgressStore.completedBoards(context, destination.subject.id)
            }
            val started = remember(destination, refreshTick) {
                CrosswordProgressStore.startedBoards(context, destination.subject.id)
            }
            CrosswordHeader(
                title = destination.subject.name,
                subtitle = sy.medpro.watani.data.tr("اختر أي لوحة، كل اللوحات مفتوحة"),
                points = remember(refreshTick) { CrosswordProgressStore.pointsBalance(context) },
                onBack = { onNavigate(CrosswordDestination.Subjects) }
            )
            CrosswordBoardGrid(destination.subject, completed, started) { index ->
                onNavigate(CrosswordDestination.Play(destination.subject, index))
            }
        }
        is CrosswordDestination.Play -> PlayDestination(destination, onNavigate)
    }
}

@Composable
private fun PlayDestination(
    destination: CrosswordDestination.Play,
    onNavigate: (CrosswordDestination) -> Unit
) {
    val context = LocalContext.current
    var boards by remember(destination.subject.id) { mutableStateOf<List<CrosswordBoard>?>(null) }
    var loadFailed by remember(destination.subject.id) { mutableStateOf(false) }
    var retryTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(destination.subject.id, retryTick) {
        loadFailed = false
        boards = withContext(Dispatchers.IO) {
            CrosswordPack.loadSubject(context, destination.subject)
        }
        loadFailed = boards == null
    }
    val board = boards?.getOrNull(destination.boardIndex)
    when {
        loadFailed -> {
            CrosswordHeader(
                destination.subject.name, "الكلمات المتقاطعة", points = null,
                onBack = { onNavigate(CrosswordDestination.Boards(destination.subject)) }
            )
            CrosswordMessage(
                title = sy.medpro.watani.data.tr("اللوحات غير متاحة"),
                body = "صار خلل بتحميل لوحات هذه المادة، جرّب مرة ثانية",
                actionLabel = "حاول مرة ثانية",
                onAction = { retryTick++ }
            )
        }
        board == null -> {
            CrosswordHeader(
                destination.subject.name, "الكلمات المتقاطعة", points = null,
                onBack = { onNavigate(CrosswordDestination.Boards(destination.subject)) }
            )
            CrosswordLoading("جاري تجهيز اللوحة...")
        }
        else -> {
            val state = remember(destination.subject.id, destination.boardIndex, board) {
                CrosswordPlayState(context, destination.subject, destination.boardIndex, board)
            }
            PlayLayout(state) {
                onNavigate(CrosswordDestination.Boards(destination.subject))
            }
        }
    }
}

/**
 * Play layout (1.2.87, owner order + the classic newspaper/app
 * form): the big grid dominates the top at full width — white
 * cells, deep-maroon blocked cells, numbers in cell corners,
 * letters typed inside the grid itself — then the selected clue,
 * the actions, and the numbered أفقي/عمودي clue lists under the
 * grid (scrolling page, any clue tappable in any order). No
 * letter slots outside the grid, no hidden clue lists. The
 * Arabic keyboard is compact and pinned at the bottom so it
 * never steals the board; drag/pinch zoom stays for big boards.
 */
@Composable
internal fun PlayLayout(state: CrosswordPlayState, onBack: () -> Unit) {
    CrosswordHeader(
        title = sy.medpro.watani.data.tr("الكلمات المتقاطعة"),
        subtitle = sy.medpro.watani.data.tr("${state.subject.name} · اللوحة ${state.boardIndex + 1} · ") +
            "حللت ${state.solvedWords.size} من ${state.board.words.size}",
        points = state.balance,
        onBack = onBack
    )
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CrosswordGrid(
                state,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(
                        (state.board.cols.toFloat() / state.board.rows)
                            .coerceAtLeast(0.7f)
                    )
            )
            SelectedClueBar(state = state)
            CrosswordActions(state)
            ClueLists(state)
            Spacer(modifier = Modifier.height(4.dp))
        }
        ArabicKeyboard(
            state,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
