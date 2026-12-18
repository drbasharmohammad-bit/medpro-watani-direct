@file:Suppress("TooManyFunctions") // 1.2.85 new-feature UI/logic bundles; reviewed against detekt report.

package sy.medpro.watani.ui.medsearch

import android.content.Context
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** بحث سابق واحد محفوظ على تلفون الطالب. */
data class MedSearchHistoryEntry(
    val tab: MedSearchTab,
    val query: String,
    val savedAt: Long
)

/**
 * كاش «بحث طبي عالمي» على تلفون الطالب: آخر رد ناجح لكل بحث
 * يحفظ بنصه الخام في filesDir/medsearch فيفتح أوفلاين بنفس
 * المحلل، وسجل آخر البحوث يعرض عند فتح الشاشة. محلي فقط —
 * لا يزامن ولا يرسل لأي مكان.
 */
object MedSearchCache {

    private const val DIR_NAME = "medsearch"
    private const val HISTORY_FILE = "history.json"
    private const val MAX_HISTORY = 20

    /** تطبيع مفتاح البحث: فراغات وحالة أحرف لا تصنع نسخاً. */
    fun normalizeQuery(query: String): String =
        query.trim().lowercase().replace(Regex("\\s+"), " ")

    fun cacheKey(tab: MedSearchTab, query: String): String =
        "${tab.wireName}_${sha256Hex(normalizeQuery(query))}"

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun dir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    // Catch convention §1.1: cache write is best-effort local
    // state; a failed write only means no offline copy, and the
    // live answer already reached the screen.
    fun save(
        context: Context,
        tab: MedSearchTab,
        query: String,
        rawBody: String,
        recordHistory: Boolean = true
    ) {
        try {
            File(dir(context), "${cacheKey(tab, query)}.json")
                .writeText(rawBody, Charsets.UTF_8)
            if (recordHistory) {
                prependHistory(
                    context,
                    MedSearchHistoryEntry(tab, query.trim(), System.currentTimeMillis())
                )
            }
        } catch (_: IOException) {
            // Offline copy is a bonus, never a blocker.
        }
    }

    // Catch convention §1.1: fail-closed cache read — null reads
    // as "no saved copy" and the screen keeps its error state.
    fun load(context: Context, tab: MedSearchTab, query: String): String? = try {
        File(dir(context), "${cacheKey(tab, query)}.json")
            .takeIf { it.isFile }
            ?.readText(Charsets.UTF_8)
            ?.takeIf { it.isNotBlank() }
    } catch (_: IOException) {
        null
    }

    fun history(context: Context): List<MedSearchHistoryEntry> =
        decodeHistory(loadHistoryText(context))

    private fun loadHistoryText(context: Context): String? = try {
        File(dir(context), HISTORY_FILE)
            .takeIf { it.isFile }
            ?.readText(Charsets.UTF_8)
    } catch (_: IOException) {
        null
    }

    private fun prependHistory(context: Context, entry: MedSearchHistoryEntry) {
        val kept = history(context).filterNot {
            it.tab == entry.tab &&
                normalizeQuery(it.query) == normalizeQuery(entry.query)
        }
        val next = (listOf(entry) + kept).take(MAX_HISTORY)
        File(dir(context), HISTORY_FILE).writeText(encodeHistory(next), Charsets.UTF_8)
    }

    /** Pure codec (unit-tested): history list ⇄ JSON text. */
    fun encodeHistory(entries: List<MedSearchHistoryEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("tab", e.tab.wireName)
                    .put("query", e.query)
                    .put("savedAt", e.savedAt)
            )
        }
        return arr.toString()
    }

    fun decodeHistory(text: String?): List<MedSearchHistoryEntry> = try {
        val arr = JSONArray(text ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i)
            val tab = MedSearchTab.entries.firstOrNull { it.wireName == o?.optString("tab") }
            val query = o?.optString("query", "")?.trim().orEmpty()
            if (o == null || tab == null || query.isEmpty()) {
                null
            } else {
                MedSearchHistoryEntry(tab, query, o.optLong("savedAt", 0L))
            }
        }
    } catch (_: JSONException) {
        emptyList()
    }
}
