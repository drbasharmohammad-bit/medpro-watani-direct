package sy.medpro.watani.ui.ddx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.data.DdxCaseDto
import sy.medpro.watani.data.DdxDictionaryEntry
import sy.medpro.watani.data.DdxListEntry

/**
 * Owner defect 2026-12-13 (ddxTypingPicksInstantly): in the DDx
 * trainer «كتابة كلمة لا تعمل كما يجب، والخيارات لا يستطيع الطالب
 * ضغط خيار واحد منها مباشرة». Typing must surface tappable
 * suggestions from the first letters, in any spelling variant or
 * word order, and picking must never duplicate or silently fail.
 */
@Suppress("TooManyFunctions")
class DdxDiagnosisSearchTest {

    private val dictionary = listOf(
        DdxDictionaryEntry("احتشاء عضلة القلب", "Myocardial infarction"),
        DdxDictionaryEntry("التهاب رئوي", "Pneumonia"),
        DdxDictionaryEntry("قصور القلب", "Heart failure"),
        DdxDictionaryEntry("انصمام رئوي", "Pulmonary embolism"),
        DdxDictionaryEntry("ذبحة صدرية", "Angina pectoris"),
        DdxDictionaryEntry("إنتان الدم", "Sepsis"),
        DdxDictionaryEntry("حمى التيفوئيد", "Typhoid fever")
    )

    private fun suggest(
        query: String,
        excluded: Set<String> = emptySet()
    ): List<String> = ddxDiagnosisSuggestions(query, dictionary, excluded)
        .map { it.diagnosisEn }

    @Test
    fun firstLettersAlreadySuggest() {
        assertEquals(listOf("Myocardial infarction"), suggest("احتشا"))
        assertEquals(listOf("Pneumonia", "Pulmonary embolism"), suggest("رئوي").sorted())
    }

    @Test
    fun hamzaAndTaMarbutaVariantsMatch() {
        assertEquals(listOf("Myocardial infarction"), suggest("إحتشاء"))
        assertEquals(listOf("Sepsis"), suggest("انتان"))
        assertEquals(listOf("Angina pectoris"), suggest("ذبحه صدريه"))
    }

    @Test
    fun alefMaqsuraAndHamzaSeatVariantsMatch() {
        assertEquals(listOf("Typhoid fever"), suggest("حمي"))
        assertEquals(listOf("Typhoid fever"), suggest("تيفويد"))
    }

    @Test
    fun diacriticsAreIgnored() {
        assertEquals(listOf("Myocardial infarction"), suggest("اِحْتِشَاء"))
    }

    @Test
    fun wordOrderAndArticleDoNotMatter() {
        assertEquals(listOf("Myocardial infarction"), suggest("قلب احتشاء"))
        assertEquals(listOf("Myocardial infarction"), suggest("احتشاء القلب"))
        assertEquals(listOf("Heart failure"), suggest("القلب قصور"))
    }

    @Test
    fun englishPartialWordsMatch() {
        assertEquals(listOf("Myocardial infarction"), suggest("myoc"))
        assertEquals(listOf("Heart failure"), suggest("heart fail"))
    }

    @Test
    fun blankAndNonsenseQueriesSuggestNothing() {
        assertTrue(suggest("").isEmpty())
        assertTrue(suggest("   ").isEmpty())
        assertTrue(suggest("xyzqq").isEmpty())
        assertTrue(suggest("تشخيص غير موجود إطلاقاً").isEmpty())
    }

    @Test
    fun alreadyPickedDiagnosesNeverReappear() {
        assertTrue(
            suggest("احتشاء", excluded = setOf("myocardial infarction")).isEmpty()
        )
    }

    @Test
    fun exactNameRanksFirst() {
        val shuffled = listOf(
            DdxDictionaryEntry("قصور القلب الاحتقاني", "Congestive heart failure"),
            DdxDictionaryEntry("قصور القلب", "Heart failure")
        )
        val result = ddxDiagnosisSuggestions("قصور القلب", shuffled, emptySet())
        assertEquals("Heart failure", result.first().diagnosisEn)
    }

    @Test
    fun suggestionLimitIsRespected() {
        val many = (1..20).map {
            DdxDictionaryEntry("التهاب نوع $it", "Inflammation type $it")
        }
        assertEquals(8, ddxDiagnosisSuggestions("التهاب", many, emptySet()).size)
    }

    @Test
    fun duplicateDetectionCoversIdentityAndSpellingVariants() {
        val picked = DdxListEntry(
            keyEn = "Angina pectoris",
            labelAr = "ذبحة صدرية",
            labelEn = "Angina pectoris",
            isFreeText = false
        )
        assertTrue(ddxIsDuplicateEntry(picked, listOf(picked)))
        val freeTextVariant = DdxListEntry(
            keyEn = null,
            labelAr = "ذبحه صدريه",
            labelEn = null,
            isFreeText = true
        )
        assertTrue(ddxIsDuplicateEntry(freeTextVariant, listOf(picked)))
        val other = DdxListEntry(
            keyEn = "Sepsis",
            labelAr = "إنتان الدم",
            labelEn = "Sepsis",
            isFreeText = false
        )
        assertFalse(ddxIsDuplicateEntry(other, listOf(picked)))
        assertFalse(ddxIsDuplicateEntry(picked, emptyList()))
    }

    @Test
    fun pickingTwiceAddsOnce() {
        var working = emptyList<DdxListEntry>()
        var danger = emptyList<DdxListEntry>()
        val edits = ddxPlayEdits(
            state = DdxPlayEditState(
                working = working,
                mnmSelected = emptySet(),
                dangerExtras = danger
            ),
            setters = DdxPlayEditSetters(
                onWorkingChange = { working = it },
                onMnmChange = {},
                onDangerChange = { danger = it },
                onRevealNext = {},
                onAdvanceToCommit = {}
            )
        )
        val entry = DdxListEntry(
            keyEn = "Sepsis",
            labelAr = "إنتان الدم",
            labelEn = "Sepsis",
            isFreeText = false
        )
        // First tap adds; the wiring snapshot still holds the old
        // list, so simulate the recomposition between taps by
        // rebuilding edits from the updated state for the second.
        edits.working.onPick(entry)
        assertEquals(listOf(entry), working)
        val editsAfter = ddxPlayEdits(
            state = DdxPlayEditState(
                working = working,
                mnmSelected = emptySet(),
                dangerExtras = danger
            ),
            setters = DdxPlayEditSetters(
                onWorkingChange = { working = it },
                onMnmChange = {},
                onDangerChange = { danger = it },
                onRevealNext = {},
                onAdvanceToCommit = {}
            )
        )
        editsAfter.working.onPick(entry)
        assertEquals(listOf(entry), working)
        editsAfter.danger.onPick(entry)
        assertEquals(listOf(entry), danger)
    }

    @Test
    fun caseListSearchIsSpellingInsensitive() {
        val case = DdxCaseDto(
            id = "c1",
            titleAr = "ألم صدر حاد",
            chiefComplaintAr = "ألم صدري ضاغط",
            systemAr = "قلبية",
            specialtyAr = null,
            difficulty = "core",
            estimatedMinutes = null,
            presentation = null,
            stagedData = null,
            differentialReference = null,
            finalDiagnosis = null,
            redFlagsAr = null,
            teachingSummaryAr = null,
            scoringHints = null
        )
        fun filter(query: String) = ddxFilteredCases(
            listOf(case),
            DdxListFilters(query, systemFilter = null, difficultyFilter = null)
        )
        assertEquals(1, filter("الم صدر").size)
        assertEquals(1, filter("").size)
        assertTrue(filter("وجع بطن").isEmpty())
    }

    @Test
    fun freeTextRuleUnchanged() {
        assertTrue(isFreeTextDiagnosis("تشخيص من عندي", dictionary, allowFreeText = true))
        assertFalse(isFreeTextDiagnosis("ذبحة صدرية", dictionary, allowFreeText = true))
        assertFalse(isFreeTextDiagnosis("تشخيص من عندي", dictionary, allowFreeText = false))
        assertFalse(isFreeTextDiagnosis("  ", dictionary, allowFreeText = true))
    }
}
