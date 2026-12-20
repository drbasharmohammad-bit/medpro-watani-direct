@file:Suppress("MagicNumber", "LongParameterList", "LongMethod", "CyclomaticComplexMethod") // layout/geometry literals of the dashboard

package sy.medpro.watani.ui.library

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * تصدير الداشبورد (1.2.89): PDF جديد فيه كل صفحة بهامشها الموسع
 * وكتاباتها وملاحظات تظليلها — الأصل ما ينلمس أبداً، والملف
 * المصدَّر يفتح بأي قارئ خارجي (PDF قياسي من PdfDocument).
 * الصفحات بلا كتابات تخرج كما هي بهامشها أيضاً حتى يبقى الملف
 * متناسقاً؛ ملف كبير (مئات الصفحات) يُصدَّر صفحة صفحة بلا تحميل
 * الكل بالذاكرة.
 */
internal object PdfDashboardExport {
    // Expanded-margin geometry, shared with the edit surface: the
    // page sits centred with this fraction of page width on each
    // side and of page height above/below.
    const val MARGIN_X_FRAC = 0.38f
    const val MARGIN_Y_FRAC = 0.16f
    private const val RENDER_WIDTH_PX = 1240
    private const val NOTE_TEXT_PT = 11f
    private const val NOTE_LINE_PT = 15f
    private const val HIGHLIGHT_ALPHA = 90

    /**
     * Writes the exported PDF and returns it, or null on failure
     * (encrypted book PdfRenderer cannot open, IO error). [notesFor]
     * supplies the text-highlight notes of a page, drawn in the
     * bottom margin so they travel with the export.
     */
    fun export(
        context: Context,
        pdfFile: File,
        title: String,
        fingerprint: String,
        notesFor: (Int) -> List<String>
    ): File? = runCatching {
        val outDir = File(context.cacheDir, "dashboard_exports").apply { mkdirs() }
        val safeTitle = title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim()
            .ifBlank { "ملف" }
        val out = File(outDir, "$safeTitle - ملاحظاتي.pdf")
        val fd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(fd)
        val doc = PdfDocument()
        try {
            for (index in 0 until renderer.pageCount) {
                exportPage(context, renderer, doc, index, fingerprint, notesFor(index))
            }
            FileOutputStream(out).use { doc.writeTo(it) }
        } finally {
            doc.close()
            renderer.close()
            fd.close()
        }
        out.takeIf { it.isFile && it.length() > 0 }
    }.getOrNull()

    private fun exportPage(
        context: Context,
        renderer: PdfRenderer,
        doc: PdfDocument,
        index: Int,
        fingerprint: String,
        notes: List<String>
    ) {
        val page = renderer.openPage(index)
        try {
            val pageW = page.width.toFloat()
            val pageH = page.height.toFloat()
            val outW = (pageW * (1f + 2f * MARGIN_X_FRAC)).toInt()
            val outH = (pageH * (1f + 2f * MARGIN_Y_FRAC)).toInt()
            val info = PdfDocument.PageInfo.Builder(outW, outH, index + 1).create()
            val outPage = doc.startPage(info)
            val canvas = outPage.canvas
            canvas.drawColor(Color.rgb(0xFB, 0xF6, 0xEC))
            val originX = pageW * MARGIN_X_FRAC
            val originY = pageH * MARGIN_Y_FRAC
            drawPageBitmap(page, canvas, originX, originY, pageW, pageH)
            val strokes = PdfDashboardStore.load(context, fingerprint, index)
            drawStrokes(canvas, strokes, originX, originY, pageW, pageH)
            drawNotes(canvas, notes, originX, originY + pageH, pageW)
            doc.finishPage(outPage)
        } finally {
            page.close()
        }
    }

    private fun drawPageBitmap(
        page: PdfRenderer.Page,
        canvas: Canvas,
        originX: Float,
        originY: Float,
        pageW: Float,
        pageH: Float
    ) {
        val bitmap = Bitmap.createBitmap(
            RENDER_WIDTH_PX,
            (RENDER_WIDTH_PX * pageH / pageW).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        try {
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            canvas.drawBitmap(
                bitmap,
                Rect(0, 0, bitmap.width, bitmap.height),
                RectF(originX, originY, originX + pageW, originY + pageH),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
        } finally {
            bitmap.recycle()
        }
    }

    /** Ink drawing shared shape with the edit surface: pen strokes
     * are variable-width segments (pressure), highlight is a wide
     * translucent band, underline a straight rule, hide an opaque
     * maroon bar. */
    internal fun drawStrokes(
        canvas: Canvas,
        strokes: List<DashStroke>,
        originX: Float,
        originY: Float,
        pageW: Float,
        pageH: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (stroke in strokes) {
            when (stroke.tool) {
                DashTool.HIDE -> drawHideBar(canvas, stroke, originX, originY, pageW, pageH)
                DashTool.HIGHLIGHT, DashTool.UNDERLINE ->
                    drawBand(canvas, paint, stroke, originX, originY, pageW, pageH)
                else -> drawPen(canvas, paint, stroke, originX, originY, pageW, pageH)
            }
        }
    }

    private fun drawHideBar(
        canvas: Canvas,
        stroke: DashStroke,
        originX: Float,
        originY: Float,
        pageW: Float,
        pageH: Float
    ) {
        val r = DashInkMath.hideRect(stroke)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = stroke.colorArgb
        }
        canvas.drawRoundRect(
            RectF(
                originX + r[0] * pageW, originY + r[1] * pageH,
                originX + r[2] * pageW, originY + r[3] * pageH
            ),
            6f, 6f, fill
        )
    }

    private fun drawBand(
        canvas: Canvas,
        paint: Paint,
        stroke: DashStroke,
        originX: Float,
        originY: Float,
        pageW: Float,
        pageH: Float
    ) {
        val a = stroke.points.firstOrNull() ?: return
        val b = stroke.points.lastOrNull() ?: return
        paint.color = stroke.colorArgb
        paint.alpha = if (stroke.tool == DashTool.HIGHLIGHT) HIGHLIGHT_ALPHA else 255
        paint.strokeWidth = stroke.widthFrac * pageW
        canvas.drawLine(
            originX + a.x * pageW, originY + a.y * pageH,
            originX + b.x * pageW, originY + b.y * pageH,
            paint
        )
        paint.alpha = 255
    }

    private fun drawPen(
        canvas: Canvas,
        paint: Paint,
        stroke: DashStroke,
        originX: Float,
        originY: Float,
        pageW: Float,
        pageH: Float
    ) {
        paint.color = stroke.colorArgb
        // Keep the stroke's own alpha (pencil is soft/translucent).
        paint.alpha = Color.alpha(stroke.colorArgb)
        if (stroke.points.size == 1) {
            val p = stroke.points.first()
            paint.style = Paint.Style.FILL
            canvas.drawCircle(
                originX + p.x * pageW, originY + p.y * pageH,
                DashInkMath.sampleWidth(stroke.widthFrac, p.pressure) * pageW / 2f,
                paint
            )
            paint.style = Paint.Style.STROKE
            return
        }
        for (i in 1 until stroke.points.size) {
            val a = stroke.points[i - 1]
            val b = stroke.points[i]
            paint.strokeWidth =
                DashInkMath.sampleWidth(stroke.widthFrac, b.pressure) * pageW
            canvas.drawLine(
                originX + a.x * pageW, originY + a.y * pageH,
                originX + b.x * pageW, originY + b.y * pageH,
                paint
            )
        }
    }

    private fun drawNotes(
        canvas: Canvas,
        notes: List<String>,
        x: Float,
        topY: Float,
        pageW: Float
    ) {
        if (notes.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0x5E, 0x12, 0x24)
            textSize = NOTE_TEXT_PT
        }
        var y = topY + NOTE_LINE_PT
        for (note in notes) {
            val line = "ملاحظة: " + note.replace("\n", " ")
            canvas.drawText(line.take(90), x, y, paint)
            y += NOTE_LINE_PT
            if (y > topY + pageW * 0.2f) break
        }
    }

    /** Share sheet for the exported file (any external PDF reader). */
    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "تصدير PDF بملاحظاتي"))
    }
}
