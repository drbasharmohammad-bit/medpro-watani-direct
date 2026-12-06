package sy.medpro.watani.ui.girls

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import sy.medpro.watani.R
import java.io.File
import java.io.FileOutputStream

/**
 * Girls motivational share-card renderer (1.2.75): a 1080×1920 story
 * card, calm and simple per the owner's direction — one flat family
 * background, the phrase centred in the middle (at most 3 lines, the
 * size steps down until it fits), and the app's QR code small in a
 * white rounded square at the bottom: bottom-LEFT for Arabic phrases,
 * bottom-RIGHT for English ones, with "Med Pro" beneath it.
 *
 * Follows [sy.medpro.watani.ui.share.ShareCardRenderer]: real Arabic
 * shaping via StaticLayout (strings are never reversed by hand), font
 * loading with fallback, and a single fixed cache file overwritten on
 * every share.
 *
 * The QR payload is the canonical latest-APK URL from the bot runbook
 * (watani-content/pages.dev/apk/watani-latest.apk) — a stable address
 * that always serves the newest build, so the code never goes stale.
 * It is generated on-device by [QrCodeEncoder]; no network, no image
 * download.
 */
object GirlsCardRenderer {
    const val WIDTH = 1080
    const val HEIGHT = 1920

    /** The stable latest-APK address the QR code encodes. */
    const val APP_DOWNLOAD_URL = "https://watani-content.pages.dev/apk/watani-latest.apk"

    private const val PNG_QUALITY_PERCENT = 100
    private const val SIDE_PADDING_PX = 96f
    private const val PHRASE_CENTER_Y_PX = 820f
    private const val PHRASE_SIZE_LARGE_PX = 96f
    private const val PHRASE_SIZE_MEDIUM_PX = 80f
    private const val PHRASE_SIZE_SMALL_PX = 66f
    private const val PHRASE_MAX_LINES = 3
    private const val PHRASE_LINE_SPACING = 1.35f
    private const val QR_BOX_SIZE_PX = 240f
    private const val QR_BOX_CORNER_PX = 24f
    private const val QR_EDGE_MARGIN_PX = 64f
    private const val QR_QUIET_MODULES = 4
    private const val BRAND_TEXT_SIZE_PX = 30f
    private const val BRAND_GAP_PX = 16f

    /** The thin gold line under the phrase (v3 calm/simple previews:
     * 120px wide, 2px high, 56px below the phrase, in the family
     * accent colour, centred). */
    private const val DIVIDER_WIDTH_PX = 120f
    private const val DIVIDER_HEIGHT_PX = 2f
    private const val DIVIDER_GAP_PX = 56f
    private const val DIVIDER_CORNER_PX = 2f

    /** Arabic phrase: Thmanyah Serif Display Black first, then its
     * Regular cut, then Thmanyah Sans Bold, then Noto Sans Arabic. */
    private fun arabicTypeface(context: Context): Typeface {
        return loadTypeface(context, R.font.thmanyahserifdisplay_black)
            ?: loadTypeface(context, R.font.thmanyahserifdisplay_regular)
            ?: loadTypeface(context, R.font.thmanyahsans_bold)
            ?: loadTypeface(context, R.font.noto_sans_arabic_regular)
            ?: Typeface.SANS_SERIF
    }

    /** English phrase: Playfair Display (the bundled Latin serif),
     * falling back to the platform serif. */
    private fun englishTypeface(context: Context): Typeface {
        return loadTypeface(context, R.font.playfairdisplay_regular)
            ?: Typeface.SERIF
    }

    private fun brandTypeface(context: Context): Typeface {
        return loadTypeface(context, R.font.thmanyahsans_bold)
            ?: Typeface.SANS_SERIF
    }

    fun render(context: Context, phrase: GirlsPhrase): Bitmap {
        val family = GirlsDesigns.familyForPhrase(phrase.id)
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(family.background.toArgb())

        val isArabic = phrase.language == GirlsPhraseLanguage.ARABIC
        val typeface = if (isArabic) arabicTypeface(context) else englishTypeface(context)
        val textColor = family.text.toArgb()
        val contentWidth = (WIDTH - SIDE_PADDING_PX * 2).toInt()
        val layout = choosePhraseLayout(phrase.text, typeface, textColor, contentWidth, isArabic)
        val phraseTop = PHRASE_CENTER_Y_PX - layout.height / 2f
        canvas.save()
        canvas.translate(SIDE_PADDING_PX, phraseTop)
        layout.draw(canvas)
        canvas.restore()
        drawDivider(canvas, phraseTop + layout.height, family.accent.toArgb())

        drawQrBlock(canvas, context, family.text.toArgb(), isArabic)
        return bitmap
    }

    /** The largest size step whose layout fits in [PHRASE_MAX_LINES]. */
    private fun choosePhraseLayout(
        text: String,
        typeface: Typeface,
        textColor: Int,
        contentWidth: Int,
        isArabic: Boolean
    ): StaticLayout {
        for (size in listOf(PHRASE_SIZE_LARGE_PX, PHRASE_SIZE_MEDIUM_PX, PHRASE_SIZE_SMALL_PX)) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                textSize = size
                color = textColor
            }
            val layout = phraseLayout(text, paint, contentWidth, isArabic)
            if (layout.lineCount <= PHRASE_MAX_LINES) return layout
        }
        val smallPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = PHRASE_SIZE_SMALL_PX
            color = textColor
        }
        return phraseLayout(text, smallPaint, contentWidth, isArabic)
    }

    private fun phraseLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        isArabic: Boolean
    ): StaticLayout {
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(
                if (isArabic) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
            )
            .setLineSpacing(0f, PHRASE_LINE_SPACING)
            .setIncludePad(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            builder.setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
        }
        return builder.build()
    }

    /**
     * The thin gold line under the phrase: centred, in the family
     * accent colour (each v3 preview uses its own family's accent).
     */
    private fun drawDivider(canvas: Canvas, phraseBottom: Float, accentColor: Int) {
        val top = phraseBottom + DIVIDER_GAP_PX
        val left = (WIDTH - DIVIDER_WIDTH_PX) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        canvas.drawRoundRect(
            RectF(left, top, left + DIVIDER_WIDTH_PX, top + DIVIDER_HEIGHT_PX),
            DIVIDER_CORNER_PX, DIVIDER_CORNER_PX, paint
        )
    }

    /**
     * The QR block: white rounded square with the on-device QR code
     * (quiet zone included), "Med Pro" beneath it in the family text
     * colour. Arabic cards: bottom-left. English cards: bottom-right.
     */
    private fun drawQrBlock(canvas: Canvas, context: Context, brandColor: Int, isArabic: Boolean) {
        val matrix = QrCodeEncoder.encode(APP_DOWNLOAD_URL) ?: return
        val boxTop = HEIGHT - QR_EDGE_MARGIN_PX - BRAND_TEXT_SIZE_PX - BRAND_GAP_PX - QR_BOX_SIZE_PX
        val boxLeft = if (isArabic) {
            QR_EDGE_MARGIN_PX
        } else {
            WIDTH - QR_EDGE_MARGIN_PX - QR_BOX_SIZE_PX
        }
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(
            RectF(boxLeft, boxTop, boxLeft + QR_BOX_SIZE_PX, boxTop + QR_BOX_SIZE_PX),
            QR_BOX_CORNER_PX, QR_BOX_CORNER_PX, boxPaint
        )
        val units = matrix.size + QR_QUIET_MODULES * 2
        val module = QR_BOX_SIZE_PX / units
        val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        for (row in 0 until matrix.size) {
            for (col in 0 until matrix.size) {
                if (!matrix.isDark(row, col)) continue
                val left = boxLeft + (col + QR_QUIET_MODULES) * module
                val top = boxTop + (row + QR_QUIET_MODULES) * module
                canvas.drawRect(left, top, left + module, top + module, darkPaint)
            }
        }
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = brandTypeface(context)
            textSize = BRAND_TEXT_SIZE_PX
            color = brandColor
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "Med Pro",
            boxLeft + QR_BOX_SIZE_PX / 2f,
            boxTop + QR_BOX_SIZE_PX + BRAND_GAP_PX + BRAND_TEXT_SIZE_PX,
            brandPaint
        )
    }

    /**
     * Saves the card PNG into cacheDir/share_images and returns the
     * file — the same single-fixed-name rule as the question share
     * cards: one file, overwritten on every share, so the folder
     * never accumulates a PNG per share.
     */
    fun saveToCache(context: Context, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "share_images")
        if (!dir.exists()) dir.mkdirs()
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith("girls_card_") && f.name != "girls_card.png") {
                try {
                    f.delete()
                } catch (_: Exception) {
                    // Best-effort sweep of legacy timestamped files;
                    // a leftover file is harmless (cache dir).
                }
            }
        }
        val file = File(dir, "girls_card.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY_PERCENT, out)
        }
        return file
    }
}

private fun loadTypeface(context: Context, resId: Int): Typeface? =
    try {
        ResourcesCompat.getFont(context, resId)
    } catch (_: Exception) {
        null
    }
