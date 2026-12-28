package sy.medpro.watani.data

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.unit.LayoutDirection
import org.json.JSONObject
import java.util.Locale

/**
 * 1.2.111 — full Kurmanji interface locale (owner order).
 * Interface chrome only: question/explanation/book text is never
 * translated; [tr] maps known interface strings from
 * assets/ku_ui.json and returns unknown text unchanged.
 * Kurdish is Latin Hawar, so the interface flips to LTR.
 */
object AppLanguage {
    val ARABIC: Locale = Locale.forLanguageTag("ar")
    val KURDISH: Locale = Locale.forLanguageTag("ku")
    const val KURDISH_ACTIVATED: Boolean = true
    const val MARKER: String = "KURDISH_LOCALE_1_2_111"
    private const val PREFS = "app_language"
    private const val KEY = "language"
    private const val MIN_PHRASE = 3
    @Volatile private var kurdish: Boolean = false
    @Volatile private var dict: Map<String, String> = emptyMap()
    private val cache = HashMap<String, String>()
    private var templatePatterns: List<Pair<Regex, String>> = emptyList()
    private var phraseKeys: List<String> = emptyList()

    fun isKurdish(): Boolean = kurdish
    fun layoutDirection(): LayoutDirection =
        if (kurdish) LayoutDirection.Ltr else LayoutDirection.Rtl
    fun currentLocale(): Locale = if (kurdish) KURDISH else ARABIC

    fun init(context: Context) {
        kurdish = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "ar") == "ku"
        if (kurdish && dict.isEmpty()) loadDict(context)
    }

    fun setLanguage(context: Context, toKurdish: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, if (toKurdish) "ku" else "ar").apply()
        kurdish = toKurdish
        synchronized(cache) { cache.clear() }
        if (toKurdish && dict.isEmpty()) loadDict(context)
    }

    fun wrap(context: Context): Context {
        init(context)
        val config = Configuration(context.resources.configuration)
        config.setLocale(currentLocale())
        config.setLayoutDirection(currentLocale())
        return context.createConfigurationContext(config)
    }

    private fun loadDict(context: Context) {
        try {
            val raw = context.assets.open("ku_ui.json").bufferedReader().readText()
            val json = JSONObject(raw)
            val map = HashMap<String, String>(json.length() * 2)
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = json.getString(k)
            }
            dict = map
            templatePatterns = map.entries.filter { it.key.contains('$') }
                .map { (k, v) -> templateRegex(k) to v }
            phraseKeys = map.keys.filter { !it.contains('$') && it.length >= MIN_PHRASE }
                .sortedByDescending { it.length }
        } catch (_: Exception) {
            dict = emptyMap()
        }
    }

    private val placeholder = Regex("\\$\\{[^}]+\\}|\\$[A-Za-z_]\\w*")

    private fun templateRegex(template: String): Regex {
        val parts = placeholder.split(template)
        val body = parts.joinToString("(.+?)") { Regex.escape(it) }
        return Regex("^$body$", RegexOption.DOT_MATCHES_ALL)
    }

    private fun fillTemplate(value: String, captures: List<String>): String {
        val iter = captures.iterator()
        return placeholder.replace(value) {
            if (iter.hasNext()) iter.next() else it.value
        }
    }

    fun tr(text: String): String {
        var result = text
        if (kurdish && text.any { it in '\u0600'..'\u06FF' }) {
            synchronized(cache) { result = cache[text] ?: translate(text).also { cache[text] = it } }
        }
        return result
    }

    private fun translate(text: String): String {
        var result = dict[text]
        if (result == null) {
            val hit = templatePatterns.firstNotNullOfOrNull { (regex, value) ->
                regex.matchEntire(text)?.let { fillTemplate(value, it.groupValues.drop(1)) }
            }
            result = hit ?: phraseKeys.fold(text) { acc, key ->
                if (key in acc) acc.replace(key, dict.getValue(key)) else acc
            }
        }
        return result
    }
}

/** Short alias used at interface render sites. */
fun tr(text: String): String = AppLanguage.tr(text)
