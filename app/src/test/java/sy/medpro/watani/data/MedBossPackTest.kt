package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «ادرس مع MEDBOSS» (1.2.109): server pack family + counts. */
class MedBossPackTest {

    @Test
    fun medbossPathsClassifyToTheirOwnFamily() {
        assertEquals(
            SectionFamily.MEDBOSS,
            SectionVerification.familyOf("medboss/index.json")
        )
        assertEquals(
            SectionFamily.MEDBOSS,
            SectionVerification.familyOf("medboss/medboss/hematology.json")
        )
        assertEquals(
            SectionFamily.MEDBOSS,
            SectionVerification.familyOf("medboss/board/internal.json")
        )
    }

    /**
     * 1.2.116 ROOT FIX pin: medboss/… lives only on R2 behind
     * the gateway. If this prefix ever leaves the restricted
     * mirror list again, contentRequest sends it to Pages,
     * Pages 404s, and the section hangs on «جارٍ تجهيز القسم…»
     * on every open (owner phone, 2026-12-28 + 2027-01-01).
     */
    @Test
    fun medbossPathsRouteThroughGateway_neverPages() {
        assertTrue(WorkerActivationApi.isRestrictedPath("medboss/index.json"))
        assertTrue(
            WorkerActivationApi.isRestrictedPath("medboss/medboss/cardiology.json")
        )
        assertTrue(
            WorkerActivationApi.isRestrictedPath("medboss/miniboss/ent.json")
        )
        assertTrue(
            WorkerActivationApi.isRestrictedPath("medboss/board/internal.json")
        )
        assertTrue(
            WorkerActivationApi.isRestrictedPath("v1/medboss/index.json")
        )
        assertFalse(WorkerActivationApi.isRestrictedPath("medbossx/index.json"))
        assertEquals(
            "https://watani-api.drbasharmohammad.workers.dev" +
                "/v1/content?path=medboss/index.json",
            WorkerActivationApi.buildGatewayUrl("medboss/index.json")
        )
    }

    @Test
    fun indexCountIsBooksAcrossBothSeries() {
        val json = """
            {"version":"1","series":[
              {"key":"medboss","label":"MedBoss","books":[
                {"subject":"الدموية","file":"medboss/medboss/a.json"},
                {"subject":"الجلدية","placeholder":true}]},
              {"key":"miniboss","label":"MiniBoss","books":[
                {"subject":"القلبية","file":"medboss/miniboss/b.json"}]}
            ]}
        """.trimIndent()
        assertEquals(3, medBossFileCount("medboss/index.json", json))
        val index = parseMedBossIndex(json)
        assertEquals(true, index?.series?.first()?.books?.last()?.placeholder)
    }

    @Test
    fun bookCountIsTopicsAndBoardCountIsQuestions() {
        val book = """{"series":"medboss","subject":"الدموية","topics":[
            {"order":1,"title":"فقر الدم","counts":{"national":2},
             "refs":{"national":[{"id":"q1","file":"questions/الدموية.json"}]}},
            {"order":2,"title":"الابيضاض"}]}"""
        assertEquals(2, medBossFileCount("medboss/medboss/a.json", book))
        val board = """{"section":"بورد داخلية","count":1,"questions":[
            {"id":"1","text":"س؟","options":["أ","ب"],"correct":0}]}"""
        assertEquals(1, medBossFileCount("medboss/board/internal.json", board))
    }
}
