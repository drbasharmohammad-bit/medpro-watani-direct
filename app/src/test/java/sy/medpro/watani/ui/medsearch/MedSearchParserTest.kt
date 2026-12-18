package sy.medpro.watani.ui.medsearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «بحث طبي عالمي» — محللات ردود الخادم: مغلف موحد، حقول ناقصة
 * لا تسقط النتائج السليمة، ورد مشوه يعيد null لحالة خطأ واضحة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MedSearchParserTest {

    @Test
    fun drugs_fullEnvelope_parsesSectionsAndSource() {
        val body = """
            {"ok":true,"tab":"drugs","query":"metformin","cached":true,
             "fetchedAt":1766000000000,"results":[
              {"id":"abc-123","name":"METFORMIN HYDROCHLORIDE",
               "genericName":"metformin hydrochloride","labeler":"ACME",
               "publishedDate":"Jan 01, 2026","boxedWarning":"Lactic acidosis…",
               "sections":{"indications":"Type 2 diabetes.",
                 "dosage":"500 mg twice daily.",
                 "contraindications":"eGFR below 30.",
                 "warnings":"Hold before contrast.",
                 "adverseReactions":"Diarrhea.",
                 "drugInteractions":"Alcohol."},
               "source":"DailyMed + openFDA (FDA label)",
               "sourceUrl":"https://dailymed.nlm.nih.gov/dailymed/drugInfo.cfm?setid=abc-123"}
             ]}
        """.trimIndent()
        val env = MedSearchParser.parseDrugs(body)!!
        assertEquals("metformin", env.query)
        assertTrue(env.cachedOnServer)
        assertEquals(1, env.results.size)
        val drug = env.results[0]
        assertEquals("500 mg twice daily.", drug.sections.dosage)
        assertEquals("Alcohol.", drug.sections.drugInteractions)
        assertEquals(6, drug.sections.present().size)
        assertTrue(drug.source.contains("DailyMed"))
    }

    @Test
    fun drugs_missingSectionsAndNamelessRow_onlyNamelessDrops() {
        val body = """
            {"ok":true,"query":"x","results":[
              {"name":"ASPIRIN","sections":{"dosage":"81 mg."}},
              {"sections":{"dosage":"orphan"}},
              {"name":"  ","sections":{}}
            ]}
        """.trimIndent()
        val env = MedSearchParser.parseDrugs(body)!!
        assertEquals(1, env.results.size)
        assertEquals("ASPIRIN", env.results[0].name)
        assertNull(env.results[0].sections.warnings)
        assertEquals("DailyMed + openFDA", env.results[0].source)
    }

    @Test
    fun research_openAccessAndAbstract_parse() {
        val body = """
            {"ok":true,"query":"sglt2","results":[
              {"id":"123","title":"SGLT2 inhibitors in heart failure",
               "authors":"Smith J, Doe A","journal":"Lancet","year":"2025",
               "abstract":"Background…","isOpenAccess":true,
               "fullTextUrl":"https://europepmc.org/article/PMC/PMC1",
               "doi":"10.1000/x","source":"Europe PMC"}
            ]}
        """.trimIndent()
        val paper = MedSearchParser.parseResearch(body)!!.results[0]
        assertEquals("2025", paper.year)
        assertTrue(paper.isOpenAccess)
        assertEquals("Europe PMC", paper.source)
    }

    @Test
    fun rare_synonymsAndMatchedSigns_parse() {
        val body = """
            {"ok":true,"query":"marfan","results":[
              {"orphaCode":"558","name":"Marfan syndrome",
               "synonyms":["MFS"],"definition":"A connective tissue disorder.",
               "prevalence":"1-5 / 10 000","inheritance":"Autosomal dominant",
               "ageOfOnset":"All ages","matchedSigns":["Arachnodactyly"],
               "source":"Orphadata (Orphanet, CC BY 4.0)",
               "sourceUrl":"https://www.orpha.net/en/disease/detail/558"}
            ]}
        """.trimIndent()
        val disease = MedSearchParser.parseRare(body)!!.results[0]
        assertEquals("558", disease.orphaCode)
        assertEquals(listOf("MFS"), disease.synonyms)
        assertEquals(listOf("Arachnodactyly"), disease.matchedSigns)
    }

    @Test
    fun signs_requireIdAndName() {
        val body = """
            {"ok":true,"query":"seizure","results":[
              {"id":"HP:0001250","name":"Seizure","source":"HPO"},
              {"id":"HP:0001249"},
              {"name":"No id"}
            ]}
        """.trimIndent()
        val env = MedSearchParser.parseSigns(body)!!
        assertEquals(1, env.results.size)
        assertEquals("HP:0001250", env.results[0].id)
    }

    @Test
    fun malformedOrNotOk_returnsNull() {
        assertNull(MedSearchParser.parseDrugs(null))
        assertNull(MedSearchParser.parseDrugs(""))
        assertNull(MedSearchParser.parseDrugs("not json"))
        assertNull(MedSearchParser.parseResearch("""{"ok":false,"error":"bad_query"}"""))
        assertNull(MedSearchParser.parseRare("""{"ok":true}"""))
    }

    @Test
    fun emptyResults_isSuccessWithNoRows() {
        val env = MedSearchParser.parseResearch(
            """{"ok":true,"query":"zzzz","results":[]}"""
        )!!
        assertTrue(env.results.isEmpty())
        assertFalse(env.cachedOnServer)
    }
}
