package sy.medpro.watani.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import sy.medpro.watani.R
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.ShareLinks
import sy.medpro.watani.data.safeOptionTexts
import java.io.File
import java.io.FileOutputStream

/**
 * Share-card renderer (spec template, 1080x1350):
 * - warm ivory background #FBF7F2 with very faint gold geometric
 *   decoration in the corners (arcs + dots, low alpha),
 * - full-width dark-maroon header band: "Med Pro" in bold white,
 *   a tasteful gold medical plus, and the subject as a gold pill with
 *   maroon text,
 * - question in dark text (Thmanyah Sans; Noto Sans Arabic fallback), ~44px at
 *   1.35 line spacing, laid out ONLY with StaticLayout (real Arabic
 *   shaping + RTL — strings are never reversed by hand),
 * - each option in a white rounded card with a light maroon border and
 *   a maroon circular badge carrying the Arabic label,
 * - NO hint of the correct answer anywhere,
 * - gold gradient footer band (~150px): "الجواب والشرح الكامل بالتطبيق"
 *   in bold maroon + "t.me/medprowatain" smaller.
 *
 * Long questions: font sizes step down (question 44->36->30, options
 * 40->34->30) until everything fits; if it still overflows at the
 * smallest size, the question text is truncated with "…" (documented
 * behaviour) rather than letting content spill over the footer.
 */
/** The option-card draw inputs of [ShareCardRenderer] (batch 5.7
 * detekt cure: §3.1(P) parameter-object grouping for
 * drawShareOptions). */
private data class ShareOptionsSpec(
    val labels: List<String>,
    val oLayouts: List<StaticLayout>,
    val optionSize: Float,
    val startY: Float
)

object ShareCardRenderer {
    const val WIDTH = 1080
    const val HEIGHT = 1350

    private val IVORY = Color.parseColor("#FBF7F2")
    private val MAROON = Color.parseColor("#7A1F2B")
    private val MAROON_DARK = Color.parseColor("#52131C")
    private val GOLD = Color.parseColor("#D4AF37")
    private val GOLD_DARK = Color.parseColor("#A67C1E")
    private val TEXT_DARK = Color.parseColor("#2C1518")

    private const val PADDING = 64f
    private const val HEADER_H = 196f
    private const val FOOTER_H = 150f
// Wave5-C4: named design constants (values byte-identical to the literals replaced).
private const val PNG_QUALITY_PERCENT = 100
private const val PILL_TEXT_INSET_PX = 16
private const val TRUNCATION_STEP_CHARS = 16
private const val MIN_TRUNCATED_LENGTH_CHARS = 24
private const val PLUS_CENTER_X_PX = 108f
private const val PLUS_CENTER_Y_PX = 84f
private const val PLUS_ARM_HALF_WIDTH_PX = 13f
private const val PLUS_ARM_HALF_HEIGHT_PX = 42f
private const val PLUS_CORNER_RADIUS_PX = 8f
private const val LOGO_TEXT_SIZE_PX = 56f
private const val LOGO_AREA_WIDTH_PX = 190
private const val LOGO_TRANSLATE_X_PX = 190f
private const val LOGO_TRANSLATE_Y_PX = 34f
private const val PILL_TEXT_SIZE_PX = 34f
private const val PILL_WIDTH_PADDING_PX = 56f
private const val PILL_TOP_PX = 122f
private const val PILL_HEIGHT_PX = 52f
private const val PILL_CORNER_RADIUS_PX = 26f
private const val PILL_TEXT_START_INSET_PX = 8f
private const val PILL_TEXT_TOP_INSET_PX = 7f
private const val BODY_TOP_GAP_PX = 44f
private const val QUESTION_BOTTOM_GAP_PX = 36f
internal const val QUESTION_BOTTOM_GAP_INT_PX = 36
private const val QUESTION_TEXT_SIZE_LARGE_PX = 44f
private const val QUESTION_TEXT_SIZE_MEDIUM_PX = 36f
private const val QUESTION_TEXT_SIZE_SMALL_PX = 30f
private const val OPTION_TEXT_SIZE_LARGE_PX = 40f
private const val OPTION_TEXT_SIZE_MEDIUM_PX = 34f
private const val OPTION_TEXT_SIZE_SMALL_PX = 30f
private const val CARD_VERTICAL_PADDING_PX = 40f
internal const val CARD_VERTICAL_PADDING_INT_PX = 40
private const val CARD_CORNER_RADIUS_PX = 28f
private const val OPTION_TEXT_START_INSET_PX = 28f
private const val OPTION_TEXT_TOP_INSET_PX = 20f
private const val CARD_GAP_PX = 20f
internal const val CARD_GAP_INT_PX = 20
private const val BORDER_ALPHA = 46
private const val BORDER_STROKE_PX = 2.5f
private const val BADGE_CENTER_INSET_PX = 52f
private const val BADGE_RADIUS_PX = 31f
private const val OPTION_TEXT_SCALE = 0.92f
private const val OPTION_LETTER_BOX_SIZE_PX = 64
private const val TEXT_BASELINE_OFFSET_PX = 32f
private const val FOOTER_TITLE_SIZE_PX = 46f
private const val FOOTER_TEXT_SIZE_PX = 33f
private const val FOOTER_TOP_GAP_PX = 22f
private const val FOOTER_TEXT_GAP_PX = 8f
private const val TEXT_WIDTH_LOGO_RESERVE_PX = 56f
private const val WIDGET_TEXT_RESERVE_PX = 118f
private const val ARC_ALPHA = 20
private const val ARC_STROKE_PX = 3f
private const val ARC_RADIUS_SMALL_PX = 90f
private const val ARC_RADIUS_LARGE_PX = 210f
private const val ARC_START_ANGLE_DEGREES = 270f
private const val ARC_START_ANGLE_2_DEGREES = 90f
private const val ARC_SWEEP_ANGLE_DEGREES = 90f
private const val DOT_ALPHA = 26
private const val DOT_ROWS = 3
private const val DOT_COLS = 5
private const val DOT_GRID_ORIGIN_X_PX = 56f
private const val DOT_GRID_ORIGIN_Y_PX = 250f
private const val DOT_GRID_STEP_PX = 34f
private const val DOT_RADIUS_PX = 5f
private const val FOOTER_DOT_OFFSET_PX = 120f


    /** Thmanyah Sans first (regular + bold OTF in res/font); when the OTF
     * cannot be loaded on a device, fall back to the bundled Noto Sans Arabic. */
    private fun fonts(context: Context): Pair<Typeface, Typeface> {
        val regular = loadTypeface(context, R.font.thmanyahsans_regular)
            ?: loadTypeface(context, R.font.noto_sans_arabic_regular)
            ?: Typeface.SANS_SERIF
        val bold = loadTypeface(context, R.font.thmanyahsans_bold)
            ?: loadTypeface(context, R.font.noto_sans_arabic_regular)
            ?: Typeface.SANS_SERIF
        return regular to bold
    }


    fun render(context: Context, question: QuestionDto, subjectLabel: String): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val (regular, bold) = fonts(context)
        val contentWidth = WIDTH - (PADDING * 2).toInt()

        // ---- background + faint gold corner decoration ----
        canvas.drawColor(IVORY)
        drawDecoration(canvas)

        drawShareHeader(canvas, bold, subjectLabel)

        // ---- body: pick the largest size step that fits ----
        // Crash fix 1.2.75 (Bug 1): a null option element
        // injected by Moshi would crash the canvas text layout
        // (StaticLayout on a null string) — null -> "".
        val options = safeOptionTexts(question.options)
        val labels = options.indices.map { ShareLinks.optionLabel(question, it) }
        val bodyTop = HEADER_H + BODY_TOP_GAP_PX
        val bodyBottom = HEIGHT - FOOTER_H - QUESTION_BOTTOM_GAP_PX
        val available = (bodyBottom - bodyTop).toInt()

        var questionText = question.text?.trim().orEmpty()
        val (qLayout, oLayouts, sizes) = chooseShareLayouts(regular, questionText, options, contentWidth, available)
        val (_, optionSize) = sizes

        var y = bodyTop
        canvas.save()
        canvas.translate(PADDING, y)
        qLayout.draw(canvas)
        canvas.restore()
        y += qLayout.height + QUESTION_BOTTOM_GAP_PX

        drawShareOptions(canvas, bold, ShareOptionsSpec(labels, oLayouts, optionSize, y))

        drawShareFooter(canvas, regular, bold, contentWidth)

        return bitmap
    }

    /** The header band: maroon band, gold plus, brand and subject
     * pill (batch 5.7 extraction, verbatim). */
    private fun drawShareHeader(canvas: Canvas, bold: Typeface, subjectLabel: String) {
    // ---- header band ----
    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MAROON }
    canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEADER_H, headerPaint)
    // gold plus (medical cross), left side of the band
    val plusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
    val plusCx = PLUS_CENTER_X_PX
    val plusCy = PLUS_CENTER_Y_PX
    canvas.drawRoundRect(
        RectF(
            plusCx - PLUS_ARM_HALF_WIDTH_PX, plusCy - PLUS_ARM_HALF_HEIGHT_PX,
            plusCx + PLUS_ARM_HALF_WIDTH_PX, plusCy + PLUS_ARM_HALF_HEIGHT_PX
        ),
        PLUS_CORNER_RADIUS_PX, PLUS_CORNER_RADIUS_PX, plusPaint
    )
    canvas.drawRoundRect(
        RectF(
            plusCx - PLUS_ARM_HALF_HEIGHT_PX, plusCy - PLUS_ARM_HALF_WIDTH_PX,
            plusCx + PLUS_ARM_HALF_HEIGHT_PX, plusCy + PLUS_ARM_HALF_WIDTH_PX
        ),
        PLUS_CORNER_RADIUS_PX, PLUS_CORNER_RADIUS_PX, plusPaint
    )
    // brand (right-aligned, RTL start)
    val brandLayout = layout(
        "Med Pro",
        textPaint(bold, LOGO_TEXT_SIZE_PX, Color.WHITE, bold = true),
        (WIDTH - LOGO_AREA_WIDTH_PX - PADDING.toInt()),
        lineSpacing = 1.1f
    )
    canvas.save()
    canvas.translate(LOGO_TRANSLATE_X_PX, LOGO_TRANSLATE_Y_PX)
    brandLayout.draw(canvas)
    canvas.restore()
    // subject pill: gold capsule, maroon text, under the brand
    val pillPaint = textPaint(bold, PILL_TEXT_SIZE_PX, MAROON_DARK, bold = true)
    val pillText = subjectLabel.ifBlank { "بنك الأسئلة" }
    val pillTextWidth = pillPaint.measureText(pillText)
    val pillW = pillTextWidth + PILL_WIDTH_PADDING_PX
    val pillTop = PILL_TOP_PX
    val pillLeft = WIDTH - PADDING - pillW
    val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
    canvas.drawRoundRect(RectF(pillLeft, pillTop, pillLeft + pillW, pillTop + PILL_HEIGHT_PX), PILL_CORNER_RADIUS_PX, PILL_CORNER_RADIUS_PX, pillBg)
    val pillLayout = layout(pillText, pillPaint, pillW.toInt() - PILL_TEXT_INSET_PX, lineSpacing = 1.0f)
    canvas.save()
    canvas.translate(pillLeft + PILL_TEXT_START_INSET_PX, pillTop + PILL_TEXT_TOP_INSET_PX)
    pillLayout.draw(canvas)
    canvas.restore()
    }

    /** Picks the largest size step whose layouts fit the body,
     * truncating the question at the smallest step when needed
     * (batch 5.7 extraction, verbatim). */
    private fun chooseShareLayouts(
        regular: Typeface,
        questionTextIn: String,
        options: List<String>,
        contentWidth: Int,
        available: Int
    ): Triple<StaticLayout, List<StaticLayout>, Pair<Float, Float>> {
        var questionText = questionTextIn
    val steps = listOf(
        QUESTION_TEXT_SIZE_LARGE_PX to OPTION_TEXT_SIZE_LARGE_PX,
        QUESTION_TEXT_SIZE_MEDIUM_PX to OPTION_TEXT_SIZE_MEDIUM_PX,
        QUESTION_TEXT_SIZE_SMALL_PX to OPTION_TEXT_SIZE_SMALL_PX
    )
    var chosen: Triple<StaticLayout, List<StaticLayout>, Pair<Float, Float>>? = null
    for ((qSize, oSize) in steps) {
        val qLayout = layout(questionText, textPaint(regular, qSize, TEXT_DARK), contentWidth)
        val oLayouts = options.map { layout(it, textPaint(regular, oSize, TEXT_DARK), optionTextWidth()) }
        if (totalBodyHeight(qLayout, oLayouts) <= available) {
            chosen = Triple(qLayout, oLayouts, qSize to oSize)
            break
        }
    }
    if (chosen == null) {
        // Still overflowing at the smallest step: truncate the
        // question with "…" until it fits (documented behaviour).
        val (qSize, oSize) = steps.last()
        val oLayouts = options.map { layout(it, textPaint(regular, oSize, TEXT_DARK), optionTextWidth()) }
        var truncated = questionText
        var qLayout = layout(truncated, textPaint(regular, qSize, TEXT_DARK), contentWidth)
        while (totalBodyHeight(qLayout, oLayouts) > available && truncated.length > MIN_TRUNCATED_LENGTH_CHARS) {
            truncated = truncated.dropLast(TRUNCATION_STEP_CHARS).trimEnd() + "…"
            qLayout = layout(truncated, textPaint(regular, qSize, TEXT_DARK), contentWidth)
        }
        chosen = Triple(qLayout, oLayouts, qSize to oSize)
    }
        return chosen
    }

    /** The option cards (batch 5.7 extraction, verbatim). */
    private fun drawShareOptions(
        canvas: Canvas,
        bold: Typeface,
        spec: ShareOptionsSpec
    ) {
        var y = spec.startY
    // ---- option cards ----
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MAROON; alpha = BORDER_ALPHA; style = Paint.Style.STROKE; strokeWidth = BORDER_STROKE_PX
    }
    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MAROON }
    spec.oLayouts.forEachIndexed { i, _ ->
        val oLayout = spec.oLayouts[i]
        val cardH = oLayout.height + CARD_VERTICAL_PADDING_PX
        val rect = RectF(PADDING, y, WIDTH - PADDING, y + cardH)
        canvas.drawRoundRect(rect, CARD_CORNER_RADIUS_PX, CARD_CORNER_RADIUS_PX, cardPaint)
        canvas.drawRoundRect(rect, CARD_CORNER_RADIUS_PX, CARD_CORNER_RADIUS_PX, borderPaint)
        // badge circle at the RTL start (right side)
        val badgeCx = WIDTH - PADDING - BADGE_CENTER_INSET_PX
        val badgeCy = y + cardH / 2f
        canvas.drawCircle(badgeCx, badgeCy, BADGE_RADIUS_PX, badgePaint)
        val badgeLayout = layout(
            spec.labels[i],
            textPaint(bold, spec.optionSize * OPTION_TEXT_SCALE, Color.WHITE, bold = true),
            OPTION_LETTER_BOX_SIZE_PX,
            lineSpacing = 1.0f
        )
        canvas.save()
        canvas.translate(badgeCx - TEXT_BASELINE_OFFSET_PX, badgeCy - badgeLayout.height / 2f)
        badgeLayout.draw(canvas)
        canvas.restore()
        // option text, right-aligned block left of the badge
        canvas.save()
        canvas.translate(PADDING + OPTION_TEXT_START_INSET_PX, y + OPTION_TEXT_TOP_INSET_PX)
        oLayout.draw(canvas)
        canvas.restore()
        y += cardH + CARD_GAP_PX
    }
    }

    /** The footer band: gold gradient with title + handle (batch
     * 5.7 extraction, verbatim). */
    private fun drawShareFooter(canvas: Canvas, regular: Typeface, bold: Typeface, contentWidth: Int) {
    // ---- footer band: gold gradient ----
    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, HEIGHT - FOOTER_H, WIDTH.toFloat(), HEIGHT.toFloat(),
            GOLD, GOLD_DARK, Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, HEIGHT - FOOTER_H, WIDTH.toFloat(), HEIGHT.toFloat(), footerPaint)
    val footerTitle = layout(
        "الجواب والشرح الكامل بالتطبيق",
        textPaint(bold, FOOTER_TITLE_SIZE_PX, MAROON_DARK, bold = true),
        contentWidth,
        lineSpacing = 1.05f
    )
    canvas.save()
    canvas.translate(PADDING, HEIGHT - FOOTER_H + FOOTER_TOP_GAP_PX)
    footerTitle.draw(canvas)
    canvas.restore()
    val footerHandle = layout(
        "t.me/medprowatain",
        textPaint(regular, FOOTER_TEXT_SIZE_PX, MAROON_DARK),
        contentWidth,
        lineSpacing = 1.0f
    )
    canvas.save()
    canvas.translate(PADDING, HEIGHT - FOOTER_H + FOOTER_TOP_GAP_PX + footerTitle.height + FOOTER_TEXT_GAP_PX)
    footerHandle.draw(canvas)
    canvas.restore()
    }


    private fun optionTextWidth(): Int {
        // card width minus: card side padding (28+28), badge zone (~118)
        return (WIDTH - (PADDING * 2) - TEXT_WIDTH_LOGO_RESERVE_PX - WIDGET_TEXT_RESERVE_PX).toInt()
    }


    /** Very faint gold geometry: concentric arcs + dot grids in corners. */
    private fun drawDecoration(canvas: Canvas) {
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GOLD; alpha = ARC_ALPHA; style = Paint.Style.STROKE; strokeWidth = ARC_STROKE_PX
        }
        for (r in listOf(ARC_RADIUS_SMALL_PX, FOOTER_H, ARC_RADIUS_LARGE_PX)) {
            canvas.drawArc(RectF(-r, HEIGHT - FOOTER_H - r, r, HEIGHT - FOOTER_H + r), ARC_START_ANGLE_DEGREES, ARC_SWEEP_ANGLE_DEGREES, false, arcPaint)
            canvas.drawArc(RectF(WIDTH - r, -r, WIDTH + r, r), ARC_START_ANGLE_2_DEGREES, ARC_SWEEP_ANGLE_DEGREES, false, arcPaint)
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD; alpha = DOT_ALPHA }
        for (row in 0 until DOT_ROWS) {
            for (col in 0 until DOT_COLS) {
                canvas.drawCircle(DOT_GRID_ORIGIN_X_PX + col * DOT_GRID_STEP_PX, DOT_GRID_ORIGIN_Y_PX + row * DOT_GRID_STEP_PX, DOT_RADIUS_PX, dotPaint)
                canvas.drawCircle(
                WIDTH - DOT_GRID_ORIGIN_X_PX - col * DOT_GRID_STEP_PX,
                HEIGHT - FOOTER_H - FOOTER_DOT_OFFSET_PX + row * DOT_GRID_STEP_PX, DOT_RADIUS_PX, dotPaint
            )
            }
        }
    }

    /**
     * Saves the card PNG into cacheDir/share_images and returns the file.
     * F-15: a single FIXED file name, overwritten on every share — the
     * old timestamped names accumulated one PNG per share in the cache
     * forever. Legacy timestamped files from older builds are swept on
     * each save so the folder holds exactly one card.
     */
    fun saveToCache(context: Context, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "share_images")
        if (!dir.exists()) dir.mkdirs()
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith("question_card_") && f.name != "question_card.png") {
                try { f.delete() } catch (_: Exception) { }
            }
        }
        val file = File(dir, "question_card.png")
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY_PERCENT, out) }
        return file
    }
}

private fun loadTypeface(context: Context, resId: Int): Typeface? =
    try { ResourcesCompat.getFont(context, resId) } catch (_: Exception) { null }
private fun textPaint(typeface: Typeface, size: Float, color: Int, bold: Boolean = false): TextPaint {
    return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = if (bold) Typeface.create(typeface, Typeface.BOLD) else typeface
        textSize = size
        this.color = color
    }
}
private fun layout(text: String, paint: TextPaint, width: Int, lineSpacing: Float = 1.35f): StaticLayout {
    val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setTextDirection(TextDirectionHeuristics.RTL)
        .setLineSpacing(0f, lineSpacing)
        .setIncludePad(false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        // D-20 lint fix: setBreakStrategy's constant set is
        // LineBreaker's (Layout.BREAK_STRATEGY_* was the wrong
        // constant family — same int value, wrong type). The
        // LineBreaker constant is a compile-time inlined int,
        // so referencing it here loads no API-29 class on
        // older devices.
        builder.setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
    }
    return builder.build()
}
private fun totalBodyHeight(qLayout: StaticLayout, oLayouts: List<StaticLayout>): Int {
    var h = qLayout.height + ShareCardRenderer.QUESTION_BOTTOM_GAP_INT_PX
    oLayouts.forEach { h += it.height + ShareCardRenderer.CARD_VERTICAL_PADDING_INT_PX + ShareCardRenderer.CARD_GAP_INT_PX }
    return h
}
