@file:Suppress(
    "MagicNumber", "LongParameterList", "LongMethod",
    "CyclomaticComplexMethod", "TooGenericExceptionCaught",
    "SwallowedException"
) // dashboard layout/geometry literals

package sy.medpro.watani.ui.library

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import java.io.File

/**
 * وضع تعديل الكتاب كله (1.2.90) بنموذج تطبيقات الملاحظات
 * الحقيقية (GoodNotes/Kilonotes): طبقة عرض/تحويل واحدة تملك
 * التكبير والتحريك، وطبقة حبر واحدة فوقها بإحداثيات صفحة،
 * ومستهلك لمس واحد فقط — إصبع واحد للأداة، إصبعان للتحريك
 * والتكبير أثناء التحرير، ولمسة الإصبع الثاني تلغي الضربة
 * الجارية. الصفحة كبيرة تملأ الشاشة ومحتواها الحقيقي ظاهر
 * دائماً: السطح يرسم صفحته بنفسه عبر [renderPageFast]/[renderPageFull] ولا يعتمد
 * على كاش القراءة (سبب الصفحة البيضاء بـ1.2.89: دخول التعديل
 * فكّ مؤثر إخلاء الكاش فأتلف صور الصفحات وبقيت صفحة بيضاء).
 * شريط أدوات صغير عائم واحد، وزر «تم — قراءة» واضح يحفظ
 * ويخرج بلا إلغاء وبلا فقدان حبر، وتنقل بين الصفحات داخل
 * التحرير نفسه.
 */

private val DashPaper = Color(0xFFFBF6EC)
internal val DashInkColors = listOf(
    Color(0xFF5E1224), Color(0xFF1D4ED8), Color(0xFF15803D),
    Color(0xFFDC2626), Color(0xFF111111), Color(0xFFC2A059)
)
internal val DashWidths = listOf(0.0022f, 0.004f, 0.007f)

internal class DashEditState {
    var tool by mutableStateOf(DashTool.PEN)
    var penType by mutableStateOf(DashPenType.FOUNTAIN)
    var color by mutableStateOf(DashInkColors.first())
    var widthFrac by mutableStateOf(DashWidths[1])
    var fingerprint by mutableStateOf<String?>(null)
    var transform by mutableStateOf(DashTransform())
    var live by mutableStateOf<DashStroke?>(null)
    var liveTick by mutableStateOf(0)
    var paperStyle by mutableStateOf(DashPaperStyle.DOTTED)
    var lassoRect by mutableStateOf<FloatArray?>(null)
    var spaceLineY by mutableStateOf<Float?>(null)
    val strokesByPage = mutableStateMapOf<Int, List<DashStroke>>()
    val undoByPage = mutableStateMapOf<Int, List<List<DashStroke>>>()
    val redoByPage = mutableStateMapOf<Int, List<List<DashStroke>>>()
}

/** Recycle [old] only when this surface rendered it: never the
 * shared reading-cache seed, never the bitmap just installed. */
private fun recycleOwned(old: Bitmap?, installed: Bitmap, seed: Bitmap?) {
    if (old == null || old === installed || old === seed) return
    if (!old.isRecycled) old.recycle()
}

@Composable
internal fun PdfDashboardEditSurface(
    pdfFile: File,
    title: String,
    initialPage: Int,
    initialBitmap: Bitmap? = null,
    totalPages: Int,
    pageAspectFor: (Int) -> Float,
    renderPageFast: suspend (Int) -> Bitmap?,
    renderPageFull: suspend (Int) -> Bitmap?,
    notesFor: (Int) -> List<String>,
    onClose: (Int) -> Unit,
    onOpenClassic: (Int) -> Unit = {},
    onTextSelect: (Int, DashPoint, DashPoint) -> Unit = { _, _, _ -> },
    onTapPage: (Int, DashPoint) -> Unit = { _, _ -> },
    onPageChange: (Int) -> Unit = {},
    onPagePainted: () -> Unit = {},
    textHighlightRectsFor: (Int) -> List<sy.medpro.watani.data.WordBox> = { emptyList() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(pdfFile.absolutePath) {
        DashEditState().also { it.tool = DashTool.HAND }
    }
    // One surface, two modes: READING is the first thing the
    // student sees (dotted dashboard, side page buttons, pinch/
    // pan, tap-a-word highlight); EDIT swaps only the toolbar.
    var editing by remember(pdfFile.absolutePath) { mutableStateOf(false) }
    // 1.2.95 true fullscreen (owner's order): hides the top
    // bar, side page buttons and the reading/edit toolbar in
    // BOTH modes; only a thin exit chip stays. The app scaffold
    // and system bars are already hidden for the reader's whole
    // lifetime by PdfViewerScreen.
    var fullscreen by remember(pdfFile.absolutePath) { mutableStateOf(false) }
    var page by remember(pdfFile.absolutePath) {
        mutableStateOf(initialPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0)))
    }
    var pageBitmap by remember(pdfFile.absolutePath) {
        mutableStateOf(initialBitmap)
    }
    var renderFailed by remember(pdfFile.absolutePath) { mutableStateOf(false) }
    var renderAttempt by remember(pdfFile.absolutePath) { mutableStateOf(0) }

    BackHandler {
        if (fullscreen) {
            fullscreen = false
        } else if (editing) {
            editing = false
            state.tool = DashTool.HAND
        } else {
            onClose(page)
        }
    }

    // Fingerprint once per book (not per page), off the main thread.
    LaunchedEffect(pdfFile.absolutePath) {
        state.fingerprint = withContext(Dispatchers.IO) {
            runCatching { PdfDashboardStore.fingerprint(pdfFile) }.getOrNull()
        }
    }

    // The edit surface renders its OWN page bitmap through the
    // reader's bounded pipeline — content is always the real
    // page, never a recycled reading-cache bitmap.
    LaunchedEffect(pdfFile.absolutePath, page, renderAttempt) {
        renderFailed = false
        // Two stages like reading: the fast paint lands first so
        // the real page is visible at once, then the full render
        // swaps in sharper — never a blank page while waiting.
        val targetPage = page
        val fast = try {
            renderPageFast(targetPage)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (targetPage != page) return@LaunchedEffect
        if (fast != null && !fast.isRecycled) {
            onPagePainted()
            val old = pageBitmap
            pageBitmap = fast
            recycleOwned(old, fast, initialBitmap)
        }
        val full = try {
            renderPageFull(targetPage)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (targetPage != page) return@LaunchedEffect
        if (full != null && !full.isRecycled) {
            val old = pageBitmap
            pageBitmap = full
            recycleOwned(old, full, initialBitmap)
        } else if (pageBitmap == null) {
            renderFailed = true
        }
    }
    DisposableEffect(pdfFile.absolutePath) {
        onDispose {
            pageBitmap?.let {
                if (it !== initialBitmap && !it.isRecycled) it.recycle()
            }
        }
    }

    // Ink for the current page, loaded once per page per session.
    LaunchedEffect(state.fingerprint, page) {
        val fp = state.fingerprint ?: return@LaunchedEffect
        if (state.strokesByPage[page] == null) {
            state.strokesByPage[page] = withContext(Dispatchers.IO) {
                PdfDashboardStore.load(context, fp, page)
            }
        }
    }

    // Ordered single-thread saves: two rapid strokes can never
    // land out of order and resurrect older ink (reader audit).
    val saveDispatcher = remember {
        Dispatchers.IO.limitedParallelism(1)
    }

    fun autosave(forPage: Int) {
        val fp = state.fingerprint ?: return
        val snapshot = state.strokesByPage[forPage].orEmpty()
        scope.launch(saveDispatcher) {
            PdfDashboardStore.save(context, fp, forPage, snapshot)
        }
    }

    fun commit(next: List<DashStroke>) {
        state.undoByPage[page] =
            state.undoByPage[page].orEmpty() + listOf(state.strokesByPage[page].orEmpty())
        state.redoByPage[page] = emptyList()
        state.strokesByPage[page] = next
        autosave(page)
    }

    fun goToPage(target: Int) {
        val clamped = target.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        if (clamped != page) {
            autosave(page)
            pageBitmap?.let {
                if (it !== initialBitmap && !it.isRecycled) it.recycle()
            }
            pageBitmap = null
            state.live = null
            state.transform = DashTransform()
            page = clamped
            onPageChange(clamped)
        }
    }

    var wasLandscape by remember(pdfFile.absolutePath) {
        mutableStateOf<Boolean?>(null)
    }
    Box(
        Modifier.fillMaxSize().background(DashPaper)
            .onSizeChanged { sz ->
                val land = sz.width > sz.height
                if (wasLandscape != null && wasLandscape != land) {
                    state.transform = DashTransform()
                }
                wasLandscape = land
            }
            .semantics {
                contentDescription = "داشبورد تعديل الصفحة $PDF_DASHBOARD_MARKER"
            }
    ) {
        DashCanvas(
            state = state,
            strokes = state.strokesByPage[page].orEmpty(),
            pageBitmap = pageBitmap,
            pageAspect = pageAspectFor(page),
            onCommit = ::commit,
            onLiveStrokes = { next -> state.strokesByPage[page] = next },
            reading = !editing,
            textHighlightRects = textHighlightRectsFor(page),
            onTextSelect = { s, e -> onTextSelect(page, s, e) },
            onTapPage = { p -> onTapPage(page, p) },
            onSwipeTurn = { dir -> goToPage(page + dir) },
            onEraseDone = { before ->
                state.undoByPage[page] =
                    state.undoByPage[page].orEmpty() + listOf(before)
                state.redoByPage[page] = emptyList()
                autosave(page)
            }
        )
        if (pageBitmap == null && !renderFailed) {
            CircularProgressIndicator(
                color = MaroonPrimary,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        if (renderFailed) {
            Column(
                Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "تعذّر رسم هذه الصفحة",
                    fontFamily = ThmanyahFontFamily, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, color = MaroonPrimary
                )
                Text(
                    "إعادة المحاولة",
                    Modifier.clip(RoundedCornerShape(50)).background(MaroonPrimary)
                        .clickable { renderAttempt++ }
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                    fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, color = Color.White
                )
            }
        }
        if (!fullscreen) DashTopBar(
            title = title,
            page = page,
            totalPages = totalPages,
            state = state,
            editing = editing,
            onDone = {
                if (editing) {
                    autosave(page)
                    editing = false
                    state.tool = DashTool.HAND
                } else {
                    onClose(page)
                }
            },
            onPrev = { goToPage(page - 1) },
            onNext = { goToPage(page + 1) }
        )
        // Big side page buttons (1.2.93): page turning without
        // hunting the small top arrows.
        if (!fullscreen) DashSideNavButton(
            label = "›", description = "الصفحة السابقة كبيرة",
            enabled = page > 0,
            modifier = Modifier.align(Alignment.CenterStart)
                .padding(start = 6.dp)
        ) { goToPage(page - 1) }
        if (!fullscreen) DashSideNavButton(
            label = "‹", description = "الصفحة التالية كبيرة",
            enabled = page < totalPages - 1,
            modifier = Modifier.align(Alignment.CenterEnd)
                .padding(end = 6.dp)
        ) { goToPage(page + 1) }
        if (fullscreen) {
            // Fullscreen keeps page turning (owner trapped with
            // no way to change pages): thin exit + counter on
            // top, thin prev/next at the sides, swipe also turns.
            Row(
                Modifier.align(Alignment.TopEnd).statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "صفحة ${page + 1} من $totalPages",
                    Modifier.clip(RoundedCornerShape(50))
                        .background(MaroonPrimary.copy(alpha = 0.85f))
                        .border(1.dp, GoldAccent, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .semantics { contentDescription = "رقم الصفحة بملء الشاشة" },
                    fontFamily = ThmanyahFontFamily, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, color = Color.White,
                    maxLines = 1
                )
                Text(
                    "خروج من ملء الشاشة",
                    Modifier.clip(RoundedCornerShape(50))
                        .background(MaroonPrimary.copy(alpha = 0.85f))
                        .border(1.dp, GoldAccent, RoundedCornerShape(50))
                        .clickable { fullscreen = false }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .semantics { contentDescription = "خروج من ملء الشاشة" },
                    fontFamily = ThmanyahFontFamily, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, color = Color.White,
                    maxLines = 1
                )
            }
            DashSideNavButton(
                label = "›", description = "الصفحة السابقة بملء الشاشة",
                enabled = page > 0,
                modifier = Modifier.align(Alignment.CenterStart)
                    .padding(start = 6.dp)
            ) { goToPage(page - 1) }
            DashSideNavButton(
                label = "‹", description = "الصفحة التالية بملء الشاشة",
                enabled = page < totalPages - 1,
                modifier = Modifier.align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
            ) { goToPage(page + 1) }
        } else if (!editing) {
            DashReadingBar(
                selecting = state.tool == DashTool.TEXT_SELECT,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                onEdit = { editing = true; state.tool = DashTool.PEN },
                onToggleSelect = {
                    state.tool = if (state.tool == DashTool.TEXT_SELECT) {
                        DashTool.HAND
                    } else {
                        DashTool.TEXT_SELECT
                    }
                },
                onClassic = { onOpenClassic(page) },
                onFullscreen = { state.transform = DashTransform(); fullscreen = true }
            )
        } else DashFloatingToolbar(
            state = state,
            modifier = Modifier.align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            onUndo = {
                val prev = state.undoByPage[page]?.lastOrNull()
                if (prev != null) {
                    state.redoByPage[page] = state.redoByPage[page].orEmpty() +
                        listOf(state.strokesByPage[page].orEmpty())
                    state.undoByPage[page] = state.undoByPage[page].orEmpty().dropLast(1)
                    state.strokesByPage[page] = prev
                    autosave(page)
                }
            },
            onRedo = {
                val next = state.redoByPage[page]?.lastOrNull()
                if (next != null) {
                    state.undoByPage[page] = state.undoByPage[page].orEmpty() +
                        listOf(state.strokesByPage[page].orEmpty())
                    state.redoByPage[page] = state.redoByPage[page].orEmpty().dropLast(1)
                    state.strokesByPage[page] = next
                    autosave(page)
                }
            },
            onResetView = { state.transform = DashTransform() },
            onFullscreen = { state.transform = DashTransform(); fullscreen = true },
            onSave = {
                if (state.fingerprint == null) {
                    Toast.makeText(
                        context, "جهّز الملف أولًا ثم احفظ",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    state.strokesByPage.keys.forEach { autosave(it) }
                    autosave(page)
                    Toast.makeText(
                        context, "انحفظت تعديلاتك على الجهاز",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onExport = {
                val fp = state.fingerprint
                if (fp == null) {
                    Toast.makeText(context, "جهّز الملف أولًا ثم صدّر", Toast.LENGTH_SHORT).show()
                } else {
                    val inkSnapshot = state.strokesByPage.toMap()
                    scope.launch {
                        val file = withContext(Dispatchers.IO) {
                            // Flush the newest ink BEFORE exporting —
                            // the exporter reads the store, so an
                            // async autosave could lose the last
                            // stroke from the exported file.
                            inkSnapshot.forEach { (pg, strokes) ->
                                PdfDashboardStore.save(context, fp, pg, strokes)
                            }
                            PdfDashboardExport.export(context, pdfFile, title, fp, notesFor)
                        }
                        if (file != null) {
                            PdfDashboardExport.share(context, file)
                        } else {
                            Toast.makeText(
                                context,
                                "تعذّر التصدير — الملف مقفل أو تالف",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun DashTopBar(
    title: String,
    page: Int,
    totalPages: Int,
    state: DashEditState,
    editing: Boolean = true,
    onDone: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    // Quantised zoom % read in THIS composition only: pinch/pan
    // never recomposes the whole edit surface (smoothness fix).
    val scalePct by remember {
        androidx.compose.runtime.derivedStateOf {
            (state.transform.scale * 20).toInt() * 5
        }
    }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            if (editing) "✓ تم — قراءة" else "رجوع",
            Modifier.clip(RoundedCornerShape(50)).background(MaroonPrimary)
                .border(1.dp, GoldAccent, RoundedCornerShape(50))
                .clickable { onDone() }
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .semantics { contentDescription = "تم الخروج من التحرير إلى القراءة" },
            fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
            fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1
        )
        // «داشبورد» lives in the small top bar (owner's order),
        // never as an element over the page face.
        Text(
            "داشبورد",
            Modifier.clip(RoundedCornerShape(50))
                .background(GoldAccent)
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .semantics { contentDescription = "داشبورد" },
            fontFamily = ThmanyahFontFamily, fontSize = 12.sp,
            fontWeight = FontWeight.Bold, color = MaroonPrimary,
            maxLines = 1
        )
        Column(Modifier.weight(1f)) {
            Text(
                title, fontFamily = ThmanyahFontFamily, fontSize = 15.sp,
                fontWeight = FontWeight.Bold, color = MaroonPrimary, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                "صفحة ${page + 1} من $totalPages — " +
                    (if (editing) {
                        "إصبع للكتابة وإصبعان للتحريك والتكبير"
                    } else {
                        "إصبعان للتقريب والتحريك، واضغط كلمة لتظليلها"
                    }) +
                    if (scalePct != 100) {
                        " — $scalePct٪"
                    } else {
                        ""
                    },
                fontFamily = ThmanyahFontFamily, fontSize = 11.sp,
                color = MaroonPrimary.copy(alpha = 0.7f), maxLines = 1
            )
        }
        DashNavButton("›", "الصفحة السابقة", onPrev)
        DashNavButton("‹", "الصفحة التالية", onNext)
    }
}

@Composable
private fun DashNavButton(label: String, description: String, onClick: () -> Unit) {
    Text(
        label,
        Modifier.size(38.dp).clip(CircleShape).background(Color.White)
            .border(1.dp, GoldAccent, CircleShape)
            .clickable { onClick() }
            .padding(top = 4.dp)
            .semantics { contentDescription = description },
        fontFamily = ThmanyahFontFamily, fontSize = 20.sp,
        fontWeight = FontWeight.Bold, color = MaroonPrimary,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

@Composable
private fun DashSideNavButton(
    label: String,
    description: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Text(
        label,
        modifier.size(48.dp).clip(CircleShape)
            .background(
                if (enabled) MaroonPrimary else MaroonPrimary.copy(alpha = 0.25f)
            )
            .border(1.dp, GoldAccent, CircleShape)
            .clickable(enabled = enabled) { onClick() }
            .padding(top = 6.dp)
            .semantics { contentDescription = description },
        fontFamily = ThmanyahFontFamily, fontSize = 26.sp,
        fontWeight = FontWeight.Bold, color = Color.White,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

/** Small edge toolbar for reading: edit, text-select, classic
 * tools. Never a floating button over the page centre. */
@Composable
private fun DashReadingBar(
    selecting: Boolean,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit,
    onToggleSelect: () -> Unit,
    onClassic: () -> Unit,
    onFullscreen: () -> Unit = {}
) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(MaroonPrimary)
            .border(1.dp, GoldAccent, RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        DashReadingButton("✎ تعديل", false, onEdit)
        DashReadingButton(
            if (selecting) "تظليل نص ✓" else "تظليل نص",
            selecting, onToggleSelect
        )
        DashReadingButton("أدوات القراءة", false, onClassic)
        DashReadingButton("⛶ ملء الشاشة", false, onFullscreen)
    }
}

@Composable
private fun DashReadingButton(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        label,
        Modifier.clip(RoundedCornerShape(50))
            .background(if (active) GoldAccent else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp)
            .semantics { contentDescription = label },
        fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = if (active) MaroonPrimary else Color.White, maxLines = 1
    )
}
