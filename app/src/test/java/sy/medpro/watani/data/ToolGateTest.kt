package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tools gate logic (build 1.2.54): 10 free uses per tool by default,
 * the 11th locks for a non-activated student and always passes for an
 * activated one (offline-safe — the decision is purely local).
 */
class ToolGateTest {

    @Test
    fun firstTenUsesPass_eleventhLocks() {
        for (used in 0..9) {
            val d = ToolGate.decide(used, freeLimit = 10, activated = false)
            assertEquals("used=$used must pass", ToolGate.Access.ALLOW, d.access)
            assertEquals(10 - used, d.remainingFree)
        }
        val eleventh = ToolGate.decide(10, freeLimit = 10, activated = false)
        assertEquals(ToolGate.Access.LOCKED, eleventh.access)
        assertEquals(0, eleventh.remainingFree)
        assertEquals(ToolGate.Access.LOCKED, ToolGate.decide(25, 10, activated = false).access)
    }

    @Test
    fun activatedAlwaysPasses() {
        assertEquals(ToolGate.Access.ALLOW, ToolGate.decide(0, 10, activated = true).access)
        assertEquals(ToolGate.Access.ALLOW, ToolGate.decide(10, 10, activated = true).access)
        assertEquals(ToolGate.Access.ALLOW, ToolGate.decide(10_000, 10, activated = true).access)
    }

    @Test
    fun limitIsAdjustable() {
        // The gateway-driven limit replaces the default wholesale.
        assertEquals(ToolGate.Access.LOCKED, ToolGate.decide(3, freeLimit = 3, activated = false).access)
        assertEquals(ToolGate.Access.ALLOW, ToolGate.decide(2, freeLimit = 3, activated = false).access)
        assertEquals(ToolGate.Access.LOCKED, ToolGate.decide(0, freeLimit = 0, activated = false).access)
        assertEquals(10, ToolGate.DEFAULT_FREE_LIMIT)
    }

    @Test
    fun registryCoversTheEighteenToolsUniquely() {
        // 1.2.82: the three mistakes tools merged into one «أخطائي».
        // 1.2.83: the four new server-driven tools join the registry.
        // Audio cases are the fifth server-driven tool (23 total),
        // gated like forensic/outbreak/poison — not free forever.
        // 1.2.102: rate calculator left the registry (profile only,
        // no counter, no lock) — 23 tools remain.
        assertEquals(23, ToolGate.TOOLS.size)
        assertEquals(23, ToolGate.TOOLS.map { it.id }.toSet().size)
        assertEquals(23, ToolGate.TOOLS.map { it.title }.toSet().size)
        val audio = ToolGate.byTitle("حالات سريرية صوتية")
        assertNotNull(audio)
        assertEquals("tool_audio_cases", audio!!.id)
        assertEquals(false, audio.freeForever)
        // The two tiles that used to be hard-gated are tools now.
        assertNotNull(ToolGate.byTitle("أخطائي"))
        assertNotNull(ToolGate.byTitle("محاكاة الامتحان"))
        assertNotNull(ToolGate.byId("my_mistakes"))
        assertNotNull(ToolGate.byId("calculators"))
        assertNotNull(ToolGate.byId("focus_timer"))
        // Every tool documents what one use means.
        assertTrue(ToolGate.TOOLS.all { it.usageDefinition.isNotBlank() })
        // 1.2.102: the rate calculator is not a gated tool any more.
        assertEquals(null, ToolGate.byTitle("حاسبة المعدل والمفاضلة"))
        assertEquals(null, ToolGate.byId("rate_calculator"))
    }

    @Test
    fun mergedMistakesToolIsEntryAndLegacyTitlesResolveToIt() {
        val merged = ToolGate.byTitle("أخطائي")
        assertNotNull(merged)
        assertEquals(ToolUsageKind.ENTRY, merged!!.usageKind)
        assertEquals(merged, ToolGate.byId("my_mistakes"))
        // The three pre-merge titles are not tools of their own
        // any more, but still resolve to the merged tool so every
        // legacy path (drawer, home tile, widget) stays gated.
        for (legacy in listOf(
            "المراجعة الذكية Anki",
            "المراجعة الذكية Anki - الخاطئة",
            "بنك أخطائي",
            "سجل أخطائي والاختبارات"
        )) {
            assertEquals("legacy $legacy must resolve to the merged tool", merged, ToolGate.byTitle(legacy))
        }
        assertTrue(ToolGate.TOOLS.none { it.title == "بنك أخطائي" })
        assertTrue(ToolGate.TOOLS.none { it.title == "المراجعة الذكية Anki" })
        assertTrue(ToolGate.TOOLS.none { it.title == "سجل أخطائي والاختبارات" })
        assertTrue(ToolGate.TOOLS.none { it.id == "flashcards" })
        assertTrue(ToolGate.TOOLS.none { it.id == "mistakes_bank" })
        assertTrue(ToolGate.TOOLS.none { it.id == "history" })
    }

    @Test
    fun newToolsAreRegisteredAndRadiologyIsFreeForever() {
        // 1.2.83: the four server-driven tools.
        assertNotNull(ToolGate.byTitle("المحقّق الشرعيّ"))
        assertNotNull(ToolGate.byTitle("محقّق الأوبئة"))
        assertNotNull(ToolGate.byTitle("كاشف السموم"))
        assertNotNull(ToolGate.byTitle("اعثر على الآفة"))
        assertEquals(ToolUsageKind.COMPLETION, ToolGate.byId("tool_forensic")!!.usageKind)
        assertEquals(ToolUsageKind.COMPLETION, ToolGate.byId("tool_outbreak")!!.usageKind)
        assertEquals(ToolUsageKind.COMPLETION, ToolGate.byId("tool_poison")!!.usageKind)
        // Radiology is FREE FOREVER: never locked, at any use count.
        val radiology = ToolGate.byId("tool_radiology")!!
        assertTrue(radiology.freeForever)
        assertEquals(
            ToolGate.Access.ALLOW,
            ToolGate.decideFor(radiology, 10_000, freeLimit = 10, activated = false).access
        )
        // The other three tools still lock at the limit.
        val forensic = ToolGate.byId("tool_forensic")!!
        assertEquals(
            ToolGate.Access.LOCKED,
            ToolGate.decideFor(forensic, 10, freeLimit = 10, activated = false).access
        )
    }
}
