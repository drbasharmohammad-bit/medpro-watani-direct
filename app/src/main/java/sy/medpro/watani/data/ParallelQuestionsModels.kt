package sy.medpro.watani.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * «الأسئلة الداعمة» pack (1.2.92) — 5,560 parallel questions in the
 * national-exam style (10 per topic, 556 topics, 27 subjects, five
 * close options, an explanation after every question), authored
 * 2026-12-07 and previously shipped only as PDFs. Now a server pack
 * ("parallel_questions.json") loaded through the exact mechanism of
 * the ECG strip pack: manifest entry + PackDownloadManager first
 * download into sections_cache, refreshed when republished, never a
 * public Pages asset. Subject names are the national-bank names
 * (الهضمية والكبد، الأطفال 1) so the simulator's block scopes match.
 * The exam simulator is the consumer: a supporting/mixed sitting
 * draws its 120-per-block from this pool by the real block rule.
 */
@JsonClass(generateAdapter = true)
data class ParallelEnvelope(
    @Json(name = "version") val version: Int?,
    @Json(name = "count") val count: Int?,
    @Json(name = "questions") val questions: List<ParallelQuestionDto>?
) {
    /** Questions that can actually be served: stem, five options,
     * a correct index inside them, subject and explanation. */
    fun usableQuestions(): List<ParallelQuestionDto> =
        (questions ?: emptyList()).filter { q ->
            val options = q.options ?: emptyList()
            !q.id.isNullOrBlank() && !q.subject.isNullOrBlank() &&
                !q.stem.isNullOrBlank() &&
                options.size >= MIN_PARALLEL_OPTIONS &&
                options.all { !it.isNullOrBlank() } &&
                q.correct != null && q.correct in options.indices &&
                !q.explanation.isNullOrBlank()
        }

    companion object {
        const val PACK_PATH = "parallel_questions.json"
        const val EXPECTED_COUNT = 5560
        private const val MIN_PARALLEL_OPTIONS = 2
    }
}

@JsonClass(generateAdapter = true)
data class ParallelQuestionDto(
    @Json(name = "id") val id: String?,
    @Json(name = "subject") val subject: String?,
    @Json(name = "topic") val topic: String?,
    @Json(name = "stem") val stem: String?,
    @Json(name = "options") val options: List<String?>?,
    @Json(name = "correct") val correct: Int?,
    @Json(name = "explanation") val explanation: String?,
    // «حسب الدكاترة» (1.2.108, DOCTORS_CLASSIFICATION_1_2_108):
    // the Damascus doctors pack (damascus_doctors.json) carries
    // the same envelope plus these four fields per question —
    // the attributed doctor (also the topic), the course the
    // question came from, its position inside that course file,
    // and its «الزبدة». All nullable with defaults: the packs
    // published before them (parallel / damascus_important /
    // board_important) parse exactly as before, absent -> null.
    @Json(name = "doctor") val doctor: String? = null,
    @Json(name = "course") val course: String? = null,
    @Json(name = "order") val order: Int? = null,
    @Json(name = "zubda") val zubda: String? = null
)
