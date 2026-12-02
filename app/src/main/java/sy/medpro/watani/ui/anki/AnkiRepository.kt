package sy.medpro.watani.ui.anki

import android.content.Context
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import sy.medpro.watani.data.WataniApi
import java.io.File
import kotlin.text.Charsets

/**
 * Loads the Anki set with a guaranteed working copy at all times:
 *
 * 1. BUNDLED ASSET (`assets/anki.json`, the doctor's 9,071-card set,
 *    version 2026-11-07) ships inside the APK, so the section works
 *    fully offline from the very first launch — no fetch can ever
 *    leave a new device card-less again.
 * 2. The cache file (filesDir/anki/anki.json) holds the last ADOPTED
 *    remote set when one was fully verified.
 * 3. Remote updates are ATOMIC (F-05/F-06 fix): the remote text is
 *    parsed completely and adopted only when (a) it parses, (b) the
 *    parsed card count equals the file's declared `total`, (c) it has
 *    at least one card, and (d) its version is strictly NEWER than the
 *    working copy's version under an explicit ordering. Only then are
 *    content and version persisted together (checked rename). Any
 *    failure at any step keeps the working copy — a version is never
 *    stored for content that was not adopted, and a corrupt/older
 *    remote can never poison the cache (the old code persisted the
 *    raw remote text BEFORE parsing it).
 *
 * Version ordering: versions are `yyyy-MM-dd` dates (e.g. 2026-11-07),
 * so lexicographic comparison IS chronological order for this format;
 * a version that does not match the date shape is compared
 * lexicographically as a fallback, and a missing remote version is
 * never adopted over a versioned working copy.
 */
class AnkiRepository(private val context: Context) {

    private val moshi = sy.medpro.watani.security.NetworkFactory.moshi

    // D12/C7: the factory DOWNLOAD profile (connect 60 s -> 30 s
    // by design, the profile value; read stays 60 s, no call cap).
    private val client = sy.medpro.watani.security.NetworkFactory.client(
        sy.medpro.watani.security.NetworkFactory.Profile.DOWNLOAD
    )

    /**
     * 1.2.70 O2 — THE LOCAL SEAM: the working copy that is ALREADY
     * on the device (adopted cache first, bundled asset as the
     * guaranteed floor), parsed through the same strict validation
     * (an invalid cache falls back to the asset). No network is
     * touched here, ever — this is what [load] now returns
     * immediately, and what the O2 test pins.
     */
    suspend fun loadLocal(): AnkiSet = withContext(Dispatchers.IO) {
        val cachedText = readCache()
        val cachedSet = cachedText?.let { memoizedParse(it) }
        when {
            cachedSet != null -> cachedSet
            else -> {
                val assetText = readBundledAsset()
                assetText?.let { memoizedParse(it) }
                    ?: AnkiSet(version = null, subjects = emptyList())
            }
        }
    }

    /**
     * 1.2.70 O2: local-first delivery. The old load() awaited the
     * remote freshness fetch (up to 3 attempts × the DOWNLOAD
     * profile's timeouts) BEFORE returning the working copy — on a
     * dead connection the cards waited out the whole retry cycle
     * although a complete set was already on the device (the audit's
     * F-O2, and the real defect behind the anki.json size item Z5).
     * Now: the local set returns at once, and the freshness fetch
     * runs as a BACKGROUND refresh (still at most once per process,
     * N1-02). A strictly-newer remote is validated and atomically
     * persisted exactly as before, then published on [refreshedSet]
     * so an open screen adopts it live; otherwise it is simply the
     * working copy the next entry loads.
     */
    suspend fun load(): AnkiSet {
        val local = loadLocal()
        startBackgroundRefresh(local)
        return local
    }

    private fun startBackgroundRefresh(workingSet: AnkiSet) {
        if (sessionFetchDone) return
        sessionFetchDone = true
        refreshScope.launch {
            val remoteText = fetchRemote() ?: return@launch
            val remoteSet = memoizedParse(remoteText) ?: return@launch
            val remoteVersion = remoteSet.version?.takeIf { it.isNotBlank() }
                ?: return@launch
            val workingVersion = workingSet.version?.takeIf { it.isNotBlank() }
            if (!AnkiValidation.isStrictlyNewer(remoteVersion, workingVersion)) {
                return@launch
            }
            // Atomic adoption: content + version persist together,
            // only after full validation above.
            if (persistCache(remoteText)) {
                _refreshedSet.value = remoteSet
            }
        }
    }

    /** validatedParse behind a per-process memo: the same text is
     * never parsed twice in one process. The key is the text's
     * SHA-256 — orders of magnitude cheaper than the full Moshi
     * validation parse it guards. */
    private fun memoizedParse(text: String): AnkiSet? {
        val key = try {
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(text.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
        val cached = if (key != null && key == memoizedKey) memoizedSet else null
        val parsed = cached ?: AnkiValidation.validatedParse(text, moshi)
        if (parsed != null && key != null && cached == null) {
            memoizedKey = key
            memoizedSet = parsed
        }
        return parsed
    }

    private fun readBundledAsset(): String? = try {
        context.assets.open("anki.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            .takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }

    // تحصين (7 نوفمبر 23:47، بأمر الدكتور): إعادة محاولة الجلب حتى 3 مرات عند
    // الفشل قبل الرجوع للكاش — فشل شبكي عابر واحد لا يترك القسم بلا تحديث،
    // ولا يترك جهازًا جديدًا بلا بطاقات بينما الملف حيّ على الخادم.
    // 1.2.70 M9: suspend + delay() — the only caller is load()'s
    // withContext(IO) coroutine; the old Thread.sleep blocked the
    // IO thread and ignored cancellation between attempts.
    private suspend fun fetchRemote(): String? {
        repeat(MAX_FETCH_ATTEMPTS) { attempt ->
            val result = try {
                val url = "${WataniApi.BASE_URL}anki/anki.json"
                client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                    if (!resp.isSuccessful) null
                    else resp.body?.string()?.takeIf { it.isNotBlank() }
                }
            } catch (_: Exception) {
                null
            }
            if (result != null) return result
            if (attempt < MAX_FETCH_ATTEMPTS - 1) {
                delay(RETRY_DELAY_MS * (attempt + 1))
            }
        }
        return null
    }

    companion object {
        /** O2: the set adopted by the background refresh during
         * this process (null until one lands). The flashcards
         * screen collects it and swaps its working set live. */
        private val _refreshedSet =
            kotlinx.coroutines.flow.MutableStateFlow<AnkiSet?>(null)
        val refreshedSet: kotlinx.coroutines.flow.StateFlow<AnkiSet?> =
            _refreshedSet.asStateFlow()

        /** O2: the refresh's own scope — documented fire-and-forget
         * (M11 pattern): a SupervisorJob on IO, owned by the
         * process, never by a screen. */
        private val refreshScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
        )

        /** N1-02: the remote freshness fetch runs once per process. */
        @Volatile
        var sessionFetchDone: Boolean = false

        /** N1-02: last validated parse, keyed by its text's SHA-256. */
        @Volatile
        var memoizedKey: String? = null

        @Volatile
        var memoizedSet: AnkiSet? = null

        const val MAX_FETCH_ATTEMPTS = 3
        const val RETRY_DELAY_MS = 1500L
    }

    private fun cacheFile(): File {
        val dir = File(context.filesDir, "anki")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "anki.json")
    }

    private fun readCache(): String? = try {
        val file = cacheFile()
        if (file.exists()) file.readText(Charsets.UTF_8).takeIf { it.isNotBlank() } else null
    } catch (_: Exception) {
        null
    }

    /**
     * Atomic cache persist (F-07): write to temp, then a CHECKED rename
     * over the old file in one step — the old cache is never deleted
     * before its replacement exists, and a failed rename reports
     * failure so the caller keeps the previous working copy.
     */
    private fun persistCache(text: String): Boolean {
        return try {
            val file = cacheFile()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(text, Charsets.UTF_8)
            if (temp.renameTo(file)) {
                true
            } else {
                if (temp.exists()) temp.delete()
                false
            }
        } catch (_: Exception) {
            false
        }
    }
}
