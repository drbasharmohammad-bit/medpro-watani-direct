package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 1.2.70 C2 (first step of the audit's staged WataniRepository
 * split): the First Aid domain, extracted from the god class into
 * its own repository. This is a MOVE, not a rewrite — every
 * function below is the pre-extraction body verbatim, with the
 * shared platform services it always used (section-cache files,
 * manifest refresh, the resumable fetch, temp install) now called
 * through [host], the WataniRepository that owns them. All public
 * entry points keep their names and signatures as one-line
 * delegates on WataniRepository, so no caller changed.
 *
 * The domain's process-wide state (parsed-section cache, refresh
 * scope + stamps, refresh interval, seed assets) moved with it
 * into this class's companion — it was companion state on
 * WataniRepository for exactly the same process-sharing reason.
 *
 * What did NOT move (recorded debt, staged plan in
 * BUILD_STATUS.md): the bank/download core, the library/HLS
 * domain and the cases/packs getters still live in
 * WataniRepository; PdfViewerScreen and MainActivity.onCreate
 * are untouched. No behaviour change anywhere in this extraction.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S6/T11:
// seed/getter failures fall back to the network read / a visible unavailable state.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
class FirstAidRepository internal constructor(
    private val context: Context,
    private val moshi: com.squareup.moshi.Moshi,
    private val host: WataniRepository
) {

    // ---------------- First Aid - Med Pro (firstaid/, 1.2.36) ----------------
    // FREE family: files live on the public origin and flow through the
    // ordinary manifest + downloadSection path (never the gateway, never
    // a restricted list). Every getter is cache-first via readSectionText;
    // a cached copy is silently refreshed through refreshSectionIfStale
    // (hash-compare, no-op when current), and a missing copy is pulled
    // once through fetchManifest + downloadSection. Null on any failure —
    // the section screen owns the retry/empty states.

    /** Background stale-refresh for a First Aid path (1.2.43):
     * fire-and-forget on the process scope, throttled per path to
     * one attempt per [FIRST_AID_REFRESH_MIN_INTERVAL_MS] so tab
     * re-entries and unit opens never storm the network. A refresh
     * that installs a newer file changes the cache file's stamp, so
     * the in-memory parsed entry invalidates itself on next read. */
    private fun scheduleFirstAidRefresh(path: String) {
        val now = System.currentTimeMillis()
        val last = firstAidRefreshStamps[path] ?: 0L
        if (now - last < FIRST_AID_REFRESH_MIN_INTERVAL_MS) return
        firstAidRefreshStamps[path] = now
        firstAidRefreshScope.launch {
            try {
                host.refreshSectionIfStale(path)
            } catch (_: Exception) {
            }
        }
    }

    /** Installs the bundled structure seed for [path] (the two step
     * indexes only — see FIRST_AID_SEED_ASSETS) into the encrypted
     * section cache. Only when NO cache file exists yet: a real
     * downloaded copy is never overwritten by the older seed. */
    private fun seedFirstAidSection(path: String): Boolean {
        val asset = FIRST_AID_SEED_ASSETS[path]
        return asset != null && !host.getSectionFile(path).exists() && try {
            val text = context.assets.open(asset)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            host.writeSectionText(path, text)
        } catch (e: Exception) {
            false
        }
    }

    private fun firstAidFileStamp(path: String): String? {
        val file = host.getSectionFile(path)
        return if (file.exists()) "${file.lastModified()}:${file.length()}" else null
    }

    private suspend fun <T> getFirstAidSection(path: String, clazz: Class<T>): T? =
        withContext(Dispatchers.IO) {
            try {
                // 1.2.43 cache-first contract (doctor's order): a
                // parsed in-memory copy or the on-disk cache returns
                // IMMEDIATELY — the stale-refresh runs in the
                // background and never blocks the first draw again.
                val stamp = firstAidFileStamp(path)
                if (stamp != null) {
                    @Suppress("UNCHECKED_CAST")
                    val hit = sharedFirstAidCache.get(path, stamp) as? T
                    if (hit != null) {
                        scheduleFirstAidRefresh(path)
                        return@withContext hit
                    }
                }
                var text = host.readSectionText(path)
                if (text == null && seedFirstAidSection(path)) {
                    text = host.readSectionText(path)
                }
                val parsed = text?.let { moshi.adapter(clazz).fromJson(it) }
                if (parsed != null) {
                    firstAidFileStamp(path)?.let {
                        sharedFirstAidCache.put(path, it, text.length, parsed as Any)
                    }
                    scheduleFirstAidRefresh(path)
                    return@withContext parsed
                }
                // Nothing cached and no seed: the one genuine
                // network path — pull the file once (extracted
                // helper; this getter sits at the complexity gate).
                fetchFirstAidSectionFresh(path, clazz)
            } catch (e: Exception) {
                null
            }
        }

    /** The network tail of [getFirstAidSection]: manifest → download
     * → parse → memory-cache. Null on any failure. */
    private suspend fun <T> fetchFirstAidSectionFresh(path: String, clazz: Class<T>): T? {
        // Cache audit fix F2 (1.2.45, بند 6): the section screen
        // fires four of these loads in parallel at first open; each
        // used to fetch the manifest independently. The refresh
        // snapshot (60-second TTL) collapses the burst into one
        // shared fetch, exactly like every other refresh check.
        val entry = host.fetchManifestForRefresh()?.files?.get(path)
        val freshText = if (entry != null && host.downloadSection(path, entry).isSuccess) {
            host.readSectionText(path)
        } else {
            null
        }
        val fresh = freshText?.let { moshi.adapter(clazz).fromJson(it) }
        if (fresh != null) {
            firstAidFileStamp(path)?.let {
                sharedFirstAidCache.put(path, it, freshText?.length ?: 0, fresh as Any)
            }
        }
        return fresh
    }

    /** Step index (1 or 2): systems in book order + per-unit summaries
     * + booklet catalog. Path: "firstaid/index_step<step>.json". */
    suspend fun getFirstAidIndex(step: Int): FirstAidIndexDto? =
        getFirstAidSection("firstaid/index_step$step.json", FirstAidIndexDto::class.java)

    /** One unified unit package. Path: "firstaid/units<step>/<id>.json". */
    suspend fun getFirstAidUnit(step: Int, id: String): FirstAidUnitPackageDto? =
        getFirstAidSection("firstaid/units$step/$id.json", FirstAidUnitPackageDto::class.java)

    /** True when the unit package already sits in the section cache —
     * its getter then returns with no network wait at all. */
    fun isFirstAidUnitCached(step: Int, id: String): Boolean =
        host.getSectionFile("firstaid/units$step/$id.json").exists()

    /** Background warm-up of a step's unit packages (1.2.45, the
     * doctor's professional-cache standard): the moment the section's
     * indexes resolve, every not-yet-cached package of the step is
     * pulled silently on the refresh scope (bounded-parallel since
     * 1.2.48), so the first open of a unit is a cache hit instead of
     * a network fetch behind a spinner. Best-effort and silent by
     * contract: a failed package is simply planned again on the next
     * section entry, and the unit's own open remains the fallback fetch. */
    fun prefetchFirstAidUnits(step: Int, ids: List<String>) {
        val missing = FirstAidPrefetchRules.missing(ids) { isFirstAidUnitCached(step, it) }
        if (missing.isEmpty()) return
        firstAidRefreshScope.launch {
            // Bounded parallelism (1.2.48, performance item 9): the
            // packages are independent files, so the warm-up pulls a
            // few at a time instead of one by one — the first open of
            // a unit becomes a cache hit sooner on slow networks.
            ParallelFetch.mapBounded(missing, ParallelFetch.DOWNLOAD_CONCURRENCY) { id ->
                try {
                    getFirstAidUnit(step, id)
                } catch (_: Exception) {
                    // Silent: the open-path fetch stays the fallback.
                }
            }
        }
    }

    /** The integration layer: 157 topic links + integration sessions. */
    suspend fun getFirstAidIntegration(): FirstAidIntegrationDto? =
        getFirstAidSection("firstaid/integration.json", FirstAidIntegrationDto::class.java)

    /** The five printed Step-2 practice tests (499 questions as printed). */
    suspend fun getFirstAidBanks(): FirstAidBanksDto? =
        getFirstAidSection("firstaid/banks_step2.json", FirstAidBanksDto::class.java)

    /**
     * UWorld enrichment for one subject (build 1.2.63): responder
     * statistics + original explanation/attached figures, keyed by the
     * published question id. Dormant files — requested only by the
     * UWorld quiz and the First Aid bank layer.
     */
    suspend fun getUworldEnrichment(subjectName: String): UworldEnrichFileDto? =
        getFirstAidSection("uwenrich/$subjectName.json", UworldEnrichFileDto::class.java)

    /**
     * UWorld English originals for one subject (build 1.2.65): the
     * proven English stem/options/explanation per published
     * question id, from the uworlden sidecar files. Requested only
     * by the UWorld quiz, like the enrichment beside it.
     */
    suspend fun getUworldEnglish(subjectName: String): UworldEnglishFileDto? =
        getFirstAidSection("uworlden/$subjectName.json", UworldEnglishFileDto::class.java)

    /** First Aid Step 1 practice bank: index, per-subject files, links. */
    suspend fun getStep1BankIndex(): Step1BankIndexDto? =
        getFirstAidSection("firstaid/step1bank/index.json", Step1BankIndexDto::class.java)

    suspend fun getStep1BankSubject(code: String): Step1BankSubjectDto? =
        getFirstAidSection("firstaid/step1bank/$code.json", Step1BankSubjectDto::class.java)

    suspend fun getStep1BankLinks(): Step1BankLinksDto? =
        getFirstAidSection("firstaid/step1bank/links.json", Step1BankLinksDto::class.java)

    /** Step 2 unit/section links into the published UWorld bank. */
    suspend fun getStep2BankLinks(): Step2BankLinksDto? =
        getFirstAidSection("firstaid/step2bank_links.json", Step2BankLinksDto::class.java)

    /** Local file of a First Aid booklet PDF (library-download pattern:
     * a plain filesDir asset, downloaded on first open, then read by
     * the existing PdfViewerScreen). [relativePath] is the index's
     * booklet "file" value prefixed with "firstaid/", e.g.
     * "firstaid/booklets2/FirstAid-Step2-CARD-Booklet.pdf". */
    fun getFirstAidBookletFile(relativePath: String): File {
        val dir = File(context.filesDir, "firstaid_booklets")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, relativePath.replace('/', '_'))
    }


    suspend fun downloadFirstAidBooklet(
        relativePath: String,
        expectedSize: Long = 0L,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val targetFile = getFirstAidBookletFile(relativePath)
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        // PDF magic check (1.2.37 hardening): a real booklet starts
        // with the five bytes "%PDF-". Applied to the cached copy
        // AND to every fresh download before it is installed — a
        // right-size-but-wrong-content file (HTML error page, a
        // truncated transfer) must never reach the reader.
        fun hasPdfHeader(f: File): Boolean = try {
            if (!f.exists() || f.length() < PDF_HEADER_LENGTH) {
                false
            } else {
                f.inputStream().use { input ->
                    val head = ByteArray(PDF_HEADER_LENGTH)
                    var off = 0
                    while (off < head.size) {
                        val r = input.read(head, off, head.size - off)
                        if (r < 0) break
                        off += r
                    }
                    off == head.size && String(head, Charsets.US_ASCII) == "%PDF-"
                }
            }
        } catch (_: Exception) {
            false
        }
        if (isCompleteLocalFile(targetFile, expectedSize)) {
            if (hasPdfHeader(targetFile)) {
                return@withContext Result.success(targetFile)
            }
            // Cached copy has the right size but is not a PDF:
            // drop it and fall through to a fresh download.
            targetFile.delete()
        }
        // D4: resumable fetch — the partial survives network failures
        // and resumes by Range on the next attempt; it is deleted
        // only by the verification failures below.
        val fetched = host.fetchToTempResumable(
            requestFor = {
                okhttp3.Request.Builder()
                    .url("${WataniApi.BASE_URL}$relativePath")
                    .build()
            },
            tempFile = tempFile,
            expectedSize = expectedSize,
            onProgress = onProgress
        )
        if (fetched.isFailure) {
            return@withContext Result.failure(
                fetched.exceptionOrNull()
                    ?: Exception("تعذر تحميل الكتيّب — تحقق من الاتصال وحاول مجددًا.")
            )
        }
        // Post-transfer verification (1.2.37, kept): expected size
        // AND the PDF magic header. A mismatch is a VERIFICATION
        // failure — the only kind that deletes the partial.
        if (expectedSize > 0 && tempFile.length() != expectedSize) {
            val actualSize = tempFile.length()
            if (tempFile.exists()) tempFile.delete()
            return@withContext Result.failure(
                java.io.IOException(
                    "حجم الكتيّب غير مطابق: المتوقع $expectedSize بايت والواصل فعليًا $actualSize بايت — حُذفت النسخة الناقصة."
                )
            )
        }
        if (!hasPdfHeader(tempFile)) {
            if (tempFile.exists()) tempFile.delete()
            return@withContext Result.failure(
                java.io.IOException(
                    "الملف المحمّل ليس كتيّب PDF صالحًا: ترويسة %PDF- مفقودة من أول الملف — حُذفت النسخة التالفة."
                )
            )
        }
        if (!host.installTempFile(tempFile, targetFile)) {
            return@withContext Result.failure(
                java.io.IOException("تعذر تثبيت الكتيّب على الجهاز.")
            )
        }
        Result.success(targetFile)
    }

    /** Local file of one Step-1 First Aid media figure (disk asset on
     * the public origin, auscultation-clip pattern). The pack's media
     * [file] value is "media/<id>.png" relative to the unit; on the
     * origin the figure lives at "firstaid/media/<UNIT>/<id>.png". */
    fun getFirstAidMediaFile(unitId: String, mediaFile: String): File {
        val dir = File(context.filesDir, "firstaid_media")
        if (!dir.exists()) dir.mkdirs()
        val base = mediaFile.substringAfterLast('/')
        return File(dir, "${unitId}_$base")
    }

    /** Downloads one Step-1 media figure to its local file (no-op
     * success when already present). Figures download WITH their unit:
     * the unit player pulls every media entry of the open unit, then
     * the reference renderer shows each figure at its in-text marker. */
    suspend fun downloadFirstAidMedia(
        unitId: String,
        mediaFile: String,
        expectedSize: Long = 0L
    ): Result<File> =
        withContext(Dispatchers.IO) {
            val targetFile = getFirstAidMediaFile(unitId, mediaFile)
            val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
            if (targetFile.exists() && targetFile.length() > 0) {
                // D7: a cached figure is trusted only when its bytes
                // carry a known image signature — a truncated or
                // wrong-content file is dropped and re-downloaded
                // instead of being served forever.
                if (ImageHeaderCheck.fileMatchesKnownFormat(targetFile)) {
                    return@withContext Result.success(targetFile)
                }
                targetFile.delete()
            }
            // D4: resumable fetch (partial kept on network failure).
            // D7: the fetch enforces the Content-Length / expected
            // size (when a caller has one) before returning, and the
            // landed temp must pass the image-header check below.
            val base = mediaFile.substringAfterLast('/')
            val fetched = host.fetchToTempResumable(
                requestFor = {
                    okhttp3.Request.Builder()
                        .url("${WataniApi.BASE_URL}firstaid/media/$unitId/$base")
                        .build()
                },
                tempFile = tempFile,
                expectedSize = expectedSize
            )
            if (fetched.isFailure) {
                return@withContext Result.failure(
                    fetched.exceptionOrNull()
                        ?: Exception("تعذر تحميل الشكل — تحقق من الاتصال.")
                )
            }
            if (!ImageHeaderCheck.fileMatchesKnownFormat(tempFile)) {
                // Verification failure: the only kind that deletes
                // the partial (D4 rule).
                tempFile.delete()
                return@withContext Result.failure(
                    java.io.IOException("الملف المحمّل ليس صورة صالحة — حُذف ولن يُعرض.")
                )
            }
            if (!host.installTempFile(tempFile, targetFile)) {
                return@withContext Result.failure(
                    java.io.IOException("تعذر تثبيت الشكل على الجهاز.")
                )
            }
            Result.success(targetFile)
        }


    companion object {
        // ── First Aid load-path repair (1.2.43, doctor's device
        // report: section jank + «الواجهة الثابتة تكون عند الطالب من
        // تحميل التطبيق») ──────────────────────────────────────────
        // Before 1.2.43 every First Aid getter AWAITED a full manifest
        // network fetch inline before returning even a warm cached
        // copy (refreshSectionIfStale → fetchManifest, no TTL), the
        // section host awaited four such loads sequentially behind a
        // spinner, tab switches destroyed the composition and repeated
        // the whole chain, and nothing was parsed-cached in memory.
        // The pieces below implement the mandated shape: cache-first
        // with INSTANT return, refresh in the background (throttled),
        // a process-wide parsed cache stamped by the cache file's own
        // (mtime, length) so a refreshed file invalidates itself, a
        // 60-second TTL on the manifest used by refresh checks, and
        // bundled STRUCTURE seeds for the two step indexes.

        private val sharedFirstAidCache = EnvelopeCache<Any>()

        private val firstAidRefreshScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
        )

        private val firstAidRefreshStamps =
            java.util.concurrent.ConcurrentHashMap<String, Long>()

        private const val FIRST_AID_REFRESH_MIN_INTERVAL_MS = 5 * 60 * 1000L
        private const val PDF_HEADER_LENGTH = 5

        /** Bundled seeds: ONLY the two step indexes — the section's
         * navigation skeleton (system names, unit titles, counts).
         * No questions, no explanations, no unit content: those keep
         * flowing through the normal download path (the doctor's
         * standing rule against embedding valuable content in the
         * APK stands). The seed installs into the encrypted section
         * cache on first use and is then silently refreshed like any
         * cached copy, so a fresh install shows the section's full
         * structure instantly, offline. */
        private val FIRST_AID_SEED_ASSETS: Map<String, String> = mapOf(
            "firstaid/index_step1.json" to "firstaid/index_step1.json",
            "firstaid/index_step2.json" to "firstaid/index_step2.json"
        )
    }
}
