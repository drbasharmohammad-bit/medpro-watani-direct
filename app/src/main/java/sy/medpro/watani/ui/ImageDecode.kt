package sy.medpro.watani.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * Decode-at-display-size (build 1.2.48, performance list item 6 —
 * images decoded at the size they are shown, not at source
 * resolution). Before this helper, the app's downloaded/served
 * bitmaps were decoded at FULL source size and only then scaled by
 * the layout: a First Aid figure of several megapixels was held in
 * memory to fill a phone-width slot, and the auscultation waveform
 * was decoded whole to be drawn 54dp tall. The decoders below read
 * the bounds first and subsample by a power of two so the decoded
 * bitmap is the smallest one that still covers the display target —
 * same pixels on screen, a fraction of the memory and decode time.
 *
 * [sampleSize] is pure arithmetic and unit-tested; the decode entry
 * points never throw (null on any failure, exactly like the
 * call sites' previous try/catch behaviour).
 */
object ImageDecode {

    /** Generous width cap for full-width in-text figures: covers
     * the widest phone/tablet render slot without waste. */
    const val FIGURE_TARGET_WIDTH_PX = 1200

    /** UWorld enrichment figures render wider than book figures
     * (1.2.63): they carry fine print (ECG traces, lab tables). */
    const val ENRICH_FIGURE_TARGET_WIDTH_PX = 1400

    /** Width cap for the auscultation waveform strip. */
    const val WAVEFORM_TARGET_WIDTH_PX = 1080

    /** Height cap for the auscultation waveform strip (54dp at the
     * highest common densities). */
    const val WAVEFORM_TARGET_HEIGHT_PX = 256

    /** Hard ceiling on decoded pixels (width x height), whatever
     * the target: a width cap alone lets a very tall figure decode
     * to tens of megapixels (4M px = 16 MB as ARGB_8888). */
    const val MAX_DECODED_PIXELS = 4_000_000L

    /** Largest power-of-two sample size whose decode still covers
     * [targetWidthPx] (and [targetHeightPx] when > 0), then raised
     * further when needed so the decoded pixel count stays under
     * [MAX_DECODED_PIXELS] — the pixel ceiling wins over covering
     * the target. Never upsamples. */
    fun sampleSize(
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidthPx: Int,
        targetHeightPx: Int = 0
    ): Int {
        var sample = 1
        val usableSource = sourceWidth > 0 && sourceHeight > 0
        val hasTarget = targetWidthPx > 0 || targetHeightPx > 0
        if (usableSource && hasTarget) {
            while (true) {
                val next = sample * 2
                val widthOk = targetWidthPx <= 0 || sourceWidth / next >= targetWidthPx
                val heightOk = targetHeightPx <= 0 || sourceHeight / next >= targetHeightPx
                if (widthOk && heightOk) sample = next else break
            }
        }
        if (usableSource) {
            while ((sourceWidth / sample).toLong() * (sourceHeight / sample) >
                MAX_DECODED_PIXELS
            ) {
                sample *= 2
            }
        }
        return sample
    }

    /** Decodes the file at [path] subsampled toward the target. */
    fun decodeFileDownsampled(
        path: String,
        targetWidthPx: Int,
        targetHeightPx: Int = 0
    ): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            // Bounds failed: never fall back to a full-size decode
            // of an unknown (possibly huge) image.
            null
        } else {
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(
                    bounds.outWidth, bounds.outHeight, targetWidthPx, targetHeightPx
                )
            }
            BitmapFactory.decodeFile(path, options)
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    /** Decodes the drawable resource [resId] subsampled toward the
     * target (widget backgrounds are drawn at widget size). */
    fun decodeResourceDownsampled(
        resources: Resources,
        resId: Int,
        targetWidthPx: Int,
        targetHeightPx: Int = 0
    ): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(resources, resId, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(
                    bounds.outWidth, bounds.outHeight, targetWidthPx, targetHeightPx
                )
            }
            BitmapFactory.decodeResource(resources, resId, options)
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }
}
