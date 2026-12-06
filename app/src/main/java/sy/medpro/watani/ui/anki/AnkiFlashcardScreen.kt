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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnkiFlashcardScreen(onBack: () -> Unit, wrongOnly: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    OfflineStudyVault.ensureInitialized(context)
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()

    val session = remember { AnkiSessionState(context, wrongOnly) }
    val deck = rememberAnkiDeckFacts(context = context, session = session, stats = stats)

    AnkiSessionEffects(
        session = session,
        loadedSet = deck.loadedSet,
        wrongOnly = wrongOnly,
        context = context
    )

    // Back-navigation fix (1.2.22): during a review session, the
    // system back button returns to the subject picker (backToPicker)
    // instead of leaving the whole section mid-session.
    androidx.activity.compose.BackHandler(enabled = session.sessionStarted) { session.backToPicker() }

    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            // Back-navigation fix (1.2.22): the top-bar back steps
            // like the system button — session → picker → exit.
            SlimSubBar(onBack = { if (session.sessionStarted) session.backToPicker() else onBack() }) {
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
                modifier = Modifier.fillMaxSize().widthIn(max = 720.dp).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                AnkiScreenContent(session = session, deck = deck, stats = stats, onBack = onBack)
            }
        }
    }
}
