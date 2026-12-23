@file:Suppress("MagicNumber", "LongParameterList", "LongMethod", "CyclomaticComplexMethod") // layout/geometry literals of the dashboard

package sy.medpro.watani.ui.library

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import kotlin.math.exp
import kotlin.math.hypot

/**
 * قارئ PDF داشبورد (1.2.89): قلب الحبر التحريري.
 *
 * Adapted from xnotes-android (github.com/shardulvs/xnotes-android),
 * Copyright (c) 2026 Shardul Vikram Singh, MIT License — the pressure
 * response curve and variable-width ribbon model below follow its
 * StrokeEngine (logistic pressure easing, width swelling/tapering
 * with pen pressure). The full MIT notice ships in
 * third_party/xnotes-LICENSE.txt and in this header:
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use, copy,
 * modify, merge, publish, distribute, sublicense, and/or sell copies
 * of the Software, subject to including the above copyright notice
 * and this permission notice in all copies or substantial portions
 * of the Software. THE SOFTWARE IS PROVIDED "AS IS", WITHOUT
 * WARRANTY OF ANY KIND.
 *
 * Coordinates are page-normalised: x and y are fractions of the
 * PAGE width/height, so the expanded margin lives at x<0, x>1,
 * y<0, y>1 and ink never drifts when the window, zoom or device
 * changes — the same stroke lands on the same page spot on reopen.
 */

/** Marker grepped in source + APK before delivery (release discipline). */
internal const val PDF_DASHBOARD_MARKER = "pdfDashboard12101Vertical"

internal enum class DashTool { PEN, HIGHLIGHT, UNDERLINE, ERASER, HIDE, SPACE, HAND, LASSO, TEXT_SELECT }

/** Pen types (1.2.93, owner's order): fountain (pressure),
 * pencil (thin, soft), brush (wide, pressure). */
internal enum class DashPenType { FOUNTAIN, BALL, PENCIL, BRUSH }

/** Paper templates (GoodNotes-style): dotted / grid / lined / blank. */
internal enum class DashPaperStyle { DOTTED, GRID, LINED, BLANK }

internal data class DashPoint(val x: Float, val y: Float, val pressure: Float = 0.5f)

internal data class DashStroke(
    val id: Long,
    val tool: DashTool,
    val colorArgb: Int,
    val widthFrac: Float,
    val points: List<DashPoint>
)

internal object DashInkMath {
    // xnotes StrokeEngine constants (MIT, see header): the logistic
    // pressure S-curve steepness and the width floor/ceiling factors.
    private const val PRESSURE_CURVE_K = 8.0
    private const val WIDTH_MIN_FACTOR = 0.35f
    private const val WIDTH_MAX_FACTOR = 1.9f
    private const val HALF = 0.5

    /** Logistic pressure easing (xnotes `logisticEase`): light and
     * hard ends move width gently, the mid-range moves it fast. */
    fun easedPressure(pressure: Float): Float {
        val p = pressure.coerceIn(0f, 1f).toDouble()
        val eased = 1.0 / (1.0 + exp(-PRESSURE_CURVE_K * (p - HALF)))
        val lo = 1.0 / (1.0 + exp(PRESSURE_CURVE_K * HALF))
        val hi = 1.0 / (1.0 + exp(-PRESSURE_CURVE_K * HALF))
        return ((eased - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
    }

    /** Ribbon width (page-width fraction) for one sample. */
    fun sampleWidth(baseWidthFrac: Float, pressure: Float): Float {
        val t = easedPressure(pressure)
        return baseWidthFrac * (WIDTH_MIN_FACTOR + t * (WIDTH_MAX_FACTOR - WIDTH_MIN_FACTOR))
    }

    /** Insert-space: every stroke wholly below [atY] shifts down by
     * [gap]; a stroke crossing the line keeps its upper points and
     * shifts its lower points, opening blank room mid-page. */
    fun insertSpace(strokes: List<DashStroke>, atY: Float, gap: Float): List<DashStroke> =
        strokes.map { stroke ->
            stroke.copy(
                points = stroke.points.map { p ->
                    if (p.y >= atY) p.copy(y = p.y + gap) else p
                }
            )
        }

    /** Eraser: drop strokes with any point inside [radius] of (x,y).
     * Radius is in page-width fractions; y is scaled by [aspect]
     * (page height / width) so the eraser stays round on paper. */
    fun eraseAt(
        strokes: List<DashStroke>,
        x: Float,
        y: Float,
        radius: Float,
        aspect: Float
    ): List<DashStroke> = strokes.filter { stroke ->
        stroke.points.none { p ->
            hypot((p.x - x).toDouble(), ((p.y - y) * aspect).toDouble()) <= radius
        }
    }

    /** Hide-answer bars are stored as two corner points. Height
     * is capped at a fifth of the page: an accidental long drag
     * can never paint a red half-screen over the book. */
    fun hideRect(stroke: DashStroke): FloatArray {
        val a = stroke.points.firstOrNull() ?: DashPoint(0f, 0f)
        val b = stroke.points.lastOrNull() ?: a
        // 1.2.96: clipped to the page itself — a hide bar drawn
        // in the margin must never render as a stray red block
        // floating beside the page (owner photo).
        val top = minOf(a.y, b.y).coerceIn(0f, 1f)
        return floatArrayOf(
            minOf(a.x, b.x).coerceIn(0f, 1f), top,
            maxOf(a.x, b.x).coerceIn(0f, 1f),
            minOf(maxOf(a.y, b.y), top + MAX_HIDE_HEIGHT_FRAC).coerceIn(0f, 1f)
        )
    }

    const val MAX_HIDE_HEIGHT_FRAC = 0.2f
}

/**
 * Dashboard ink persistence: one JSON file per (file fingerprint,
 * page) under filesDir/pdf_dashboard_notes — deliberately NOT in
 * SharedPreferences, so the reader cloud backup/sync (which mirrors
 * prefs highlights) never carries personal-file notes. Autosave runs
 * after every finished stroke; a half-written file is replaced
 * atomically via tmp+rename so a kill mid-save keeps the old ink.
 */
internal object PdfDashboardStore {
    private const val DIR = "pdf_dashboard_notes"
    private const val HASH_BUFFER = 64 * 1024
    private const val HEX_MASK = 0xff

    /** SHA-256 of the file bytes — the notes key. Same file, same
     * fingerprint, wherever it was opened from. */
    fun fingerprint(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(HASH_BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and HEX_MASK) }
    }

    private fun pageFile(context: Context, fingerprint: String, page: Int): File =
        File(File(File(context.filesDir, DIR), fingerprint), "page-$page.json")

    fun load(context: Context, fingerprint: String, page: Int): List<DashStroke> {
        val file = pageFile(context, fingerprint, page)
        if (!file.isFile) return emptyList()
        return runCatching { decode(file.readText()) }.getOrDefault(emptyList())
    }

    fun save(context: Context, fingerprint: String, page: Int, strokes: List<DashStroke>) {
        val file = pageFile(context, fingerprint, page)
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(encode(strokes))
            if (!tmp.renameTo(file)) {
                file.writeText(encode(strokes))
                tmp.delete()
            }
        }
    }

    fun pagesWithInk(context: Context, fingerprint: String): List<Int> {
        val dir = File(File(context.filesDir, DIR), fingerprint)
        return dir.listFiles().orEmpty()
            .mapNotNull { it.name.removePrefix("page-").removeSuffix(".json").toIntOrNull() }
            .sorted()
    }

    internal fun encode(strokes: List<DashStroke>): String {
        val arr = JSONArray()
        for (s in strokes) {
            val pts = JSONArray()
            for (p in s.points) {
                pts.put(JSONArray().put(p.x.toDouble()).put(p.y.toDouble()).put(p.pressure.toDouble()))
            }
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("tool", s.tool.name)
                    .put("color", s.colorArgb)
                    .put("width", s.widthFrac.toDouble())
                    .put("points", pts)
            )
        }
        return JSONObject().put("marker", PDF_DASHBOARD_MARKER).put("strokes", arr).toString()
    }

    internal fun decode(raw: String): List<DashStroke> {
        val arr = JSONObject(raw).optJSONArray("strokes") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val tool = runCatching { DashTool.valueOf(o.optString("tool")) }
                .getOrDefault(DashTool.PEN)
            val ptsArr = o.optJSONArray("points") ?: JSONArray()
            val pts = (0 until ptsArr.length()).mapNotNull { j ->
                val t = ptsArr.optJSONArray(j) ?: return@mapNotNull null
                DashPoint(
                    t.optDouble(0).toFloat(),
                    t.optDouble(1).toFloat(),
                    t.optDouble(2, 0.5).toFloat()
                )
            }
            if (pts.isEmpty()) {
                null
            } else {
                DashStroke(
                    id = o.optLong("id", i.toLong()),
                    tool = tool,
                    colorArgb = o.optInt("color"),
                    widthFrac = o.optDouble("width", 0.004).toFloat(),
                    points = pts
                )
            }
        }
    }
}
