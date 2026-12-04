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
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import sy.medpro.watani.R
import sy.medpro.watani.data.SupportMessage
import sy.medpro.watani.data.SupportMessages
import java.io.File
import java.io.FileOutputStream

/**
 * Support-tip share card (build 1.2.11, the doctor's order — share the
 * home support message as a beautiful image). Same visual identity and
 * template geometry as the approved question share card
 * ([ShareCardRenderer], 1080x1350): warm ivory background with faint
 * gold corner decoration, full-width dark-maroon header band
 * "Med Pro" with the gold medical plus, the tip's category as a
 * gold pill, the message text in Thmanyah (Noto Sans Arabic fallback) laid out
 * ONLY with StaticLayout (real Arabic shaping + RTL), and the gold
 * gradient footer carrying "t.me/medprowatain". The text is vertically
 * centred in the body area; font steps down until it fits, and — as a
 * last resort — truncates with "…" rather than spilling over the
 * footer (same documented behaviour as the question card).
 */
object TipCardRenderer {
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
private const val HEADER_BOTTOM_GAP_PX = 56f
private const val BODY_BOTTOM_GAP_PX = 56f
private const val DIVIDER_HEIGHT_PX = 26f
private const val DIVIDER_THICKNESS_PX = 7f
private const val DIVIDER_DASH_PX = 3.5f
private const val FOOTER_RULE_WIDTH_PX = 120f
private const val TIP_TEXT_SIZE_HUGE_PX = 52f
private const val TIP_TEXT_SIZE_LARGE_PX = 46f
private const val TIP_TEXT_SIZE_MEDIUM_PX = 40f
private const val TIP_TEXT_SIZE_SMALL_PX = 34f
private const val FOOTER_TITLE_SIZE_PX = 46f
private const val FOOTER_TEXT_SIZE_PX = 33f
private const val FOOTER_TOP_GAP_PX = 22f
private const val FOOTER_TEXT_GAP_PX = 8f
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


    private fun loadTypeface(context: Context, resId: Int): Typeface? =
        try { ResourcesCompat.getFont(context, resId) } catch (_: Exception) { null }

    private fun fonts(context: Context): Pair<Typeface, Typeface> {
        val regular = loadTypeface(context, R.font.thmanyahsans_regular)
            ?: loadTypeface(context, R.font.noto_sans_arabic_regular)
            ?: Typeface.SANS_SERIF
        val bold = loadTypeface(context, R.font.thmanyahsans_bold)
            ?: loadTypeface(context, R.font.noto_sans_arabic_regular)
            ?: Typeface.SANS_SERIF
        return regular to bold
    }

    private fun textPaint(typeface: Typeface, size: Float, color: Int, bold: Boolean = false): TextPaint {
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = if (bold) Typeface.create(typeface, Typeface.BOLD) else typeface
            textSize = size
            this.color = color
        }
    }

    private fun layout(text: String, paint: TextPaint, width: Int, lineSpacing: Float = 1.5f): StaticLayout {
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(0f, lineSpacing)
            .setIncludePad(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            builder.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
        }
        return builder.build()
    }

    fun render(context: Context, message: SupportMessage): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val (regular, bold) = fonts(context)
        val contentWidth = WIDTH - (PADDING * 2).toInt()

        // ---- background + faint gold corner decoration ----
        canvas.drawColor(IVORY)
        drawDecoration(canvas)

        drawHeader(canvas, bold, message)
        drawBody(canvas, bold, message, contentWidth)
        drawFooter(canvas, regular, bold, contentWidth)

        return bitmap
    }

    /** Header band (identical to the question card): maroon band,
     * gold plus, brand, and the category pill under the brand. */
    private fun drawHeader(canvas: Canvas, bold: Typeface, message: SupportMessage) {
        // ---- header band (identical to the question card) ----
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MAROON }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEADER_H, headerPaint)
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
        // category pill: gold capsule, maroon text, under the brand
        val pillPaint = textPaint(bold, PILL_TEXT_SIZE_PX, MAROON_DARK, bold = true)
        val pillText = SupportMessages.categoryTitle(message.categoryId).ifBlank { "رسائل دعم وطمأنينة" }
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

    /** Body: the largest size step that fits, vertically centred,
     * with the gold divider above the text. */
    private fun drawBody(canvas: Canvas, bold: Typeface, message: SupportMessage, contentWidth: Int) {
        // ---- body: largest size step that fits, vertically centred ----
        val bodyTop = HEADER_H + HEADER_BOTTOM_GAP_PX
        val bodyBottom = HEIGHT - FOOTER_H - BODY_BOTTOM_GAP_PX
        val available = (bodyBottom - bodyTop).toInt()
        val dividerH = DIVIDER_HEIGHT_PX // gold divider above the text + its spacing
        val steps = listOf(TIP_TEXT_SIZE_HUGE_PX, TIP_TEXT_SIZE_LARGE_PX, TIP_TEXT_SIZE_MEDIUM_PX, TIP_TEXT_SIZE_SMALL_PX)
        var text = message.text.trim()
        var chosen: StaticLayout? = null
        for (size in steps) {
            val l = layout(text, textPaint(bold, size, TEXT_DARK, bold = true), contentWidth)
            if (l.height + dividerH <= available) { chosen = l; break }
        }
        if (chosen == null) {
            val size = steps.last()
            var truncated = text
            var l = layout(truncated, textPaint(bold, size, TEXT_DARK, bold = true), contentWidth)
            while (l.height + dividerH > available && truncated.length > MIN_TRUNCATED_LENGTH_CHARS) {
                truncated = truncated.dropLast(TRUNCATION_STEP_CHARS).trimEnd() + "…"
                l = layout(truncated, textPaint(bold, size, TEXT_DARK, bold = true), contentWidth)
            }
            chosen = l
        }
        val textLayout = checkNotNull(chosen)
        val blockH = dividerH + textLayout.height
        var y = bodyTop + (available - blockH) / 2f
        // gold divider: short rounded bar at the RTL start (right side)
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
        canvas.drawRoundRect(
            RectF(WIDTH - PADDING - FOOTER_RULE_WIDTH_PX, y, WIDTH - PADDING, y + DIVIDER_THICKNESS_PX),
            DIVIDER_DASH_PX, DIVIDER_DASH_PX, dividerPaint
        )
        y += dividerH
        canvas.save()
        canvas.translate(PADDING, y)
        textLayout.draw(canvas)
        canvas.restore()
    }

    /** Footer band: gold gradient (same as the question card). */
    private fun drawFooter(canvas: Canvas, regular: Typeface, bold: Typeface, contentWidth: Int) {
        // ---- footer band: gold gradient (same as the question card) ----
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, HEIGHT - FOOTER_H, WIDTH.toFloat(), HEIGHT.toFloat(),
                GOLD, GOLD_DARK, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, HEIGHT - FOOTER_H, WIDTH.toFloat(), HEIGHT.toFloat(), footerPaint)
        val footerTitle = layout(
            "المزيد من رسائل الدعم والتحفيز بالتطبيق",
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

    /** Very faint gold geometry: identical to the question card. */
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
     * Saves the tip card PNG into cacheDir/share_images and returns the
     * file. Same F-15 discipline as the question card: one FIXED file
     * name, overwritten on every share; legacy timestamped tip cards
     * are swept so the folder stays bounded.
     */
    fun saveToCache(context: Context, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "share_images")
        if (!dir.exists()) dir.mkdirs()
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith("tip_card_") && f.name != "tip_card.png") {
                try { f.delete() } catch (_: Exception) { }
            }
        }
        val file = File(dir, "tip_card.png")
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY_PERCENT, out) }
        return file
    }
}
