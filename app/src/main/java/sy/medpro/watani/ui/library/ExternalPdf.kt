@file:Suppress("MagicNumber", "LongParameterList", "LongMethod", "CyclomaticComplexMethod") // layout/geometry literals of the dashboard

package sy.medpro.watani.ui.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * فتح أي PDF عند الطالب بقارئنا (1.2.89): فلترا VIEW وSEND
 * بالمانيفست يظهران التطبيق بمنتقي «فتح بواسطة» وبالمشاركة.
 * الرابط يُحفظ هنا ويُستهلك فقط داخل واجهة المسجّل دخوله —
 * يعني الملف يمر بتسجيل الدخول أولاً دائماً. الملف يُنسخ لداخل
 * التطبيق ببصمته (filesDir/personal_pdfs/<sha256>.pdf) فملاحظات
 * الداشبورد تلتصق به وترجع عند إعادة فتحه، وبلا أي إذن جديد
 * (الوصول عبر منح النظام للرابط نفسه). ملفات الطالب الشخصية
 * وملاحظاتها محلية فقط: لا مزامنة سحابية لها بأي طبقة.
 */
internal object ExternalPdfRouter {
    private val _pending = MutableStateFlow<Uri?>(null)
    val pending: StateFlow<Uri?> = _pending.asStateFlow()

    /** Extract a PDF uri from a VIEW/SEND intent, or null. */
    fun uriFrom(intent: Intent?): Uri? {
        val type = intent?.type.orEmpty()
        val sendNotPdf = intent?.action == Intent.ACTION_SEND &&
            !type.contains("pdf", ignoreCase = true)
        return if (intent == null || sendNotPdf) {
            null
        } else {
            when (intent.action) {
                Intent.ACTION_VIEW -> intent.data
                Intent.ACTION_SEND -> @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                else -> null
            }
        }
    }

    fun request(intent: Intent?) {
        uriFrom(intent)?.let { _pending.value = it }
    }

    fun consume() {
        _pending.value = null
    }
}

internal data class ImportedPdf(val file: File, val title: String)

internal object ExternalPdfImporter {
    private const val DIR = "personal_pdfs"
    private const val MAX_TITLE = 80

    /**
     * Copies the granted uri into app storage keyed by its SHA-256
     * fingerprint. Re-opening the same file lands on the same copy
     * (and the same dashboard notes); the original is never touched.
     */
    fun import(context: Context, uri: Uri): ImportedPdf? = runCatching {
        val title = displayName(context, uri)
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val tmp = File(dir, "import-${System.nanoTime()}.tmp")
        val input = context.contentResolver.openInputStream(uri)
            ?: return null
        input.use { stream ->
            tmp.outputStream().use { out -> stream.copyTo(out) }
        }
        if (tmp.length() == 0L) {
            tmp.delete()
            return null
        }
        val fingerprint = PdfDashboardStore.fingerprint(tmp)
        val dest = File(dir, "$fingerprint.pdf")
        if (dest.isFile && dest.length() == tmp.length()) {
            tmp.delete()
        } else {
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        }
        // Title sidecar so recents/reopen keep the student's name.
        File(dir, "$fingerprint.title").writeText(title)
        ImportedPdf(dest, title)
    }.getOrNull()

    private fun displayName(context: Context, uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
        val raw = fromProvider ?: uri.lastPathSegment ?: "ملف PDF"
        return raw.removeSuffix(".pdf").removeSuffix(".PDF")
            .take(MAX_TITLE).ifBlank { "ملف PDF" }
    }
}

/**
 * Host inside the signed-in UI only: consumes a pending external
 * PDF, imports it, and opens our reader (with the dashboard) over
 * the app. Back closes the file and returns to the app.
 */
@Composable
internal fun ExternalPdfHost() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val pending by ExternalPdfRouter.pending.collectAsStateWithLifecycle()
    var imported by remember { mutableStateOf<ImportedPdf?>(null) }
    var importing by remember { mutableStateOf(false) }

    LaunchedEffect(pending) {
        val uri = pending ?: return@LaunchedEffect
        importing = true
        val result = withContext(Dispatchers.IO) {
            ExternalPdfImporter.import(context, uri)
        }
        importing = false
        ExternalPdfRouter.consume()
        if (result != null) {
            imported = result
        } else {
            Toast.makeText(
                context, "تعذّر فتح الملف — تأكد أنه PDF سليم", Toast.LENGTH_LONG
            ).show()
        }
    }

    if (importing) {
        Box(
            Modifier.fillMaxSize().background(Color(0xFFFBF6EC)),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = sy.medpro.watani.ui.theme.MaroonPrimary)
            Text("جارٍ فتح ملفك بقارئ ميد برو…")
        }
    }
    imported?.let { pdf ->
        BackHandler { imported = null }
        Box(Modifier.fillMaxSize()) {
            PdfViewerScreen(
                PdfViewerArgs(
                    pdfFile = pdf.file,
                    title = pdf.title,
                    onBack = { imported = null }
                )
            )
        }
    }
}
