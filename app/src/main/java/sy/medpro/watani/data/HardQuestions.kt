package sy.medpro.watani.data

/**
 * «الأسئلة الصعبة» (1.2.103) — pure selection logic, no Android,
 * no I/O, unit-tested off-device.
 *
 * A question is hard ONLY on a real signal, never on an invented
 * score (the owner's rule: every number in the app is real):
 *
 *  1. Collective difficulty — the gateway's solve-rate aggregate
 *     for this exact question id: fewer than half of the students
 *     who answered it got it right, on at least
 *     [MIN_ATTEMPTS_FOR_PERCENT] attempts (the server itself only
 *     publishes a percentage at or above that floor). The row's
 *     source rides along: a `medboss_poll` row is a previous
 *     channel poll, not app answers, and the UI says so.
 *  2. Personal difficulty — the student personally missed this
 *     exact question before (their own mistakes bank, not yet
 *     mastered), with the real wrong-count.
 *
 * Nothing else qualifies: no difficulty field exists on the
 * national question records, so none is invented here. A question
 * with neither signal never appears, however long its stem is.
 */

/** The server publishes a solve percentage only at/above this many
 * attempts; below it the row carries attempts alone and can never
 * mark a question hard. */
const val MIN_ATTEMPTS_FOR_PERCENT: Int = 10

/** Hard for the cohort: strictly fewer than half answered right. */
const val HARD_PERCENT_CEILING: Double = 50.0

/** One national question as the hard-questions sweep found it on
 * the device: the question itself plus where it came from (subject
 * shard / standalone dawra file, and the named dawra it belongs
 * to). [sourcePath] is the downloaded file it was read from. */
data class HardCandidate(
    val question: QuestionDto,
    val subject: String,
    val session: String,
    val sourcePath: String
) {
    /** Dedup identity: the question id, falling back to the
     * normalized stem hash (the simulator pool's B-3 rule). */
    val identity: String
        get() = question.id?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { "id:$it" }
            ?: ("stem:" + MistakeKeys.stemHash(question.text.orEmpty()))
}

/** Which real signal(s) put a question on the hard list. */
enum class HardSource { COHORT, MINE, BOTH }

/** One hard question with the real numbers behind its place. */
data class HardQuestion(
    val candidate: HardCandidate,
    /** Gateway percent-correct (0..100), null when the server has
     * no publishable row for this question. */
    val percentCorrect: Double?,
    /** Real attempts behind [percentCorrect]; 0 when unknown. */
    val attempts: Int,
    /** `medboss_poll` for a previous channel poll, null for
     * app-collected answers — shown to the student as-is. */
    val statsSource: String?,
    /** How many times THIS student missed it (0 = never / not in
     * their mistakes bank). */
    val myWrongCount: Int
) {
    val source: HardSource
        get() = when {
            percentCorrect != null && myWrongCount > 0 -> HardSource.BOTH
            percentCorrect != null -> HardSource.COHORT
            else -> HardSource.MINE
        }
}

/** The student's own miss record for one question identity. */
data class MyMiss(val wrongCount: Int, val mastered: Boolean)

/**
 * Builds the hard list from the downloaded national candidates,
 * the gateway stats (by question id) and the student's own misses
 * (by [HardCandidate.identity]).
 *
 * Rules, in order:
 *  - a candidate needs a usable stem/options/key (the F-08 rule)
 *    and appears once per identity — the same question in a
 *    subject shard and a standalone dawra file is one row, and
 *    the first occurrence's subject/session label wins;
 *  - cohort-hard = percent present, attempts at/above the server
 *    floor, percent strictly below [HARD_PERCENT_CEILING];
 *  - mine-hard = missed before and not yet mastered (a mastered
 *    question leaves the personal list; it can still be
 *    cohort-hard);
 *  - order: both-signals first, then cohort by percent ascending
 *    (hardest first; more attempts wins a tie), then mine-only by
 *    wrong-count descending.
 */
fun buildHardQuestions(
    candidates: List<HardCandidate>,
    statsById: Map<String, UworldStatsDto>,
    myMisses: Map<String, MyMiss>
): List<HardQuestion> {
    val seen = HashSet<String>()
    return candidates
        .filter { isUsableHardCandidate(it) && seen.add(it.identity) }
        .mapNotNull { hardQuestionOf(it, statsById, myMisses) }
        .sortedWith(HARD_ORDER)
}

/** One candidate's hard row, or null when neither real signal
 * qualifies it. */
private fun hardQuestionOf(
    candidate: HardCandidate,
    statsById: Map<String, UworldStatsDto>,
    myMisses: Map<String, MyMiss>
): HardQuestion? {
    val stats = candidate.question.id?.trim()?.takeIf { it.isNotEmpty() }
        ?.let { statsById[it] }
    val percent = stats?.percentCorrect
        ?.takeIf { (stats.peopleTaken ?: 0) >= MIN_ATTEMPTS_FOR_PERCENT }
        ?.takeIf { it < HARD_PERCENT_CEILING }
    val miss = myMisses[candidate.identity]
    val myWrong = if (miss != null && !miss.mastered) miss.wrongCount else 0
    return if (percent == null && myWrong <= 0) {
        null
    } else {
        HardQuestion(
            candidate = candidate,
            percentCorrect = percent,
            attempts = if (percent != null) stats?.peopleTaken ?: 0 else 0,
            statsSource = if (percent != null) stats?.source else null,
            myWrongCount = myWrong
        )
    }
}

private val HARD_ORDER: Comparator<HardQuestion> =
    compareBy<HardQuestion> { sourceRank(it.source) }
        .thenBy { it.percentCorrect ?: Double.MAX_VALUE }
        .thenByDescending { it.attempts }
        .thenByDescending { it.myWrongCount }
        .thenBy { officialSubjectRank(it.candidate.subject) }
        .thenBy { it.candidate.session }

private fun sourceRank(source: HardSource): Int = when (source) {
    HardSource.BOTH -> 0
    HardSource.COHORT -> 1
    HardSource.MINE -> 2
}

/** F-08 hygiene: a gradable question only — non-blank stem, at
 * least two options, a correct index inside them. */
fun isUsableHardCandidate(candidate: HardCandidate): Boolean {
    val question = candidate.question
    val options = safeOptionTexts(question.options)
    return !question.text.isNullOrBlank() &&
        options.size >= MIN_HARD_OPTIONS &&
        getCorrectIndices(question, options).isNotEmpty()
}

private const val MIN_HARD_OPTIONS: Int = 2

/** The filter the hard list is showing: which signal, which exam
 * block (null = both), which subject (null = all). */
data class HardFilter(
    val source: HardSource? = null,
    val block: Int? = null,
    val subject: String? = null
)

/** Applies [filter] to an already-built hard list. [blockOf] maps
 * a subject name to its real exam block (1/2, null = neither) —
 * injected so this file stays free of simulator imports. */
fun filterHardQuestions(
    hard: List<HardQuestion>,
    filter: HardFilter,
    blockOf: (String) -> Int?
): List<HardQuestion> = hard.filter { item ->
    (filter.source == null || item.source == filter.source ||
        (filter.source != HardSource.BOTH && item.source == HardSource.BOTH)) &&
        (filter.block == null || blockOf(item.candidate.subject) == filter.block) &&
        (filter.subject == null || item.candidate.subject == filter.subject)
}

/** Real per-subject counts of a hard list, in the official
 * subject order — the filter chips show exactly these numbers. */
fun hardSubjectCounts(hard: List<HardQuestion>): List<Pair<String, Int>> =
    hard.groupingBy { it.candidate.subject }.eachCount().entries
        .sortedWith(compareBy({ officialSubjectRank(it.key) }, { it.key }))
        .map { it.key to it.value }
