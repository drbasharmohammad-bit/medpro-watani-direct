package sy.medpro.watani.data

import org.json.JSONArray
import org.json.JSONObject

/** Parsing + classification family of [OfflineStudyVault] (batch 5.4
 * §3.2 seam): the stored-JSON readers and the specialty classifier,
 * moved verbatim from the vault object; the vault keeps the state,
 * the flow and every public recording function. */
internal object OfflineStudyVaultParsing {

    internal fun classifySpecialtyCategory(rawTitle: String): String {
        val t = rawTitle.lowercase()
        return when {
            isSurgeryTitle(t) -> "الجراحة"
            isPediatricsTitle(t) -> "الأطفال"
            isObstetricsTitle(t) -> "النسائية والتوليد"
            isSensoryTitle(t) -> "الجلدية والعينية والأذنية"
            else -> "الباطنة"
        }
    }

    private fun isSurgeryTitle(t: String): Boolean =
        t.contains("جراح") || t.contains("surgery")

    private fun isPediatricsTitle(t: String): Boolean =
        t.contains("أطفال") || t.contains("اطفال") || t.contains("ped")

    private fun isObstetricsTitle(t: String): Boolean =
        t.contains("نسائ") || t.contains("توليد") || t.contains("ob") || t.contains("gyn")

    private fun isSensoryTitle(t: String): Boolean =
        t.contains("جلد") || t.contains("عين") || t.contains("أذن") || t.contains("اذن")

    internal fun parseMistakes(json: String): List<SavedMistakeItem> {
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        SavedMistakeItem(
                            id = o.optString("id", "m_$i"),
                            subjectTitle = o.optString("subjectTitle", "الباطنة"),
                            questionText = o.optString("questionText", ""),
                            selectedAnswer = o.optString("selectedAnswer", ""),
                            correctAnswer = o.optString("correctAnswer", ""),
                            explanation = o.optString("explanation", ""),
                            timestamp = o.optLong("timestamp", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
    internal fun parseDailyActivity(json: String): Map<String, Int> {
        return try {
            val root = JSONObject(json)
            val map = mutableMapOf<String, Int>()
            root.keys().forEach { k -> map[k] = root.optInt(k, 0) }
            OfflineStudyVault.trimDailyActivity(map)
        } catch (_: Exception) {
            emptyMap()
        }
    }
    internal fun parseSpecialtyStats(json: String): Pair<Map<String, Int>, Map<String, Int>> {
        return try {
            val root = JSONObject(json)
            val ansObj = root.optJSONObject("answered") ?: JSONObject()
            val corObj = root.optJSONObject("correct") ?: JSONObject()
            val ansMap = mutableMapOf<String, Int>()
            val corMap = mutableMapOf<String, Int>()
            ansObj.keys().forEach { k -> ansMap[k] = ansObj.optInt(k, 0) }
            corObj.keys().forEach { k -> corMap[k] = corObj.optInt(k, 0) }
            ansMap to corMap
        } catch (_: Exception) {
            emptyMap<String, Int>() to emptyMap()
        }
    }}
