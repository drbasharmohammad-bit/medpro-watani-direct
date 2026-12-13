package sy.medpro.watani.ui.newtools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.data.ToolCaseDto

/**
 * حالات سريرية صوتية — the play rules the owner judged on
 * device: −5 per investigation with a zero floor, earned
 * points only for a correct answer, back walks stages instead
 * of exiting, the result stays locked until finished, and the
 * 200-case list filtering (search / specialty / solved).
 */
// One cohesive rule suite for one small logic object.
@Suppress("TooManyFunctions")
class AudioCaseLogicTest {

    @Test
    fun reachablePointsDeductFivePerInvestigation() {
        assertEquals(100, AudioCaseLogic.reachablePoints(100, 0, 5))
        assertEquals(95, AudioCaseLogic.reachablePoints(100, 1, 5))
        assertEquals(75, AudioCaseLogic.reachablePoints(100, 5, 5))
        assertEquals(15, AudioCaseLogic.deduction(3, 5))
    }

    @Test
    fun reachablePointsNeverGoBelowZero() {
        assertEquals(0, AudioCaseLogic.reachablePoints(100, 25, 5))
        assertEquals(0, AudioCaseLogic.reachablePoints(10, 3, 5))
    }

    @Test
    fun earnedPointsOnlyForCorrectAnswer() {
        assertEquals(85, AudioCaseLogic.earnedPoints(100, 3, 5, true))
        assertEquals(0, AudioCaseLogic.earnedPoints(100, 3, 5, false))
        assertEquals(0, AudioCaseLogic.earnedPoints(100, 3, 5, null))
        assertEquals(100, AudioCaseLogic.earnedPoints(100, 0, 5, true))
    }

    @Test
    fun investigationRequestableOnceAndOnlyBeforeAnswering() {
        assertTrue(AudioCaseLogic.canRequestInvestigation(0, emptySet(), false))
        assertFalse(AudioCaseLogic.canRequestInvestigation(0, setOf(0), false))
        assertFalse(AudioCaseLogic.canRequestInvestigation(1, emptySet(), true))
    }

    @Test
    fun backWalksStagesAndOnlyLeavesFromNarrationOrResult() {
        assertEquals(
            AudioBackTarget.CASE_LIST,
            AudioCaseLogic.backTarget(AudioStage.NARRATION)
        )
        assertEquals(
            AudioBackTarget.PREVIOUS_STAGE,
            AudioCaseLogic.backTarget(AudioStage.INVESTIGATIONS)
        )
        assertEquals(
            AudioBackTarget.PREVIOUS_STAGE,
            AudioCaseLogic.backTarget(AudioStage.QUESTION)
        )
        assertEquals(
            AudioBackTarget.CASE_LIST,
            AudioCaseLogic.backTarget(AudioStage.RESULT)
        )
        assertEquals(
            AudioStage.NARRATION,
            AudioCaseLogic.previousStage(AudioStage.INVESTIGATIONS)
        )
        assertEquals(
            AudioStage.INVESTIGATIONS,
            AudioCaseLogic.previousStage(AudioStage.QUESTION)
        )
    }

    @Test
    fun nextStageNeedsAnswerBeforeResult() {
        assertEquals(
            AudioStage.INVESTIGATIONS,
            AudioCaseLogic.nextStage(AudioStage.NARRATION, false)
        )
        assertEquals(
            AudioStage.QUESTION,
            AudioCaseLogic.nextStage(AudioStage.INVESTIGATIONS, false)
        )
        assertNull(AudioCaseLogic.nextStage(AudioStage.QUESTION, false))
        assertEquals(
            AudioStage.RESULT,
            AudioCaseLogic.nextStage(AudioStage.QUESTION, true)
        )
        assertNull(AudioCaseLogic.nextStage(AudioStage.RESULT, true))
    }

    @Test
    fun resultStageLockedUntilFinishedOthersAlwaysOpen() {
        assertTrue(AudioCaseLogic.stageAccessible(AudioStage.NARRATION, false))
        assertTrue(AudioCaseLogic.stageAccessible(AudioStage.INVESTIGATIONS, false))
        assertTrue(AudioCaseLogic.stageAccessible(AudioStage.QUESTION, false))
        assertFalse(AudioCaseLogic.stageAccessible(AudioStage.RESULT, false))
        assertTrue(AudioCaseLogic.stageAccessible(AudioStage.RESULT, true))
    }

    private fun case(
        id: String,
        number: Int,
        title: String,
        specialty: String
    ): ToolCaseDto = ToolCaseDto(
        formatVersion = "1.0", tool = "audio_cases", id = id,
        number = number, slug = id, title = title, intro = "intro $id",
        source = null, attribution = null, contentWarning = null,
        steps = null, final = null, reveal = "reveal", revealUrl = null,
        gaps = null, maxPoints = 100, reviewStatus = null,
        permissionStatus = null, mannerNotAsked = null,
        deteriorationMap = null, images = null, request = null,
        image = null, annotatedImage = null, target = null,
        options = null, correctIndex = null, why = null, points = null,
        freeForever = null, specialty = specialty
    )

    private val cases = listOf(
        case("audio-01", 1, "Weakness and a Slow Pulse", "Cardiology / ECG"),
        case("audio-02", 2, "Fainting on the Stairs", "Cardiology"),
        case("audio-03", 3, "The Quiet Chest", "Pulmonology"),
        case("audio-04", 4, "Fever and Rusty Sputum", "Pulmonology / Infectious Diseases")
    )

    @Test
    fun specialtiesArePrimarySegmentsDistinctAndSorted() {
        assertEquals(
            listOf("Cardiology", "Pulmonology"),
            AudioCaseLogic.specialties(cases)
        )
        assertEquals("Cardiology", AudioCaseLogic.primarySpecialty("Cardiology / ECG"))
        assertNull(AudioCaseLogic.primarySpecialty(null))
        assertNull(AudioCaseLogic.primarySpecialty("  "))
    }

    @Test
    fun filterBySpecialtyUsesPrimarySegment() {
        val cardiology = AudioCaseLogic.filterCases(
            cases, "", "Cardiology", AudioSolvedFilter.ALL, emptySet()
        )
        assertEquals(listOf("audio-01", "audio-02"), cardiology.map { it.id })
    }

    @Test
    fun filterBySearchMatchesTitleSpecialtyAndNumber() {
        assertEquals(
            listOf("audio-03"),
            AudioCaseLogic.filterCases(
                cases, "quiet", null, AudioSolvedFilter.ALL, emptySet()
            ).map { it.id }
        )
        assertEquals(
            listOf("audio-04"),
            AudioCaseLogic.filterCases(
                cases, "INFECTIOUS", null, AudioSolvedFilter.ALL, emptySet()
            ).map { it.id }
        )
        assertEquals(
            listOf("audio-02"),
            AudioCaseLogic.filterCases(
                cases, "2", null, AudioSolvedFilter.ALL, emptySet()
            ).map { it.id }
        )
        assertTrue(
            AudioCaseLogic.filterCases(
                cases, "zzz", null, AudioSolvedFilter.ALL, emptySet()
            ).isEmpty()
        )
    }

    @Test
    fun filterBySolvedState() {
        val solved = setOf("audio-01", "audio-03")
        assertEquals(
            listOf("audio-01", "audio-03"),
            AudioCaseLogic.filterCases(
                cases, "", null, AudioSolvedFilter.SOLVED, solved
            ).map { it.id }
        )
        assertEquals(
            listOf("audio-02", "audio-04"),
            AudioCaseLogic.filterCases(
                cases, "", null, AudioSolvedFilter.UNSOLVED, solved
            ).map { it.id }
        )
        assertEquals(
            4,
            AudioCaseLogic.filterCases(
                cases, "", null, AudioSolvedFilter.ALL, solved
            ).size
        )
    }

    @Test
    fun filterCombinesSearchSpecialtyAndSolved() {
        val result = AudioCaseLogic.filterCases(
            cases, "chest", "Pulmonology", AudioSolvedFilter.UNSOLVED,
            setOf("audio-04")
        )
        assertEquals(listOf("audio-03"), result.map { it.id })
    }

    @Test
    fun durationFormatting() {
        assertEquals("0:59", AudioCaseLogic.formatDurationSec(59))
        assertEquals("1:05", AudioCaseLogic.formatDurationSec(65))
        assertEquals("", AudioCaseLogic.formatDurationSec(null))
        assertEquals("", AudioCaseLogic.formatDurationSec(0))
    }

    @Test
    fun badgeScalesToTwoHundredCases() {
        assertEquals("مستمع", AudioCaseLogic.badgeLabel(0))
        assertEquals("طبيب يستمع", AudioCaseLogic.badgeLabel(9))
        assertEquals("أذن سريرية", AudioCaseLogic.badgeLabel(10))
        assertEquals("خبير الاستماع", AudioCaseLogic.badgeLabel(25))
        assertEquals("أذن خبيرة", AudioCaseLogic.badgeLabel(60))
        assertEquals("أسطورة الإصغاء", AudioCaseLogic.badgeLabel(120))
        assertEquals("أسطورة الإصغاء", AudioCaseLogic.badgeLabel(200))
    }
}
