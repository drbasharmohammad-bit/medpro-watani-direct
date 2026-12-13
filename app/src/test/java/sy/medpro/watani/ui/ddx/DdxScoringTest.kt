package sy.medpro.watani.ui.ddx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.data.DdxCaseDto
import sy.medpro.watani.data.DdxListEntry
import sy.medpro.watani.data.DdxReferenceDto

/**
 * Owner audit 2026-12-13: the scoring specification is the
 * heart of the DDx trainer and had no unit tests at all. These
 * pin the approved formula's behaviour at its important edges
 * (perfect play, empty danger set, flag-everything, missed
 * must-not-miss penalty and its shield rule, free-text slot
 * occupation, shotgun discipline floor) so a future edit that
 * changes a student's grade fails loudly here first.
 *
 * Fixture case: six reference diagnoses ranked 1..6, the last
 * two flagged must-not-miss.
 */
@Suppress("TooManyFunctions")
class DdxScoringTest {

    private fun ref(rank: Int, mnm: Boolean = false) = DdxReferenceDto(
        rank = rank,
        diagnosisAr = "تشخيص $rank",
        diagnosisEn = "Dx$rank",
        mustNotMiss = mnm,
        placementReasonAr = null,
        supportingAr = null,
        refutingAr = null,
        decisiveTestAr = "فحص $rank"
    )

    private val case = DdxCaseDto(
        id = "audit-fixture",
        titleAr = null,
        chiefComplaintAr = null,
        systemAr = null,
        specialtyAr = null,
        difficulty = null,
        estimatedMinutes = null,
        presentation = null,
        stagedData = null,
        differentialReference = listOf(
            ref(1), ref(2), ref(3), ref(4), ref(5, mnm = true), ref(6, mnm = true)
        ),
        finalDiagnosis = null,
        redFlagsAr = null,
        teachingSummaryAr = null,
        scoringHints = null
    )

    private val perfect = listOf("Dx1", "Dx2", "Dx3", "Dx4", "Dx5", "Dx6")

    @Test
    fun perfectRankingWithDangerFlagsScores100() {
        val score = scoreDdxCommit(case, perfect, listOf("Dx5", "Dx6"))
        assertEquals(100, score.total)
        assertEquals(0, score.penaltyPoints)
    }

    @Test
    fun perfectRankingWithoutDangerFlagsScores70AndNoPenalty() {
        // Presence in the probability list shields the penalty;
        // only the 30-point danger component is lost.
        val score = scoreDdxCommit(case, perfect, emptyList())
        assertEquals(70, score.total)
        assertEquals(0.0, score.riskPoints, 0.001)
        assertEquals(0, score.penaltyPoints)
    }

    @Test
    fun flaggingEverythingDilutesDangerPrecision() {
        val score = scoreDdxCommit(case, perfect, perfect)
        assertEquals(10.0, score.riskPoints, 0.001)
        assertEquals(80, score.total)
    }

    @Test
    fun missedMustNotMissAbsentEverywhereIsPenalised() {
        val score = scoreDdxCommit(case, listOf("Dx1", "Dx2", "Dx3"), emptyList())
        assertEquals(2, score.missedMnmCount)
        assertEquals(10, score.penaltyPoints)
        assertTrue(score.hasMissWarning)
        assertEquals(38, score.total)
    }

    @Test
    fun selectiveDangerFlagsShieldThePenalty() {
        // Must-not-miss absent from the ranking but flagged in a
        // selective danger set: no penalty, full danger points.
        val score = scoreDdxCommit(case, listOf(null), listOf("Dx5", "Dx6"))
        assertEquals(0, score.penaltyPoints)
        assertEquals(30.0, score.riskPoints, 0.001)
        assertEquals(30, score.total)
    }

    @Test
    fun freeTextOccupiesItsSlotAndPushesTheTopDown() {
        val score = scoreDdxCommit(
            case,
            listOf(null) + perfect,
            listOf("Dx5", "Dx6")
        )
        assertEquals(20, score.a1Points)
        assertEquals(1, score.extraStudentCount)
        assertEquals(85, score.total)
    }

    @Test
    fun reversedRankingStillEarnsCoverageAndDanger() {
        // Documented generosity of the approved formula: breadth
        // and danger (50 points) are order-insensitive.
        val score = scoreDdxCommit(case, perfect.reversed(), listOf("Dx5", "Dx6"))
        assertEquals(0, score.a1Points)
        assertEquals(58, score.total)
    }

    @Test
    fun shotgunExtrasHitTheDisciplineFloor() {
        // Why the UI caps the working list: 30 appended extras
        // cost only the floored half of breadth.
        val shotgun = perfect + (1..30).map { "Extra$it" }
        val score = scoreDdxCommit(case, shotgun, listOf("Dx5", "Dx6"))
        assertEquals(30, score.extraStudentCount)
        assertEquals(0.5, score.disciplineFactor, 0.001)
        assertEquals(90, score.total)
    }

    @Test
    fun extraAndFalseDangerLabelsAreNamed() {
        val working = listOf(
            DdxListEntry("Dx1", "تشخيص 1", "Dx1", isFreeText = false),
            DdxListEntry(null, "نص حر", null, isFreeText = true),
            DdxListEntry("Other", "تشخيص آخر", "Other", isFreeText = false)
        )
        assertEquals(listOf("نص حر", "تشخيص آخر"), ddxExtraLabels(case, working))
        val flagged = listOf(
            DdxListEntry("Dx5", "تشخيص 5", "Dx5", isFreeText = false),
            DdxListEntry("Dx2", "تشخيص 2", "Dx2", isFreeText = false)
        )
        assertEquals(listOf("تشخيص 2"), ddxFalseDangerLabels(case, flagged))
    }

    @Test
    fun decisiveTestOptionsIncludeTheTopTestAndCapAtFour() {
        val options = ddxDecisiveTestOptions(case)
        assertEquals(4, options.size)
        assertTrue("فحص 1" in options)
        assertEquals(options, ddxDecisiveTestOptions(case))
        assertEquals("فحص 1", ddxCorrectDecisiveTest(case))
    }
}
