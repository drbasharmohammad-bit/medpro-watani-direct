package sy.medpro.watani.ui.medsearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «بحث طبي عالمي» — مسارات العقد مع الخادم، ترجمة أكواد النقل
 * لحالات الشاشة، قائمة مضيفات روابط المصدر، وكاش التلفون.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MedSearchApiAndCacheTest {

    @Test
    fun searchPaths_matchContractAndEncodeQuery() {
        assertEquals(
            "/v1/medsearch/drugs?q=metformin",
            MedSearchPaths.searchPath(MedSearchTab.DRUGS, " metformin ")
        )
        assertEquals(
            "/v1/medsearch/research?q=heart+failure",
            MedSearchPaths.searchPath(MedSearchTab.RESEARCH, "heart failure")
        )
        assertEquals(
            "/v1/medsearch/rare?q=Marfan+syndrome",
            MedSearchPaths.searchPath(MedSearchTab.RARE, "Marfan syndrome")
        )
        assertEquals(
            "/v1/medsearch/signs?q=seizure",
            MedSearchPaths.signsPath("seizure")
        )
    }

    @Test
    fun rareBySignsPath_joinsHpIds() {
        assertEquals(
            "/v1/medsearch/rare?signs=HP%3A0001250%2CHP%3A0001249",
            MedSearchPaths.rareBySignsPath(listOf("HP:0001250", "HP:0001249"))
        )
    }

    @Test
    fun transportCodes_mapToScreenErrors() {
        assertEquals(MedSearchError.NotSignedIn, MedSearchPaths.errorForCode(-1))
        assertEquals(MedSearchError.Offline, MedSearchPaths.errorForCode(-2))
        assertEquals(MedSearchError.NotDeployed, MedSearchPaths.errorForCode(404))
        assertEquals(MedSearchError.RateLimited, MedSearchPaths.errorForCode(429))
        assertEquals(MedSearchError.Upstream, MedSearchPaths.errorForCode(502))
        assertEquals(MedSearchError.Upstream, MedSearchPaths.errorForCode(401))
    }

    @Test
    fun sourceUrls_onlyHttpsKnownHosts() {
        assertTrue(
            MedSearchPaths.isSourceUrlAllowed(
                "https://dailymed.nlm.nih.gov/dailymed/drugInfo.cfm?setid=x"
            )
        )
        assertTrue(MedSearchPaths.isSourceUrlAllowed("https://europepmc.org/article/PMC/PMC1"))
        assertTrue(MedSearchPaths.isSourceUrlAllowed("https://www.orpha.net/en/disease/detail/558"))
        assertFalse(MedSearchPaths.isSourceUrlAllowed("http://europepmc.org/article/PMC/PMC1"))
        assertFalse(MedSearchPaths.isSourceUrlAllowed("https://evil.example/phish"))
        assertFalse(MedSearchPaths.isSourceUrlAllowed("https://user@europepmc.org/x"))
        assertFalse(MedSearchPaths.isSourceUrlAllowed(null))
        assertFalse(MedSearchPaths.isSourceUrlAllowed(""))
    }

    @Test
    fun cacheKey_ignoresCaseAndSpacing_butSeparatesTabs() {
        val a = MedSearchCache.cacheKey(MedSearchTab.DRUGS, "  Metformin   500 ")
        val b = MedSearchCache.cacheKey(MedSearchTab.DRUGS, "metformin 500")
        val c = MedSearchCache.cacheKey(MedSearchTab.RESEARCH, "metformin 500")
        assertEquals(a, b)
        assertFalse(a == c)
        assertTrue(a.startsWith("drugs_"))
    }

    @Test
    fun historyCodec_roundTripsAndDropsBrokenRows() {
        val entries = listOf(
            MedSearchHistoryEntry(MedSearchTab.DRUGS, "metformin", 100L),
            MedSearchHistoryEntry(MedSearchTab.RARE, "Marfan syndrome", 200L)
        )
        assertEquals(entries, MedSearchCache.decodeHistory(MedSearchCache.encodeHistory(entries)))
        assertEquals(emptyList<MedSearchHistoryEntry>(), MedSearchCache.decodeHistory(null))
        assertEquals(emptyList<MedSearchHistoryEntry>(), MedSearchCache.decodeHistory("broken"))
        val mixed = """[{"tab":"drugs","query":"aspirin","savedAt":1},
                        {"tab":"nope","query":"x","savedAt":2},
                        {"tab":"rare","query":"","savedAt":3}]"""
        val decoded = MedSearchCache.decodeHistory(mixed)
        assertEquals(1, decoded.size)
        assertEquals("aspirin", decoded[0].query)
    }
}
