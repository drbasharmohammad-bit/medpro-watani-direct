package sy.medpro.watani.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Build 1.2.56 — Davidson interactive course (phase 0 wiring).
 *
 * Content is PURE SERVER DATA on the content host under
 * `v1/davidson/`, in two fully independent language tracks:
 *
 *  - English: `davidson/index_en.json`, units at
 *    `davidson/en/units/<id>.json`
 *  - Arabic:  `davidson/index_ar.json`, units at
 *    `davidson/ar/units/<id>.json`
 *
 * Per chapter, three inspectable layer files sit next to the
 * index (`problems.json` / `emergency.json` / `skills.json` per
 * language track) and one booklet PDF per chapter
 * (`booklets/ch<chapter>.pdf`) read in the app's unified PDF
 * reader. The unit shape below is the contract the content
 * pipeline produces — field for field. A block's `source` anchor
 * (chapter / pages / chunks) is INTERNAL provenance: it is parsed
 * and kept, and NEVER rendered to the student.
 */
@JsonClass(generateAdapter = true)
data class DavidsonIndexDto(
    @Json(name = "lang") val lang: String?,
    @Json(name = "title") val title: String?,
    @Json(name = "track") val track: String?,
    @Json(name = "chapter") val chapter: Int?,
    @Json(name = "chapterTitle") val chapterTitle: String?,
    @Json(name = "bookPages") val bookPages: String?,
    @Json(name = "units") val units: List<DavidsonUnitSummaryDto>?,
    @Json(name = "layers") val layers: Map<String, String>?,
    @Json(name = "booklet") val booklet: String?,
    @Json(name = "approxSizeKB") val approxSizeKB: Int?
)

@JsonClass(generateAdapter = true)
data class DavidsonUnitSummaryDto(
    @Json(name = "id") val id: String?,
    @Json(name = "chapter") val chapter: Int?,
    @Json(name = "chapterTitle") val chapterTitle: String?,
    @Json(name = "title") val title: String?,
    @Json(name = "bookPages") val bookPages: String?,
    @Json(name = "blocks") val blocksCount: Int?,
    @Json(name = "exit_test_questions") val exitQuestions: Int?,
    @Json(name = "cards") val cardsCount: Int?,
    @Json(name = "terms") val termsCount: Int?
)

@JsonClass(generateAdapter = true)
data class DavidsonUnitDto(
    @Json(name = "id") val id: String?,
    @Json(name = "lang") val lang: String?,
    @Json(name = "chapter") val chapter: Int?,
    @Json(name = "chapterTitle") val chapterTitle: String?,
    @Json(name = "bookPages") val bookPages: String?,
    @Json(name = "blocks") val blocks: List<DavidsonBlockDto>?,
    @Json(name = "exit_test") val exitTest: List<DavidsonExitQuestionDto>?,
    @Json(name = "case") val case: DavidsonCaseDto?,
    @Json(name = "cards") val cards: List<DavidsonCardDto>?,
    @Json(name = "terms") val terms: List<DavidsonTermDto>?,
    @Json(name = "zubda") val zubda: List<DavidsonZubdaSectionDto>?,
    @Json(name = "checks") val checks: List<DavidsonCheckDto>?,
    @Json(name = "big_case") val bigCase: DavidsonCaseDto?,
    @Json(name = "related") val related: List<DavidsonRelatedDto>?
)

@JsonClass(generateAdapter = true)
data class DavidsonBlockDto(
    @Json(name = "type") val type: String?,
    @Json(name = "boxKind") val boxKind: String?,
    @Json(name = "title") val title: String?,
    @Json(name = "text") val text: String?,
    @Json(name = "columns") val columns: List<String>?,
    @Json(name = "rows") val rows: List<List<String>>?,
    @Json(name = "caption") val caption: String?,
    @Json(name = "image") val image: String?,
    @Json(name = "source") val source: DavidsonSourceDto?,
    /** Source pixel dimensions of the block's figure image
     * (build 1.2.59): the figure card reserves this aspect
     * ratio from the first composition, so the list never
     * jumps when the bitmap lands. Absent on older content. */
    @Json(name = "w") val w: Int? = null,
    @Json(name = "h") val h: Int? = null
)

/** One section of the chapter «zubda» — the quick-review sheet
 * at the unit's end: the chapter's own numbers, thresholds,
 * time windows and red flags, grouped under short headings. */
@JsonClass(generateAdapter = true)
data class DavidsonZubdaSectionDto(
    @Json(name = "heading") val heading: String?,
    @Json(name = "points") val points: List<String>?
)

/** An in-reading «check yourself» question, anchored to the
 * block it follows (`after_block` = 0-based index into the
 * unit's blocks): the reader answers it where the idea was
 * just taught, and sees the chapter's own explanation. */
@JsonClass(generateAdapter = true)
data class DavidsonCheckDto(
    @Json(name = "after_block") val afterBlock: Int?,
    @Json(name = "stem") val stem: String?,
    @Json(name = "options") val options: List<String>?,
    @Json(name = "key") val key: Int?,
    @Json(name = "explain") val explain: String?
)

/** A chapter the book itself cross-references from this one.
 * `unitId` is null while that chapter is not produced yet —
 * the entry then renders as an upcoming destination on the
 * course map, never as a dead link. */
@JsonClass(generateAdapter = true)
data class DavidsonRelatedDto(
    @Json(name = "chapter") val chapter: Int?,
    @Json(name = "title") val title: String?,
    @Json(name = "note") val note: String?,
    @Json(name = "unitId") val unitId: String?
)

/** Internal provenance anchor — parsed, never shown to students. */
@JsonClass(generateAdapter = true)
data class DavidsonSourceDto(
    @Json(name = "chapter") val chapter: Int?,
    @Json(name = "pages") val pages: String?,
    @Json(name = "chunks") val chunks: List<String>?
)

@JsonClass(generateAdapter = true)
data class DavidsonExitQuestionDto(
    @Json(name = "stem") val stem: String?,
    @Json(name = "options") val options: List<String>?,
    @Json(name = "key") val key: Int?,
    @Json(name = "source_pages") val sourcePages: String?
)

@JsonClass(generateAdapter = true)
data class DavidsonCaseDto(
    @Json(name = "title") val title: String?,
    @Json(name = "intro") val intro: String?,
    @Json(name = "steps") val steps: List<DavidsonCaseStepDto>?
)

@JsonClass(generateAdapter = true)
data class DavidsonCaseStepDto(
    @Json(name = "text") val text: String?,
    @Json(name = "choices") val choices: List<DavidsonCaseChoiceDto>?,
    @Json(name = "source_pages") val sourcePages: String?
)

@JsonClass(generateAdapter = true)
data class DavidsonCaseChoiceDto(
    @Json(name = "text") val text: String?,
    @Json(name = "correct") val correct: Boolean?,
    @Json(name = "feedback") val feedback: String?
)

@JsonClass(generateAdapter = true)
data class DavidsonCardDto(
    @Json(name = "front") val front: String?,
    @Json(name = "back") val back: String?
)

@JsonClass(generateAdapter = true)
data class DavidsonTermDto(
    @Json(name = "en") val en: String?,
    @Json(name = "ar") val ar: String?,
    @Json(name = "note") val note: String?
)

/** One chapter-layer file (problems / emergency / skills): a
 * simple list of self-check entries next to the language index. */
@JsonClass(generateAdapter = true)
data class DavidsonLayerDto(
    @Json(name = "chapter") val chapter: Int?,
    @Json(name = "title") val title: String?,
    @Json(name = "items") val items: List<DavidsonLayerItemDto>?
)

@JsonClass(generateAdapter = true)
data class DavidsonLayerItemDto(
    @Json(name = "title") val title: String?,
    @Json(name = "text") val text: String?,
    @Json(name = "unitId") val unitId: String?,
    /** The book box this item distils (e.g. "27.10"), shown only as a
     * small source label on the drill card. Content sets it explicitly;
     * older layer files without it fall back to parsing the title. */
    @Json(name = "box") val box: String? = null
)

/** One entry of the published content manifest (build 1.2.59):
 * the per-file size + sha256 fingerprint the store checks a
 * cached figure against instead of re-downloading it. */
@JsonClass(generateAdapter = true)
data class DavidsonManifestEntryDto(
    @Json(name = "hash") val hash: String?,
    @Json(name = "size") val size: Long?
)

/** The published content manifest (`/v1/manifest.json`): a
 * `files` map keyed by v1-relative paths. Only the figure
 * freshness check reads it here. */
@JsonClass(generateAdapter = true)
data class DavidsonManifestDto(
    @Json(name = "files") val files: Map<String, DavidsonManifestEntryDto>?
)

/**
 * Pure Davidson rules — kept free of Android so the JVM tests pin
 * them exactly: content URLs, the owner-only hidden visibility,
 * and the exit-test pass rule (the First Aid rule: 60%).
 */
object DavidsonAccess {

    /** The owner's sign-in email — the ONLY account that sees the
     * section while its switch is HIDDEN. Compared trimmed and
     * case-insensitively. */
    const val OWNER_EMAIL = "drbasharmohammad@gmail.com"

    const val LANG_EN = "en"
    const val LANG_AR = "ar"

    /** Exit-test pass threshold — the First Aid rule. */
    const val EXIT_PASS_PERCENT = 60

    const val BASE_URL = "https://watani-content.pages.dev/v1/davidson/"

    /** The published content manifest (build 1.2.59): per-path
     * size + sha256[:16] for every content file — the cheap
     * freshness truth the figure revalidation checks against
     * instead of re-downloading whole images on every open. */
    const val CONTENT_MANIFEST_URL = "https://watani-content.pages.dev/v1/manifest.json"

    fun isOwner(signedInEmail: String?): Boolean =
        signedInEmail?.trim()?.equals(OWNER_EMAIL, ignoreCase = true) == true

    /**
     * Does the Davidson entry exist for this user at all? In the
     * HIDDEN state only the owner sees it; in every other state
     * the section exists for everyone (its entry decision then
     * follows the usual three-state behaviour, owner included).
     */
    fun isVisible(state: SwitchState, signedInEmail: String?): Boolean =
        state != SwitchState.HIDDEN || isOwner(signedInEmail)

    /** The live gate decision at the app's tab entry: the stored
     * switch state + the live activation + the signed-in email. */
    fun gateDecision(
        context: android.content.Context,
        isActivated: Boolean
    ): SectionSwitches.EntryDecision = entryDecision(
        SectionSwitchStore.state(context, SectionKey.DAVIDSON),
        isActivated,
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
    )

    /** Is the live switch state HIDDEN right now? (The entry
     * point needs it to refuse silently instead of showing the
     * lock message.) */
    fun isHiddenNow(context: android.content.Context): Boolean =
        SectionSwitchStore.state(context, SectionKey.DAVIDSON) == SwitchState.HIDDEN

    /** Entry decision for the Davidson section, owner-aware. */
    fun entryDecision(
        state: SwitchState,
        isActivated: Boolean,
        signedInEmail: String?
    ): SectionSwitches.EntryDecision {
        if (state == SwitchState.HIDDEN) {
            return if (isOwner(signedInEmail)) {
                SectionSwitches.EntryDecision.ALLOW
            } else {
                SectionSwitches.EntryDecision.LOCKED
            }
        }
        return SectionSwitches.entryDecision(state, isActivated)
    }

    /** The three inspectable layer files of a chapter, per
     * language track. Their DISPLAY titles are never hardcoded:
     * the layer file's own `title` field is what the student
     * sees (build 1.2.57 fix). */
    const val PROBLEMS_FILE = "problems.json"
    const val EMERGENCY_FILE = "emergency.json"
    const val SKILLS_FILE = "skills.json"
    val LAYER_FILES = listOf(PROBLEMS_FILE, EMERGENCY_FILE, SKILLS_FILE)

    fun indexUrl(lang: String): String = BASE_URL + "index_" + lang + ".json"

    fun unitUrl(lang: String, unitId: String): String =
        BASE_URL + lang + "/units/" + unitId + ".json"

    fun layerUrl(lang: String, layerFile: String): String =
        BASE_URL + lang + "/" + layerFile

    /** Booklets live under the LANGUAGE track on the server
     * (`davidson/<lang>/booklets/ch<n>.pdf`) — build 1.2.57 fixes
     * the phase-0 URL that omitted the language and 404'd. */
    fun bookletUrl(lang: String, chapter: Int): String =
        BASE_URL + lang + "/booklets/ch" + chapter + ".pdf"

    /**
     * The full URL of a figure image a block references. The
     * content contract: a block's `image` is either an absolute
     * URL or a path relative to the Davidson base (the figures
     * line publishes compressed images under the base and sets
     * the field — the reader renders it when present and keeps
     * the caption-only card when absent).
     */
    fun figureUrl(image: String?): String? {
        val path = image?.trim().orEmpty()
        if (path.isBlank()) return null
        return if (path.startsWith("http://") || path.startsWith("https://")) {
            path
        } else {
            BASE_URL + path.trimStart('/')
        }
    }

    /** The content-manifest key of a figure image path (the
     * manifest's keys are relative to v1/, figure paths to
     * the Davidson base). */
    fun figureManifestKey(image: String): String =
        "davidson/" + image.trim().trimStart('/')

    /**
     * Figure freshness decision (build 1.2.59): a cached
     * figure is re-downloaded only when its manifest entry
     * proves it changed — the size differs, or the sha256
     * fingerprint differs. No entry (or an unreadable local
     * fingerprint at a matching size) keeps the cache: the
     * check must never cost more than the download it saves.
     */
    fun figureStale(cachedSize: Long, cachedHash: String?, entrySize: Long?, entryHash: String?): Boolean {
        if (entrySize == null || entryHash == null) return false
        if (cachedSize != entrySize) return true
        return cachedHash != null && cachedHash != entryHash
    }

    /**
     * Silent-revalidation decision (build 1.2.58): the cached
     * copy is replaced only when the fresh copy actually
     * differs — identical bytes keep the cache untouched, and
     * a failed fetch (null fresh) keeps it too.
     */
    fun revalidationReplaces(cached: String?, fresh: String?): Boolean =
        fresh != null && cached != fresh

    /** Bytes overload of [revalidationReplaces] (booklet, figures). */
    fun revalidationReplaces(cached: ByteArray?, fresh: ByteArray?): Boolean =
        fresh != null && (cached == null || !cached.contentEquals(fresh))

    /** Grades one in-reading check: the chosen option index
     * against the check's key (null choice/key never passes). */
    fun gradeCheck(check: DavidsonCheckDto, chosen: Int?): Boolean =
        check.key != null && chosen != null && chosen == check.key

    /** Indices (into the checks list) of the checks anchored
     * immediately after [blockIndex], in content order. */
    fun checkIndicesForBlock(checks: List<DavidsonCheckDto>, blockIndex: Int): List<Int> =
        checks.indices.filter { checks[it].afterBlock == blockIndex }

    /** Cache-relative path of one content file (the offline store
     * mirrors the server layout under its own root). */
    fun unitCachePath(lang: String, unitId: String): String =
        lang + "/units/" + unitId + ".json"

    fun bookletCachePath(lang: String, chapter: Int): String =
        lang + "/booklets/ch" + chapter + ".pdf"

    fun indexCachePath(lang: String): String = "index_" + lang + ".json"

    /** The book-box number a box block's title opens with
     * ("27.7 …" → "27.7"), or null when the title carries none. */
    fun boxNumber(title: String?): String? =
        title?.trim()?.let { BOX_NUMBER_AT_START.find(it)?.groupValues?.get(1) }

    /** A box block's title with its leading box number removed. */
    fun boxTitle(title: String?): String {
        val trimmed = title?.trim().orEmpty()
        val number = boxNumber(trimmed) ?: return trimmed
        return trimmed.removePrefix(number).trim()
    }

    /** The first book-box reference inside a text ("…Box 27.7…"
     * / "…الإطار 27.7…"), or null when the text names none. */
    fun boxRefOf(text: String?): String? {
        val source = text.orEmpty()
        val named = BOX_REF_NAMED.find(source)?.groupValues?.get(1)
        return named ?: BOX_NUMBER_ANYWHERE.find(source)?.groupValues?.get(1)
    }

    /** Percent of one progress component; -1 when the component
     * does not exist (total ≤ 0) so averages can skip it. */
    fun componentPercent(done: Int, total: Int): Int =
        if (total <= 0) -1 else done.coerceIn(0, total) * PERCENT_WHOLE / total

    /** A chapter's overall progress: the plain average of its
     * journey components' percents (components that do not exist
     * are skipped; no components at all scores 0). */
    fun chapterProgress(components: List<Pair<Int, Int>>): Int {
        val percents = components.mapNotNull { (done, total) ->
            componentPercent(done, total).takeIf { it >= 0 }
        }
        return if (percents.isEmpty()) 0 else percents.sum() / percents.size
    }

    private val BOX_NUMBER_AT_START = Regex("^(\\d+\\.\\d+)\\b")
    private val BOX_REF_NAMED = Regex("(?:Box|الإطار)\\s*(\\d+\\.\\d+)")
    private val BOX_NUMBER_ANYWHERE = Regex("(\\d+\\.\\d+)")

    /** Score of an exit test: correct answers over total, as a
     * whole percent. An empty test scores 0 and never passes. */
    fun exitScorePercent(correct: Int, total: Int): Int =
        if (total <= 0) 0 else correct * PERCENT_WHOLE / total

    fun exitPassed(correct: Int, total: Int): Boolean =
        total > 0 && exitScorePercent(correct, total) >= EXIT_PASS_PERCENT

    /** Grades one exit test: chosen option index per question
     * (null = unanswered, counts wrong) against each key. */
    fun gradeExitTest(
        questions: List<DavidsonExitQuestionDto>,
        chosen: List<Int?>
    ): Int = questions.indices.count { i ->
        val key = questions[i].key
        key != null && chosen.getOrNull(i) == key
    }

    /** Questions in one generated cumulative test (build
     * 1.2.58, proposal 11). */
    const val CUMULATIVE_SIZE = 20

    /**
     * The cumulative-test pool (build 1.2.58, proposal 11):
     * the exit-test questions of the DONE units only, in
     * track order — never a question from a chapter the
     * student has not completed, and never anything but the
     * chapters' own exit questions.
     */
    fun cumulativePool(
        units: List<DavidsonUnitDto>,
        doneUnitIds: Set<String>
    ): List<DavidsonExitQuestionDto> =
        units.filter { it.id != null && it.id in doneUnitIds }
            .flatMap { it.exitTest.orEmpty() }

    /** One generated cumulative set: a seeded shuffle of the
     * pool capped at [CUMULATIVE_SIZE]; a new seed regenerates
     * a new mix from the same pool. */
    fun cumulativeSample(
        pool: List<DavidsonExitQuestionDto>,
        seed: Long
    ): List<DavidsonExitQuestionDto> =
        pool.shuffled(kotlin.random.Random(seed)).take(CUMULATIVE_SIZE)

    private const val PERCENT_WHOLE = 100
}
