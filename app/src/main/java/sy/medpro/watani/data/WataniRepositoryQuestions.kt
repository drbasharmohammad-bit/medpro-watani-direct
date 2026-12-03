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
            collectQuestionMatch(q, idSet, topic.name ?: envelope.subjectName ?: "", result)
        }
    }
    for (session in envelope.sessions.orEmpty()) {
        for (q in session.questions.orEmpty()) {
            collectQuestionMatch(q, idSet, session.name ?: envelope.subjectName ?: "", result)
        }
    }
}

/** The match-and-insert step of findQuestionsInEnvelope, extracted
 * verbatim: the label expression is a pure read of immutable DTO
 * fields, so evaluating it per question instead of only on a match
 * changes nothing observable. */
internal fun collectQuestionMatch(
    q: QuestionDto,
    idSet: Set<String>,
    label: String,
    result: MutableMap<String, Pair<QuestionDto, String>>
) {
    val id = q.id?.trim()
    if (id != null && id in idSet && id !in result) {
        result[id] = q to label
    }
}
