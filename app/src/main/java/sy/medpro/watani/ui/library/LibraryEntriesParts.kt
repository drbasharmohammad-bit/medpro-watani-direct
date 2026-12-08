package sy.medpro.watani.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import sy.medpro.watani.data.LibrarySubject
import sy.medpro.watani.data.ReadingStats
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ConceptsCardKind
import sy.medpro.watani.data.conceptsCardKind
import sy.medpro.watani.ui.concepts.ConceptUnitsState
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

// Wave 5 cluster 5 batch 5.2: the entries list items of
// LibraryScreen, split out of LibraryRoutes.kt (same package)
// — verbatim moves; behaviour unchanged.

// The entries builder's inputs (holder + input + callbacks +
// navigation + today's stats + layout flag) are each a distinct
// concern of this LazyListScope builder; there is no params object
// to group them into, and the layout flag is hoisted because the
// scope is not @Composable.
@Suppress("LongParameterList")
internal fun androidx.compose.foundation.lazy.LazyListScope.libraryEntriesItems(
    holder: LibraryScreenState,
    input: LibraryEntriesInput,
    callbacks: LibraryScreenCallbacks,
    onNavigate: (LibraryRoute) -> Unit,
    todayStats: ReadingStats.TodayStats,
    mediumWidth: Boolean
) {
    val subjectsWithVideos = input.subjectsWithVideos
    val conceptState = input.conceptState
    val panel = input.panel
    val context = holder.context
    val hasVideos = subjectsWithVideos.isNotEmpty()
    val courses = holder.courses
    val courseVisibility = libraryCourseVisibility(context)
    // Tablet 1.2.75 + reading stats (P2-4 wiring): today's reading
    // strip first (full width, only once the student has read
    // anything today), then the entry cards two per row at ≥600 dp
    // instead of one full-width card after another.
    if (todayStats.pages > 0 || todayStats.minutes > 0) {
        item {
            TodayReadingStrip(pages = todayStats.pages, minutes = todayStats.minutes)
        }
    }
    // The entry cards as slots, so the layout can pair them without
    // duplicating any card body.
    val entrySlots = mutableListOf<@Composable () -> Unit>()
    if (hasVideos) {
        entrySlots.add {
            VideosEntryCard(
                totalVideos = subjectsWithVideos.sumOf { it.videos?.size ?: 0 },
                subjectsCount = subjectsWithVideos.size,
                onClick = { onVideosEntryClick(context, holder, callbacks, onNavigate) }
            )
        }
    }
    libraryEntriesCourseSlots(entrySlots, courses.size, courseVisibility, callbacks, onNavigate)
    if (conceptState.loaded) {
        entrySlots.add {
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
    if (mediumWidth) {
        val rows = entrySlots.chunked(2)
        items(rows.size) { rowIndex ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rows[rowIndex].forEach { slot ->
                    Box(modifier = Modifier.weight(1f)) { slot() }
                }
                if (rows[rowIndex].size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    } else {
        entrySlots.forEach { slot ->
            item { slot() }
        }
    }
    // 1.2.80: fill the empty half below the cards — the library
    // totals (already on screen: videos/subjects/booklets +
    // concepts counts) and, when the student has not read
    // anything today, a clear empty state with a nudge. No new
    // data source: only counts this list already holds.
    if (hasVideos || conceptState.loaded) {
        item {
            LibraryEntriesTail(
                subjectsWithVideos = subjectsWithVideos,
                conceptState = conceptState,
                todayStats = todayStats
            )
        }
    }
}

/** Today's reading strip (1.2.75 P2-4 wiring): pages read today +
 * reading minutes today, from [ReadingStats] — the reader records
 * both while the student reads. */
@Composable
private fun TodayReadingStrip(pages: Int, minutes: Int) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "قراءتي اليوم",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "$pages صفحة · $minutes دقيقة قراءة",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
        }
    }
}


/** The course entry cards as slots for [libraryEntriesItems]'s
 * grid (same cards, same order — appended, not emitted, so the
 * caller can pair them two per row on tablets). A course whose
 * switch hides it from this account renders its LOCKED card
 * («يُفتح بالتفعيل») instead of vanishing. */
internal fun libraryEntriesCourseSlots(
    slots: MutableList<@Composable () -> Unit>,
    coursesCount: Int,
    courseVisibility: Pair<CourseCardVisibility, CourseCardVisibility>,
    callbacks: LibraryScreenCallbacks,
    onNavigate: (LibraryRoute) -> Unit
) {
    val (davidsonVisibility, wadihVisibility) = courseVisibility
    if (coursesCount > 0) {
        slots.add {
            CoursesEntryCard(
                coursesCount = coursesCount,
                onClick = { onNavigate(LibraryRoute.Courses) }
            )
        }
    }
    when (davidsonVisibility) {
        CourseCardVisibility.VISIBLE -> slots.add {
            DavidsonEntryCard(onClick = callbacks.onOpenDavidson)
        }
        CourseCardVisibility.LOCKED -> slots.add {
            LockedCourseEntryCard(
                title = "كورس دافيدسون",
                subtitle = "Davidson التفاعلي — وحدات بترتيب فصول الكتاب، كتيّب لكل فصل واختبار خروج، يعمل بلا إنترنت",
                onRequireActivation = callbacks.onRequireActivation
            )
        }
    }
    when (wadihVisibility) {
        CourseCardVisibility.VISIBLE -> slots.add {
            WadihEntryCard(onClick = callbacks.onOpenWadih)
        }
        CourseCardVisibility.LOCKED -> slots.add {
            LockedCourseEntryCard(
                title = "كورس الواضح في طب الأطفال",
                subtitle = "الواضح في طب الأطفال التفاعلي — وحدات بترتيب فصول الكتاب، واختبار خروج، يعمل بلا إنترنت",
                onRequireActivation = callbacks.onRequireActivation
            )
        }
    }
}

/** One course card's entries state (1.2.80): VISIBLE renders
 * the normal entry card; LOCKED renders the display-only
 * locked card («يُفتح بالتفعيل») for a section hidden from
 * this account — never no card at all. */
internal enum class CourseCardVisibility { VISIBLE, LOCKED }

/** Whether the Davidson and Wadih course cards are VISIBLE or
 * LOCKED: each is VISIBLE when its access check grants
 * visibility for the signed-in account (owner-only while its
 * section switch is HIDDEN) and LOCKED otherwise — i.e. a
 * non-owner student with a HIDDEN switch sees the locked card,
 * never an empty gap. No gate logic changes: this only decides
 * which card renders. */
private fun libraryCourseVisibility(context: android.content.Context): Pair<CourseCardVisibility, CourseCardVisibility> {
    val email = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
    // Build 1.2.66 — the Davidson course's only entry: a card in
    // this list, present ONLY when DavidsonAccess grants
    // visibility for the signed-in account (owner-only while the
    // section switch is HIDDEN); otherwise the locked card.
    val davidsonVisibility =
        if (sy.medpro.watani.data.DavidsonAccess.isVisible(
                sy.medpro.watani.data.SectionSwitchStore.state(
                    context, sy.medpro.watani.data.SectionKey.DAVIDSON
                ),
                email
            )
        ) {
            CourseCardVisibility.VISIBLE
        } else {
            CourseCardVisibility.LOCKED
        }
    // Wadih (1.2.73-private): same owner-only visibility as
    // Davidson while its switch is HIDDEN.
    val wadihVisibility =
        if (sy.medpro.watani.data.WadihAccess.isVisible(
                sy.medpro.watani.data.SectionSwitchStore.state(
                    context, sy.medpro.watani.data.SectionKey.WADIH
                ),
                email
            )
        ) {
            CourseCardVisibility.VISIBLE
        } else {
            CourseCardVisibility.LOCKED
        }
    return davidsonVisibility to wadihVisibility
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
//
// 1.2.80: the card renders in the same filled-maroon treatment
// as the videos/courses/Davidson/Wadih entry cards — the white
// LibCard read as demoted beside them (UXAuditPro). Texts,
// counts and actions are verbatim the ui/concepts cards';
// only the surface changes (white → maroon, body text → white
// 0.85, small notes → white 0.85, «إلغاء» → gold, so every label
// stays readable on maroon). ConceptsScreens.kt is outside this
// keep the two in sync when either changes.
@Suppress("LongMethod") // the ConceptsEntryCard precedent in
// ConceptsScreens.kt: one card, one cohesive visual unit; its
// four branches are the card's complete display state.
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
        ConceptsCardKind.ENTRY -> MaroonConceptsCard(
            subtitle = "شرح المفاهيم الأهم في الدورات — ${conceptState.unitCount} موضوعًا في " +
                "${conceptState.subjectCount} مادة، مرتّبة بأسئلة البنك أولًا",
            onClick = { onNavigate(LibraryRoute.ConceptsSubjects) },
            showArrow = true,
            action = if (conceptState.updateAvailable) {
                {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.NewReleases,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (conceptState.serverCount != null &&
                                conceptState.serverCount > conceptState.unitCount
                            ) {
                                "أُضيفت مواضيع جديدة — صار المحتوى ${conceptState.serverCount} موضوعًا"
                            } else {
                                "توجد إضافة جديدة للمحتوى"
                            },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = panel.onDownloadClick,
                            enabled = !panel.downloading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldAccent,
                                contentColor = MaroonDeep
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                if (panel.downloading) "جارٍ التحديث..." else "حدّث الآن",
                                fontSize = 13.sp
                            )
                        }
                    }
                    if (panel.downloading) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { panel.progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = GoldAccent,
                            trackColor = Color.White.copy(alpha = 0.25f)
                        )
                    }
                }
            } else {
                null
            }
        )
        // مثبّتة وحديثة لكن صورها ناقصة (1.2.71):
        // البطاقة تفتح القسم كالمعتاد، وزرها
        // يستكمل الصور فقط بنفس مسار التحميل.
        ConceptsCardKind.COMPLETE_IMAGES -> MaroonConceptsCard(
            subtitle = "شرح المفاهيم الأهم في الدورات — ${conceptState.unitCount} موضوعًا. " +
                "صور الشرح غير مكتملة على الجهاز بعد.",
            onClick = { onNavigate(LibraryRoute.ConceptsSubjects) },
            showArrow = true,
            action = {
                Button(
                    onClick = panel.onDownloadClick,
                    enabled = !panel.downloading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldAccent,
                        contentColor = MaroonDeep
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (panel.downloading) "جارٍ استكمال الصور..." else "استكمال الصور", fontSize = 14.sp)
                }
                if (panel.downloading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { panel.progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = GoldAccent,
                        trackColor = Color.White.copy(alpha = 0.25f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (panel.imagesTotal > 0) {
                            Text(
                                "${panel.imagesDone}/${panel.imagesTotal}",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = { sy.medpro.watani.data.ConceptsPackManager.cancelDownload() }) {
                            Text("إلغاء", fontSize = 13.sp, color = GoldAccent)
                        }
                    }
                } else if (panel.imagesRemaining > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "بقيت ${panel.imagesRemaining} صورة — إعادة المحاولة تجلب الناقصة فقط.",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                } else if (panel.failed) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "تعذّر الاستكمال — تحقق من الاتصال وحاول مجددًا.",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        )
        // لا حزمة على الجهاز بعد لكن الخادم يعرضها:
        // بطاقة تحميل صريحة — التحميل مرة واحدة ثم
        // يعمل القسم بلا إنترنت.
        ConceptsCardKind.DOWNLOAD -> MaroonConceptsCard(
            subtitle = "شرح المفاهيم الأهم في الدورات — ${conceptState.serverCount ?: 0} موضوعًا. " +
                "حمّلها مرة واحدة وادرسها بعدها بلا إنترنت.",
            onClick = null,
            showArrow = false,
            action = {
                Button(
                    onClick = panel.onDownloadClick,
                    enabled = !panel.downloading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldAccent,
                        contentColor = MaroonDeep
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (panel.downloading) {
                            "جارٍ تحميل المواضيع..."
                        } else {
                            "تحميل المواضيع (${conceptState.serverCount ?: 0})"
                        },
                        fontSize = 14.sp
                    )
                }
                if (panel.downloading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { panel.progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = GoldAccent,
                        trackColor = Color.White.copy(alpha = 0.25f)
                    )
                }
                if (panel.failed && !panel.downloading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "تعذّر التحميل — تحقق من الاتصال وحاول مجددًا.",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        )
        // لا حزمة وتعذّر فحص الخادم نفسه: بطاقة
        // صريحة بإعادة الفحص — لا اختفاء صامت.
        ConceptsCardKind.UNVERIFIED -> MaroonConceptsCard(
            subtitle = "شرح المفاهيم الأهم في الدورات — تعذّر التحقق من توفر المواضيع حاليًا. " +
                "تحقق من الاتصال وأعد المحاولة.",
            onClick = null,
            showArrow = false,
            action = {
                Button(
                    onClick = onRetryCheck,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldAccent,
                        contentColor = MaroonDeep
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("إعادة التحقق", fontSize = 14.sp)
                }
            }
        )
    }
}

/** The «ادرس مع ميد برو» card shell in the entries' maroon
 * treatment (1.2.80): deep-maroon card, gold School icon, white
 * title, white 0.85 subtitle, optional gold arrow, optional
 * action slot below. [onClick] null = a display-only card with
 * no navigation affordance. */
@Composable
private fun MaroonConceptsCard(
    subtitle: String,
    onClick: (() -> Unit)?,
    showArrow: Boolean,
    action: (@Composable () -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        elevation = CardDefaults.cardElevation(2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.School,
                    contentDescription = null,
                    tint = GoldAccent,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "ادرس مع ميد برو",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        subtitle,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        lineHeight = 17.sp
                    )
                }
                if (showArrow) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = GoldAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            if (action != null) {
                Spacer(modifier = Modifier.height(12.dp))
                action()
            }
        }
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

/** The entries list's tail (1.2.80): fills the empty half below
 * the cards with the library totals — videos, subjects and
 * booklets from the envelope already on screen, plus the
 * concepts counts once the pack state has loaded — and, when
 * the student has not read anything today, a clear empty state
 * with a nudge. No new data source and no navigation: the
 * totals are orientation, the nudge is text only. The
 * maroon-gradient card + gold rule are the library's light
 * visual signature, from theme colours only (MaroonBrush,
 * GoldSoft, GoldBrush) — no new colour, no double frame. */
@Composable
internal fun LibraryEntriesTail(
    subjectsWithVideos: List<LibrarySubject>,
    conceptState: ConceptUnitsState,
    todayStats: ReadingStats.TodayStats
) {
    val totalVideos = subjectsWithVideos.sumOf { it.videos?.size ?: 0 }
    val totalBooklets = subjectsWithVideos.flatMap { it.videos.orEmpty() }.bookletPaths().size
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "مكتبتك في لمحة",
            fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 16.5.sp, color = libHeading()
        )
        Box(Modifier.size(width = 28.dp, height = 3.dp).clip(RoundedCornerShape(99.dp)).background(LibColors.GoldBrush))
        LibraryAtAGlanceCard(
            totalVideos = totalVideos,
            subjectsCount = subjectsWithVideos.size,
            totalBooklets = totalBooklets,
            conceptState = conceptState
        )
        if (todayStats.pages == 0 && todayStats.minutes == 0) {
            LibCard(modifier = Modifier.fillMaxWidth(), radius = 20.dp) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(libGoldTint()),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.LibraryBooks, contentDescription = null,
                            tint = libGoldText(), modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "لم تبدأ القراءة اليوم بعد",
                            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                            fontSize = 15.sp, color = libInk(), lineHeight = 21.sp
                        )
                        Text(
                            "افتح فيديو أو موضوعًا من «ادرس مع ميد برو» — وستظهر قراءتك هنا.",
                            fontFamily = NotoSansArabicFontFamily,
                            fontSize = 12.5.sp, color = libMutedStrong()
                        )
                    }
                }
            }
        }
    }
}

/** The «مكتبتك في لمحة» totals card: the maroon-gradient +
 * gold-numbers signature, in the subjects-summary card's
 * language (MaroonBrush, GoldSoft numbers). */
@Composable
private fun LibraryAtAGlanceCard(
    totalVideos: Int,
    subjectsCount: Int,
    totalBooklets: Int,
    conceptState: ConceptUnitsState
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(24.dp), clip = false)
            .clip(RoundedCornerShape(24.dp))
            .background(LibColors.MaroonBrush)
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SummaryStat(totalVideos.toString(), "فيديو", Modifier.weight(1f))
                Box(
                    Modifier
                        .width(1.dp).height(38.dp)
                        .background(Color.White.copy(alpha = 0.18f))
                )
                SummaryStat(subjectsCount.toString(), "مادة", Modifier.weight(1f))
                Box(
                    Modifier
                        .width(1.dp).height(38.dp)
                        .background(Color.White.copy(alpha = 0.18f))
                )
                SummaryStat(totalBooklets.toString(), "كتيّبًا", Modifier.weight(1f))
            }
            if (conceptState.loaded) {
                Text(
                    "«ادرس مع ميد برو»: ${conceptState.unitCount} موضوعًا في ${conceptState.subjectCount} مادة",
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
            }
        }
    }
}
