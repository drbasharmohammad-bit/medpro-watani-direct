package sy.medpro.watani.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ConceptsCardKind
import sy.medpro.watani.data.conceptsCardKind
import sy.medpro.watani.ui.concepts.ConceptUnitsState
import sy.medpro.watani.ui.concepts.ConceptsDownloadCard
import sy.medpro.watani.ui.concepts.ConceptsEntryCard
import sy.medpro.watani.ui.concepts.ConceptsImagesIncompleteCard
import sy.medpro.watani.ui.concepts.ConceptsUnverifiedCard
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep

// Wave 5 cluster 5 batch 5.2: the entries list items of
// LibraryScreen, split out of LibraryRoutes.kt (same package)
// — verbatim moves; behaviour unchanged.

internal fun androidx.compose.foundation.lazy.LazyListScope.libraryEntriesItems(
    holder: LibraryScreenState,
    input: LibraryEntriesInput,
    callbacks: LibraryScreenCallbacks,
    onNavigate: (LibraryRoute) -> Unit
) {
    val subjectsWithVideos = input.subjectsWithVideos
    val conceptState = input.conceptState
    val panel = input.panel
    val context = holder.context
    val hasVideos = subjectsWithVideos.isNotEmpty()
    val courses = holder.courses
    // Build 1.2.66 — the Davidson course's only entry: a card in
    // this list, present ONLY when DavidsonAccess grants
    // visibility for the signed-in account (owner-only while the
    // section switch is HIDDEN); otherwise no card, no slot.
    val davidsonEntryVisible = sy.medpro.watani.data.DavidsonAccess.isVisible(
        sy.medpro.watani.data.SectionSwitchStore.state(
            context, sy.medpro.watani.data.SectionKey.DAVIDSON
        ),
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
    )
    // Wadih (1.2.73-private): same owner-only visibility as
    // Davidson while its switch is HIDDEN.
    val wadihEntryVisible = sy.medpro.watani.data.WadihAccess.isVisible(
        sy.medpro.watani.data.SectionSwitchStore.state(
            context, sy.medpro.watani.data.SectionKey.WADIH
        ),
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
    )
    if (hasVideos) {
        item {
            VideosEntryCard(
                totalVideos = subjectsWithVideos.sumOf { it.videos?.size ?: 0 },
                subjectsCount = subjectsWithVideos.size,
                onClick = { onVideosEntryClick(context, holder, callbacks, onNavigate) }
            )
        }
    }
    libraryEntriesCourseItems(courses.size, davidsonEntryVisible, wadihEntryVisible, callbacks, onNavigate)
    if (conceptState.loaded) {
        item {
            LibraryConceptsEntryCard(
                conceptState = conceptState,
                panel = panel,
                imagesComplete = holder.conceptsImagesComplete,
                onNavigate = onNavigate,
                onRetryCheck = { holder.conceptsRefreshKey++ }
            )
        }
    } else if (!hasVideos) {
        // The local cache read has not landed yet (a moment at
        // most): a plain spinner, so the tab never flashes the
        // wrong card.
        item { LibraryEntriesSpinner() }
    }
}


internal fun LazyListScope.libraryEntriesCourseItems(
    coursesCount: Int,
    davidsonEntryVisible: Boolean,
    wadihEntryVisible: Boolean,
    callbacks: LibraryScreenCallbacks,
    onNavigate: (LibraryRoute) -> Unit
) {
    if (coursesCount > 0) {
        item {
            CoursesEntryCard(
                coursesCount = coursesCount,
                onClick = { onNavigate(LibraryRoute.Courses) }
            )
        }
    }
    if (davidsonEntryVisible) {
        item {
            DavidsonEntryCard(onClick = callbacks.onOpenDavidson)
        }
    }
    if (wadihEntryVisible) {
        item {
            WadihEntryCard(onClick = callbacks.onOpenWadih)
        }
    }
}

// Build 1.2.53: the videos section switch (defaults to ACTIVATED
// == today's behaviour inside the activation-gated library).
internal fun onVideosEntryClick(
    context: android.content.Context,
    holder: LibraryScreenState,
    callbacks: LibraryScreenCallbacks,
    onNavigate: (LibraryRoute) -> Unit
) {
    when (sy.medpro.watani.data.SectionSwitchStore.decision(
        context,
        sy.medpro.watani.data.SectionKey.VIDEOS,
        sy.medpro.watani.data.WorkerActivationApi.isActivated(context)
    )) {
        sy.medpro.watani.data.SectionSwitches.EntryDecision.ALLOW ->
            onNavigate(LibraryRoute.Videos)
        sy.medpro.watani.data.SectionSwitches.EntryDecision.LOCKED ->
            holder.openError = sy.medpro.watani.data.SectionSwitches.LOCKED_MESSAGE
        // 1.2.71 paywall package: NEEDS_ACTIVATION
        // opens the payment page (the Library
        // model — this very section's tab gate),
        // never a message-only dead end.
        sy.medpro.watani.data.SectionSwitches.EntryDecision.NEEDS_ACTIVATION ->
            callbacks.onRequireActivation()
    }
}


@Composable
internal fun LibraryEntriesSpinner() {
    Box(
        Modifier.fillMaxWidth().padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

// The concepts card dispatch of the entries list (the
// conceptsCardKind when of LibraryScreen, verbatim).
@Composable
internal fun LibraryConceptsEntryCard(
    conceptState: ConceptUnitsState,
    panel: ConceptsPanelState,
    imagesComplete: Boolean?,
    onNavigate: (LibraryRoute) -> Unit,
    onRetryCheck: () -> Unit
) {
    when (conceptsCardKind(
        hasPack = conceptState.hasPack,
        serverKnown = conceptState.serverKnown,
        updateAvailable = conceptState.updateAvailable,
        imagesComplete = imagesComplete != false
    )) {
        ConceptsCardKind.ENTRY -> ConceptsEntryCard(
            unitCount = conceptState.unitCount,
            subjectCount = conceptState.subjectCount,
            onClick = { onNavigate(LibraryRoute.ConceptsSubjects) },
            updateAvailable = conceptState.updateAvailable,
            serverCount = conceptState.serverCount,
            updating = panel.downloading,
            updateProgress = panel.progress,
            onUpdateClick = panel.onDownloadClick
        )
        // مثبّتة وحديثة لكن صورها ناقصة (1.2.71):
        // البطاقة تفتح القسم كالمعتاد، وزرها
        // يستكمل الصور فقط بنفس مسار التحميل.
        ConceptsCardKind.COMPLETE_IMAGES -> ConceptsImagesIncompleteCard(
            unitCount = conceptState.unitCount,
            downloading = panel.downloading,
            progress = panel.progress,
            failed = panel.failed,
            imagesDone = panel.imagesDone,
            imagesTotal = panel.imagesTotal,
            imagesRemaining = panel.imagesRemaining,
            onOpenClick = { onNavigate(LibraryRoute.ConceptsSubjects) },
            onCompleteClick = panel.onDownloadClick,
            onCancelClick = { sy.medpro.watani.data.ConceptsPackManager.cancelDownload() }
        )
        // لا حزمة على الجهاز بعد لكن الخادم يعرضها:
        // بطاقة تحميل صريحة — التحميل مرة واحدة ثم
        // يعمل القسم بلا إنترنت.
        ConceptsCardKind.DOWNLOAD -> ConceptsDownloadCard(
            serverCount = conceptState.serverCount ?: 0,
            downloading = panel.downloading,
            progress = panel.progress,
            failed = panel.failed,
            onDownloadClick = panel.onDownloadClick
        )
        // لا حزمة وتعذّر فحص الخادم نفسه: بطاقة
        // صريحة بإعادة الفحص — لا اختفاء صامت.
        ConceptsCardKind.UNVERIFIED -> ConceptsUnverifiedCard(
            onRetryClick = onRetryCheck
        )
    }
}


/** The «الفيديوهات» section entry (1.2.14) — visual twin of the
 * «ادرس مع ميد برو» entry card (ConceptsEntryCard): the Library
 * tab opens on these parallel entries, as the books entry used to
 * sit beside the videos. Rendered only when the library actually
 * has videos. */
@Composable
internal fun VideosEntryCard(
    totalVideos: Int,
    subjectsCount: Int,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        elevation = CardDefaults.cardElevation(2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.PlayCircle,
                contentDescription = null,
                tint = GoldAccent,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "الفيديوهات",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "محاضرات الدورات — $totalVideos فيديو في $subjectsCount مادة",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    lineHeight = 17.sp
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = GoldAccent,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
