package sy.medpro.watani.integration

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.SectionFamily
import sy.medpro.watani.data.SectionVerification
import sy.medpro.watani.ui.explanation.ExplanationIndex
import sy.medpro.watani.ui.explanation.ExplanationRecordDto
import sy.medpro.watani.ui.explanation.ExplanationSection
import sy.medpro.watani.ui.explanation.explanationContentOf
import sy.medpro.watani.ui.explanation.explanationKeyOf
import sy.medpro.watani.ui.explanation.lookupKey
import sy.medpro.watani.ui.explanation.normalizeExplanationKey
import sy.medpro.watani.ui.explanation.toContent
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer-3 proof of the Damascus-explanations readiness (build
 * 1.2.67, the doctor's «بهي النسخة يكون جاهز لاستقبال الشروحات»):
 * when the Damascus explanation waves arrive as CONTENT (no APK
 * change), a Damascus record — keyed by its NUMERIC qid, carrying
 * the three blocks (summary / why_correct / why_wrong) — must bind
 * to its question and render, exactly like a national record.
 *
 * Every payload below is TEST DATA ONLY, shaped byte-for-byte on
 * the real Damascus layer format (the Oct 2026 layer that was
 * merged into the unified `explanations/` layer: records with a
 * numeric `qid` and no `id`, an index whose `qid_index` maps the
 * numeric-string key to its shard). Nothing here is published.
 *
 * The chain proven end to end, on the app's REAL seams:
 *  1. a Damascus-style QUESTION (published shape: the number
 *     inside `id`; future shape: a separate numeric `qid`) resolves
 *     its layer key by the architectural id-or-qid normalization;
 *  2. a Damascus-style RECORD resolves the SAME key from its qid;
 *  3. the layer index's qid_index fast path maps that key to the
 *     record's shard (the repository's first lookup step);
 *  4. the record converts to content with all three blocks, and
 *     the REAL ExplanationSection renders all three;
 *  5. the section verifier knows the explanations family, so a
 *     layer file verifies through its own branch (the 1.2.64
 *     UNKNOWN-rejection defect cannot recur for this family);
 *  6. the embedded channel (the 1.2.3 dawrat_jami3at-first design)
 *     still builds the same three blocks from on-question fields.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class DamascusExplanationReadinessIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    // The repository's own Moshi stack (reflective factory), so the
    // parse proven here is the parse the app performs.
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    private val damascusShardJson = """
        [
          {
            "qid": 322594,
            "classification": "damascus-test",
            "subject": "أذنية",
            "n_options": 5,
            "correct_label": "ب",
            "explanation": {
              "summary": "زبدة اختبارية: التهاب الأذن الوسطى الحاد يُشخَّص بالألم وطبلة محتقنة منتفخة.",
              "why_correct": "لأن انتفاخ الطبلة مع الاحتقان والألم الحاد هو العلامة الأقوى للالتهاب الحاد.",
              "why_wrong": {
                "هـ": "التهاب الأذن الخارجية يصيب مجرى السمع لا الطبلة المنتفخة.",
                "أ": "الشمع المتراكم لا يسبب ألمًا حادًا ولا انتفاخًا بالطبلة.",
                "ج": "التهاب الخشاء مضاعفة لاحقة وليس التشخيص الأولي هنا.",
                "د": "انثقاب الطبلة يُظهر تقيّحًا خارجيًا لا طبلة منتفخة سليمة."
              }
            },
            "sources": [],
            "confidence": "high",
            "flags": []
          }
        ]
    """.trimIndent()

    private val damascusIndexJson = """
        {
          "version": "test",
          "files": {"أذنية.json": {"count": 1, "hash": "testhash", "size": 100}},
          "qid_index": {"322594": "أذنية.json"}
        }
    """.trimIndent()

    private fun parseDamascusRecord(): ExplanationRecordDto {
        val type = Types.newParameterizedType(
            List::class.java, ExplanationRecordDto::class.java
        )
        val records = moshi.adapter<List<ExplanationRecordDto>>(type)
            .fromJson(damascusShardJson)
        assertNotNull(records)
        assertEquals(1, records!!.size)
        return records[0]
    }

    private fun parseQuestion(json: String): QuestionDto {
        val q = moshi.adapter(QuestionDto::class.java).fromJson(json)
        assertNotNull(q)
        return q!!
    }

    // ---------- 1+2: the two sides resolve the SAME key ----------

    @Test
    fun damascusRecord_resolvesItsNumericQidKey() {
        val record = parseDamascusRecord()
        assertEquals("322594", record.lookupKey())
    }

    @Test
    fun damascusQuestion_resolvesTheSameKey_idOrQid() {
        // Today's published shape: the number rides inside `id`.
        val publishedShape = parseQuestion(
            """{"id":"322594","text":"t","options":["a","b"],"correct":1}"""
        )
        assertEquals("322594", explanationKeyOf(publishedShape.id, publishedShape.qid))

        // Future shape: a separate numeric `qid`, no `id` at all.
        val qidOnly = parseQuestion(
            """{"qid":322594,"text":"t","options":["a","b"],"correct":1}"""
        )
        assertEquals("322594", explanationKeyOf(qidOnly.id, qidOnly.qid))

        // The architectural rule: id wins when both are present.
        val both = parseQuestion(
            """{"id":"NAT-ASB-0014","qid":322594,"text":"t","options":["a","b"],"correct":1}"""
        )
        assertEquals("NAT-ASB-0014", explanationKeyOf(both.id, both.qid))

        // And the two sides meet: question key == record key.
        assertEquals(
            parseDamascusRecord().lookupKey(),
            explanationKeyOf(publishedShape.id, publishedShape.qid)
        )
    }

    @Test
    fun numericKeys_normalizeWithoutDecimalTail() {
        // Moshi hands JSON numbers back as Double in Any fields —
        // the exact trap normalizeExplanationKey exists for.
        assertEquals("322594", normalizeExplanationKey(322594.0))
        assertEquals("322594", normalizeExplanationKey(322594))
        assertEquals("322594", normalizeExplanationKey(" 322594 "))
    }

    // ---------- 3: the index fast path ----------

    @Test
    fun layerIndex_qidIndexMapsDamascusKeyToItsShard() {
        val index = moshi.adapter(ExplanationIndex::class.java).fromJson(damascusIndexJson)
        assertNotNull(index)
        assertEquals("أذنية.json", index!!.qidIndex?.get("322594"))
    }

    // ---------- 4: three blocks, converted and rendered ----------

    @Test
    fun damascusRecord_convertsWithAllThreeBlocks() {
        val content = parseDamascusRecord().toContent()
        assertNotNull(content)
        assertTrue(content!!.summary!!.contains("زبدة اختبارية"))
        assertTrue(content.whyCorrect!!.contains("انتفاخ الطبلة"))
        assertEquals(4, content.whyWrong.size)
        // why_wrong is letter-rank ordered (أ first) whatever order
        // the layer file carried.
        assertEquals("أ", content.whyWrong.first().first)
        assertEquals("هـ", content.whyWrong.last().first)
    }

    @Test
    fun displayPath_rendersAllThreeBlocksForDamascusRecord() {
        val content = parseDamascusRecord().toContent()
        assertNotNull(content)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                ExplanationSection(content = content)
            }
        }
        composeRule.onNodeWithText("زبدة اختبارية", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("لماذا الإجابة الصحيحة صحيحة:", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("انتفاخ الطبلة", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("لماذا الخيارات الأخرى غير صحيحة:", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("الشمع المتراكم", substring = true).assertIsDisplayed()
    }

    // ---------- 5: the verifier knows the family ----------

    @Test
    fun verifier_explanationsFamilyVerifiesShardAndIndex() {
        assertEquals(
            SectionFamily.EXPLANATIONS,
            SectionVerification.familyOf("explanations/أذنية.json")
        )
        assertEquals(
            SectionFamily.EXPLANATIONS,
            SectionVerification.familyOf("explanations/index.json")
        )
        assertEquals(
            1,
            SectionVerification.verifySectionCount(
                "explanations/أذنية.json", damascusShardJson, moshi
            )
        )
        assertEquals(
            1,
            SectionVerification.verifySectionCount(
                "explanations/index.json", damascusIndexJson, moshi
            )
        )
    }

    // ---------- 6: the embedded channel (1.2.3) ----------

    @Test
    fun embeddedChannel_buildsThreeBlocksFromOnQuestionFields() {
        val content = explanationContentOf(
            summary = "زبدة مدمجة اختبارية",
            whyCorrect = "لأن العلامة مطابقة للتشخيص.",
            whyWrong = mapOf("أ" to "خيار لا يناسب الصورة السريرية.")
        )
        assertNotNull(content)
        assertEquals("زبدة مدمجة اختبارية", content!!.summary)
        assertEquals("لأن العلامة مطابقة للتشخيص.", content.whyCorrect)
        assertEquals(1, content.whyWrong.size)
    }
}
