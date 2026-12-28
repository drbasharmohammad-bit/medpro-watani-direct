@file:Suppress("MagicNumber", "LongParameterList", "LongMethod", "CyclomaticComplexMethod") // layout/geometry literals of the dashboard

package sy.medpro.watani.ui.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.downloadFraction
import sy.medpro.watani.data.downloadPercent
import kotlinx.coroutines.withTimeoutOrNull
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * فتح أي PDF عند الطالب بقارئنا: فلترا VIEW وSEND بالمانيفست
 * يظهران التطبيق بمنتقي «فتح بواسطة» وبالمشاركة. الرابط يُحفظ
 * هنا ويُستهلك فقط داخل واجهة المسجّل دخوله — يعني الملف يمر
 * بتسجيل الدخول أولاً دائماً. الملف يُنسخ لداخل التطبيق ببصمته
 * فملاحظات الداشبورد تلتصق به وترجع عند إعادة فتحه، وبلا أي
 * إذن جديد. ملفات الطالب الشخصية وملاحظاتها محلية فقط.
 *
 * إصلاح تعليق 1.2.89 (1.2.90): كان الاستيراد ينسخ الملف كاملاً
 * ثم يعيد قراءته كاملاً لحساب البصمة، بلا تقدم ظاهر وبلا مهلة
 * وبلا إلغاء، ومؤشر الانتظار ونصه متراكبان بنفس النقطة — ملف
 * كبير أو مزوّد بطيء (سحابة/واتساب) يبدو تجمّداً أبدياً. الآن:
 * نسخ وبصمة بمرور واحد على خيط خلفي، تقدم ظاهر بالنسبة، مهلة
 * صريحة، زر إلغاء، ورسالة خطأ صريحة مع زر إعادة محاولة،
 * وتحقق من ترويسة PDF قبل الفتح.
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

internal sealed interface ExternalImportResult {
    data class Ok(val pdf: ImportedPdf) : ExternalImportResult
    data class Failed(val messageAr: String) : ExternalImportResult
}

internal object ExternalPdfImporter {
    private const val DIR = "personal_pdfs"
    private const val MAX_TITLE = 80
    private const val CHUNK = 64 * 1024
    const val TIMEOUT_MS = 90_000L

    /**
     * Single-pass copy+fingerprint from [input] into [dir]:
     * progress is reported as bytes copied, the PDF header is
     * validated, and the destination is keyed by SHA-256 so
     * reopening the same file lands on the same copy and notes.
     */
    // Catch convention (docs/CATCH_CONVENTION.md §1.1): documented
    // keep — any provider/IO failure resolves to an explicit
    // Arabic failure state, never a hang or a crash.
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    fun importFromStream(
        input: InputStream,
        dir: File,
        title: String,
        onProgress: (Long) -> Unit = {}
    ): ExternalImportResult {
        dir.mkdirs()
        val tmp = File(dir, "import-${System.nanoTime()}.tmp")
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val total = copyAndDigest(input, tmp, digest, onProgress)
                ?: run {
                    tmp.delete()
                    return ExternalImportResult.Failed(
                        "هذا الملف ليس PDF سليماً"
                    )
                }
            if (total == 0L) {
                ExternalImportResult.Failed("الملف فارغ — تأكد أنه PDF سليم")
            } else {
                val fingerprint = digest.digest()
                    .joinToString("") { "%02x".format(it.toInt() and 0xff) }
                val dest = File(dir, "$fingerprint.pdf")
                if (dest.isFile && dest.length() == total) {
                    tmp.delete()
                } else if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                File(dir, "$fingerprint.title").writeText(title)
                ExternalImportResult.Ok(ImportedPdf(dest, title))
            }
        } catch (e: CancellationException) {
            tmp.delete()
            throw e
        } catch (e: Exception) {
            tmp.delete()
            ExternalImportResult.Failed(
                "تعذّر قراءة الملف من مصدره — جرّب تنزيله على الجهاز أولاً ثم افتحه"
            )
        }
    }

    /** Copy [input] to [tmp] while digesting; null when the
     * header is not %PDF-, else total bytes copied. */
    private fun copyAndDigest(
        input: InputStream,
        tmp: File,
        digest: MessageDigest,
        onProgress: (Long) -> Unit
    ): Long? {
        var total = 0L
        var headerChecked = false
        val out = tmp.outputStream()
        try {
            val buffer = ByteArray(CHUNK)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                if (!headerChecked && !startsWithPdfHeader(buffer, read)) {
                    return null
                }
                headerChecked = true
                digest.update(buffer, 0, read)
                out.write(buffer, 0, read)
                total += read
                onProgress(total)
            }
        } finally {
            runCatching { out.close() }
            runCatching { input.close() }
        }
        return total
    }

    private fun startsWithPdfHeader(buffer: ByteArray, read: Int): Boolean =
        String(buffer, 0, minOf(read, 5), Charsets.US_ASCII)
            .startsWith("%PDF-")

    /** Saved personal files for the drawer's «ملفاتي»
     * (1.2.93): newest first, title from its sidecar. Local
     * only — never synced or uploaded. */
    fun listSaved(context: Context): List<ImportedPdf> {
        val dir = File(context.filesDir, DIR)
        return dir.listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(".pdf") }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val title = runCatching {
                    File(dir, file.nameWithoutExtension + ".title")
                        .readText().trim()
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: "ملف PDF"
                ImportedPdf(file, title)
            }
    }

    /** Removes the saved copy + title (dashboard writings are
     * keyed by fingerprint and stay, so reopening the same
     * file later restores them). */
    fun deleteSaved(pdf: ImportedPdf) {
        runCatching { pdf.file.delete() }
        runCatching {
            File(
                pdf.file.parentFile,
                pdf.file.nameWithoutExtension + ".title"
            ).delete()
        }
    }

    fun import(
        context: Context,
        uri: Uri,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): ExternalImportResult {
        val title = displayName(context, uri)
        val expectedSize = querySize(context, uri)
        val input = runCatching { context.contentResolver.openInputStream(uri) }
            .getOrNull()
            ?: return ExternalImportResult.Failed(
                "تعذّر الوصول للملف — ربما انتهت صلاحية الرابط، افتحه من جديد من ملفاتك"
            )
        return importFromStream(
            input,
            File(context.filesDir, DIR),
            title
        ) { copied -> onProgress(copied, expectedSize) }
    }

    /** Timeout wrapper: a stalled provider can never hang the
     * import forever — it resolves to an explicit failure. */
    suspend fun <T> withImportTimeout(
        timeoutMs: Long = TIMEOUT_MS,
        block: suspend () -> T
    ): T? = supervisorScope {
        // The copy itself is blocking IO: a stalled provider read
        // cannot be interrupted, so the timeout guards the WAIT —
        // the UI always resolves to an explicit failure on time
        // even if the abandoned read drains later in background.
        val deferred = async(Dispatchers.IO) { block() }
        val result = withTimeoutOrNull(timeoutMs) { deferred.await() }
        if (result == null) deferred.cancel()
        result
    }

    private fun querySize(context: Context, uri: Uri): Long = runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (idx >= 0 && cursor.moveToFirst() && !cursor.isNull(idx)) {
                cursor.getLong(idx)
            } else {
                -1L
            }
        } ?: -1L
    }.getOrDefault(-1L)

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
 * PDF, imports it with visible progress / timeout / cancel /
 * retry, and opens our reader over the app. Back closes the
 * file and returns to the app.
 */
@Composable
internal fun ExternalPdfHost(
    onReaderFullscreenChange: ((Boolean) -> Unit)? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val pending by ExternalPdfRouter.pending.collectAsStateWithLifecycle()
    var imported by remember { mutableStateOf<ImportedPdf?>(null) }
    var importing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var failure by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    var importJob by remember { mutableStateOf<Job?>(null) }

    fun startImport(uri: Uri) {
        failure = null
        importing = true
        progress = null
        importJob = scope.launch {
            val result = ExternalPdfImporter.withImportTimeout {
                withContext(Dispatchers.IO) {
                    ExternalPdfImporter.import(context, uri) { copied, expected ->
                        progress = copied to expected
                    }
                }
            }
            importing = false
            progress = null
            when (result) {
                is ExternalImportResult.Ok -> imported = result.pdf
                is ExternalImportResult.Failed -> failure = uri to result.messageAr
                null -> failure = uri to
                    "طال فتح الملف أكثر من اللازم — تأكد من اتصالك أو نزّل الملف على الجهاز ثم أعد المحاولة"
            }
        }
    }

    LaunchedEffect(pending) {
        val uri = pending ?: return@LaunchedEffect
        // Consume first so recreation/recomposition can never
        // re-import in a loop; the uri lives in host state.
        ExternalPdfRouter.consume()
        startImport(uri)
    }

    if (importing) {
        Box(
            Modifier.fillMaxSize().background(Color(0xFFFBF6EC))
                .clickable(enabled = false) {},
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(color = MaroonPrimary)
                val p = progress
                Text(sy.medpro.watani.data.tr(if (p != null && p.second > 0) {
                        "جارٍ فتح ملفك بقارئ ميد برو… " +
                            "${downloadPercent(downloadFraction(p.first, p.second))}٪"
                    } else {
                        "جارٍ فتح ملفك بقارئ ميد برو…"
                    }),
                    fontFamily = ThmanyahFontFamily, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, color = MaroonPrimary
                )
                if (p != null && p.second > 0) {
                    LinearProgressIndicator(
                        progress = { downloadFraction(p.first, p.second) },
                        color = MaroonPrimary,
                        trackColor = GoldAccent.copy(alpha = 0.35f)
                    )
                }
                Text(sy.medpro.watani.data.tr("إلغاء"),
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White)
                        .clickable {
                            importJob?.cancel()
                            importing = false
                            progress = null
                        }
                        .padding(horizontal = 22.dp, vertical = 9.dp),
                    fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, color = MaroonPrimary
                )
            }
        }
    }
    failure?.let { (uri, message) ->
        Box(
            Modifier.fillMaxSize().background(Color(0xFFFBF6EC))
                .clickable(enabled = false) {},
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(sy.medpro.watani.data.tr(message),
                    fontFamily = ThmanyahFontFamily, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, color = MaroonPrimary
                )
                Text(sy.medpro.watani.data.tr("إعادة المحاولة"),
                    Modifier.clip(RoundedCornerShape(50)).background(MaroonPrimary)
                        .clickable { startImport(uri) }
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, color = Color.White
                )
                Text(sy.medpro.watani.data.tr("إغلاق"),
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White)
                        .clickable { failure = null }
                        .padding(horizontal = 22.dp, vertical = 9.dp),
                    fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
                    color = MaroonPrimary
                )
            }
        }
    }
    imported?.let { pdf ->
        BackHandler { imported = null }
        Box(Modifier.fillMaxSize()) {
            PdfViewerScreen(
                PdfViewerArgs(
                    pdfFile = pdf.file,
                    title = pdf.title,
                    onBack = { imported = null },
                    onFullscreenChange = onReaderFullscreenChange
                )
            )
        }
    }
}
