package sy.medpro.watani.ui.drawer

import android.content.Context
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.data.GuideEnvelope
import sy.medpro.watani.data.GuideGroupDto
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: the guide-pack plumbing shared by
// StudyGuideScreen and ContactScreen, plus the study-guide
// branch children — split out of AllDrawerScreens.kt (same
// package); verbatim moves; behaviour unchanged.

// Disk-only reload (cache audit fix F6, 1.2.45): reads the
// installed guide, silently refreshes it if stale, and returns
// it (or null). NEVER starts a download — the first download
// belongs to PackDownloadManager, so it survives leaving the
// screen (and cannot loop on the manager's completion signal).
// The body of both screens' reloadGuide, verbatim.
internal suspend fun loadGuideEnvelopeFromDisk(context: Context): GuideEnvelope? {
    val repo = WataniRepository(context)
    var env = repo.getGuideEnvelope()
    // 1.2.6: silently refresh a stale local pack (see
    // WataniRepository.refreshSectionIfStale).
    if (env != null && repo.refreshSectionIfStale("guide.json")) {
        env = repo.getGuideEnvelope() ?: env
    }
    return env
}

// F6: the manager announces the pack's fate — the observer pair
// both guide screens used to inline, verbatim.
@Composable
internal fun GuidePackObservers(
    envelopeLoaded: Boolean,
    onReload: () -> Unit,
    onFailure: () -> Unit
) {
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["guide.json"]) {
        if (!envelopeLoaded && (packState.completedRuns["guide.json"] ?: 0) > 0) {
            onReload()
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("guide.json" in packState.failed &&
            "guide.json" !in packState.downloading && !envelopeLoaded
        ) {
            onFailure()
        }
    }
}

@Composable
internal fun StudyGuideLoading() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = brandInk())
    }
}

@Composable
internal fun StudyGuideEmpty(onLoadGuide: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.MenuBook, contentDescription = null, tint = brandInk(), modifier = Modifier.size(64.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(sy.medpro.watani.data.tr("لم يتم تحميل دليل الدراسة (guide.json) بعد."),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            shape = MaterialTheme.shapes.medium,
            onClick = onLoadGuide,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) {
            Text(sy.medpro.watani.data.tr("تحميل دليل الدراسة"))
        }
    }
}

@Composable
internal fun StudyGuideGroupList(groups: List<GuideGroupDto>, onOpenGroup: (GuideGroupDto) -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(groups) { group ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpenGroup(group) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        group.title ?: "موضوع",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk(),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.ArrowForwardIos, contentDescription = null, tint = brandInk(), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
internal fun StudyGuideGroupContent(group: GuideGroupDto) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Text(group.title ?: "", fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp, color = brandInk())
        Spacer(modifier = Modifier.height(16.dp))
        Text(group.content ?: group.items?.joinToString("\n• ") ?: "", fontSize = 15.sp, lineHeight = 24.sp)
    }
}
