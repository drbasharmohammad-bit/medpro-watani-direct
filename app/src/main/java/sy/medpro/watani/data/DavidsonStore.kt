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
        if (!file.isFile) return null
        val expected = loadManifest(lang)[relPath] ?: return null
        val text = runCatching { file.readText() }.getOrNull() ?: return null
        return if (sha256(text) == expected) text else null
    }

    fun parseIndex(json: String): DavidsonIndexDto? =
        runCatching { moshi.adapter(DavidsonIndexDto::class.java).fromJson(json) }.getOrNull()

    fun parseUnit(json: String): DavidsonUnitDto? =
        runCatching { moshi.adapter(DavidsonUnitDto::class.java).fromJson(json) }.getOrNull()

    fun parseLayer(json: String): DavidsonLayerDto? =
        runCatching { moshi.adapter(DavidsonLayerDto::class.java).fromJson(json) }.getOrNull()

    /** Cache-first index: the verified cache wins; otherwise the
     * network copy is fetched, stored and returned. */
    suspend fun loadIndex(lang: String): DavidsonIndexDto? {
        readCached(lang, DavidsonAccess.indexCachePath(lang))?.let { cached ->
            parseIndex(cached)?.let { return it }
        }
        val fresh = fetch(DavidsonAccess.indexUrl(lang)) ?: return null
        putCached(lang, DavidsonAccess.indexCachePath(lang), fresh)
        return parseIndex(fresh)
    }

    suspend fun loadUnit(lang: String, unitId: String): DavidsonUnitDto? {
        val rel = DavidsonAccess.unitCachePath(lang, unitId)
        readCached(lang, rel)?.let { cached -> parseUnit(cached)?.let { return it } }
        val fresh = fetch(DavidsonAccess.unitUrl(lang, unitId)) ?: return null
        putCached(lang, rel, fresh)
        return parseUnit(fresh)
    }

    suspend fun loadLayer(lang: String, layerFile: String): DavidsonLayerDto? {
        val rel = lang + "/" + layerFile
        readCached(lang, rel)?.let { cached -> parseLayer(cached)?.let { return it } }
        val fresh = fetch(DavidsonAccess.layerUrl(lang, layerFile)) ?: return null
        putCached(lang, rel, fresh)
        return parseLayer(fresh)
    }

    /**
     * Atomic full-track download (the section rule: a track
     * downloads as one whole — index + every unit — or reports
     * failure; already-verified files are kept and skipped).
     * Returns true only when the index and every unit it lists
     * are present and fingerprint-verified at the end.
     */
    suspend fun downloadTrack(lang: String): Boolean {
        val index = loadIndex(lang) ?: return false
        val ids = index.units.orEmpty().mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
        for (id in ids) {
            if (loadUnit(lang, id) == null) return false
        }
        return ids.all { readCached(lang, DavidsonAccess.unitCachePath(lang, it)) != null }
    }

    /** Downloads one chapter booklet PDF (atomic, like the JSON
     * files) and returns the local file for the unified reader. */
    suspend fun loadBooklet(chapter: Int): File? {
        val rel = "booklets/ch" + chapter + ".pdf"
        val target = cacheFile(rel)
        if (target.isFile && target.length() > 0) return target
        val bytes = fetchBytes(DavidsonAccess.bookletUrl(chapter)) ?: return null
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.writeBytes(bytes)
            tmp.delete()
        }
        return target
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

    companion object {
        const val PREFS_NAME = "davidson_progress"
        private const val TIMEOUT_MS = 20_000
    }
}
