package sy.medpro.watani.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

/**
 * The concepts / reverse / explanations count checks of the
 * section-verification family (moved verbatim from
 * [SectionCountChecks] — batch 5.8). Same honesty rule: parse the
 * family's real envelope shape and fail loudly on a mismatch.
 */
object SectionCountExtraChecks {

    fun verifyConceptsCount(jsonString: String, moshi: Moshi): Int {
        // Build 1.2.13: the «ادرس مع ميد برو» pack is a units
        // envelope with NO declared count field in its contract —
        // without this branch it would fall into the subject check,
        // count 0 and never download (the exact 1.2.1 defect
        // class). Honest check: the pack must parse and carry at
        // least one unit; the returned count is the real number
        // of units (the manifest entry's count is built from it).
        val conceptsEnv = moshi.adapter(ConceptsEnvelope::class.java).fromJson(jsonString)
        val actualCount = conceptsEnv?.units?.size ?: 0
        check(conceptsEnv != null && actualCount > 0) {
            "ملف مفاهيم «ادرس مع ميد برو» بلا وحدات — أعد التحميل."
        }
        return actualCount
    }

    fun verifyReverseCount(jsonString: String, moshi: Moshi): Int {
        val revEnv = moshi.adapter(ReverseEnvelope::class.java).fromJson(jsonString)
        val declaredCount = revEnv?.count ?: 0
        val actualCount = revEnv?.rounds?.size ?: 0
        check(revEnv != null) {
            "خطأ في تطابق عدد جولات اقلبها الداخلي (المتوقع $declaredCount والفعلي $actualCount)"
        }
        check(declaredCount <= 0 || actualCount == declaredCount) {
            "خطأ في تطابق عدد جولات اقلبها الداخلي (المتوقع $declaredCount والفعلي $actualCount)"
        }
        return actualCount
    }

    /**
     * Explanation-layer files (build 1.2.67, Damascus readiness —
     * the family is registered before the layer ever rides a
     * section manifest, per the 1.2.64 lesson). Two real shapes,
     * parsed generically so this data-layer check needs no UI-layer
     * DTO: a SHARD is a JSON array of record objects (the count is
     * the array size, and every element must be an object), and the
     * layer INDEX is an object whose `files` map declares each
     * shard's record count (the count is their sum). An empty or
     * malformed file fails loudly like every other family.
     */
    fun verifyExplanationsCount(path: String, jsonString: String, moshi: Moshi): Int {
        return if (path.endsWith("index.json")) {
            val indexType = Types.newParameterizedType(
                Map::class.java, String::class.java, Any::class.java
            )
            val index = moshi.adapter<Map<String, Any?>>(indexType).fromJson(jsonString)
                ?: error("ملف فهرس الشروحات غير صالح — أعد التحميل.")
            val files = index["files"] as? Map<*, *>
                ?: error("ملف فهرس الشروحات غير صالح — أعد التحميل.")
            var total = 0
            for (entry in files.values) {
                val count = (entry as? Map<*, *>)?.get("count") as? Number
                    ?: error("ملف فهرس الشروحات غير صالح — أعد التحميل.")
                total += count.toInt()
            }
            check(total > 0) { "فهرس الشروحات بلا سجلات — أعد التحميل." }
            total
        } else {
            val listType = Types.newParameterizedType(List::class.java, Any::class.java)
            val records = moshi.adapter<List<Any?>>(listType).fromJson(jsonString)
                ?: error("ملف شروحات غير صالح — أعد التحميل.")
            check(records.isNotEmpty()) { "ملف شروحات فارغ — أعد التحميل." }
            check(records.all { it is Map<*, *> }) { "ملف شروحات غير صالح — أعد التحميل." }
            records.size
        }
    }
}
