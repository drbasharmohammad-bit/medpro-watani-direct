package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * D16-C2 (wave 5, CLUSTER5 §4.3 seam (e), last WataniRepository
 * seam): the section-download core — the central encrypted
 * section read/write points, the section file/stat helpers, the
 * silent refresh family and the download/staging/install pipeline
 * — extracted from WataniRepository into its own repository. This
 * is a MOVE, not a rewrite: every function below is the
 * pre-extraction body verbatim, with the shared platform services
 * it always used (the downloaded-sections registry state and its
 * save, the manifest refresh fetch, the pair-download extraction
 * children in WataniRepositorySections.kt) now called through
 * [host], the WataniRepository that owns them. All public entry
 * points keep their names and signatures as one-line delegates on
 * WataniRepository, so no caller changed.
 *
 * The fetch half of staging (fetchSectionToTemp /
 * executeSectionFetch / copySectionBodyToTemp) and the shared
 * resumable-fetch core (fetchToTempResumable / installTempFile)
 * live on as same-package extension functions in the sibling
 * WataniSectionDownloadRepository*.kt files (TooManyFunctions
 * discipline, D16-A/B pattern); this class keeps exactly the 10
 * download-core members below plus the nested
 * [StagedSectionDownload] type, which moved WITH the core from
 * WataniRepository (its only outside consumer,
 * WataniRepositorySections.kt, re-points its import here).
 *
 * The shared fetch core moved with this family (decision,
 * D16-C2): its consumers are this core itself and the media
 * family via host delegates — WataniRepository keeps one-line
 * internal delegates for both, so the media/HLS call sites are
 * untouched, and the core's removal is what brings
 * WataniRepository under its line budget.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S14/T24:
// cache-read family returns null = «unavailable» (callers render that state); other sites convert to Result.failure
// or fall back to cache — documented family contract (the WataniRepository class-level keep, re-established
// here for the bodies that moved with this family).
// Crash fix 1.2.75 (Bug 3): the Moshi instance left with the
// whole-file count check — the streaming verifier needs none.
@Suppress("SwallowedException", "TooGenericExceptionCaught", "TooManyFunctions") // 1.2.73-private.
class WataniSectionDownloadRepository internal constructor(
    internal val context: Context,
    internal val host: WataniRepository
) {

    companion object {
        /** The question-bank families swept by
         * [refreshInstalledBankSections] (build 1.2.21; dawrat_sessions/
         * added 1.2.32 so an installed standalone dawra file receives
         * content corrections silently like every other bank file).
         * Single-file packs (concepts.json and friends) are NOT bank
         * sections and keep their own refresh paths. (D16-C2: moved
         * verbatim from the WataniRepository companion with its only
         * consumer.) */
        private val BANK_SECTION_PREFIXES =
            listOf("questions/", "questions_en/", "dawrat_jami3at/", "uworld/", "dawrat_sessions/")
    }

    internal fun getSectionFile(path: String): File {
        val dir = File(context.filesDir, "sections_cache")
        if (!dir.exists()) dir.mkdirs()
        val sanitized = path.replace('/', '_').replace('\\', '_')
        return File(dir, "$sanitized.json")
    }

    /**
     * Silent best-effort refresh of an already-downloaded section
     * (build 1.2.6): the self-loading pack screens call this AFTER a
     * local copy loaded successfully, so a republished pack reaches
     * the device without the user revisiting the sections manager.
     *
     * Contract: returns true only when a newer file was downloaded
     * and installed (the caller then re-reads the pack from disk).
     * ANY failure — offline, manifest fetch failure, stale cached
     * manifest, download/verification failure — returns false and
     * leaves the local copy untouched; this function never throws,
     * so callers can invoke it inside their existing load flow with
     * no error surfacing and no UI flicker.
     */
    suspend fun refreshSectionIfStale(path: String): Boolean {
        // التحديث اختياري افتراضياً: لا إعادة تحميل صامتة
        // إلا بمفتاح إجبار البيانات من السيرفر.
        if (!UpdateModeStore.isDataForced(context)) return false
        var result = false
        try {
            val manifest = host.fetchManifestForRefresh()
            val entry = manifest?.files?.get(path)
            val entity = host.downloadedSectionsState.value
                .firstOrNull { it.sectionPath == path }
            if (manifest != null && entry != null && sectionNeedsRefresh(entity, entry)) {
                result = downloadSection(path, entry, skipIfBusy = true).isSuccess
            }
        } catch (e: Exception) {
            result = false
        }
        return result
    }

    /**
     * Bank auto-update (build 1.2.21): the self-loading packs refresh
     * themselves on open via [refreshSectionIfStale], but the question
     * banks never called it from any screen — an installed bank only
     * updated when the student noticed the «تحميل» button return in
     * the section list and pressed it. This applies the SAME stale
     * check ([sectionNeedsRefresh] against a freshly fetched manifest)
     * to every ALREADY-INSTALLED section of the bank families
     * (questions/, questions_en/, dawrat_jami3at/, uworld/,
     * dawrat_sessions/) and
     * re-downloads the stale ones through the standard [downloadSection]
     * path — atomic as always: size + family hash + real count are
     * verified before install, and any failure keeps the working copy.
     *
     * Contract mirrors [refreshSectionIfStale]: best-effort.
     * Sections that were never installed are NEVER downloaded here
     * (no entity -> skipped), the concepts pack is deliberately not
     * part of this sweep (it has its own explicit Library download
     * card), paths in [excludePaths] (a manual download in flight on
     * the same file) are skipped, and any failure leaves the local
     * copies untouched.
     *
     * 2026-12-23 (أمر المالك): التحديث لم يعد صامتاً عن الأسئلة
     * الجديدة — يرجع تنبيهاً لكل ملف دورة محمّل سابقاً زاد عدد
     * أسئلته ونزل تحديثه بنجاح فعلاً، ليعرف الطالب ماذا وصله
     * وبأي مادة. التصحيح بنفس العدد يبقى صامتاً كما كان.
     */
    suspend fun refreshInstalledBankSections(
        excludePaths: Set<String> = emptySet()
    ): List<CourseUpdateNotice> {
        var result: List<CourseUpdateNotice> = emptyList()
        try {
            val manifest = host.fetchManifest().getOrNull()
            val files = manifest?.files
            if (files != null) {
                val installed = host.downloadedSectionsState.value.filter { entity ->
                    entity.sectionPath !in excludePaths &&
                        BANK_SECTION_PREFIXES.any { entity.sectionPath.startsWith(it) }
                }
                // قبل أي تنزيل: من زاد عدد أسئلته عمّا على الجهاز؟
                val pendingNotices = detectCourseUpdateNotices(files, installed)
                    .associateBy { it.path }
                // 1.2.106 owner spec: course-group files are
                // NEVER auto-downloaded here. The student is
                // notified and presses «حمّل الجديد» above the
                // section/university, which downloads only the
                // changed files. Silent refresh remains only
                // for families outside those groups.
                val toRefresh = if (!UpdateModeStore.isDataForced(context)) {
                    emptyList()
                } else installed.mapNotNull { entity ->
                    if (isGroupManagedPath(entity.sectionPath)) return@mapNotNull null
                    val entry = files[entity.sectionPath] ?: return@mapNotNull null
                    if (sectionNeedsRefresh(entity, entry)) entity to entry else null
                }
                // Bounded parallelism (1.2.48, performance item 9): the
                // per-section downloads are independent; the registry
                // save reloads the full prefs state after each section
                // lands, so concurrent saves stay consistent.
                ParallelFetch.mapBounded(
                    toRefresh, ParallelFetch.DOWNLOAD_CONCURRENCY
                ) { (entity, entry) ->
                    entity.sectionPath to downloadSection(entity.sectionPath, entry).isSuccess
                }
                result = pendingNotices.values.toList()
            }
        } catch (e: Exception) {
            result = emptyList()
        }
        return result
    }

    // ------------------------------------------------------------------
    // Phase-2 hardening (Nov 2026): encrypted sections_cache.
    // THE central read/write point for section files — every getter
    // below reads through [readSectionText] and every save goes
    // through [writeSectionText]/[writeSectionFile], which store
    // AES-GCM ciphertext (see SectionCacheCrypto). Legacy plaintext
    // files are migrated to encrypted form on first read there.
    // (The ByteArray save variant was removed in 1.2.70: D5 made
    // every section save stream from a verified file instead.)
    // ------------------------------------------------------------------

    internal fun readSectionText(path: String): String? =
        SectionCacheCrypto.readText(context, getSectionFile(path))

    /** 1.2.110 streaming section read: JSON parsers consume the
     * decrypted stream directly, no whole-file String in memory. */
    internal fun <T> withSectionStream(
        path: String,
        block: (java.io.InputStream) -> T?
    ): T? = SectionCacheCrypto.withDecryptedStream(context, getSectionFile(path), block)

    internal fun writeSectionText(path: String, text: String): Boolean =
        SectionCacheCrypto.writeText(getSectionFile(path), text)

    /** D5: streaming install — encrypts a verified plaintext FILE
     * into the section store without loading it into memory. */
    internal fun writeSectionFile(path: String, plainFile: File): Boolean =
        SectionCacheCrypto.writeFile(getSectionFile(path), plainFile)

    suspend fun downloadSection(
        path: String,
        entry: ManifestFileEntry,
        onProgress: (Float) -> Unit = {},
        skipIfBusy: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        // 1.2.70 M8: refuse BEFORE the first byte when the device
        // cannot hold the section plus the reserve — the old path
        // died mid-download with a generic error on a full phone.
        if (!DiskSpace.hasRoomFor(context.filesDir, entry.size ?: 0L)) {
            return@withContext Result.failure(Exception(DiskSpace.INSUFFICIENT_MESSAGE))
        }
        val staged = stageSectionDownload(path, entry, onProgress, skipIfBusy)
            .getOrElse { return@withContext Result.failure(it) }
        val installed = installStagedSectionDownload(staged)
        // الـ100٪ هنا فقط: بعد التحقق والتثبيت فعلياً.
        if (installed.isSuccess) onProgress(1f)
        installed
    }

    /**
     * Pair-atomic download of a university subject and its «حسب
     * السنوات» twin (cache audit fix F4, 1.2.45). Before this, the
     * pair was downloaded as two sequential single downloads from
     * the view model: a twin failure left the NEW subject file
     * installed beside the OLD years file (version skew inside the
     * pair), and a first download that died between the two left a
     * subject file installed that no surface may present (the
     * pair-up-to-date verdict hides it — no data loss, but the
     * atomicity of بند 4 was incomplete).
     *
     * Both files are now STAGED first — fetched to their temp
     * files and fully verified (size + family hash + real count
     * via [SectionVerification]) — and only when BOTH verifications
     * pass is either file written and registered. Any failure
     * before the writes deletes both temps and leaves the working
     * pair exactly as it was. Progress is reported across the pair
     * (subject half, then twin half).
     */
    suspend fun downloadSectionPair(
        path: String,
        entry: ManifestFileEntry,
        twinPath: String,
        twinEntry: ManifestFileEntry,
        onProgress: (Float) -> Unit = {}
    ): Result<Int> = withContext(Dispatchers.IO) {
        val staged = host.downloadSectionPairException(path, entry, twinPath, twinEntry, onProgress)
            .getOrElse { return@withContext Result.failure(it) }
        val (failure, backup) = host.downloadSectionPairFile(staged.first, staged.second, path)
        if (failure != null) return@withContext failure
        val installed = host.downloadSectionPairContent(staged.second, path, backup!!)
        // الـ100٪ هنا فقط: بعد تثبيت الملفين معاً فعلياً.
        if (installed.isSuccess) onProgress(1f)
        installed
    }

    /** One fully downloaded + verified section file, staged in its
     * temp file and ready to install (see [stageSectionDownload]).
     * [computedHash] and [actualCount] are derived from the staged
     * plaintext during verification — the registry never stores a
     * verbatim copy of the manifest's declared values (F-01). */
    internal class StagedSectionDownload(
        val path: String,
        val entry: ManifestFileEntry,
        val tempFile: File,
        val computedHash: String,
        val actualCount: Int,
        val subjectIndex: SubjectIndexEntry? = null
    )

    /**
     * The fetch + verify half of a section download: device gate,
     * gateway/Pages fetch into the temp file (Range-resumed), then
     * F-01/F-02 verification of the staged plaintext (manifest size
     * + family hash, then the real parsed count via
     * [SectionVerification]). NOTHING is written to the section
     * cache and nothing is registered here — that is
     * [installStagedSectionDownload], so [downloadSectionPair] can
     * stage two files and install them only when both verify.
     *
     * Temp-file discipline matches the historical single download:
     * a verification failure deletes the temp (its bytes are proven
     * wrong); a network/auth failure KEEPS it, so a later attempt
     * resumes via Range instead of restarting.
     */
    internal suspend fun stageSectionDownload(
        path: String,
        entry: ManifestFileEntry,
        onProgress: (Float) -> Unit = {},
        skipIfBusy: Boolean = false
    ): Result<StagedSectionDownload> = withContext(Dispatchers.IO) {
        SectionDownloadGate.withSection(path, skipIfBusy) {
            stageSectionDownloadLocked(path, entry, onProgress)
        } ?: Result.failure(Exception("هذا القسم يُحمَّل الآن بالفعل."))
    }

    private suspend fun stageSectionDownloadLocked(
        path: String,
        entry: ManifestFileEntry,
        onProgress: (Float) -> Unit
    ): Result<StagedSectionDownload> = withContext(Dispatchers.IO) {
        try {
            val file = getSectionFile(path)
            val tempFile = File(file.parentFile, "${file.name}.tmp")

            // 1.2.67 weak-connection fix: the fetch runs under
            // SectionDownloadRetry — a mid-body drop on a flaky
            // connection no longer kills the attempt; it backs off
            // (2s/5s/12s, 3 retries) and resumes by Range from the
            // temp bytes already on disk. Terminal decisions (gate,
            // activation) surface immediately, unchanged.
            val completeTemp = entry.size != null && tempFile.exists() &&
                tempFile.length() == entry.size &&
                isSectionResumeSafe(
                    SectionResumeMeta.read(SectionResumeMeta.fileFor(tempFile)), entry
                )
            if (!completeTemp) {
                SectionDownloadRetry.run {
                    fetchSectionToTemp(path, entry, tempFile, onProgress)
                }.getOrElse { return@withContext Result.failure(it) }
            }

            // Phase-2 hardening (Nov 2026) — verification order is
            // UNCHANGED, only the final persisted form changed:
            // F-01/F-02 verification still runs on the PLAINTEXT bytes
            // (the downloaded temp file), BEFORE anything is saved;
            // the section is then stored ENCRYPTED (SectionCacheCrypto)
            // and the plaintext temp is deleted, so no plaintext
            // question JSON ever persists in sections_cache. The old
            // working copy is replaced only by the checked encrypted
            // write (F-07 spirit): a failed verification or a failed
            // encryption leaves the previously installed copy untouched.
            // D5: verification streams the staged file — size from
            // its length, family hash computed in 64 KB chunks
            // (incremental Blake2b / SHA-256); the file is never
            // read whole into a ByteArray. Crash fix 1.2.75 (Bug 3
            // — OOM): the count check streams too, through
            // [SectionStreamingVerify.verifySectionCountFile] — the
            // old `tempFile.readText()` loaded the whole 16+ MB
            // section JSON into one String just to count it. There
            // is no whole-file read left in this function.
            // F-01 with stale-manifest recovery (1.2.73-private,
            // the approach fix — the Dec 2026 ophthalmology
            // incident): the manifest entry the UI seeded from can
            // be STALE — the app seeds its section lists from the
            // on-disk manifest cache, and the Cloudflare edge near
            // Syria can serve a cached manifest older than the file
            // just published (ophthalmology: expected 211,690 by
            // the old manifest, actual 1,112,276 — the section
            // refused to load even after sign-out + a full app
            // restart). A size/hash mismatch against a stale entry
            // is NOT proof the file is wrong, so it never
            // hard-fails the download by itself. Recovery order
            // (see [effectiveEntryForStagedFile]):
            //   1. Re-fetch a FRESH manifest and re-check the same
            //      path against the fresh entry — a match means the
            //      stale entry was the problem (and the fresh entry
            //      is the one the install registers against; the
            //      fetch also refreshes the on-disk manifest cache).
            //   2. A remaining mismatch REJECTS the staged file
            //      (temp deleted, caller retries): accepting a
            //      well-formed but stale cached copy and
            //      registering its own hash made the update
            //      "succeed" with old content and never retry.
            val effectiveEntry = effectiveEntryForStagedFile(path, tempFile, entry)
                ?: run {
                    // Matches neither the seeded nor a fresh
                    // manifest entry: proven wrong/stale bytes.
                    // Delete the temp (a Range resume would keep
                    // serving them) and fail so the caller retries
                    // the download; the installed copy is untouched.
                    tempFile.delete()
                    SectionResumeMeta.delete(SectionResumeMeta.fileFor(tempFile))
                    return@withContext Result.failure(
                        Exception("وصلت نسخة قديمة من الملف — أعد المحاولة.")
                    )
                }
            val computedHash = SectionVerification.manifestHashHex(path, tempFile)

            // F-02/F-03/F-04: content verification (streaming core
            // in SectionStreamingVerify): real parse + honest
            // declared-count comparison, no coerced counts anywhere.
            // The staged file is streamed, never read whole.
            val (actualCount, subjectIndex) = try {
                SectionStreamingVerify.verifySectionFile(path, tempFile)
            } catch (e: IllegalStateException) {
                tempFile.delete()
                SectionResumeMeta.delete(SectionResumeMeta.fileFor(tempFile))
                return@withContext Result.failure(Exception(e.message))
            }

            Result.success(
                StagedSectionDownload(
                    path = path,
                    entry = effectiveEntry,
                    tempFile = tempFile,
                    computedHash = computedHash,
                    actualCount = actualCount,
                    subjectIndex = subjectIndex
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: ActivationRevokedException) {
            // Typed revocation passes through unwrapped (M3): callers
            // distinguish it from ordinary download failures.
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(Exception("تعذر التحميل — تحقق من اتصال الإنترنت وحاول مجددًا.", e))
        }
    }

    /**
     * Stale-manifest recovery for the F-01 check (1.2.73-private,
     * the approach fix — see the recovery-order comment in
     * [stageSectionDownload]). Returns the manifest entry the
     * staged file should be registered against: the FRESH entry
     * when a fresh manifest fetch re-checks the file as matching
     * (the seeded entry was stale), the ORIGINAL entry when it
     * already matches, and null when the file matches neither —
     * the caller then deletes the temp and fails for a retry.
     */
    private suspend fun effectiveEntryForStagedFile(
        path: String,
        tempFile: File,
        entry: ManifestFileEntry
    ): ManifestFileEntry? {
        val entryMismatch = SectionVerification.manifestMismatch(
            path, tempFile, entry.size, entry.hash
        ) != null
        if (!entryMismatch) return entry
        val freshEntry = host.fetchManifest().getOrNull()?.files?.get(path)
        val freshMismatch = freshEntry?.let {
            SectionVerification.manifestMismatch(path, tempFile, it.size, it.hash) != null
        }
        return if (SectionVerification.manifestAcceptsStagedFile(true, freshMismatch)) {
            freshEntry
        } else {
            null
        }
    }

    /**
     * The install half of a section download: the staged, verified
     * plaintext is stored ENCRYPTED through the central write point,
     * the temp is deleted, and the section is registered with the
     * hash/count computed during verification. A failed write
     * deletes the temp and leaves the previously installed copy
     * untouched.
     */
    internal fun installStagedSectionDownload(staged: StagedSectionDownload): Result<Int> {
        // D5: the GCM encryption streams from the staged temp file
        // directly (ContentEncryption.encryptFile) — no in-memory
        // copy of the section exists at install time.
        if (!writeSectionFile(staged.path, staged.tempFile)) {
            staged.tempFile.delete()
            SectionResumeMeta.delete(SectionResumeMeta.fileFor(staged.tempFile))
            return Result.failure(Exception("تعذر حفظ ملف القسم على الجهاز — أعد المحاولة."))
        }
        staged.tempFile.delete()
        SectionResumeMeta.delete(SectionResumeMeta.fileFor(staged.tempFile))

        // F-01: the registry stores the hash COMPUTED from the
        // verified plaintext (never a verbatim copy of entry.hash),
        // so isSectionUpToDate compares two independently derived
        // values and a swapped/corrupt file cannot look current.
        val entity = DownloadedSectionEntity(
            sectionPath = staged.path,
            version = staged.entry.version ?: "1.0",
            hash = staged.computedHash,
            count = staged.actualCount,
            downloadedAt = System.currentTimeMillis()
        )
        host.saveDownloadedSection(entity)
        staged.subjectIndex?.let { index ->
            host.pack.persistSubjectIndexEntry(staged.path, staged.computedHash, index)
        }
        // Gentle lease: a successful restricted download is a
        // successful server verification.
        if (WorkerActivationApi.requiresActivation(context, staged.path)) {
            WorkerActivationApi.noteServerVerified(context)
        }
        // «زوادة الطالب» (1.2.51): a full national-bank subject
        // download brings the subject's tips pack with it — the
        // pack entry comes from the same manifest snapshot family
        // (fetchManifestForRefresh), and the hook is fire-and-forget:
        // a tips failure can never fail or delay the bank download.
        if (staged.path.startsWith("questions/")) {
            val tipsSubject = staged.path.removePrefix("questions/")
                .removeSuffix(".json")
            if (TipsContract.isTipsSubject(tipsSubject)) {
                                // FIRE-AND-FORGET (1.2.70 M11, unified wording): this launch is
                        // deliberately ownerless — a short, self-contained, fully
                        // try/caught side effect whose result nobody awaits and whose
                        // loss on process death is acceptable (the durable state lives
                        // on disk / is re-driven by the next trigger). Do NOT convert
                        // it into a stored Job unless a caller needs its result or its
                        // cancellation; if it ever grows a result, it moves to a
                        // lifecycle-owned scope instead.
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val tipsEntry = host.fetchManifestForRefresh()?.files
                            ?.get(TipsContract.packPath(tipsSubject))
                        TipsRepository.ensurePack(context, tipsSubject, tipsEntry)
                    } catch (_: Exception) {
                    }
                }
            }
        }
        return Result.success(staged.actualCount)
    }

    /** Deletes one section's local copy + registry + index so a
     * corrupt cache heals by redownloading that subject only,
     * never by clearing all app data. */
    fun sectionTempBytes(path: String): Long {
        val file = getSectionFile(path)
        val temp = File(file.parentFile, "${file.name}.tmp")
        return if (temp.exists()) temp.length() else 0L
    }

    fun clearSectionCache(path: String) {
        val file = getSectionFile(path)
        file.delete()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.delete()
        SectionResumeMeta.delete(SectionResumeMeta.fileFor(temp))
        host.manifestStore.removeDownloadedSection(path)
        host.subjectEnvelopeCache.evict(path)
        host.yearsEnvelopeCache.evict(path)
        try {
            context.getSharedPreferences(WataniRepository.SUBJECT_INDEX_PREFS, Context.MODE_PRIVATE)
                .edit().remove(path).apply()
        } catch (_: Exception) {
        }
    }
}
