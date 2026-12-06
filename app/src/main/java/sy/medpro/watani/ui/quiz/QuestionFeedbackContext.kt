package sy.medpro.watani.ui.quiz

/** Everything the feedback buttons need about the question they
 * sit on. Built in QuizQuestionItemBody; null (the default) hides
 * both buttons — the mistakes bank re-uses QuestionCard without
 * feedback, unchanged.
 *
 * Own file (1.2.75): it was the first top-level declaration of
 * QuizFeedbackParts.kt, whose name it does not share — detekt's
 * MatchingDeclarationName. Same cure as ConceptUnitsState. */
data class QuestionFeedbackContext(
    val questionKey: String,
    val questionId: String,
    val sourcePath: String,
    val subject: String,
    val title: String,
    val questionTextSnippet: String,
    // 1.2.76 «حفظ السؤال»: the card's direction, for the saved
    // snapshot (English-bank questions render LTR on review).
    val ltr: Boolean = false
)
