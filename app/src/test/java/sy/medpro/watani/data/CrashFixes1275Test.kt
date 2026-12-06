package sy.medpro.watani.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import sy.medpro.watani.ui.features.ErCase

/**
 * Crash fixes 1.2.75 (owner order 2026-12-06 06:41 EST — 1.2.75
 * must not crash like live 1.2.72): Bugs 1 and 2. Both fixes are
 * pure-data-layer behaviour, so they are proven here without a
 * Compose render: the null-safe helpers are the exact code the
 * `Text()` calls receive. A full Compose render test is not
 * feasible in unit tests (no Compose test rule in this module's
 * test setup); the helpers below are the crash boundary.
 * (Bug 3, the streaming section verifier, has its own test in
 * [SectionStreamingCountTest].)
 */
class CrashFixes1275Test {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    // ---------- Bug 1: null Text() crash (createCharSequence NPE) ----------

    @Test
    fun nullOptionElementBecomesEmptyStringAndKeepsIndices() {
        // The real injection path: Moshi parses the JSON exactly
        // as the app does, and the null survives into the DTO
        // (Moshi never validates List<String> elements).
        val dto = moshi.adapter(QuestionDto::class.java).fromJson(
            """{"id":"1","text":"t","options":["a",null,"c"],"correct":2,"explanation":"e"}"""
        ) ?: fail("test JSON must parse")
        val safe = safeOptionTexts(dto.options)
        assertEquals(listOf("a", "", "c"), safe)
        // Indices preserved: the correct answer is still index 2.
        assertEquals(listOf(2), getCorrectIndices(dto, safe))
    }

    @Test
    fun nullTextAndExplanationBecomeEmptyStrings() {
        val dto = moshi.adapter(QuestionDto::class.java).fromJson(
            """{"id":"1","text":null,"options":["a"],"correct":0,"explanation":null}"""
        ) ?: fail("test JSON must parse")
        assertEquals("", safeText(dto.text))
        assertEquals("", safeText(dto.explanation))
    }

    @Test
    fun safeTextAndSafeOptionTextsHandleNullInputs() {
        assertEquals("", safeText(null))
        assertEquals(emptyList<String>(), safeOptionTexts(null))
        assertEquals(emptyList<String>(), safeOptionTexts(emptyList()))
    }

    // ---------- Bug 2: ErCase.node NPE (null `nodes`) ----------

    @Test
    fun erCaseWithNullNodesReturnsNullInsteadOfCrashing() {
        val c = erCaseWithNodes(null)
        assertNull(c.node("n1"))
        assertNull(c.node("anything"))
    }

    @Test
    fun erCaseWithNoNodesAndUnknownIdReturnsNull() {
        val c = erCaseWithNodes(emptyList())
        assertNull(c.node("missing"))
    }

    @Test
    fun erCaseParsedFromJsonWithExplicitNullNodes() {
        // The mechanism proof: a Kotlin `= emptyList()` default
        // alone does NOT apply when Moshi sees an explicit null,
        // so `nodes` is declared nullable — this JSON must parse
        // (not throw) and node() must return null, not crash.
        val c = moshi.adapter(ErCase::class.java).fromJson(erCaseJson(nodesJson = "null")) ?: fail("test JSON must parse")
        assertNull(c.nodes)
        assertNull(c.node("n1"))
    }

    @Test
    fun erCaseParsedFromJsonWithMissingNodes() {
        val c = moshi.adapter(ErCase::class.java).fromJson(erCaseJson(nodesJson = null)) ?: fail("test JSON must parse")
        assertNull(c.nodes)
        assertNull(c.node("n1"))
    }

    @Test
    fun erCaseWithNodesStillFindsItsNode() {
        val json = """{"id":"x","title":"t","presentation":"p","guidelineRef":"g","startNodeId":"n1","endSummary":"s",
            "nodes":[{"id":"n1","text":"q","vitals":{},"actions":[]}]}"""
        val c = moshi.adapter(ErCase::class.java).fromJson(json) ?: fail("test JSON must parse")
        assertEquals("n1", c.node("n1")?.id)
        assertNull(c.node("n2"))
    }

    // ---------- helpers ----------

    private fun erCaseWithNodes(nodes: List<sy.medpro.watani.ui.features.ErNode>?): ErCase =
        ErCase(
            id = "x", title = "t", presentation = "p", guidelineRef = "g",
            startNodeId = "n1", nodes = nodes, endSummary = "s"
        )

    private fun erCaseJson(nodesJson: String?): String {
        val nodesPart = if (nodesJson == null) "" else ""","nodes":$nodesJson"""
        return """{"id":"x","title":"t","presentation":"p","guidelineRef":"g","startNodeId":"n1","endSummary":"s"$nodesPart}"""
    }
}
