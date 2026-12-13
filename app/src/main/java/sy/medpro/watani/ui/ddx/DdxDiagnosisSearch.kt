package sy.medpro.watani.ui.ddx

import sy.medpro.watani.data.DdxDictionaryEntry
import sy.medpro.watani.data.DdxListEntry

// Diagnosis search for the DDx picker (ddxTypingPicksInstantly,
// owner defect 2026-12-13: "كتابة كلمة لا تعمل كما يجب، والخيارات
// لا يستطيع الطالب ضغط خيار واحد منها مباشرة"). The old picker
// matched the typed text as a raw substring of the dictionary
// name, so any spelling variant (إ/ا، ة/ه، ى/ي، همزات، تشكيل،
// «ال» التعريف، ترتيب كلمات مختلف) silently produced zero
// suggestions and the student saw typing "do nothing". The search
// below normalizes both sides and matches word by word in any
// order, so the first letters typed already surface tappable
// suggestions. Pure functions — unit-tested in
// DdxDiagnosisSearchTest.

private const val ARTICLE_MIN_LENGTH = 3
private const val ARTICLE_LENGTH = 2
private const val RANK_WORD_MATCH = 3

/** Search-normal form of a diagnosis name or typed query:
 * lower-cased, Arabic diacritics/tatweel dropped, hamza seats and
 * the ة/ه + ى/ي + ؤ/و + ئ/ي variants unified, punctuation turned
 * into spaces, whitespace collapsed. Doubled letters collapse to
 * one on both sides («التيفوئيد» and typed «التيفويد» meet), so a
 * doubled letter typed or omitted never blocks the match. */
internal fun ddxNormalizeSearchText(text: String): String {
    val out = StringBuilder(text.length)
    for (ch in text.lowercase()) {
        val mapped: Char? = when (ch) {
            // Tanwin, harakat, superscript alef, tatweel: noise.
            in '\u064B'..'\u0652', '\u0670', '\u0640' -> null
            'أ', 'إ', 'آ', 'ٱ' -> 'ا'
            'ة' -> 'ه'
            'ى', 'ئ' -> 'ي'
            'ؤ' -> 'و'
            else -> if (ch.isLetterOrDigit()) ch else ' '
        }
        val duplicateLetter =
            mapped != null && mapped.isLetter() && out.isNotEmpty() &&
                out[out.length - 1] == mapped
        if (mapped != null && !duplicateLetter) {
            out.append(mapped)
        }
    }
    return out.toString().split(' ').filter { it.isNotEmpty() }
        .joinToString(" ")
}

/** One normalized word without a leading «ال», so typing «قلب»
 * matches «القلب» and typing «القلب» matches «قلب». Both the
 * query and the entry words are stripped the same way, so a word
 * whose «ال» is part of it («التهاب») still matches itself. */
private fun ddxStripArticle(word: String): String =
    if (word.length > ARTICLE_MIN_LENGTH && word.startsWith("ال")) {
        word.drop(ARTICLE_LENGTH)
    } else {
        word
    }

/** Normalized search tokens of [text], articles stripped. */
private fun ddxSearchTokens(text: String): List<String> =
    ddxNormalizeSearchText(text).split(' ')
        .filter { it.isNotEmpty() }
        .map { ddxStripArticle(it) }

/** The haystack one dictionary entry is searched in: its Arabic
 * and English names, normalized, articles stripped per word. */
private fun ddxEntryHaystack(entry: DdxDictionaryEntry): String =
    (ddxSearchTokens(entry.diagnosisAr) + ddxSearchTokens(entry.diagnosisEn))
        .joinToString(" ")

/** Rank of a matched entry for [normalizedQuery]: exact name
 * first, then a name starting with the query, then a name
 * containing the whole query phrase, then word-wise matches. */
private fun ddxSuggestionRank(
    entry: DdxDictionaryEntry,
    normalizedQuery: String
): Int {
    val ar = ddxNormalizeSearchText(entry.diagnosisAr)
    val en = ddxNormalizeSearchText(entry.diagnosisEn)
    return when {
        ar == normalizedQuery || en == normalizedQuery -> 0
        ar.startsWith(normalizedQuery) || en.startsWith(normalizedQuery) -> 1
        ar.contains(normalizedQuery) || en.contains(normalizedQuery) -> 2
        else -> RANK_WORD_MATCH
    }
}

/** Tappable suggestions for what the student typed: every typed
 * word must appear (as a substring, so partial words work) in
 * the entry's Arabic or English name, in any order and any
 * spelling variant. Already-picked diagnoses ([excludedKeys],
 * ddxMatchKey form) never reappear. Blank query → no
 * suggestions; the picker shows its how-to hint instead. */
internal fun ddxDiagnosisSuggestions(
    query: String,
    dictionary: List<DdxDictionaryEntry>,
    excludedKeys: Set<String>,
    limit: Int = SUGGESTION_LIMIT
): List<DdxDictionaryEntry> {
    val tokens = ddxSearchTokens(query)
    if (tokens.isEmpty()) return emptyList()
    val normalizedQuery = ddxNormalizeSearchText(query)
    return dictionary
        .filter { entry -> ddxMatchKey(entry.diagnosisEn) !in excludedKeys }
        .filter { entry ->
            val haystack = ddxEntryHaystack(entry)
            tokens.all { token -> haystack.contains(token) }
        }
        .sortedWith(
            compareBy(
                { entry -> ddxSuggestionRank(entry, normalizedQuery) },
                { entry -> entry.diagnosisAr.length }
            )
        )
        .take(limit)
}

/** True when [candidate] is already in [list]: same dictionary
 * identity, or the same typed label in search-normal form (so a
 * free-text repeat, in any spelling variant, is not added twice). */
internal fun ddxIsDuplicateEntry(
    candidate: DdxListEntry,
    list: List<DdxListEntry>
): Boolean {
    val candidateKey = candidate.keyEn?.let { ddxMatchKey(it) }
    val candidateLabel = ddxNormalizeSearchText(candidate.labelAr)
    return list.any { existing ->
        (candidateKey != null && existing.keyEn != null &&
            ddxMatchKey(existing.keyEn) == candidateKey) ||
            ddxNormalizeSearchText(existing.labelAr) == candidateLabel
    }
}
