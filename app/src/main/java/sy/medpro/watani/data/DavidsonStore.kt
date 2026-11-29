package sy.medpro.watani.data

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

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
 */
class DavidsonStore(context: Context) {

    private val appContext = context.applicationContext
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    fun rootDir(): File = File(appContext.filesDir, "davidson").apply { mkdirs() }

    private fun cacheFile(relPath: String): File = File(rootDir(), relPath)

    private fun manifestFile(lang: String): File = cacheFile("manifest_" + lang + ".json")

    private fun loadManifest(lang: String): MutableMap<String, String> {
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

    /** Writes [text] atomically: temp sibling, then rename. */
    private fun writeAtomic(target: File, text: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text)
            tmp.delete()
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
        lang, DavidsonAccess.indexCachePath(lang), DavidsonAccess.indexUrl(lang), ::parseIndex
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
        revalidateText(lang, DavidsonAccess.indexCachePath(lang), DavidsonAccess.indexUrl(lang))

    suspend fun revalidateUnit(lang: String, unitId: String): Boolean = revalidateText(
        lang, DavidsonAccess.unitCachePath(lang, unitId), DavidsonAccess.unitUrl(lang, unitId)
    )

    suspend fun revalidateLayer(lang: String, layerFile: String): Boolean =
        revalidateText(lang, lang + "/" + layerFile, DavidsonAccess.layerUrl(lang, layerFile))

    /** The booklet's silent revalidation (bytes, like its load). */
    suspend fun revalidateBooklet(lang: String, chapter: Int): Boolean {
        val target = cacheFile(DavidsonAccess.bookletCachePath(lang, chapter))
        val fresh = fetchBytes(DavidsonAccess.bookletUrl(lang, chapter))
        val current = if (target.isFile) runCatching { target.readBytes() }.getOrNull() else null
        return if (DavidsonAccess.revalidationReplaces(current, fresh)) {
            writeBytesAtomic(target, fresh!!)
            true
        } else false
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
     * fingerprint convention. */
    private fun sha256File16(file: File): String? = runCatching {
        MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            .joinToString("") { "%02x".format(it) }.substring(0, MANIFEST_HASH_LENGTH)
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
            else -> {
                val fresh = fetchBytes(DavidsonAccess.BASE_URL + path)
                val current = runCatching { target.readBytes() }.getOrNull()
                if (DavidsonAccess.revalidationReplaces(current, fresh)) {
                    writeBytesAtomic(target, fresh!!)
                    true
                } else false
            }
        }
    }

    /**
     * Silent WHOLE-TRACK revalidation (build 1.2.58 — the
     * phase-0 cache trap: 1.2.57 revalidated the index alone,
     * while units, layers and the booklet stayed cache-first
     * forever, so a device that cached the phase-0 files kept
     * rendering them — emergency drills empty because the old
     * layer used prompt/answer keys, a booklet without the
     * book's figures). Every file of the track is refetched
     * and replaced ONLY when its bytes differ; a network
     * failure keeps the cache. Returns true when anything
     * changed. (Build 1.2.59: figures are the one exception —
     * they are checked against the content manifest and
     * refetched only when proven stale, never wholesale.)
     */
    suspend fun revalidateTrack(lang: String): Boolean {
        var changed = revalidateIndex(lang)
        val index = loadIndex(lang)
        val ids = index?.units.orEmpty().mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
        for (id in ids) {
            if (revalidateUnit(lang, id)) changed = true
        }
        for (layerFile in DavidsonAccess.LAYER_FILES) {
            if (revalidateLayer(lang, layerFile)) changed = true
        }
        val chapter = index?.chapter ?: index?.units.orEmpty().firstOrNull()?.chapter
        if (chapter != null && revalidateBooklet(lang, chapter)) changed = true
        // Build 1.2.59: figures revalidate cheaply — one small
        // manifest fetch serves every figure's freshness check,
        // and only a proven-stale figure is re-downloaded (the
        // 1.2.58 round re-downloaded every cached figure whole
        // on every section open).
        val figureImages = ids.flatMap { id ->
            loadUnit(lang, id)?.blocks.orEmpty()
                .mapNotNull { it.image?.trim()?.takeIf { p -> p.isNotBlank() } }
        }
        if (figureImages.isNotEmpty()) {
            val manifest = loadContentManifest()
            for (image in figureImages) {
                if (revalidateFigure(image, manifest[DavidsonAccess.figureManifestKey(image)])) changed = true
            }
        }
        return changed
    }

    suspend fun loadUnit(lang: String, unitId: String): DavidsonUnitDto? = loadCachedFirst(
        lang, DavidsonAccess.unitCachePath(lang, unitId), DavidsonAccess.unitUrl(lang, unitId), ::parseUnit
    )

    /** Every unit the track's index lists, in track order
     * (cache-first each) — the cumulative test's raw material. */
    suspend fun loadTrackUnits(lang: String): List<DavidsonUnitDto> {
        val index = loadIndex(lang) ?: return emptyList()
        return index.units.orEmpty()
            .mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
            .mapNotNull { loadUnit(lang, it) }
    }

    suspend fun loadLayer(lang: String, layerFile: String): DavidsonLayerDto? = loadCachedFirst(
        lang, lang + "/" + layerFile, DavidsonAccess.layerUrl(lang, layerFile), ::parseLayer
    )

    /**
     * Atomic full-track download (the section rule: a track
     * downloads as one whole — index + every unit + the three
     * chapter layers — or reports failure; already-verified
     * files are kept and skipped). The chapter booklet is
     * fetched best-effort on top. Returns true only when the
     * index, every unit it lists and every layer are present
     * and fingerprint-verified at the end.
     */
    suspend fun downloadTrack(lang: String): Boolean {
        val index = loadIndex(lang)
        val ids = index?.units.orEmpty().mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
        var complete = index != null
        for (id in ids) {
            if (loadUnit(lang, id) == null) complete = false
        }
        for (layerFile in DavidsonAccess.LAYER_FILES) {
            if (loadLayer(lang, layerFile) == null) complete = false
        }
        val chapter = index?.chapter ?: index?.units.orEmpty().firstOrNull()?.chapter
        if (chapter != null) loadBooklet(lang, chapter)
        // Figures are best-effort on top of the atomic track:
        // every image the units reference joins the offline
        // cache, so the reader shows the book's figures with
        // no connection too.
        for (id in ids) {
            val unit = loadUnit(lang, id) ?: continue
            for (block in unit.blocks.orEmpty()) {
                val image = block.image?.trim().orEmpty()
                if (image.isNotBlank()) loadFigure(image)
            }
        }
        return complete && ids.all { readCached(lang, DavidsonAccess.unitCachePath(lang, it)) != null }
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

    /** Writes [bytes] atomically: temp sibling, then rename. */
    private fun writeBytesAtomic(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.writeBytes(bytes)
            tmp.delete()
        }
    }

    /** Fetches one figure's bytes into its cache file. */
    private suspend fun fetchFigure(path: String, target: File): File? {
        val bytes = fetchBytes(DavidsonAccess.BASE_URL + path) ?: return null
        writeBytesAtomic(target, bytes)
        return if (target.isFile && target.length() > 0) target else null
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
        val target = cacheFile(DavidsonAccess.bookletCachePath(lang, chapter))
        val cached = target.isFile && target.length() > 0
        val bytes = if (cached) null else fetchBytes(DavidsonAccess.bookletUrl(lang, chapter))
        if (bytes != null) writeBytesAtomic(target, bytes)
        return if (target.isFile && target.length() > 0) target else null
    }

    private fun fetch(url: String): String? = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = TIMEOUT_MS
        conn.readTimeout = TIMEOUT_MS
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) null
            else conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun fetchBytes(url: String): ByteArray? = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = TIMEOUT_MS
        conn.readTimeout = TIMEOUT_MS
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) null
            else conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    // ── Progress (per language track: davidson_en / davidson_ar) ──

    private fun prefs() = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun progressKey(lang: String): String = "davidson_" + lang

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
        const val PREFS_NAME = "davidson_progress"
        private const val TIMEOUT_MS = 20_000
        private const val MANIFEST_HASH_LENGTH = 16
    }
}
