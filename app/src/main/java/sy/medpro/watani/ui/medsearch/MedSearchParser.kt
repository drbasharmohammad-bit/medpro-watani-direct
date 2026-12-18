package sy.medpro.watani.ui.medsearch

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * محللات ردود خادم «بحث طبي عالمي» — دوال نقية على نص الرد،
 * تختبر بوحدات JVM. أي رد مشوه يعيد null فتعرض الشاشة حالة خطأ
 * واضحة بدل التعليق أو عرض محتوى مخترع. الحقول الناقصة داخل نتيجة
 * واحدة لا تسقط بقية النتائج: النتيجة بلا اسم/عنوان تسقط وحدها.
 */
object MedSearchParser {

    // Catch convention §1.1: fail-closed parse read — a malformed
    // body becomes null and the screen shows its error state.
    private fun rootOrNull(body: String?): JSONObject? = try {
        JSONObject(body ?: "").takeIf { it.optBoolean("ok", false) }
    } catch (_: JSONException) {
        null
    }

    private fun JSONObject.text(key: String): String? =
        optString(key, "").trim().takeIf { it.isNotEmpty() && it != "null" }

    private fun JSONObject.textList(key: String): List<String> {
        val arr: JSONArray = optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optString(i, "").trim().takeIf { it.isNotEmpty() }
        }
    }

    private fun <T> envelope(body: String?, parseOne: (JSONObject) -> T?): MedSearchEnvelope<T>? {
        val root = rootOrNull(body)
        val arr = root?.optJSONArray("results")
        return if (root == null || arr == null) {
            null
        } else {
            MedSearchEnvelope(
                query = root.optString("query", ""),
                cachedOnServer = root.optBoolean("cached", false),
                fetchedAt = root.optLong("fetchedAt", 0L),
                results = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let(parseOne)
                }
            )
        }
    }

    fun parseDrugs(body: String?): MedSearchEnvelope<DrugResult>? = envelope(body) { o ->
        val name = o.text("name")
        val s = o.optJSONObject("sections") ?: JSONObject()
        name?.let {
            DrugResult(
                id = o.optString("id", ""),
                name = it,
                genericName = o.text("genericName"),
                labeler = o.text("labeler"),
                publishedDate = o.text("publishedDate"),
                boxedWarning = o.text("boxedWarning"),
                sections = DrugSections(
                    indications = s.text("indications"),
                    dosage = s.text("dosage"),
                    contraindications = s.text("contraindications"),
                    warnings = s.text("warnings"),
                    adverseReactions = s.text("adverseReactions"),
                    drugInteractions = s.text("drugInteractions")
                ),
                source = o.text("source") ?: "DailyMed + openFDA",
                sourceUrl = o.text("sourceUrl")
            )
        }
    }

    fun parseResearch(body: String?): MedSearchEnvelope<ResearchResult>? = envelope(body) { o ->
        o.text("title")?.let { title ->
            ResearchResult(
                id = o.optString("id", ""),
                title = title,
                authors = o.text("authors"),
                journal = o.text("journal"),
                year = o.text("year"),
                abstractText = o.text("abstract"),
                isOpenAccess = o.optBoolean("isOpenAccess", false),
                fullTextUrl = o.text("fullTextUrl"),
                doi = o.text("doi"),
                source = o.text("source") ?: "Europe PMC"
            )
        }
    }

    fun parseRare(body: String?): MedSearchEnvelope<RareResult>? = envelope(body) { o ->
        o.text("name")?.let { name ->
            RareResult(
                orphaCode = o.optString("orphaCode", ""),
                name = name,
                synonyms = o.textList("synonyms"),
                definition = o.text("definition"),
                prevalence = o.text("prevalence"),
                inheritance = o.text("inheritance"),
                ageOfOnset = o.text("ageOfOnset"),
                matchedSigns = o.textList("matchedSigns"),
                source = o.text("source") ?: "Orphadata (Orphanet)",
                sourceUrl = o.text("sourceUrl")
            )
        }
    }

    fun parseSigns(body: String?): MedSearchEnvelope<SignTerm>? = envelope(body) { o ->
        val id = o.text("id")
        val name = o.text("name")
        if (id == null || name == null) {
            null
        } else {
            SignTerm(id = id, name = name, source = o.text("source") ?: "HPO")
        }
    }
}
