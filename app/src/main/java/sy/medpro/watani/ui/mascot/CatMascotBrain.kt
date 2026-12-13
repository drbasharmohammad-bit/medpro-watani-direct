package sy.medpro.watani.ui.mascot

/**
 * Brown-cat mascot brain — pure Kotlin, JVM-testable.
 *
 * Owner conditions (2026-12-13, final): optional and OFF by default
 * until the student enables it in Settings; appears with questions
 * and solving; 3-4 colours to choose from; never covers the
 * question or the options; reduced motion honoured immediately.
 *
 * The artwork is the licensed "Blue Cat" by marianna.rudakova
 * (CC BY 4.0, Rive Marketplace 28394-53976), recoloured brown and
 * in three further colours. Attribution lives ONLY in the
 * credits block (see CatMascotCredits), never in student UI.
 */
enum class CatColor(val label: String) {
    BROWN("بني"),
    GRAY("رمادي"),
    MAROON("عنابي"),
    BLUE("أزرق");

    companion object {
        fun fromName(name: String?): CatColor =
            entries.firstOrNull { it.name == name } ?: BROWN
    }
}

enum class CatState { WELCOME, ENCOURAGE, SMILE, CELEBRATE, COMFORT_1, COMFORT_2, COMFORT_3, GIGGLE }

sealed interface CatEvent {
    data object SessionStarted : CatEvent
    data object AnsweredCorrect : CatEvent
    data object AnsweredWrong : CatEvent
    data object Tapped : CatEvent
}

data class CatPresentation(val id: Long, val state: CatState, val message: String, val durationMs: Long)

/**
 * Streaks + anti-annoyance throttles. Answer reactions always show
 * (owner order: with the solving) but are short and self-hiding;
 * session-start encouragement is throttled so hopping between
 * quizzes never spams. [nowMs] is injected for tests.
 */
class CatMascotBrain {

    var wrongStreak: Int = 0
        private set
    var correctStreak: Int = 0
        private set

    private var nextId = 1L
    private var welcomed = false
    private var lastStartAtMs = Long.MIN_VALUE / 2
    private var messageCursor = 0

    fun onEvent(event: CatEvent, nowMs: Long): CatPresentation? = when (event) {
        CatEvent.SessionStarted -> {
            wrongStreak = 0
            correctStreak = 0
            when {
                !welcomed -> {
                    welcomed = true
                    lastStartAtMs = nowMs
                    present(CatState.WELCOME, pick(WELCOME_MESSAGES), DUR_WELCOME)
                }
                nowMs - lastStartAtMs >= START_COOLDOWN_MS -> {
                    lastStartAtMs = nowMs
                    present(CatState.ENCOURAGE, pick(START_MESSAGES), DUR_ENCOURAGE)
                }
                else -> null
            }
        }

        CatEvent.AnsweredCorrect -> {
            wrongStreak = 0
            correctStreak++
            if (correctStreak >= CELEBRATE_STREAK) {
                present(CatState.CELEBRATE, pick(CELEBRATE_MESSAGES), DUR_CELEBRATE)
            } else {
                present(CatState.SMILE, pick(SMILE_MESSAGES), DUR_SMILE)
            }
        }

        CatEvent.AnsweredWrong -> {
            correctStreak = 0
            wrongStreak++
            when (wrongStreak) {
                1 -> present(CatState.COMFORT_1, pick(COMFORT_1_MESSAGES), DUR_COMFORT_1)
                2 -> present(CatState.COMFORT_2, pick(COMFORT_2_MESSAGES), DUR_COMFORT_2)
                else -> present(CatState.COMFORT_3, pick(COMFORT_3_MESSAGES), DUR_COMFORT_3)
            }
        }

        CatEvent.Tapped -> present(CatState.GIGGLE, pick(TAP_MESSAGES), DUR_GIGGLE)
    }

    private fun present(state: CatState, message: String, durationMs: Long): CatPresentation =
        CatPresentation(nextId++, state, message, durationMs)

    private fun pick(messages: List<String>): String {
        val message = messages[messageCursor % messages.size]
        messageCursor++
        return message
    }

    companion object {
        const val CELEBRATE_STREAK = 3
        const val START_COOLDOWN_MS = 120_000L
        const val DUR_WELCOME = 3_800L
        const val DUR_ENCOURAGE = 3_000L
        const val DUR_SMILE = 1_700L
        const val DUR_COMFORT_1 = 2_600L
        const val DUR_COMFORT_2 = 3_200L
        const val DUR_COMFORT_3 = 4_200L
        const val DUR_CELEBRATE = 3_400L
        const val DUR_GIGGLE = 2_200L

        private val WELCOME_MESSAGES = listOf(
            "أهلاً فيك! أنا معك بهالأسئلة، يلا نبدأ",
            "نوّرت! جاهز نحل سوا؟"
        )
        private val START_MESSAGES = listOf(
            "يلا، أسئلة جديدة وطاقة جديدة!",
            "أنا جاهزة، وأنت قدّها"
        )
        private val SMILE_MESSAGES = listOf("صح! أحسنت", "تمام، هيك الشغل!", "برافو عليك!")
        private val COMFORT_1_MESSAGES = listOf(
            "ما صار شي، الغلطة بتعلّم. كمّل",
            "قريبة! راجع الشرح وارجع أقوى"
        )
        private val COMFORT_2_MESSAGES = listOf(
            "أعرف إنها مزعجة… خد نفس، أنا معك",
            "سؤالين صعبين ورا بعض، مو نهاية الدنيا"
        )
        private val COMFORT_3_MESSAGES = listOf(
            "أنا زعلانة معك، بس واثقة فيك. اقرأ الشرح على مهل",
            "تعبّت؟ خد استراحة قصيرة وارجع، أنا ناطرتك"
        )
        private val CELEBRATE_MESSAGES = listOf(
            "ثلاثة صح ورا بعض! ما عم توقف!",
            "هيك بيكون التفوق، كمّل!"
        )
        private val TAP_MESSAGES = listOf("هيهي! دغدغتني", "أنا هون، يلا ارجع للأسئلة يا بطل")
    }
}
