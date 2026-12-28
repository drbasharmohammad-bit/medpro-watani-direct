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
            phraseKeys = map.keys.filter { !it.contains('$') && it.length >= 3 }
                .sortedByDescending { it.length }
        } catch (_: Exception) {
            dict = emptyMap()
        }
    }

    private fun templateRegex(template: String): Regex {
        val sb = StringBuilder("^")
        var i = 0
        while (i < template.length) {
            val c = template[i]
            if (c == '$' && i + 1 < template.length && template[i + 1] == '{') {
                val end = template.indexOf('}', i)
                if (end > i) { sb.append("(.+?)"); i = end + 1; continue }
            }
            if (c == '$' && i + 1 < template.length &&
                (template[i + 1].isLetter() || template[i + 1] == '_')) {
                var j = i + 1
                while (j < template.length &&
                    (template[j].isLetterOrDigit() || template[j] == '_')) j++
                sb.append("(.+?)"); i = j; continue
            }
            sb.append(Regex.escape(c.toString())); i++
        }
        sb.append("$")
        return Regex(sb.toString(), RegexOption.DOT_MATCHES_ALL)
    }

    private fun fillTemplate(value: String, captures: List<String>): String {
        var idx = 0
        val sb = StringBuilder()
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '$' && i + 1 < value.length && value[i + 1] == '{') {
                val end = value.indexOf('}', i)
                if (end > i && idx < captures.size) {
                    sb.append(captures[idx++]); i = end + 1; continue
                }
            }
            if (c == '$' && i + 1 < value.length &&
                (value[i + 1].isLetter() || value[i + 1] == '_')) {
                var j = i + 1
                while (j < value.length &&
                    (value[j].isLetterOrDigit() || value[j] == '_')) j++
                if (idx < captures.size) sb.append(captures[idx++])
                i = j; continue
            }
            sb.append(c); i++
        }
        return sb.toString()
    }

    fun tr(text: String): String {
        if (!kurdish || text.isEmpty()) return text
        if (!text.any { it in '\u0600'..'\u06FF' }) return text
        synchronized(cache) { cache[text]?.let { return it } }
        var result = dict[text]
        if (result == null) {
            for ((regex, value) in templatePatterns) {
                val match = regex.matchEntire(text) ?: continue
                result = fillTemplate(value, match.groupValues.drop(1))
                break
            }
        }
        if (result == null) {
            var replaced = text
            for (key in phraseKeys) {
                if (key in replaced) replaced = replaced.replace(key, dict.getValue(key))
            }
            result = replaced
        }
        synchronized(cache) { cache[text] = result }
        return result
    }
}

/** Short alias used at interface render sites. */
fun tr(text: String): String = AppLanguage.tr(text)
