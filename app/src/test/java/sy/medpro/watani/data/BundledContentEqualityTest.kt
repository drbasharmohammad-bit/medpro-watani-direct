package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.clinical.CalcSpec
import sy.medpro.watani.ui.clinical.calcSpecs
import sy.medpro.watani.ui.features.ErCase

/**
 * 1.2.70 C4 — the before/after equality proof for moving the
 * waveA–D ER cases and the set1/set2 calculator specs out of
 * Kotlin literals into bundled JSON.
 *
 * BEFORE (measured on the pre-conversion code in this same
 * build's history): waveA 50 + waveB 47 + waveC 44 + waveD 43 =
 * 184 ErCase literals (grep-counted `ErCase(` constructors and
 * cross-checked against the audit's 7,405 lines / 184 cases,
 * +5 pilots = the documented 189 total); set1 30 + set2 26 = 56
 * CalcSpec literals (the catalog's own documented count).
 *
 * This test loads the JSON through the production reader and
 * pins those counts plus spot content from both ends of both
 * collections (first wave case's structure, the eGFR spec's
 * inputs, set2's first formula), so a conversion slip — a lost
 * case, a dropped field, a mangled string — fails CI.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BundledContentEqualityTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun erWavesCarryAll184CasesWithStructureIntact() {
        val waves = listOf("er_wave_a.json", "er_wave_b.json", "er_wave_c.json", "er_wave_d.json")
            .map { BundledJsonContent.loadList(context, it, ErCase::class.java) }
        assertEquals(listOf(50, 47, 44, 43), waves.map { it.size })
        val all = waves.flatten()
        assertEquals(184, all.size)
        assertEquals(184, all.map { it.id }.toSet().size)

        val first = all.first { it.id == "a_nstemi" }
        // Crash fix 1.2.75 (Bug 2): ErCase.nodes is nullable now
        // (a case file with "nodes": null parses as a caseless
        // case) and node() returns null for a missing node.
        assertEquals(2, first.nodes?.size ?: 0)
        assertEquals("n1", first.startNodeId)
        val n1 = requireNotNull(first.node("n1"))
        assertEquals(92, n1.vitals.hr)
        assertEquals(4, n1.actions.size)
        assertEquals(10, n1.actions[0].points)
        assertEquals("n2", n1.actions[0].nextNodeId)
        assertNotNull(n1.actions[3].endOutcome)
        // Every action everywhere is decidable: it either moves
        // to a sibling node or ends the case with an outcome.
        for (case in all) {
            val nodeIds = case.nodes.orEmpty().map { it.id }.toSet()
            for (node in case.nodes.orEmpty()) {
                for (action in node.actions) {
                    assertTrue(
                        "action in ${case.id}/${node.id} must lead somewhere",
                        action.nextNodeId in nodeIds || !action.endOutcome.isNullOrBlank()
                    )
                }
            }
        }
    }

    @Test
    fun calcSpecsCarryAll56SpecsWithFieldsIntact() {
        val specs = calcSpecs(context)
        assertEquals(56, specs.size)
        assertEquals(56, specs.map { it.id }.toSet().size)

        val egfr = specs.first { it.id == "egfr_ckd_epi_2021" }
        assertEquals(3, egfr.inputs.size)
        assertEquals("scr", egfr.inputs[0].key)
        assertEquals(0.1, egfr.inputs[0].min!!, 0.0)
        assertEquals(15.0, egfr.inputs[0].max!!, 0.0)
        assertTrue(egfr.workedExample.contains("69.2"))

        // Set 2's first spec is the PaO2/FiO2 ratio whose formula
        // lived in a triple-quoted raw string in the old set2.kt —
        // its embedded newline must have survived conversion.
        val pf = specs.first { it.id == "pao2_fio2_ratio" || it.formula.contains("PaO2 / FiO2") }
        assertTrue(pf.formula.contains("\n"))
        assertTrue(pf.formula.contains("برلين"))
    }
}
