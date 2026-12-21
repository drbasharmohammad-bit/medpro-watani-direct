package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.data.ToolsProgressStore

/**
 * حالات سريرية صوتية — one case session. It lives in the tool
 * screen's session cache, above the stage switch and every
 * scroll container, so:
 * - the player controller it owns survives scrolling and stage
 *   changes (audioKeepsPlayingOnScroll);
 * - leaving to the list and re-entering an unfinished case
 *   resumes exactly where the student stopped (stage,
 *   requested investigations, answer, playhead) — the audio
 *   itself pauses and its player is released on exit, then
 *   recreated at the saved position on return;
 * - completion is recorded exactly once, ever: a replay of a
 *   solved case is practice («إعادة تدريب») and neither counts
 *   a gated use again nor re-records the mistake.
 */
@Suppress("TooManyFunctions")
internal class AudioCaseGame(
    private val context: Context,
    private val repository: ToolsContentRepository,
    val case: ToolCaseDto
) {
    var stage by mutableStateOf(AudioStage.NARRATION)
        private set
    var requested by mutableStateOf<Set<Int>>(emptySet())
        private set
    var selectedOption by mutableStateOf<Int?>(null)
        private set
    var finished by mutableStateOf(false)
        private set
    var showTranscript by mutableStateOf(true)
    var audioFile by mutableStateOf<File?>(null)
        private set
    var audioLoading by mutableStateOf(true)
        private set
    var audioError by mutableStateOf<String?>(null)
        private set
    var controller by mutableStateOf<AudioPlayerController?>(null)
        private set

    /** Solved in an earlier session: this run is practice only. */
    val wasSolvedBefore: Boolean =
        ToolsProgressStore.isSolved(context, NewToolKind.AUDIO_CASES, case.id ?: "")
    val bestPointsBefore: Int =
        ToolsProgressStore.bestPoints(context, NewToolKind.AUDIO_CASES, case.id ?: "")

    private var completionRecorded = false

    /** Whether the current finished run was practice (set in [finish]). */
    var finishedAsPractice by mutableStateOf(false)
        private set
    private var savedPositionMs = 0L

    /** False after leaving to the list: a late download must not
     * recreate a player nobody is looking at. */
    private var inCase = true

    val maxPoints: Int = case.maxPoints ?: AudioCaseLogic.DEFAULT_MAX_POINTS
    val investigationCost: Int =
        case.investigationCost ?: AudioCaseLogic.DEFAULT_INVESTIGATION_COST

    val answered: Boolean get() = selectedOption != null

    val answeredCorrect: Boolean?
        get() = selectedOption?.let { it == (case.steps?.firstOrNull()?.correctIndex ?: -1) }

    /** Points deducted by the investigations requested so far. */
    val deduction: Int
        get() = AudioCaseLogic.deduction(requested.size, investigationCost)

    /** Points still reachable before answering — shown live. */
    val reachablePoints: Int
        get() = AudioCaseLogic.reachablePoints(maxPoints, requested.size, investigationCost)

    val earnedPoints: Int
        get() = AudioCaseLogic.earnedPoints(
            maxPoints, requested.size, investigationCost, answeredCorrect
        )

    /** The points chip: reachable while playing, earned once answered. */
    val shownPoints: Int get() = if (answered) earnedPoints else reachablePoints

    val mistakes: Int get() = if (answeredCorrect == false) 1 else 0

    /** True when this run cannot record points (already solved / recorded). */
    val isPractice: Boolean get() = wasSolvedBefore || completionRecorded

    /**
     * Load the narration: the local file when present, otherwise
     * download it now — audioDownloadOnFirstOpen. With 200 cases
     * the sync fetches only the cases bundle; each MP3 (~0.4 MB)
     * downloads on its case's first open, is sha256-verified and
     * kept, so the case then works fully offline. Re-entering
     * recreates the player at the saved playhead.
     */
    suspend fun loadAudio() {
        inCase = true
        if (controller != null) {
            audioLoading = false
            return
        }
        val audio = case.audio
        if (audio == null) {
            audioLoading = false
            audioError = "لا يوجد صوت لهذه الحالة"
            return
        }
        audioLoading = true
        audioError = null
        // Both lookups run on Dispatchers.IO inside the repository
        // (pack slice read + streaming sha256) — never on main.
        val file = repository.localAudioFile(audio) ?: repository.audioFile(audio)
        audioFile = file
        audioLoading = false
        if (file == null) {
            audioError = "الصوت غير منزَّل بعد — تحقق من الاتصال ثم نزّله"
        } else if (controller == null && inCase) {
            controller = kotlinx.coroutines.withContext(
                kotlinx.coroutines.Dispatchers.Main
            ) { AudioPlayerController(context, file, savedPositionMs) }
        }
    }

    fun requestInvestigation(index: Int) {
        if (AudioCaseLogic.canRequestInvestigation(index, requested, answered)) {
            requested = requested + index
        }
    }

    /** Answer once; a wrong first attempt goes to «أخطائي» (never on replay). */
    fun recordAnswer(optionIndex: Int) {
        if (answered) return
        selectedOption = optionIndex
        if (answeredCorrect == false && !isPractice) {
            val step = case.steps?.firstOrNull()
            recordToolMistake(
                context, NewToolKind.AUDIO_CASES, case,
                stem = step?.question ?: case.title ?: "",
                options = step?.options.orEmpty(),
                correctIndex = step?.correctIndex ?: -1,
                why = step?.why ?: ""
            )
        }
    }

    /** Finish from the question stage: record once, show the result. */
    fun finish() {
        if (finished || !answered) return
        finishedAsPractice = isPractice
        finished = true
        stage = AudioStage.RESULT
        if (!completionRecorded && !wasSolvedBefore) {
            completionRecorded = true
            recordToolCompletion(
                context, NewToolKind.AUDIO_CASES, case, earnedPoints, mistakes
            )
        }
    }

    /** Replay the same case from scratch (practice once recorded/solved). */
    fun resetForReplay() {
        requested = emptySet()
        selectedOption = null
        finished = false
        finishedAsPractice = false
        stage = AudioStage.NARRATION
        controller?.pauseAtStart()
        savedPositionMs = 0L
    }

    fun goToStage(target: AudioStage) {
        if (AudioCaseLogic.stageAccessible(target, finished)) stage = target
    }

    /** Advance one stage; from the answered question this finishes the case. */
    fun goNext() {
        val next = AudioCaseLogic.nextStage(stage, answered) ?: return
        if (next == AudioStage.RESULT) finish() else stage = next
    }

    /**
     * Back: one stage earlier inside the case (progress kept),
     * or true when back should return to the case list. Never
     * leaves the tool from inside a case.
     */
    fun goBack(): Boolean = when (AudioCaseLogic.backTarget(stage)) {
        AudioBackTarget.CASE_LIST -> true
        AudioBackTarget.PREVIOUS_STAGE -> {
            stage = AudioCaseLogic.previousStage(stage)
            false
        }
    }

    /**
     * Leaving the case for the list: the narration stops here
     * (owner rule) and the player is released; stage, progress
     * and playhead stay in the session for re-entry.
     */
    fun onExitCase() {
        inCase = false
        controller?.let { savedPositionMs = it.pauseAndSavePosition() }
        controller?.release()
        controller = null
    }
}
