package sy.medpro.watani.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Question-id lookup family of [WataniPackRepository], moved verbatim out
 * of the class (D16-A TooManyFunctions cure, CI run 47375187208) as
 * same-package extension functions — every call site keeps its receiver shape.
 */

/**
 * Finds bank questions by their ids across the DOWNLOADED
 * subject envelopes (topics and sessions), for the concepts
 * self-test «افتح السؤال في البنك» button. Returns, per found
 * id, the question plus a display title (its topic/session
 * name, else the envelope's subject name); ids not on the
 * device are simply absent — the caller then hides the button
 * entirely. Restricted-envelope lease rules apply through
 * [getSubjectEnvelope] itself.
 *
 * Build 1.2.31: resolution goes through the question-id index —
 * after its one build, a lookup loads only the envelope(s)
 * actually holding the wanted ids (normally already cached),
 * instead of rescanning every shard per question.
 */
suspend fun WataniPackRepository.findQuestionsByIds(
    qids: Collection<String>
): Map<String, Pair<QuestionDto, String>> = withContext(Dispatchers.IO) {
    val head = host.findQuestionsByIdsHeader(qids) ?: return@withContext emptyMap()
    host.findQuestionsByIdsBody(head)
}

/** Single-id convenience over [findQuestionsByIds] — same
 * record, same title, same null-when-absent contract as the
 * pre-1.2.31 linear scan. */
suspend fun WataniPackRepository.findQuestionById(qid: String): Pair<QuestionDto, String>? =
    findQuestionsByIds(listOf(qid))[qid.trim()]
