@file:Suppress("TooManyFunctions") // pack DTOs + highlight helpers, one contract

package sy.medpro.watani.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * «ادرس مع ميد برو» concepts pack (build 1.2.13, doctor's order
 * 14 Nov 2026) — a fixed curriculum of concept units that lives
 * INSIDE the Library tab. Content file: concepts.json, a server pack
 * loaded exactly like dosing_drills.json (manifest -> downloadSection
 * -> encrypted sections_cache; see WataniRepository.getConcepts and
 * the concepts branch of SectionVerification). Unlike the drills
 * there is NO bundled sample. (Build 1.2.21 supersedes the original
 * «hidden until a pack exists» display rule: the Library card now
 * ALWAYS shows — entry, download, or «could not verify» — see
 * [conceptsCardKind]; only the section's CONTENT still requires a
 * downloaded pack.)
 *
 * Contract (one object, units array):
 * {"version":1,"units":[{"id","subject","topic","weight","watani",
 *   "damascus","explanation":[{"h","body"}],"traps":[...],
 *   "self_test":[{"qid","bank","text","options":[],"correct_index",
 *   "note"}],"diff_table":{"columns":[],"rows":[[]]},
 *   "cross_links":[{"subject","text"}],
 *   "mnemonic":{"body","hook"}}]}
 *
 * 1.2.70 IMG: a unit may also carry an OPTIONAL "image" — a path
 * relative to the content root (v1/), e.g.
 * "concept-images/<file>", pointing at the unit's clinical image
 * published beside concepts.json. 236 of the 519 live units carry
 * it (phase-2 record, 2 Dec 2026). Absent/blank = no image, and
 * packs published before the field existed parse exactly as
 * before (the DTO property defaults to null).
 *
 * All fields are nullable end-to-end (same forgiving DTO style as the
 * skills/dosing layers); the UI hides whatever a partial unit omits.
 */

@JsonClass(generateAdapter = true)
data class ConceptsEnvelope(
    @Json(name = "version") val version: Int?,
    @Json(name = "units") val units: List<ConceptUnitDto>?
)

/**
 * Persisted summary of the installed concepts pack (audit item Z,
 * 21 Nov 2026): just the two numbers the Library entry card renders
 * (topics + subjects) plus the registry hash they were computed
 * from. Stored in SharedPreferences at download/parse time so the
 * card renders on the first frame — the full 11.9MB pack parse
 * proceeds in the background and replaces the counts with its own
 * (identical) numbers when it lands. See
 * WataniRepository.conceptsInstalledSummary.
 */
data class ConceptsPackSummary(
    val hash: String,
    val unitCount: Int,
    val subjectCount: Int
)

@JsonClass(generateAdapter = true)
data class ConceptUnitDto(
    @Json(name = "id") val id: String?,
    @Json(name = "subject") val subject: String?,
    @Json(name = "topic") val topic: String?,
    @Json(name = "weight") val weight: Int?,
    @Json(name = "watani") val watani: Int?,
    @Json(name = "damascus") val damascus: Int?,
    @Json(name = "explanation") val explanation: List<ConceptSectionDto>?,
    @Json(name = "traps") val traps: List<String>?,
    @Json(name = "self_test") val selfTest: List<ConceptSelfTestDto>?,
    @Json(name = "diff_table") val diffTable: ConceptDiffTableDto?,
    @Json(name = "cross_links") val crossLinks: List<ConceptCrossLinkDto>?,
    @Json(name = "mnemonic") val mnemonic: ConceptMnemonicDto?,
    /** 1.2.70 IMG: optional clinical image, a path relative to the
     * content root (e.g. "concept-images/<file>"); null/blank when
     * the unit has none. Defaulted so older packs and older call
     * sites are unaffected. */
    @Json(name = "image") val image: String? = null,
    /** Guide highlights: explanation phrases that already came in
     * national-exam questions, with their question ids, count and
     * latest course. Defaulted: older packs parse as before. */
    @Json(name = "highlights") val highlights: List<ConceptHighlightDto>? = null,
    @Json(name = "guide") val guide: ConceptGuideDto? = null
)

@JsonClass(generateAdapter = true)
data class ConceptHighlightDto(
    @Json(name = "text") val text: String?,
    @Json(name = "qids") val qids: List<String>?,
    @Json(name = "watani_count") val wataniCount: Int?,
    @Json(name = "last_course") val lastCourse: String?
)

@JsonClass(generateAdapter = true)
data class ConceptGuideDto(
    @Json(name = "system") val system: String?,
    @Json(name = "system_en") val systemEn: String?,
    @Json(name = "weight_questions") val weightQuestions: Int?,
    @Json(name = "section") val section: String?,
    @Json(name = "guide_topics") val guideTopics: List<String>?
)

/** One highlight located inside a rendered text line. */
data class ConceptHighlightSpan(
    val start: Int,
    val end: Int,
    val highlight: ConceptHighlightDto
)

/**
 * Locates [highlights] inside [line] (exact phrase match — the
 * publisher asserts each phrase occurs in the explanation body).
 * Overlapping phrases resolve longest-first so a short phrase
 * nested in a longer one never splits it; the result is in line
 * order, non-overlapping.
 */
fun conceptHighlightSpans(
    line: String,
    highlights: List<ConceptHighlightDto>
): List<ConceptHighlightSpan> {
    val found = highlights.mapNotNull { hl ->
        val phrase = hl.text?.trim().orEmpty()
        val start = if (phrase.isEmpty()) -1 else line.indexOf(phrase)
        if (start < 0) null else ConceptHighlightSpan(start, start + phrase.length, hl)
    }.sortedWith(compareByDescending<ConceptHighlightSpan> { it.end - it.start }.thenBy { it.start })
    val kept = mutableListOf<ConceptHighlightSpan>()
    for (span in found) {
        if (kept.none { span.start < it.end && it.start < span.end }) kept += span
    }
    return kept.sortedBy { it.start }
}

/** Badge beside a highlighted phrase: «وطني ×3 — آخر دورة تشرين 2024». */
fun conceptHighlightBadge(hl: ConceptHighlightDto): String {
    val count = hl.wataniCount ?: hl.qids?.size ?: 0
    val course = hl.lastCourse?.trim().orEmpty()
    return if (course.isEmpty()) "وطني ×$count" else "وطني ×$count — آخر دورة $course"
}

@JsonClass(generateAdapter = true)
data class ConceptSectionDto(
    @Json(name = "h") val h: String?,
    @Json(name = "body") val body: String?
)

@JsonClass(generateAdapter = true)
data class ConceptSelfTestDto(
    @Json(name = "qid") val qid: String?,
    @Json(name = "bank") val bank: String?,
    @Json(name = "text") val text: String?,
    @Json(name = "options") val options: List<String>?,
    @Json(name = "correct_index") val correctIndex: Int?,
    @Json(name = "note") val note: String?
)

@JsonClass(generateAdapter = true)
data class ConceptDiffTableDto(
    @Json(name = "columns") val columns: List<String>?,
    @Json(name = "rows") val rows: List<List<String>>?
)

@JsonClass(generateAdapter = true)
data class ConceptCrossLinkDto(
    @Json(name = "subject") val subject: String?,
    @Json(name = "text") val text: String?
)

@JsonClass(generateAdapter = true)
data class ConceptMnemonicDto(
    @Json(name = "body") val body: String?,
    @Json(name = "hook") val hook: String?
)

// ------------------------------------------------------------------
// Pure logic (unit-tested in ConceptsLogicTest): text normalization,
// subject grouping/sorting, quiz-question -> unit matching and the
// self-test key resolution. No Android imports.
// ------------------------------------------------------------------

/**
 * Normalized comparison form for Arabic subject/topic names:
 * whitespace collapsed, tatweel and harakat stripped, and the usual
 * letter variants folded (أ/إ/آ -> ا, ؤ -> و, ئ -> ي, ة -> ه,
 * ى -> ي). Applied to BOTH sides of every comparison, so a bank
 * topic spelled «قصور القلب» matches a unit topic spelled with any
 * of those variants.
 */
/** The folded comparison form of one character, or null when the
 * character is dropped (tatweel / harakat / superscript alef). */
private fun foldConceptChar(ch: Char): Char? = when (ch) {
    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
    'ؤ' -> 'و'
    'ئ' -> 'ي'
    'ة' -> 'ه'
    'ى' -> 'ي'
    'ـ' -> null // tatweel
    in 'ً'..'ٟ', 'ٰ' -> null // harakat / superscript alef
    else -> ch
}

fun normalizeConceptText(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    val sb = StringBuilder()
    var lastWasSpace = true // also trims leading whitespace
    for (ch in raw.trim()) {
        val c = foldConceptChar(ch)
        if (c == null) continue
        if (c.isWhitespace()) {
            if (!lastWasSpace) {
                sb.append(' ')
                lastWasSpace = true
            }
        } else {
            sb.append(c)
            lastWasSpace = false
        }
    }
    return sb.toString().trim().lowercase()
}

/**
 * Exam-bank ordering for concept units (build 1.2.14, doctor's
 * order): the WATANI (national exam) bank leads — units sort by
 * their watani question count descending, the damascus count breaks
 * ties, and the combined pack weight comes last so the order stays
 * deterministic when both banks tie completely.
 */
val conceptUnitExamOrder: Comparator<ConceptUnitDto> =
    compareByDescending<ConceptUnitDto> { it.watani ?: 0 }
        .thenByDescending { it.damascus ?: 0 }
        .thenByDescending { it.weight ?: 0 }

/** One subject group on the «ادرس مع ميد برو» subjects list. */
data class ConceptSubjectGroup(
    val subject: String,
    val units: List<ConceptUnitDto>,
    val totalWeight: Int,
    val totalWatani: Int = 0,
    val totalDamascus: Int = 0
)

/**
 * Subjects list contract: units grouped by their subject string,
 * each group's topics sorted watani-first (see
 * [conceptUnitExamOrder]), and the groups themselves sorted by
 * TOTAL watani descending (damascus total, then combined weight,
 * break ties). Units with a blank subject or topic cannot be listed
 * or matched, so they are dropped here (they also cannot inflate
 * the visible counts).
 */
fun groupConceptsBySubject(units: List<ConceptUnitDto>): List<ConceptSubjectGroup> {
    val usable = units.filter {
        !it.subject.isNullOrBlank() && !it.topic.isNullOrBlank()
    }
    return usable
        .groupBy { it.subject!!.trim() }
        .map { (subject, groupUnits) ->
            val sorted = groupUnits.sortedWith(conceptUnitExamOrder)
            ConceptSubjectGroup(
                subject = subject,
                units = sorted,
                totalWeight = sorted.sumOf { it.weight ?: 0 },
                totalWatani = sorted.sumOf { it.watani ?: 0 },
                totalDamascus = sorted.sumOf { it.damascus ?: 0 }
            )
        }
        .sortedWith(
            compareByDescending<ConceptSubjectGroup> { it.totalWatani }
                .thenByDescending { it.totalDamascus }
                .thenByDescending { it.totalWeight }
        )
}

/**
 * Quiz -> concept link matching (build 1.2.13 spec): a question
 * belongs to a unit when one of its topic candidates (the quiz title
 * — the topic the quiz was opened from — plus any topic strings the
 * question itself carries) equals the unit's topic under
 * [normalizeConceptText]. When several units share that topic, the
 * one whose subject also matches [subjectName] wins; a single
 * candidate wins outright. Returns null when nothing matches — the
 * quiz then shows no link at all.
 */
fun findConceptUnit(
    units: List<ConceptUnitDto>,
    subjectName: String?,
    topicCandidates: List<String?>
): ConceptUnitDto? {
    val wantedTopics = topicCandidates
        .map { normalizeConceptText(it) }
        .filter { it.isNotEmpty() }
        .toSet()
    val byTopic = if (wantedTopics.isEmpty()) {
        emptyList()
    } else {
        units.filter { unit ->
            !unit.topic.isNullOrBlank() &&
                normalizeConceptText(unit.topic) in wantedTopics
        }
    }
    var result: ConceptUnitDto? = null
    if (byTopic.size == 1) {
        result = byTopic.first()
    } else if (byTopic.size > 1) {
        val wantedSubject = normalizeConceptText(subjectName)
        // Several units share the topic and the subject does not
        // disambiguate: take the heaviest (most exam-relevant) one.
        result = if (wantedSubject.isNotEmpty()) {
            byTopic.firstOrNull {
                normalizeConceptText(it.subject) == wantedSubject
            } ?: byTopic.maxByOrNull { it.weight ?: 0 }
        } else {
            byTopic.maxByOrNull { it.weight ?: 0 }
        }
    }
    return result
}

/**
 * Self-test key resolution. The pack contract carries correct_index
 * as an index into the options; the published sample value (4 in a
 * five-option question) is 0-based, but a 1-based value equal to the
 * option count would fall outside the 0-based range — that single
 * ambiguous case is read as 1-based instead of dropping the key.
 * Anything else out of range resolves to null (no reveal button
 * grading on an invented key).
 */
fun resolveSelfTestCorrectIndex(correctIndex: Int?, optionsCount: Int): Int? = when {
    correctIndex == null || optionsCount <= 0 -> null
    correctIndex in 0 until optionsCount -> correctIndex
    correctIndex in 1..optionsCount -> correctIndex - 1
    else -> null
}

// ------------------------------------------------------------------
// 1.2.70 IMG: concept clinical images — pure path logic (no Android
// imports; unit-tested in ConceptsLogicTest). The repository's
// download/display code builds on these three functions only, so
// the acceptance rule for an image reference lives in one place.
// ------------------------------------------------------------------

/**
 * The usable form of a unit's `image` value: the relative path
 * from the content root (e.g. "concept-images/<file>"), or null
 * when the unit carries no image. A value that is blank, absolute,
 * scheme-bearing, backslash-bearing or parent-climbing is NOT a
 * pack image reference — it resolves to null and is never fetched
 * or opened, so a malformed pack degrades to «no image» instead of
 * pointing the app outside the published image folder.
 */
fun conceptImageRelativePath(image: String?): String? {
    val raw = image?.trim().orEmpty()
    val segments = raw.split('/').filter { it.isNotEmpty() }
    return when {
        raw.isEmpty() -> null
        raw.startsWith("/") || raw.contains("://") || raw.contains('\\') -> null
        segments.isEmpty() || segments.any { it == "." || it == ".." } -> null
        else -> segments.joinToString("/")
    }
}

/** The local cache file name of a unit's image (its base name), or
 * null when the unit carries no usable image reference. Images
 * live in ONE flat cache dir (the UWorld figures pattern), so the
 * base name is the whole local identity of the file. */
fun conceptImageFileName(image: String?): String? =
    conceptImageRelativePath(image)?.substringAfterLast('/')

/** The distinct image paths a pack's units reference, in unit
 * order — the exact set the pack download must land on the device
 * before the download may be called complete (the O3 bundle rule
 * applied to this pack; see WataniRepository.downloadConceptsPack). */
fun conceptImagePaths(units: List<ConceptUnitDto>): List<String> =
    units.mapNotNull { conceptImageRelativePath(it.image) }.distinct()

/**
 * Result of the light manifest check for the concepts pack
 * (concepts fix, build 1.2.21 — see
 * WataniRepository.conceptsServerStatusDetailed). [known] separates
 * «checked: the server offers a pack of [serverCount] units» from
 * «the check itself could not be completed» — the distinction the
 * old (count, update) Pair erased, which is what let the Library
 * hide the section silently whenever the check failed.
 */
data class ConceptsServerStatus(
    val known: Boolean,
    val serverCount: Int? = null,
    val updateAvailable: Boolean = false
)

/** Which «ادرس مع ميد برو» card the Library entries show. */
enum class ConceptsCardKind {
    /** Pack installed on the device: entry card (opens the section). */
    ENTRY,

    /** No pack, but the server check succeeded: download card. */
    DOWNLOAD,

    /** No pack and the server check could not be completed:
     * «تعذّر التحقق» card with a re-check button — never silence. */
    UNVERIFIED,

    /**
     * Pack installed AND current (no update available) but its
     * clinical images are incomplete on the device (build 1.2.71,
     * doctor's-device fix): the card offers «استكمال الصور»,
     * which runs the same pack download — the section half is
     * skipped as already matching and only the missing images are
     * fetched. Before this state existed, the entry card was the
     * only outcome for an installed pack, so a pack whose images
     * had failed mid-download sat incomplete forever with no
     * in-app way to finish it.
     */
    COMPLETE_IMAGES
}

/**
 * The Library card decision (concepts fix, build 1.2.21, doctor's
 * order: the card ALWAYS shows in the entries state). Pure so the
 * contract is unit-tested: an installed pack always wins (the
 * section then works fully offline, whatever the server check
 * says); without a pack, a completed check yields the download
 * card and a failed check yields the unverified card — there is no
 * «render nothing» outcome.
 *
 * 1.2.71: an installed pack whose update is NOT available and
 * whose images are incomplete yields [ConceptsCardKind
 * .COMPLETE_IMAGES] instead of the plain entry. An available
 * update keeps dominating: its download re-runs the bundle rule
 * and completes the images as part of the update, so the entry
 * card (with its update button) stays in charge. The two new
 * inputs default to the pre-1.2.71 behaviour, so existing
 * callers and tests are unaffected.
 */
fun conceptsCardKind(
    hasPack: Boolean,
    serverKnown: Boolean,
    updateAvailable: Boolean = false,
    imagesComplete: Boolean = true
): ConceptsCardKind = when {
    hasPack && !updateAvailable && !imagesComplete ->
        ConceptsCardKind.COMPLETE_IMAGES
    hasPack -> ConceptsCardKind.ENTRY
    serverKnown -> ConceptsCardKind.DOWNLOAD
    else -> ConceptsCardKind.UNVERIFIED
}
