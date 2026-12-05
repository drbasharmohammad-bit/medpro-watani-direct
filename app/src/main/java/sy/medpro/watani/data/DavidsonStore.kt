package sy.medpro.watani.data

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Build 1.2.56 — Davidson offline store, following the sections'
 * standing rules: cache-first reads, ATOMIC downloads (a file is
 * written to a temp sibling and renamed into place only when
 * complete, so a killed download never leaves a torn file), and a
 * per-language manifest of SHA-256 fingerprints
 * (`manifest_<lang>.json` next to the cached files) that every
 * read verifies before parsing — a fingerprint mismatch is a
 * cache miss, never a parse of corrupt bytes.
 *
 * Progress is per language track in its own SharedPreferences
 * file, under the keys `davidson_en` / `davidson_ar`: the set of
 * unit ids whose exit test the student passed (≥60%, the First
 * Aid rule in [DavidsonAccess]).
 *
 * Build 1.2.73 (private update) — the store is parameterised
 * by [DavTrack] (default: the Davidson track, so every
 * existing caller is unchanged): the track supplies the
 * content base, the cache root, the prefs file and the
 * progress-key prefix, so a second track (Wadih, Arabic-only,
 * no layers, no booklets) reuses this whole store with a
 * separate cache and separate progress that can never collide
 * with Davidson's. A track without layers or booklets skips
 * those phases of the download and revalidation rounds
 * instead of fetching URLs that do not exist.
 */
class DavidsonStore(context: Context, val track: DavTrack = DavTrack.DAVIDSON) {

    private val appContext = context.applicationContext
    private val moshi = sy.medpro.watani.security.NetworkFactory.moshi

    /** 1.2.70 D2: ONE shared OkHttp client for every Davidson fetch
     * (was: raw HttpURLConnection, a single attempt, a 20 s timeout
     * for connect AND read, whole bodies via readBytes()). Timeouts
     * follow the app's download discipline: generous read timeout,
     * no overall call cap (the read timeout detects a dead stall) —
     * superseded as a construction site by the D12 NetworkFactory
     * download profile when that lands. */
    private val client: OkHttpClient =
        sy.medpro.watani.security.NetworkFactory.client(
            sy.medpro.watani.security.NetworkFactory.Profile.DOWNLOAD
        )

    /** Process-cached content manifest for first-download
     * verification (short TTL): one fetch serves a whole track
     * download's booklet + figure checks. */
    @Volatile private var manifestCache: Map<String, DavidsonManifestEntryDto>? = null
    @Volatile private var manifestCacheAtMs: Long = 0L

    private fun contentManifestCached(): Map<String, DavidsonManifestEntryDto> {
        val cached = manifestCache
        if (cached != null &&
            System.currentTimeMillis() - manifestCacheAtMs < MANIFEST_CACHE_TTL_MS
        ) {
            return cached
        }
        val fresh = loadContentManifest()
        if (fresh.isNotEmpty()) {
            manifestCache = fresh
            manifestCacheAtMs = System.currentTimeMillis()
        }
        return fresh
    }

    fun rootDir(): File = File(appContext.filesDir, track.rootDirName).apply { mkdirs() }

    private fun cacheFile(relPath: String): File = File(rootDir(), relPath)

    private fun manifestFile(lang: String): File = cacheFile("manifest_" + lang + ".json")

    private fun loadManifest(lang: String): MutableMap<String, String> {
        manifestReadCountForTest++
        val file = manifestFile(lang)
        if (!file.isFile) return mutableMapOf()
        return runCatching {
            val type = com.squareup.moshi.Types.newParameterizedType(
                Map::class.java, String::class.java, String::class.java
            )
            moshi.adapter<Map<String, String>>(type).fromJson(file.readText()).orEmpty().toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    private fun saveManifest(lang: String, manifest: Map<String, String>) {
        val type = com.squareup.moshi.Types.newParameterizedType(
            Map::class.java, String::class.java, String::class.java
        )
        writeAtomic(manifestFile(lang), moshi.adapter<Map<String, String>>(type).toJson(manifest))
    }

    /** Writes [text] atomically: temp sibling, then rename.
     * 1.2.70 D11: a failed rename no longer falls back to writing
     * directly over the live target (the fallback turned the safety
     * mechanism itself into a non-atomic write) — the old file is
     * kept, the temp dropped, and false returned; readers treat the
     * stale copy through the fingerprint check as before. */
    private fun writeAtomic(target: File, text: String): Boolean {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        return if (tmp.renameTo(target)) {
            true
        } else {
            tmp.delete()
            false
        }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /** Records one downloaded file + its fingerprint, atomically. */
    fun putCached(lang: String, relPath: String, text: String) {
        writeAtomic(cacheFile(relPath), text)
        val manifest = loadManifest(lang)
        manifest[relPath] = sha256(text)
        saveManifest(lang, manifest)
    }

    /**
     * 1.2.70 M12 — the «is it downloaded?» verdict for a set of unit
     * ids, WITHOUT reading any unit's content.
     *
     * Before M12 the map screens computed this as
     * `ids.all { readCached(path) != null }` — and readCached loads
     * the fingerprint manifest AND reads + SHA-256-hashes the WHOLE
     * unit file, per unit, per map open (95 units on a full track).
     * This verdict reads the manifest ONCE and then checks only
     * metadata: a manifest entry exists for the unit's path and the
     * file exists with a non-zero length. Content integrity is NOT
     * weakened where it matters: actually OPENING a unit still goes
     * through [readCached]'s full fingerprint verification — this
     * function only drives the «downloaded» badge.
     */
    fun isDownloaded(lang: String, ids: List<String>): Boolean {
        if (ids.isEmpty()) return false
        val manifest = loadManifest(lang)
        return ids.all { id ->
            val path = track.unitCachePath(lang, id)
            val file = cacheFile(path)
            manifest.containsKey(path) && file.isFile && file.length() > 0L
        }
    }

    /** Verified cache read: null unless the file exists AND its
     * fingerprint matches the manifest entry. */
    fun readCached(lang: String, relPath: String): String? {
        val file = cacheFile(relPath)
        val expected = loadManifest(lang)[relPath]
        val text = if (file.isFile) runCatching { file.readText() }.getOrNull() else null
        return if (text != null && expected != null && sha256(text) == expected) text else null
    }

    fun parseIndex(json: String): DavidsonIndexDto? =
        runCatching { moshi.adapter(DavidsonIndexDto::class.java).fromJson(json) }.getOrNull()

    fun parseUnit(json: String): DavidsonUnitDto? =
        runCatching { moshi.adapter(DavidsonUnitDto::class.java).fromJson(json) }.getOrNull()

    fun parseLayer(json: String): DavidsonLayerDto? =
        runCatching { moshi.adapter(DavidsonLayerDto::class.java).fromJson(json) }.getOrNull()

    /** Cache-first load: the verified cache wins; otherwise the
     * network copy is fetched, stored and returned. */
    private suspend fun <T> loadCachedFirst(
        lang: String,
        relPath: String,
        url: String,
        parse: (String) -> T?
    ): T? {
        val cached = readCached(lang, relPath)?.let { parse(it) }
        if (cached != null) return cached
        val fresh = fetch(url)
        if (fresh != null) putCached(lang, relPath, fresh)
        return fresh?.let { parse(it) }
    }

    suspend fun loadIndex(lang: String): DavidsonIndexDto? = loadCachedFirst(
        lang, track.indexCachePath(lang), track.indexUrl(lang), ::parseIndex
    )

    /**
     * Silent revalidation of ONE text file (build 1.2.57 —
     * the phase-0 cache was sticky forever): refetch it and
     * replace the cached copy ONLY when the fresh bytes
     * differ, so a server-side content fix reaches an
     * already-installed app on its next section open.
     * Returns true when the cache changed. A network
     * failure simply keeps the cache.
     */
    private suspend fun revalidateText(lang: String, relPath: String, url: String): Boolean {
        val fresh = fetch(url)
        val changed = DavidsonAccess.revalidationReplaces(readCached(lang, relPath), fresh)
        if (changed) putCached(lang, relPath, fresh!!)
        return changed
    }

    suspend fun revalidateIndex(lang: String): Boolean =
        revalidateText(lang, track.indexCachePath(lang), track.indexUrl(lang))

    suspend fun revalidateUnit(lang: String, unitId: String): Boolean = revalidateText(
        lang, track.unitCachePath(lang, unitId), track.unitUrl(lang, unitId)
    )

    suspend fun revalidateLayer(lang: String, layerFile: String): Boolean =
        revalidateText(lang, lang + "/" + layerFile, track.layerUrl(lang, layerFile))

    /** The booklet's silent revalidation (streamed, like its load):
     * the fresh copy is downloaded to a temp sibling and replaces
     * the cache only when its size/fingerprint actually differ. */
    suspend fun revalidateBooklet(lang: String, chapter: Int): Boolean {
        val target = cacheFile(track.bookletCachePath(lang, chapter))
        return replaceFromDownload(track.bookletUrl(lang, chapter), target, null)
    }

    /** The published content manifest, fetched once per
     * revalidation round (build 1.2.59): per-path size +
     * sha256[:16] — the cheap freshness truth for figures. */
    private fun loadContentManifest(): Map<String, DavidsonManifestEntryDto> {
        val text = fetch(DavidsonAccess.CONTENT_MANIFEST_URL) ?: return emptyMap()
        return runCatching {
            moshi.adapter(DavidsonManifestDto::class.java).fromJson(text)?.files.orEmpty()
        }.getOrDefault(emptyMap())
    }

    /** sha256[:16] of a local file — the content manifest's
     * fingerprint convention.
     *
     * 1.2.70 M4a: the digest is fed in 64KB chunks — the old body
     * read the WHOLE file into memory (`file.readBytes()`) for a
     * 16-char fingerprint, on files that can be whole PDF booklets.
     * The chunked update produces the identical digest. */
    private fun sha256File16(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(HASH_CHUNK_BYTES)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }.substring(0, MANIFEST_HASH_LENGTH)
    }.getOrNull()

    /** One cached figure's silent revalidation — CHEAP since
     * build 1.2.59: the cached copy is compared against its
     * content-manifest entry (file size + a locally computed
     * fingerprint — no download at all) and re-fetched ONLY
     * when the entry proves it changed; without an entry the
     * cache is kept as is. A figure that was never cached is
     * left to its normal load / the unit-open prefetch. */
    suspend fun revalidateFigure(image: String, entry: DavidsonManifestEntryDto?): Boolean {
        val path = image.trim().trimStart('/')
        val target = cacheFile(path)
        return when {
            path.isBlank() || path.startsWith("http") || !target.isFile -> false
            entry == null -> false
            !DavidsonAccess.figureStale(target.length(), sha256File16(target), entry.size, entry.hash) -> false
            else -> replaceFromDownload(track.baseUrl + path, target, entry)
        }
    }

    /** One text file's CHEAP silent revalidation (build
     * 1.2.60 — PERF_LOG §5.5 extended from figures to every
     * track file): with a content-manifest entry, the cached
     * copy's size + sha256[:16] are compared locally and the
     * file is refetched ONLY when proven stale. Without an
     * entry (or without a readable cache) it falls back to
     * the wholesale compare, so the 1.2.58 cache-heal
     * guarantee never depends on the manifest being there. */
    private suspend fun revalidateTextCheap(
        lang: String,
        relPath: String,
        url: String,
        entry: DavidsonManifestEntryDto?
    ): Boolean {
        val cached = if (entry == null) null else readCached(lang, relPath)
        return when {
            entry == null || cached == null -> revalidateText(lang, relPath, url)
            else -> {
                val size = cached.toByteArray(Charsets.UTF_8).size.toLong()
                val hash = sha256(cached).substring(0, MANIFEST_HASH_LENGTH)
                when {
                    !DavidsonAccess.fileStale(size, hash, entry.size, entry.hash) -> false
                    else -> {
                        val fresh = fetch(url)
                        if (DavidsonAccess.revalidationReplaces(cached, fresh)) {
                            putCached(lang, relPath, fresh!!)
                            true
                        } else {
                            false
                        }
                    }
                }
            }
        }
    }

    /** One booklet's cheap revalidation: the manifest-entry
     * path of [revalidateTextCheap] for the PDF bytes. */
    private suspend fun revalidateBookletCheap(
        lang: String,
        chapter: Int,
        entry: DavidsonManifestEntryDto?
    ): Boolean {
        val target = cacheFile(track.bookletCachePath(lang, chapter))
        val stale = when {
            entry == null || !target.isFile -> null
            else -> DavidsonAccess.fileStale(target.length(), sha256File16(target), entry.size, entry.hash)
        }
        return when (stale) {
            false -> false
            else -> revalidateBooklet(lang, chapter)
        }
    }

    /**
     * Silent WHOLE-TRACK revalidation (build 1.2.58 — the
     * phase-0 cache trap: 1.2.57 revalidated the index alone,
     * while units, layers and the booklet stayed cache-first
     * forever, so a device that cached the phase-0 files kept
     * rendering them — emergency drills empty because the old
     * layer used prompt/answer keys, a booklet without the
     * book's figures). Every file of the track is checked and
     * replaced ONLY when its bytes differ; a network failure
     * keeps the cache. Returns true when anything changed.
     * (Build 1.2.59: figures check against the content
     * manifest, never wholesale. Build 1.2.60: the same cheap
     * manifest check covers the index, the units, the layers
     * and every chapter's booklet — a wholesale refetch now
     * happens only for a file the manifest proves stale, or
     * one it does not list at all.)
     */
    suspend fun revalidateTrack(lang: String): Boolean {
        val manifest = loadContentManifest()
        fun entry(relPath: String) = manifest[track.manifestKey(relPath)]
        var changed = revalidateTextCheap(
            lang, track.indexCachePath(lang), track.indexUrl(lang),
            entry(track.indexCachePath(lang))
        )
        val index = loadIndex(lang) ?: return changed
        if (revalidateUnitsAndLayers(lang, index, ::entry)) changed = true
        if (revalidateBooklets(lang, index, ::entry)) changed = true
        if (revalidateFigures(lang, index, manifest)) changed = true
        return changed
    }

    /** The units' and the three layers' cheap revalidation. */
    private suspend fun revalidateUnitsAndLayers(
        lang: String,
        index: DavidsonIndexDto,
        entry: (String) -> DavidsonManifestEntryDto?
    ): Boolean {
        var changed = false
        for (summary in DavidsonAccess.unitsOf(index)) {
            val id = summary.id?.takeIf { it.isNotBlank() } ?: continue
            val path = track.unitCachePath(lang, id)
            if (revalidateTextCheap(lang, path, track.unitUrl(lang, id), entry(path))) changed = true
        }
        // 1.2.73: a track without layers (Wadih) has no layer
        // files to revalidate — fetching them would 404.
        if (!track.hasLayers) return changed
        for (layerFile in DavidsonAccess.LAYER_FILES) {
            val path = lang + "/" + layerFile
            if (revalidateTextCheap(lang, path, track.layerUrl(lang, layerFile), entry(path))) {
                changed = true
            }
        }
        return changed
    }

    /** Every chapter's booklet, cheaply revalidated. A track
     * without booklets (Wadih) has nothing to revalidate. */
    private suspend fun revalidateBooklets(
        lang: String,
        index: DavidsonIndexDto,
        entry: (String) -> DavidsonManifestEntryDto?
    ): Boolean {
        if (!track.hasBooklets) return false
        var changed = false
        val chapters = DavidsonAccess.chaptersOf(index).mapNotNull { it.chapter }.distinct()
        for (chapter in chapters) {
            val path = track.bookletCachePath(lang, chapter)
            if (revalidateBookletCheap(lang, chapter, entry(path))) changed = true
        }
        return changed
    }

    /** The figures' cheap revalidation (build 1.2.59): one
     * manifest serves every figure's freshness check, and
     * only a proven-stale figure is re-downloaded. */
    private suspend fun revalidateFigures(
        lang: String,
        index: DavidsonIndexDto,
        manifest: Map<String, DavidsonManifestEntryDto>
    ): Boolean {
        var changed = false
        val ids = DavidsonAccess.unitsOf(index).mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
        val images = ids.flatMap { id ->
            loadUnit(lang, id)?.blocks.orEmpty()
                .mapNotNull { it.image?.trim()?.takeIf { p -> p.isNotBlank() } }
        }
        for (image in images) {
            if (revalidateFigure(image, manifest[track.figureManifestKey(image)])) changed = true
        }
        return changed
    }

    suspend fun loadUnit(lang: String, unitId: String): DavidsonUnitDto? = loadCachedFirst(
        lang, track.unitCachePath(lang, unitId), track.unitUrl(lang, unitId), ::parseUnit
    )

    /** Every unit the track's index lists, in track order
     * (cache-first each) — the cumulative test's raw material.
     * Across every chapter of a v2 index. */
    suspend fun loadTrackUnits(lang: String): List<DavidsonUnitDto> {
        val index = loadIndex(lang) ?: return emptyList()
        return loadUnits(lang, DavidsonAccess.unitsOf(index))
    }

    /** The full units behind a list of summaries, in order
     * (cache-first each) — a chapter home's raw material. */
    suspend fun loadUnits(
        lang: String,
        summaries: List<DavidsonUnitSummaryDto>
    ): List<DavidsonUnitDto> =
        summaries.mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
            .mapNotNull { loadUnit(lang, it) }

    suspend fun loadLayer(lang: String, layerFile: String): DavidsonLayerDto? = loadCachedFirst(
        lang, lang + "/" + layerFile, track.layerUrl(lang, layerFile), ::parseLayer
    )

    /**
     * Atomic full-track download (the section rule: a track
     * downloads as one whole — index + every unit + the three
     * chapter layers — or reports failure; already-verified
     * files are kept and skipped). The chapter booklet is
     * fetched best-effort on top. Returns true only when the
     * index, every unit it lists and every layer are present
     * and fingerprint-verified at the end.
     *
     * 1.2.73: a track without layers or booklets (Wadih)
     * downloads as index + units + figures only — the layer
     * and booklet phases are skipped, never counted in the
     * total and never able to fail the round.
     */
    suspend fun downloadTrack(
        lang: String,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Boolean {
        val index = loadIndex(lang)
        val ids = index?.let { DavidsonAccess.unitsOf(it) }.orEmpty()
            .mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
        var complete = index != null
        // Build 1.2.60: every chapter's booklet, not just the
        // first chapter's.
        val chapters = index?.let { DavidsonAccess.chaptersOf(it) }.orEmpty()
            .mapNotNull { it.chapter }.distinct()
        // 1.2.72 D2: a real file counter for the round — units +
        // layers + booklets are known once the index is read;
        // the figure set is only known after the units land, so
        // the total grows by the figure count when that phase
        // starts (done/total stays truthful at every report).
        var done = 0
        val layerCount = if (track.hasLayers) DavidsonAccess.LAYER_FILES.size else 0
        val bookletCount = if (track.hasBooklets) chapters.size else 0
        var total = ids.size + layerCount + bookletCount
        onProgress(done, total)
        for (id in ids) {
            if (loadUnit(lang, id) == null) complete = false
            done++
            onProgress(done, total)
        }
        if (track.hasLayers) {
            for (layerFile in DavidsonAccess.LAYER_FILES) {
                if (loadLayer(lang, layerFile) == null) complete = false
                done++
                onProgress(done, total)
            }
        }
        if (track.hasBooklets) {
            for (chapter in chapters) {
                loadBooklet(lang, chapter)
                done++
                onProgress(done, total)
            }
        }
        // Figures are best-effort on top of the atomic track:
        // every image the units reference joins the offline
        // cache, so the reader shows the book's figures with
        // no connection too.
        val figurePaths = collectFigurePaths(lang, ids)
        total += figurePaths.size
        if (figurePaths.isNotEmpty()) onProgress(done, total)
        for (image in figurePaths) {
            loadFigure(image)
            done++
            onProgress(done, total)
        }
        return complete && isDownloaded(lang, ids)
    }

    /** Every distinct figure path the track's units reference,
     * in first-seen order (the download round's figure set). */
    private suspend fun collectFigurePaths(
        lang: String,
        ids: List<String>
    ): List<String> {
        val paths = LinkedHashSet<String>()
        for (id in ids) {
            val unit = loadUnit(lang, id) ?: continue
            for (block in unit.blocks.orEmpty()) {
                val image = block.image?.trim().orEmpty()
                if (image.isNotBlank()) paths += image
            }
        }
        return paths.toList()
    }

    /**
     * The local file of one figure image (build 1.2.58 — the
     * reader's figure cards render the book's actual figures):
     * a base-relative `image` path is mirrored into the cache
     * atomically, exactly like the booklet; returns the cached
     * file when present, fetching it first when missing. An
     * absolute URL is left to the image loader (null here).
     */
    suspend fun loadFigure(image: String): File? {
        val path = image.trim().trimStart('/')
        val target = cacheFile(path)
        return when {
            path.isBlank() || path.startsWith("http://") || path.startsWith("https://") -> null
            target.isFile && target.length() > 0 -> target
            else -> fetchFigure(path, target)
        }
    }

    /** Fetches one figure into its cache file (streamed, verified
     * against its content-manifest entry when the manifest lists it). */
    private suspend fun fetchFigure(path: String, target: File): File? {
        val entry = contentManifestCached()[track.figureManifestKey(path)]
        val ok = downloadBinary(track.baseUrl + path, target, entry)
        return if (ok && target.isFile && target.length() > 0) target else null
    }

    /** Warms this unit's figure cache (build 1.2.59): called
     * in the background when a unit opens, so every figure
     * card further down the scroll already renders a local
     * file — the reader itself never waits on the network
     * for an image. Best-effort, exactly like the figures of
     * a track download. */
    suspend fun prefetchFigures(unit: DavidsonUnitDto) {
        for (block in unit.blocks.orEmpty()) {
            val image = block.image?.trim().orEmpty()
            if (image.isNotBlank()) loadFigure(image)
        }
    }

    /** The already-cached figure file, without any fetch. */
    fun cachedFigure(image: String): File? {
        val path = image.trim().trimStart('/')
        if (path.isBlank() || path.startsWith("http")) return null
        val file = cacheFile(path)
        return if (file.isFile && file.length() > 0) file else null
    }

    /** Downloads one chapter booklet PDF of ONE language track
     * (atomic, like the JSON files) and returns the local file
     * for the unified reader. */
    suspend fun loadBooklet(lang: String, chapter: Int): File? {
        val target = cacheFile(track.bookletCachePath(lang, chapter))
        if (target.isFile && target.length() > 0) return target
        // First download: verified against the content manifest's
        // size + sha256[:16] for this booklet when listed (D2).
        val relPath = track.bookletCachePath(lang, chapter)
        val entry = contentManifestCached()[track.manifestKey(relPath)]
        val ok = downloadBinary(track.bookletUrl(lang, chapter), target, entry)
        return if (ok && target.isFile && target.length() > 0) target else null
    }

    /** Text fetch over the shared OkHttp client, bounded retries. */
    private fun fetch(url: String): String? {
        for (attempt in 0 until MAX_FETCH_ATTEMPTS) {
            val text = runCatching {
                client.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                    if (!resp.isSuccessful) null
                    else resp.body?.string()
                }
            }.getOrNull()
            if (text != null) return text
            backoffBeforeRetry(attempt)
        }
        return null
    }

    /** Streams [url] to [tmp] in 64 KB chunks, computing the
     * sha256 incrementally; returns (bytesWritten, sha256[:16],
     * contentLength) or null on any transport failure. */
    private fun streamToTemp(url: String, tmp: File): Triple<Long, String?, Long>? =
        runCatching {
            client.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body ?: return null
                val digest = MessageDigest.getInstance("SHA-256")
                var written = 0L
                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { out ->
                        val buffer = ByteArray(STREAM_BUFFER_BYTES)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            digest.update(buffer, 0, n)
                            written += n
                        }
                        out.flush()
                    }
                }
                val sha16 = digest.digest().joinToString("") { "%02x".format(it) }
                    .substring(0, MANIFEST_HASH_LENGTH)
                Triple(written, sha16, body.contentLength())
            }
        }.getOrNull()

    /**
     * D2 binary download: stream to a `.tmp` sibling, verify size +
     * sha256[:16] against the content-manifest [entry] (or the
     * Content-Length when unlisted), then rename into place.
     * Bounded retries; a failed verification discards the temp and
     * NEVER touches an existing target.
     */
    private fun downloadBinary(
        url: String,
        target: File,
        entry: DavidsonManifestEntryDto?
    ): Boolean {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        for (attempt in 0 until MAX_FETCH_ATTEMPTS) {
            val streamed = streamToTemp(url, tmp)
            if (streamed != null) {
                val (written, sha16, contentLength) = streamed
                val verified = DavidsonAccess.downloadMatchesManifest(
                    written, sha16, entry?.size, entry?.hash, contentLength
                )
                if (verified && tmp.renameTo(target)) return true
                // Verification failure is not retried against the same
                // bytes' source more than the bounded loop allows;
                // the temp is discarded either way.
                tmp.delete()
                if (verified) return false // rename failed: keep any old target
            }
            backoffBeforeRetry(attempt)
        }
        return false
    }

    /**
     * Revalidation variant of [downloadBinary]: replaces [target]
     * only when the freshly streamed copy's size or fingerprint
     * differs from the cached file's; the cached file is untouched
     * on any failure. Returns true when the cache changed.
     */
    private fun replaceFromDownload(
        url: String,
        target: File,
        entry: DavidsonManifestEntryDto?
    ): Boolean {
        if (!target.isFile) return downloadBinary(url, target, entry)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        for (attempt in 0 until MAX_FETCH_ATTEMPTS) {
            val streamed = streamToTemp(url, tmp)
            if (streamed != null) {
                val (written, sha16, contentLength) = streamed
                val verified = DavidsonAccess.downloadMatchesManifest(
                    written, sha16, entry?.size, entry?.hash, contentLength
                )
                if (!verified) {
                    tmp.delete()
                    return false
                }
                val unchanged = target.length() == written && sha256File16(target) == sha16
                if (unchanged) {
                    tmp.delete()
                    return false
                }
                val replaced = tmp.renameTo(target)
                if (!replaced) tmp.delete()
                return replaced
            }
            backoffBeforeRetry(attempt)
        }
        return false
    }

    private fun backoffBeforeRetry(attempt: Int) {
        if (attempt < MAX_FETCH_ATTEMPTS - 1) {
            try {
                Thread.sleep(if (attempt == 0) 1_000L else 3_000L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
    }

    // ── Progress (per language track: davidson_en / davidson_ar) ──

    private fun prefs() = appContext.getSharedPreferences(track.prefsName, Context.MODE_PRIVATE)

    fun progressKey(lang: String): String = track.progressKeyPrefix + "_" + lang

    fun doneUnits(lang: String): Set<String> =
        prefs().getStringSet(progressKey(lang), emptySet()).orEmpty().toSet()

    fun recordExitResult(lang: String, unitId: String, correct: Int, total: Int): Boolean {
        val passed = DavidsonAccess.exitPassed(correct, total)
        if (passed) {
            prefs().edit().putStringSet(progressKey(lang), doneUnits(lang) + unitId).apply()
        }
        return passed
    }

    // ── Journey progress (build 1.2.57: the redesigned track
    // home and players) — all inside the same per-app prefs
    // file, keyed per language track. ──

    private fun stringSet(key: String): Set<String> =
        prefs().getStringSet(key, emptySet()).orEmpty().toSet()

    private fun putStringSet(key: String, value: Set<String>) {
        prefs().edit().putStringSet(key, value).apply()
    }

    private fun intSet(key: String): Set<Int> =
        stringSet(key).mapNotNull { it.toIntOrNull() }.toSet()

    /** Layer items the student has opened (problems / skills). */
    fun seenLayerItems(lang: String, file: String): Set<Int> = intSet("seen_" + lang + "_" + file)

    fun markLayerItemSeen(lang: String, file: String, index: Int) {
        val key = "seen_" + lang + "_" + file
        putStringSet(key, stringSet(key) + index.toString())
    }

    /** Emergency drills the student assessed as known / to
     * review later (a drill sits in exactly one of the sets). */
    fun drillKnown(lang: String): Set<Int> = intSet("drillsk_" + lang)

    fun drillReview(lang: String): Set<Int> = intSet("drillsr_" + lang)

    fun recordDrill(lang: String, index: Int, known: Boolean) {
        val addKey = if (known) "drillsk_" + lang else "drillsr_" + lang
        val dropKey = if (known) "drillsr_" + lang else "drillsk_" + lang
        putStringSet(addKey, stringSet(addKey) + index.toString())
        putStringSet(dropKey, stringSet(dropKey) - index.toString())
    }

    /** Deepest block the student has reached in a unit (-1 =
     * never opened), and that block's title for the resume pill. */
    fun readingBlock(lang: String, unitId: String): Int =
        prefs().getInt("read_" + lang + "_" + unitId, -1)

    fun readingBlockTitle(lang: String, unitId: String): String =
        prefs().getString("readtitle_" + lang + "_" + unitId, "").orEmpty()

    fun recordReading(lang: String, unitId: String, blockIndex: Int, blockTitle: String?) {
        prefs().edit()
            .putInt("read_" + lang + "_" + unitId, blockIndex)
            .putString("readtitle_" + lang + "_" + unitId, blockTitle.orEmpty())
            .apply()
    }

    /** Case steps the student has answered (any choice). The
     * big chapter case keeps its own set, apart from the short
     * branching case that feeds the journey progress. */
    fun caseAnswered(lang: String, unitId: String, big: Boolean = false): Set<Int> =
        intSet((if (big) "bigcase_" else "case_") + lang + "_" + unitId)

    fun recordCaseAnswer(lang: String, unitId: String, stepIndex: Int, big: Boolean = false) {
        val key = (if (big) "bigcase_" else "case_") + lang + "_" + unitId
        putStringSet(key, stringSet(key) + stepIndex.toString())
    }

    /** The student's last stop in a track, as one opaque record
     * the track home parses ("unit|…", "emergency|…",
     * "layer|…") to offer «أكمل من حيث توقفت». */
    fun lastStop(lang: String): String = prefs().getString("stop_" + lang, "").orEmpty()

    fun recordLastStop(lang: String, stop: String) {
        prefs().edit().putString("stop_" + lang, stop).apply()
    }

    companion object {

        /** 1.2.70 M12 test seam: how many times the fingerprint
         * manifest was read from disk in this process. The M12 unit
         * test asserts one isDownloaded call over many ids performs
         * exactly ONE read (the pre-fix shape performed one per id,
         * plus a full content read + hash per id). */
        @Volatile
        var manifestReadCountForTest: Int = 0

        /** The Davidson track's progress prefs file (the
         * store itself reads [DavTrack.prefsName]; this const
         * stays for the tests that clear it directly). */
        const val PREFS_NAME = "davidson_progress"
        private const val MANIFEST_HASH_LENGTH = 16

        /** 1.2.70 M4a: sha256File16 chunk size. */
        private const val HASH_CHUNK_BYTES = 64 * 1024
        private const val MAX_FETCH_ATTEMPTS = 3
        private const val STREAM_BUFFER_BYTES = 64 * 1024
        private const val MANIFEST_CACHE_TTL_MS = 5L * 60 * 1000
    }
}
