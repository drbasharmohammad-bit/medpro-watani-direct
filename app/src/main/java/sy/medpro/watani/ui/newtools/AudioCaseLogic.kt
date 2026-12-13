package sy.medpro.watani.ui.newtools

import sy.medpro.watani.data.ToolCaseDto

/**
 * حالات سريرية صوتية — pure play logic (scoring, stages, back
 * navigation, list filtering), kept free of Android/Compose so
 * every rule the owner judged on device is unit-tested:
 * 100 points for the answer, −5 per requested investigation
 * (floor zero), free movement between narration /
 * investigations / question with progress preserved, the result
 * only after answering, and back = previous stage (never a
 * sudden exit from the tool).
 */

/** The four stages of one audio case, in play order. */
enum class AudioStage { NARRATION, INVESTIGATIONS, QUESTION, RESULT }

/** What the back button does from a stage. */
enum class AudioBackTarget { PREVIOUS_STAGE, CASE_LIST }

/** Solved-state filter for the case list. */
enum class AudioSolvedFilter { ALL, UNSOLVED, SOLVED }

@Suppress("TooManyFunctions")
object AudioCaseLogic {

    const val DEFAULT_MAX_POINTS = 100
    const val DEFAULT_INVESTIGATION_COST = 5

    /** Points deducted so far: one cost per requested investigation. */
    fun deduction(requestedCount: Int, investigationCost: Int): Int =
        requestedCount.coerceAtLeast(0) * investigationCost.coerceAtLeast(0)

    /** Points still reachable before answering (never below zero). */
    fun reachablePoints(
        maxPoints: Int,
        requestedCount: Int,
        investigationCost: Int
    ): Int = (maxPoints - deduction(requestedCount, investigationCost))
        .coerceAtLeast(0)

    /** Points earned: the reachable points when correct, else zero. */
    fun earnedPoints(
        maxPoints: Int,
        requestedCount: Int,
        investigationCost: Int,
        answeredCorrect: Boolean?
    ): Int = if (answeredCorrect == true) {
        reachablePoints(maxPoints, requestedCount, investigationCost)
    } else {
        0
    }

    /** An investigation can be requested once, and only before answering. */
    fun canRequestInvestigation(
        index: Int,
        requested: Set<Int>,
        answered: Boolean
    ): Boolean = !answered && index !in requested

    /** Narration / investigations / question are always revisitable;
     * the result opens only once the case is finished. */
    fun stageAccessible(stage: AudioStage, finished: Boolean): Boolean =
        stage != AudioStage.RESULT || finished

    /** The stage after [stage], or null at the result. Moving from
     * the question to the result requires an answer first. */
    fun nextStage(stage: AudioStage, answered: Boolean): AudioStage? =
        when (stage) {
            AudioStage.NARRATION -> AudioStage.INVESTIGATIONS
            AudioStage.INVESTIGATIONS -> AudioStage.QUESTION
            AudioStage.QUESTION -> if (answered) AudioStage.RESULT else null
            AudioStage.RESULT -> null
        }

    /**
     * Back behaviour (owner report: «الرجوع لورا فيه أخطاء»):
     * inside the case back walks one stage earlier with all
     * progress kept; only the narration stage (and the finished
     * result) return to the case list. Back never leaves the
     * tool from inside a case.
     */
    fun backTarget(stage: AudioStage): AudioBackTarget = when (stage) {
        AudioStage.NARRATION, AudioStage.RESULT -> AudioBackTarget.CASE_LIST
        AudioStage.INVESTIGATIONS, AudioStage.QUESTION ->
            AudioBackTarget.PREVIOUS_STAGE
    }

    fun previousStage(stage: AudioStage): AudioStage = when (stage) {
        AudioStage.INVESTIGATIONS -> AudioStage.NARRATION
        AudioStage.QUESTION -> AudioStage.INVESTIGATIONS
        AudioStage.NARRATION, AudioStage.RESULT -> stage
    }

    /** Primary specialty («Cardiology» of «Cardiology / ECG») for filter chips. */
    fun primarySpecialty(specialty: String?): String? =
        specialty?.substringBefore('/')?.trim()?.takeIf { it.isNotEmpty() }

    /** Distinct primary specialties present in [cases], alphabetical. */
    fun specialties(cases: List<ToolCaseDto>): List<String> =
        cases.mapNotNull { primarySpecialty(it.specialty) }
            .distinct()
            .sorted()

    /**
     * List filtering for up to 200 cases: free-text search over
     * title / specialty / intro / number, one primary-specialty
     * chip, and the solved-state filter. Pure and allocation-light
     * enough to run on every keystroke over 200 items.
     */
    fun filterCases(
        cases: List<ToolCaseDto>,
        query: String,
        specialty: String?,
        solvedFilter: AudioSolvedFilter,
        solvedIds: Set<String>
    ): List<ToolCaseDto> {
        val needle = query.trim().lowercase()
        return cases.filter { case ->
            val solved = case.id != null && case.id in solvedIds
            val solvedOk = when (solvedFilter) {
                AudioSolvedFilter.ALL -> true
                AudioSolvedFilter.SOLVED -> solved
                AudioSolvedFilter.UNSOLVED -> !solved
            }
            val specialtyOk = specialty == null ||
                primarySpecialty(case.specialty) == specialty
            val queryOk = needle.isEmpty() || listOfNotNull(
                case.title, case.specialty, case.intro,
                case.number?.toString(), case.id
            ).any { it.lowercase().contains(needle) }
            solvedOk && specialtyOk && queryOk
        }
    }

    /** «1:05» for a narration length in seconds; empty when unknown. */
    fun formatDurationSec(durationSec: Int?): String {
        if (durationSec == null || durationSec <= 0) return ""
        val minutes = durationSec / SECONDS_PER_MINUTE
        val seconds = durationSec % SECONDS_PER_MINUTE
        return String.format(java.util.Locale.ROOT, "%d:%02d", minutes, seconds)
    }

    /** Listening level badge, scaled for a 200-case library. */
    fun badgeLabel(solved: Int): String = when {
        solved <= 0 -> "مستمع"
        solved < BADGE_LISTENER_MAX -> "طبيب يستمع"
        solved < BADGE_CLINICAL_EAR_MAX -> "أذن سريرية"
        solved < BADGE_EXPERT_MAX -> "خبير الاستماع"
        solved < BADGE_MASTER_MAX -> "أذن خبيرة"
        else -> "أسطورة الإصغاء"
    }

    private const val SECONDS_PER_MINUTE = 60
    private const val BADGE_LISTENER_MAX = 10
    private const val BADGE_CLINICAL_EAR_MAX = 25
    private const val BADGE_EXPERT_MAX = 60
    private const val BADGE_MASTER_MAX = 120
}
