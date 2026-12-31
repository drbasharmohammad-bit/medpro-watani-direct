package sy.medpro.watani.ui.anki

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod") // 1.2.115: back-step history added to this screen
fun AnkiFlashcardScreen(onBack: () -> Unit, wrongOnly: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    OfflineStudyVault.ensureInitialized(context)
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()

    val session = remember { AnkiSessionState(context, wrongOnly) }
    val deck = rememberAnkiDeckFacts(context = context, session = session, stats = stats)

    AnkiSessionEffects(
        session = session,
        loadedSet = deck.loadedSet,
        wrongOnly = wrongOnly
    )

    // 1.2.115: تاريخ وضع المجموعة (جاهزة/بطاقاتي) — الرجوع
    // من «بطاقاتي» يعود للمجموعة الجاهزة قبل الخروج.
    var modeHistory by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<List<Boolean>>(emptyList())
    }
    var previousMode by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(session.myCardsMode)
    }
    var suppressModePush by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(false)
    }
    androidx.compose.runtime.LaunchedEffect(session.myCardsMode) {
        if (session.myCardsMode != previousMode) {
            if (!suppressModePush) {
                modeHistory = sy.medpro.watani.ui.host
                    .backStackPush(modeHistory, previousMode)
            }
            suppressModePush = false
            previousMode = session.myCardsMode
        }
    }
    val stepBack: () -> Unit = {
        when {
            session.sessionStarted -> session.backToPicker()
            modeHistory.isNotEmpty() -> {
                suppressModePush = true
                session.myCardsMode = modeHistory.last()
                modeHistory = modeHistory.dropLast(1)
            }
            else -> onBack()
        }
    }
    // Back-navigation fix (1.2.22): during a review session, the
    // system back button returns to the subject picker (backToPicker)
    // instead of leaving the whole section mid-session.
    androidx.activity.compose.BackHandler(
        enabled = session.sessionStarted || modeHistory.isNotEmpty()
    ) { stepBack() }

    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            // Back-navigation fix (1.2.22): the top-bar back steps
            // like the system button — session → picker → exit.
            SlimSubBar(onBack = stepBack) {
                SlimBarTitle("البطاقات الذكية")
            }
        }
    ) { padding ->
        // Tablet 1.2.75: the review card is capped at 720 dp and
        // centred instead of stretching across a tablet.
        Box(
            modifier = Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                AnkiScreenContent(session = session, deck = deck, stats = stats, onBack = onBack)
            }
        }
    }
}
