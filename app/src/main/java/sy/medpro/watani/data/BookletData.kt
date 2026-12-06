package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Library booklet data layer (build 1.2.37).
 *
 * The library links 439 videos to 245 enriched chapter booklets
 * (public PDFs under `booklets/<slug>/` on the content origin).
 * This file is the whole data side of that feature:
 *
 *  - [BookletCatalog] — display metadata from the bundled asset
 *    `booklet_links.json` (chapter titles / page counts / sizes and
 *    the per-video chapter numbers). The LINK itself lives on
 *    [LibraryItem.booklet]; the catalog is display/order data only.
 *  - [BookletDownloadManager] — downloads the PUBLIC booklet files
 *    straight from the Pages origin (booklets are not gateway
 *    restricted, so they do NOT enter the encrypted library-item
 *    pipeline), with progress, cancellation and delete. State is
 *    process-scoped so a download survives leaving the screen.
 *  - [BookletProgress] — per-booklet reading progress. The reader
 *    reports pages ZERO-based ([sy.medpro.watani.ui.library
 *    .PdfViewerScreen] onProgress passes pagerState.currentPage);
 *    this store normalizes to ONE-based at record time, so every
 *    snapshot/display («صفحة X من Y») is 1-based.
 */

/** Display metadata of one booklet, from `booklet_links.json`. */
data class BookletMeta(
    val title: String?,
    val pages: Int?,
    val size: Long?,
    val chapter: Int?
)

/** Download state of one booklet, keyed by catalog path. */
sealed class BookletDlState {
    object NotDownloaded : BookletDlState()
    data class Downloading(val progress: Float) : BookletDlState()
    object Downloaded : BookletDlState()
    data class Failed(val message: String) : BookletDlState()
}

object BookletCatalog {

    private const val ASSET_NAME = "booklet_links.json"

    @Volatile
    private var cache: Parsed? = null

    // 1.2.70 M14: composition must never parse the asset. The
    // catalog is WARMED from Dispatchers.IO at the first entry into
    // the library section (LibraryScreen calls [warmUp]); screens
    // read through [metaIfWarmed]/[chapterForVideoIfWarmed], which
    // answer from the warm cache only, and observe [warmState] so
    // they recompose with real metadata the moment warming lands.
    private val warmScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _warmState = MutableStateFlow(false)

    /** True once the catalog has been parsed (on IO). */
    val warmState: StateFlow<Boolean> = _warmState.asStateFlow()

    /** Idempotent IO warm-up: parses the asset off the calling
     * thread. Safe to call on every library entry. */
    fun warmUp(context: Context) {
        if (cache != null) {
            _warmState.value = true
            return
        }
        val appContext = context.applicationContext
        warmScope.launch {
            parsed(appContext)
            _warmState.value = true
        }
    }

    /** [meta] without EVER parsing on the calling thread: null
     * until [warmUp] has landed (callers observe [warmState]). */
    fun metaIfWarmed(path: String): BookletMeta? = cache?.booklets?.get(path)

    /** [chapterForVideo] without EVER parsing on the calling
     * thread: null until [warmUp] has landed. */
    fun chapterForVideoIfWarmed(videoId: String?): Int? {
        if (videoId.isNullOrBlank()) return null
        return cache?.videoChapters?.get(videoId)
    }

    private class Parsed(
        val booklets: Map<String, BookletMeta>,
        val videoChapters: Map<String, Int>
    )

    private fun parsed(context: Context): Parsed {
        cache?.let { return it }
        return synchronized(this) {
            cache ?: parseCatalogAsset(context).also { cache = it }
        }
    }

    private fun parseCatalogAsset(context: Context): Parsed = try {
        val raw = context.applicationContext.assets.open(ASSET_NAME)
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(raw)
        Parsed(parseBookletsJson(root), parseVideoChaptersJson(root))
    } catch (_: Exception) {
        // A missing/corrupt asset degrades to "no metadata":
        // strips still render from the DTO link alone.
        Parsed(emptyMap(), emptyMap())
    }

    private fun parseBookletsJson(root: JSONObject): Map<String, BookletMeta> {
        val booklets = mutableMapOf<String, BookletMeta>()
        val bookletsJson = root.optJSONObject("booklets") ?: return booklets
        val keys = bookletsJson.keys()
        while (keys.hasNext()) {
            val path = keys.next()
            val entry = bookletsJson.optJSONObject(path) ?: continue
            booklets[path] = BookletMeta(
                title = entry.optString("title").takeIf { it.isNotBlank() },
                pages = if (entry.has("pages")) entry.optInt("pages") else null,
                size = if (entry.has("size")) entry.optLong("size") else null,
                chapter = if (entry.has("chapter")) entry.optInt("chapter") else null
            )
        }
        return booklets
    }

    private fun parseVideoChaptersJson(root: JSONObject): Map<String, Int> {
        val videoChapters = mutableMapOf<String, Int>()
        val videosJson = root.optJSONObject("videos") ?: return videoChapters
        val keys = videosJson.keys()
        while (keys.hasNext()) {
            val videoId = keys.next()
            val entry = videosJson.optJSONObject(videoId) ?: continue
            if (entry.has("chapter")) {
                videoChapters[videoId] = entry.optInt("chapter")
            }
        }
        return videoChapters
    }

    /** Metadata of the booklet at [path] (a [LibraryItem.booklet] value). */
    fun meta(context: Context, path: String): BookletMeta? =
        parsed(context).booklets[path]

    /** Chapter number of the booklet linked to [videoId], if any. */
    fun chapterForVideo(context: Context, videoId: String?): Int? {
        if (videoId.isNullOrBlank()) return null
        return parsed(context).videoChapters[videoId]
    }
}

object BookletProgress {

    private const val PREFS_NAME = "booklet_progress"

    private val _flow = MutableStateFlow<Map<String, Float>>(emptyMap())

    /** path → reading fraction (0f..1f), for strips and the sheet. */
    val flow: StateFlow<Map<String, Float>> = _flow.asStateFlow()

    /** path → (page, totalPages); page is stored ONE-based. */
    private val snapshots = ConcurrentHashMap<String, Pair<Int, Int>>()

    @Volatile
    private var seeded = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun fractionOf(page: Int, total: Int): Float =
        if (total > 0) (page.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f

    private fun publishFractions() {
        _flow.value = snapshots.mapValues { (_, v) -> fractionOf(v.first, v.second) }
    }

    /** Loads the persisted store into memory. Idempotent. */
    fun seed(context: Context) {
        if (seeded) return
        synchronized(this) {
            if (seeded) return
            try {
                val all = prefs(context).all
                for ((path, value) in all) {
                    val snapshot = seedEntrySnapshot(value) ?: continue
                    snapshots[path] = snapshot
                }
                publishFractions()
            } catch (_: Exception) {
                // A corrupt store degrades to "no progress yet".
            }
            seeded = true
        }
    }

    /** One persisted "page:total" entry -> (page, total), or null
     * when the stored value is not a usable snapshot. */
    private fun seedEntrySnapshot(value: Any?): Pair<Int, Int>? =
        (value as? String)?.split(":")?.takeIf { it.size == 2 }?.let { parts ->
            val page = parts[0].toIntOrNull()
            val total = parts[1].toIntOrNull()
            if (page == null || total == null) {
                null
            } else if (page >= 1 && total > 0) {
                page to total
            } else {
                null
            }
        }

    private fun ensureSeeded(context: Context) {
        if (!seeded) seed(context)
    }

    /**
     * Records the reader's position. [page] arrives ZERO-based from
     * PdfViewerScreen.onProgress (pagerState.currentPage) and is
     * normalized to ONE-based here, at the store boundary, so the
     * snapshot below and every «صفحة X من Y» display are 1-based.
     */
    fun record(context: Context, path: String, page: Int, total: Int) {
        if (path.isBlank() || total <= 0) return
        ensureSeeded(context)
        val oneBased = (page + 1).coerceIn(1, total)
        val current = snapshots[path]
        if (current != null && current.first == oneBased && current.second == total) return
        snapshots[path] = oneBased to total
        publishFractions()
        try {
            prefs(context).edit().putString(path, "$oneBased:$total").apply()
        } catch (_: Exception) {
            // Persistence is best-effort; the in-memory flow is live.
        }
    }

    /** (page, totalPages) with page ONE-based, or null if never read. */
    fun snapshot(context: Context, path: String): Pair<Int, Int>? {
        ensureSeeded(context)
        return snapshots[path]
    }

    /** Reading fraction of one booklet (0f when never read). */
    fun fraction(context: Context, path: String): Float {
        val snap = snapshot(context, path) ?: return 0f
        return fractionOf(snap.first, snap.second)
    }

    /** Drops one booklet's stored progress (used on file delete). */
    fun forget(context: Context, path: String) {
        ensureSeeded(context)
        if (snapshots.remove(path) != null) publishFractions()
        try {
            prefs(context).edit().remove(path).apply()
        } catch (_: Exception) {
            // Best-effort, like record().
        }
    }
}

/**
 * Reading stats (1.2.75, P2-4): pages read today, reading time
 * today, and per-book progress. Book progress itself already lives
 * in [BookletProgress] (fraction + snapshot, keyed by the host's
 * catalog path) — this object adds the DAILY counters the reader
 * chrome and the library display read:
 *
 * - [todayPages]: distinct pages opened today, across books
 *   (a page re-read counts once — it is «pages read», not turns);
 * - [todayMinutes]: accumulated reading seconds today, in minutes;
 * - [pagesTodayForBook]: today's distinct pages of one book
 *   (key = the reader's absolute file path, the only key the
 *   reader itself knows; the library display resolves its catalog
 *   path to the same key through [BookletDownloadManager.localFile]).
 *
 * Storage is one SharedPreferences file ("reading_stats") with a
 * day rollover: the first write of a new day clears yesterday's
 * counters. All writes are best-effort; a corrupt store degrades
 * to zeros, never to a crash.
 */
object ReadingStats {

    private const val PREFS_NAME = "reading_stats"
    private const val KEY_DATE = "today_date"
    private const val KEY_PAGES = "today_pages"
    private const val KEY_SECONDS = "today_seconds"
    private const val KEY_TOTAL_SECONDS = "total_seconds"

    /** Today's distinct pages + minutes, for the reader chrome. */
    data class TodayStats(val pages: Int, val minutes: Int)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun todayKey(): String {
        val cal = java.util.Calendar.getInstance()
        return "%04d-%02d-%02d".format(
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        )
    }

    private fun pageEntry(bookKey: String, page: Int): String = "$bookKey#$page"

    /** Clears yesterday's counters on first use of a new day. */
    private fun rolloverIfNeeded(context: Context) {
        try {
            val prefs = prefs(context)
            val today = todayKey()
            if (prefs.getString(KEY_DATE, null) != today) {
                prefs.edit()
                    .putString(KEY_DATE, today)
                    .putStringSet(KEY_PAGES, emptySet())
                    .putLong(KEY_SECONDS, 0L)
                    .apply()
            }
        } catch (_: Exception) {
            // Best-effort, like BookletProgress.
        }
    }

    /** One page read: records the (book, page) pair for today. */
    fun notePageRead(context: Context, bookKey: String, page: Int) {
        if (bookKey.isBlank() || page < 0) return
        rolloverIfNeeded(context)
        try {
            val prefs = prefs(context)
            val pages = prefs.getStringSet(KEY_PAGES, emptySet()).orEmpty().toMutableSet()
            if (pages.add(pageEntry(bookKey, page))) {
                prefs.edit().putStringSet(KEY_PAGES, pages).apply()
            }
        } catch (_: Exception) {
        }
    }

    /** Reading time: adds [seconds] to today and to the lifetime total. */
    fun noteReadingSeconds(context: Context, seconds: Long) {
        if (seconds <= 0) return
        rolloverIfNeeded(context)
        try {
            val prefs = prefs(context)
            prefs.edit()
                .putLong(KEY_SECONDS, prefs.getLong(KEY_SECONDS, 0L) + seconds)
                .putLong(KEY_TOTAL_SECONDS, prefs.getLong(KEY_TOTAL_SECONDS, 0L) + seconds)
                .apply()
        } catch (_: Exception) {
        }
    }

    /** Today's distinct pages + minutes across all books. */
    fun today(context: Context): TodayStats {
        rolloverIfNeeded(context)
        return try {
            val prefs = prefs(context)
            TodayStats(
                pages = prefs.getStringSet(KEY_PAGES, emptySet()).orEmpty().size,
                minutes = (prefs.getLong(KEY_SECONDS, 0L) / 60L).toInt()
            )
        } catch (_: Exception) {
            TodayStats(0, 0)
        }
    }

    /** Today's distinct pages of one book (key = absolute file path). */
    fun pagesTodayForBook(context: Context, bookKey: String): Int {
        if (bookKey.isBlank()) return 0
        rolloverIfNeeded(context)
        return try {
            prefs(context).getStringSet(KEY_PAGES, emptySet()).orEmpty()
                .count { it.startsWith("$bookKey#") }
        } catch (_: Exception) {
            0
        }
    }

    /** Progress % are whole percents (0..100). */
    private const val PERCENT_SCALE: Int = 100

    /** Book progress % (0..100) for the library display: the
     * [BookletProgress] fraction, resolving a catalog path to the
     * reader's file key when the direct key has no snapshot. */
    fun bookPercent(context: Context, path: String): Int {
        val direct = BookletProgress.fraction(context, path)
        if (direct > 0f) return (direct * PERCENT_SCALE).toInt()
        return try {
            val fileKey = BookletDownloadManager.localFile(context, path).absolutePath
            (BookletProgress.fraction(context, fileKey) * PERCENT_SCALE).toInt()
        } catch (_: Exception) {
            0
        }
    }
}

// Catch convention (docs/CATCH_CONVENTION.md §1.1): T4 documented keep — download failure settles a visible Failed state with the exception message.
@Suppress("TooGenericExceptionCaught")
object BookletDownloadManager {
    /** Public origin path prefix of the booklet family. */
    private const val BOOKLETS_PREFIX = "booklets/"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _states = MutableStateFlow<Map<String, BookletDlState>>(emptyMap())

    /** path → download state, observed by strips and the sheet. */
    val states: StateFlow<Map<String, BookletDlState>> = _states.asStateFlow()

    private val jobs = ConcurrentHashMap<String, Job>()
    private val calls = ConcurrentHashMap<String, Call>()
    private val tempFiles = ConcurrentHashMap<String, File>()

    // Audit fix (21 Nov 2026, SEC-N1): this was the one content
    // client built WITHOUT the SPKI pinning every other client
    // applies (WataniRepository, WorkerActivationApi, gateway HLS).
    // Booklets are fetched from the pinned content host, so the
    // pinner applies cleanly; hosts outside the pin set are
    // unaffected by CertificatePinner.
    // D12/C7: the factory DOWNLOAD profile — the same 30/60/no-cap
    // shape this client always had, from the one site.
    private val client: OkHttpClient =
        sy.medpro.watani.security.NetworkFactory.client(
            sy.medpro.watani.security.NetworkFactory.Profile.DOWNLOAD
        )

    private fun setState(path: String, state: BookletDlState) {
        _states.update { it + (path to state) }
    }

    /**
     * Local file of a booklet. Catalog paths look like
     * "booklets/<slug>/<file>.pdf"; they are stored under
     * filesDir/booklets/<slug>/<file>.pdf.
     */
    fun localFile(context: Context, path: String): File {
        val relative = path.removePrefix(BOOKLETS_PREFIX)
        val dir = File(context.applicationContext.filesDir, BOOKLETS_PREFIX)
        val target = File(dir, relative)
        // Catalog paths are ours, but never let one escape the dir.
        val canonicalDir = dir.canonicalPath
        return if (target.canonicalPath.startsWith(canonicalDir)) {
            target
        } else {
            File(dir, File(relative).name)
        }
    }

    private fun tempFileFor(target: File): File =
        File(target.parentFile, target.name + ".tmp")

    /** True when the booklet's PDF is fully on disk. */
    fun isDownloaded(context: Context, path: String): Boolean {
        val f = localFile(context, path)
        return f.exists() && f.length() > 0
    }

    /**
     * Recomputes the states of [paths] from disk (a path with an
     * active download keeps its Downloading state; a recorded
     * failure survives a refresh so the sheet can offer retry).
     */
    fun refresh(context: Context, paths: List<String>) {
        val appContext = context.applicationContext
        scope.launch {
            for (path in paths) {
                if (jobs[path]?.isActive == true) continue
                val current = _states.value[path]
                if (isDownloaded(appContext, path)) {
                    if (current !is BookletDlState.Downloaded) {
                        setState(path, BookletDlState.Downloaded)
                    }
                } else if (current !is BookletDlState.Failed) {
                    if (current !is BookletDlState.NotDownloaded) {
                        setState(path, BookletDlState.NotDownloaded)
                    }
                }
            }
        }
    }

    /**
     * Starts (or ignores, when already running/downloaded) the
     * download of one booklet from the public content origin.
     * Verification mirrors the First Aid booklet hardening: the
     * expected size (when the catalog provides one) AND the "%PDF-"
     * magic header must both hold before the file is installed
     * under its final name.
     */
    fun startDownload(context: Context, path: String) {
        if (jobs[path]?.isActive == true) return
        val appContext = context.applicationContext
        if (isDownloaded(appContext, path)) {
            setState(path, BookletDlState.Downloaded)
            return
        }
        val expectedSize = BookletCatalog.meta(appContext, path)?.size ?: 0L
        val target = localFile(appContext, path)
        val temp = tempFileFor(target)
        tempFiles[path] = temp
        val job = scope.launch {
            runBookletDownload(appContext, path, expectedSize, target, temp)
        }
        jobs[path] = job
    }

    /** The launched download body of [startDownload]: free-space
     * gate, the retry loop (in BookletDownload.kt), and the
     * terminal state mapping. Cancellation keeps the partial —
     * the next start resumes from it (explicit [delete] still
     * removes it). */
    private suspend fun runBookletDownload(
        appContext: Context,
        path: String,
        expectedSize: Long,
        target: File,
        temp: File
    ) {
        // 1.2.70 M8: free-space gate (see DiskSpace) — fail with
        // the clear message before the first byte.
        if (!DiskSpace.hasRoomFor(appContext.filesDir, expectedSize)) {
            setState(path, BookletDlState.Failed(DiskSpace.INSUFFICIENT_MESSAGE))
            return
        }
        setState(path, BookletDlState.Downloading(0f))
        try {
            target.parentFile?.mkdirs()
            coroutineScope {
                downloadBookletWithRetries(BookletDownloadRequest(
                    client, calls, path, expectedSize, BookletDownloadFiles(target, temp)
                ) { fraction -> setState(path, BookletDlState.Downloading(fraction)) })
            }
            setState(path, BookletDlState.Downloaded)
        } catch (e: kotlinx.coroutines.CancellationException) {
            // D4: cancellation keeps the partial too — the next
            // start resumes from it. (Explicit delete() still
            // removes it.)
            setState(path, BookletDlState.NotDownloaded)
            throw e
        } catch (e: Exception) {
            setState(
                path,
                BookletDlState.Failed(
                    e.message ?: "فشل تنزيل الكتيّب — تحقق من الاتصال وحاول مجددًا."
                )
            )
        } finally {
            calls.remove(path)
            tempFiles.remove(path)
            jobs.remove(path)
        }
    }

    /** Cancels a running download; its coroutine cleans up. */
    fun cancel(path: String) {
        calls[path]?.cancel()
        jobs[path]?.cancel()
    }

    /** Deletes the downloaded file (and any partial temp) of [path]. */
    fun delete(context: Context, path: String) {
        cancel(path)
        val appContext = context.applicationContext
        scope.launch {
            val target = localFile(appContext, path)
            val temp = tempFiles[path] ?: tempFileFor(target)
            if (temp.exists()) temp.delete()
            if (target.exists()) target.delete()
            setState(path, BookletDlState.NotDownloaded)
        }
        BookletProgress.forget(appContext, path)
    }

}
