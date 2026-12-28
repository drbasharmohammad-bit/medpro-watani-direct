@file:Suppress("MagicNumber") // reader geometry literals

package sy.medpro.watani.ui.library

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import com.github.barteksc.pdfviewer.PDFView
import com.github.barteksc.pdfviewer.util.FitPolicy
import java.io.File

/**
 * قارئ مفتوح المصدر جاهز (1.2.112، أمر المالك): سطح القراءة
 * الصافية صار AndroidPdfViewer بفرع zacharee
 * (com.github.zacharee:AndroidPdfViewer:4.0.1، Apache License 2.0،
 * JitPack، مبني على محرك PdfiumAndroidKt نفسه عندنا فلا محرك ثانٍ) بدل قلب التقليب
 * والإيماءات المكتوب يدوياً عندنا. المواصفات محفوظة: تقليب
 * عمودي صفحة صفحة مع snap وfling، تكبير بإصبعين ونقرتين،
 * روابط داخلية وخارجية، عرض التعليقات، كلمة سر، وضع ليلي،
 * وملء الارتفاع بالأفقي. الداشبورد (هوامش منقطة وكتابة
 * وحفظ صريح) يبقى طبقتنا فوقه عند التفعيل، وبلا زر عائم.
 */

/** Marker grepped in source + APK before delivery. */
internal const val PDF_OPEN_READER_MARKER = "pdfOpenReader112Zacharee"

@Composable
internal fun PdfOpenReader(
    pdfFile: File,
    initialPage: Int,
    nightMode: Boolean,
    password: String?,
    onPageChange: (Int) -> Unit,
    onError: (Throwable) -> Unit,
    modifier: Modifier = Modifier
) {
    val landscape = LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val holder = remember(pdfFile.absolutePath) { arrayOfNulls<PDFView>(1) }
    DisposableEffect(pdfFile.absolutePath) {
        onDispose {
            holder[0]?.let { v -> v.postDelayed({ runCatching { v.recycle() } }, 900) }
            holder[0] = null
        }
    }
    AndroidView(
        modifier = modifier.fillMaxSize().semantics { contentDescription = "تقليب عمودي بين الصفحات" },
        factory = { context ->
            PDFView(context, null).also { view ->
                holder[0] = view
                loadOpenReader(
                    view, pdfFile, initialPage, nightMode,
                    password, landscape, onPageChange, onError
                )
            }
        },
        update = { view ->
            // Orientation flip: landscape fills the height,
            // portrait fits the width. Reload at the same page.
            val wanted = if (landscape) FitPolicy.HEIGHT else FitPolicy.WIDTH
            if (view.tag != wanted) {
                loadOpenReader(
                    view, pdfFile, view.currentPage, nightMode,
                    password, landscape, onPageChange, onError
                )
            }
        }
    )
}

private fun loadOpenReader(
    view: PDFView,
    pdfFile: File,
    page: Int,
    nightMode: Boolean,
    password: String?,
    landscape: Boolean,
    onPageChange: (Int) -> Unit,
    onError: (Throwable) -> Unit
) {
    // PdfiumAndroidKt throws on double-close; the viewer's
    // rendering thread can race recycle() and crash the app.
    // Tolerate already-closed instead (upstream config flag).
    runCatching {
        val kt = Class.forName("io.legere.pdfiumandroid.util.ConfigKt")
        kt.methods.firstOrNull { it.name == "setThrowOnAlreadyClosed" }
            ?.invoke(null, false)
    }
    runCatching {
        val cfg = Class.forName("io.legere.pdfiumandroid.util.Config")
        val inst = runCatching { cfg.getField("INSTANCE").get(null) }.getOrNull()
        cfg.methods.firstOrNull { it.name == "setThrowOnAlreadyClosed" }
            ?.invoke(inst, false)
    }
    val fit = if (landscape) FitPolicy.HEIGHT else FitPolicy.WIDTH
    view.tag = fit
    val config = view.fromFile(pdfFile)
        .defaultPage(page.coerceAtLeast(0))
        .enableSwipe(true)
        .swipeHorizontal(false)
        .pageSnap(true)
        .pageFling(true)
        .autoSpacing(true)
        .enableDoubletap(true)
        .enableAnnotationRendering(true)
        .nightMode(nightMode)
        .pageFitPolicy(fit)
        .fitEachPage(true)
        .spacing(8)
        .onPageChange { newPage, _ -> onPageChange(newPage) }
        .onError { error -> onError(error) }
    if (!password.isNullOrEmpty()) config.password(password)
    config.load()
}
