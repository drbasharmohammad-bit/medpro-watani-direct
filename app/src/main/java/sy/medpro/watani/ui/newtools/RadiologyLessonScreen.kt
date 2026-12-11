package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolsContent
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.theme.MaroonInk

/**
 * 1.2.83 — دروس القراءة المنهجية (radiology lessons 01–07).
 * A lesson is read, not played: title, zoomable image, and the
 * explanatory `body` (### headings, "- " bullets, **bold**).
 * No options, no points, no case progress — the back action
 * returns to the list. A lesson without `body` shows its
 * `reveal` text instead (older content shape).
 */

// Lesson typography (named so MagicNumber stays quiet).
private val LessonTitleSize = 20.sp
private val LessonIntroSize = 14.sp
private val LessonHeadingSize = 17.sp
private val LessonBodySize = 15.sp
private val LessonBodyLineHeight = 24.sp
private val LessonHintSize = 12.sp
private val LessonSourceSize = 11.sp
private const val BOLD_MARKER = "**"

/** Image loading state for one lesson (local file or on-demand download). */
private class LessonImageState(
    context: Context,
    private val lesson: ToolCaseDto,
    private val scope: CoroutineScope
) {
    private val repository = ToolsContentRepository(context)

    var file by mutableStateOf<File?>(null)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    fun load() {
        val image = lesson.image?.takeIf { !it.file.isNullOrBlank() } ?: return
        loading = true
        error = null
        scope.launch {
            val loaded = repository.imageFile(image)
            file = loaded
            loading = false
            if (loaded == null) {
                error = "الصورة غير متاحة دون اتصال — تحقق من الشبكة وحاول مجددًا"
            }
        }
    }
}

@Composable
fun RadiologyLessonScreen(
    context: Context,
    theme: NewToolTheme,
    lesson: ToolCaseDto,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val imageState = remember(lesson.id) { LessonImageState(context, lesson, scope) }

    LaunchedEffect(lesson.id) { imageState.load() }

    val bodyText = lesson.body?.takeIf { it.isNotBlank() } ?: lesson.reveal.orEmpty()
    ToolDarkScaffold(
        theme = theme,
        title = "درس رقم ${toolCaseNumber(lesson.number)}",
        points = 0,
        onBack = onBack,
        showPoints = false
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { LessonHeader(theme = theme, lesson = lesson) }
            if (!lesson.image?.file.isNullOrBlank()) {
                item {
                    LessonImageSlot(
                        theme = theme,
                        lesson = lesson,
                        file = imageState.file,
                        loading = imageState.loading,
                        error = imageState.error,
                        onRetry = { imageState.load() }
                    )
                }
            }
            item {
                LessonBodyCard(
                    theme = theme,
                    text = bodyText,
                    sourceLine = ToolsContent.partialSourceLine(lesson)
                )
            }
            item {
                Button(
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(text = "عودة إلى القائمة", color = MaroonInk, fontWeight = FontWeight.Bold)
                }
            }
            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
}

/** Lesson title + short intro above the image. */
@Composable
private fun LessonHeader(theme: NewToolTheme, lesson: ToolCaseDto) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = lesson.title ?: "",
            color = theme.onDark,
            fontWeight = FontWeight.Bold,
            fontSize = LessonTitleSize
        )
        val intro = lesson.intro?.trim().orEmpty()
        if (intro.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = intro, color = theme.mutedOnDark, fontSize = LessonIntroSize)
        }
    }
}

/**
 * The lesson image in the shared zoomable viewer — pinch, pan
 * and double-tap, with no tap marker (a lesson asks nothing).
 * Loading and offline-error states mirror the case viewer.
 */
@Composable
@Suppress("LongParameterList")
private fun LessonImageSlot(
    theme: NewToolTheme,
    lesson: ToolCaseDto,
    file: File?,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit
) {
    when {
        loading -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = theme.gold)
        }
        file != null -> Column(modifier = Modifier.fillMaxWidth()) {
            ZoomableViewer(
                theme = theme,
                file = file,
                aspect = imageAspect(lesson),
                overlay = TapOverlay(tap = null, hit = null, showHitZone = false),
                onTap = {}
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "قرصة للتكبير، سحب للتحريك، نقرة مزدوجة للتقريب",
                color = theme.mutedOnDark,
                fontSize = LessonHintSize
            )
        }
        else -> Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = error ?: "الصورة غير متاحة",
                color = theme.mutedOnDark,
                fontSize = LessonIntroSize
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = "إعادة تحميل الصورة", color = MaroonInk)
            }
        }
    }
}

/** The lesson body on a paper card: headings, bullets, short paragraphs. */
@Composable
private fun LessonBodyCard(theme: NewToolTheme, text: String, sourceLine: String?) {
    PaperCard(theme = theme) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val blocks = remember(text) { parseLessonBody(text) }
            if (blocks.isEmpty()) {
                Text(
                    text = "لا يوجد شرح لهذا الدرس بعد",
                    color = theme.paperText,
                    fontSize = LessonBodySize
                )
            }
            blocks.forEach { block -> LessonBlockView(theme = theme, block = block) }
            if (sourceLine != null) {
                Text(
                    text = sourceLine,
                    color = theme.mutedOnDark,
                    fontSize = LessonSourceSize,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun LessonBlockView(theme: NewToolTheme, block: LessonBlock) {
    when (block.kind) {
        LessonBlockKind.HEADING -> Text(
            text = lessonAnnotatedText(block.text),
            color = theme.accent,
            fontWeight = FontWeight.Bold,
            fontSize = LessonHeadingSize,
            modifier = Modifier.padding(top = 6.dp)
        )
        LessonBlockKind.BULLET -> Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "•",
                color = theme.gold,
                fontWeight = FontWeight.Bold,
                fontSize = LessonBodySize
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = lessonAnnotatedText(block.text),
                color = theme.paperText,
                fontSize = LessonBodySize,
                lineHeight = LessonBodyLineHeight,
                modifier = Modifier.weight(1f)
            )
        }
        LessonBlockKind.PARAGRAPH -> Text(
            text = lessonAnnotatedText(block.text),
            color = theme.paperText,
            fontSize = LessonBodySize,
            lineHeight = LessonBodyLineHeight
        )
    }
}

internal enum class LessonBlockKind { HEADING, BULLET, PARAGRAPH }

internal data class LessonBlock(val kind: LessonBlockKind, val text: String)

/**
 * Split a lesson body into renderable blocks: `###` lines are
 * headings, `- `/`•` lines are bullets, blank lines separate
 * paragraphs, and wrapped paragraph lines join with a space.
 */
internal fun parseLessonBody(body: String): List<LessonBlock> {
    val blocks = mutableListOf<LessonBlock>()
    val paragraph = StringBuilder()

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            blocks.add(LessonBlock(LessonBlockKind.PARAGRAPH, paragraph.toString()))
            paragraph.clear()
        }
    }

    for (rawLine in body.lines()) {
        val line = rawLine.trim()
        when {
            line.isEmpty() -> flushParagraph()
            line.startsWith("#") -> {
                flushParagraph()
                blocks.add(LessonBlock(LessonBlockKind.HEADING, line.trimStart('#').trim()))
            }
            line.startsWith("- ") || line.startsWith("•") -> {
                flushParagraph()
                blocks.add(LessonBlock(LessonBlockKind.BULLET, line.drop(1).trim()))
            }
            else -> {
                if (paragraph.isNotEmpty()) paragraph.append(' ')
                paragraph.append(line)
            }
        }
    }
    flushParagraph()
    return blocks.filter { it.text.isNotEmpty() }
}

/** Inline `**bold**` spans rendered bold; an unmatched marker is stripped. */
internal fun lessonAnnotatedText(text: String): AnnotatedString = buildAnnotatedString {
    var rest = text
    while (true) {
        val open = rest.indexOf(BOLD_MARKER)
        val close = if (open >= 0) {
            rest.indexOf(BOLD_MARKER, open + BOLD_MARKER.length)
        } else {
            -1
        }
        if (open < 0 || close < 0) {
            append(rest.replace(BOLD_MARKER, ""))
            break
        }
        append(rest.substring(0, open))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            append(rest.substring(open + BOLD_MARKER.length, close))
        }
        rest = rest.substring(close + BOLD_MARKER.length)
    }
}

/** Section title above the lessons / cases groups in the list. */
@Composable
internal fun CaseListSectionHeader(theme: NewToolTheme, title: String) {
    Text(
        text = title,
        color = theme.accent,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        modifier = Modifier.padding(top = 6.dp)
    )
}

/** One lesson card: number, title, short intro — no points, no solved state. */
@Composable
internal fun LessonListCard(
    theme: NewToolTheme,
    lesson: ToolCaseDto,
    onOpen: (ToolCaseDto) -> Unit
) {
    LibCard(
        onClick = { onOpen(lesson) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "درس رقم ${toolCaseNumber(lesson.number)}",
                color = theme.accent,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = lesson.title ?: "",
                color = theme.paperText,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = lessonPreview(lesson),
                fontSize = 12.sp,
                color = theme.mutedOnDark
            )
        }
    }
}

/**
 * Short lesson preview for its card: the intro when present,
 * otherwise the start of the body/reveal with the markdown-ish
 * markers (###, "- ", **) stripped so no symbols leak to the list.
 */
private fun lessonPreview(lesson: ToolCaseDto): String {
    val intro = lesson.intro?.trim().orEmpty()
    if (intro.isNotEmpty()) return intro.take(ToolPalette.IntroPreviewChars)
    val plain = (lesson.body ?: lesson.reveal).orEmpty()
        .lineSequence()
        .map { line -> line.trim().removePrefix("###").removePrefix("-").trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" ")
        .replace("**", "")
    return plain.take(ToolPalette.IntroPreviewChars)
}

