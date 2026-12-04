package sy.medpro.watani.ui.firstaid

/**
 * One normalized quiz item for the First Aid player (merge phase 5).
 * [correctIndex] == null is the printed-banks case: the item ships
 * with NO printed key, so the player shows it WITHOUT auto-grading —
 * no right/wrong colours, no score, no mistakes-bank record, no
 * guessing (merge plan §4.2 / phase-5 task: الـ13 تُعرض بلا تصحيح آلي).
 */
data class FaQuizItem(
    val stem: String,
    val options: List<String>,
    val correctIndex: Int?,
    val explanation: String?,
    val optionExplanations: List<String>?,
    val tag: String?,
    /** Index inside its source list (quiz/precheck/… of the unit, or
     * the question's position in its printed test) — the mistakes
     * bank's indexInFile. */
    val sourceIndex: Int
)

