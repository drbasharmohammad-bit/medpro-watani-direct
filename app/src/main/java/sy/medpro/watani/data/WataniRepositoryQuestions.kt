package sy.medpro.watani.data

/** Batch 5.1 detekt cure, extraction child of
 * findQuestionsByIdsBody: the topic/session scan of one
 * envelope into the result map. */
internal fun WataniRepository.findQuestionsInEnvelope(
    envelope: SubjectEnvelope,
    idSet: Set<String>,
    result: MutableMap<String, Pair<QuestionDto, String>>
) {
    for (topic in envelope.topics.orEmpty()) {
        for (q in topic.questions.orEmpty()) {
            val id = q.id?.trim()
            if (id != null && id in idSet && id !in result) {
                result[id] = q to (topic.name ?: envelope.subjectName ?: "")
            }
        }
    }
    for (session in envelope.sessions.orEmpty()) {
        for (q in session.questions.orEmpty()) {
            val id = q.id?.trim()
            if (id != null && id in idSet && id !in result) {
                result[id] = q to (session.name ?: envelope.subjectName ?: "")
            }
        }
    }
}
