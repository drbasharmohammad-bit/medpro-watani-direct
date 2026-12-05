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
    @Json(name = "approxSizeKB") val approxSizeKB: Int?,
    /** Index v2 (build 1.2.60): the book's own sections, each
     * holding its chapters. Absent on the published v1 index —
     * [DavidsonAccess.chaptersOf] then synthesises the single
     * chapter from the flat fields above, so nothing already
     * published breaks. */
    @Json(name = "sections") val sections: List<DavidsonSectionDto>? = null
)

/** One book section of index v2 (SPEC §6): a system/specialty
 * grouping (e.g. Neurology) holding its chapters in book
 * order. Titles are in the index file's own language. */
@JsonClass(generateAdapter = true)
data class DavidsonSectionDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "title") val title: String? = null,
    @Json(name = "chapters") val chapters: List<DavidsonChapterDto>? = null
)

/** One chapter inside a v2 section: the v1 index's chapter
 * fields, relocated — its units, its layer files, its
 * booklet. */
@JsonClass(generateAdapter = true)
data class DavidsonChapterDto(
    @Json(name = "track") val track: String? = null,
    @Json(name = "chapter") val chapter: Int? = null,
    @Json(name = "chapterTitle") val chapterTitle: String? = null,
    @Json(name = "bookPages") val bookPages: String? = null,
    @Json(name = "units") val units: List<DavidsonUnitSummaryDto>? = null,
    @Json(name = "layers") val layers: Map<String, String>? = null,
    @Json(name = "booklet") val booklet: String? = null,
    @Json(name = "approxSizeKB") val approxSizeKB: Int? = null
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
    @Json(name = "terms") val termsCount: Int?,
    /** The unit's content file, as the pipeline lists it
     * (informational — loads build the URL from the id). */
    @Json(name = "file") val file: String? = null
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
    @Json(name = "box") val box: String? = null,
    /** The chapter this item belongs to (production contract,
     * SPEC §4): layer files accumulate every chapter's items,
     * and the chapter screens filter by it. Absent on the
     * single-chapter sample files — the layer file's own
     * `chapter` then applies to all its items. */
    @Json(name = "chapter") val chapter: Int? = null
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

    // 1.2.70 C8: derived from the single host source.
    const val BASE_URL = AppEndpoints.CONTENT_V1_URL + "davidson/"

    /** The published content manifest (build 1.2.59): per-path
     * size + sha256[:16] for every content file — the cheap
     * freshness truth the figure revalidation checks against
     * instead of re-downloading whole images on every open. */
    const val CONTENT_MANIFEST_URL = AppEndpoints.CONTENT_V1_URL + "manifest.json"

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

    /** The content-manifest key of a Davidson-base-relative
     * path (the manifest's keys are relative to v1/, content
     * paths to the Davidson base). */
    fun manifestKey(baseRelativePath: String): String =
        "davidson/" + baseRelativePath.trim().trimStart('/')

    /**
     * First-download verification (1.2.70 D2): the streamed bytes
     * may be installed only when they match the content manifest's
     * declared size + sha256[:16] for the file; with no manifest
     * entry, a known Content-Length must match exactly; with
     * neither, any non-empty body passes (the caller's own parse /
     * fingerprint store remains the second line of defence).
     */
    fun downloadMatchesManifest(
        written: Long,
        sha256Prefix16: String?,
        entrySize: Long?,
        entryHash: String?,
        contentLength: Long
    ): Boolean = when {
        written <= 0L -> false
        entrySize != null && entryHash != null ->
            written == entrySize && sha256Prefix16 != null && sha256Prefix16 == entryHash
        entrySize != null -> written == entrySize
        contentLength > 0L -> written == contentLength
        else -> true
    }

    /** The content-manifest key of a figure image path. */
    fun figureManifestKey(image: String): String = manifestKey(image)

    /**
     * Figure freshness decision (build 1.2.59): a cached
     * figure is re-downloaded only when its manifest entry
     * proves it changed — the size differs, or the sha256
     * fingerprint differs. No entry (or an unreadable local
     * fingerprint at a matching size) keeps the cache: the
     * check must never cost more than the download it saves.
     */
    fun figureStale(cachedSize: Long, cachedHash: String?, entrySize: Long?, entryHash: String?): Boolean =
        fileStale(cachedSize, cachedHash, entrySize, entryHash)

    /**
     * The same freshness decision for ANY content file (build
     * 1.2.60 — PERF_LOG §5.5 extended from figures to the
     * track's text files and booklets): revalidation compares
     * the cached copy's size + sha256[:16] against the content
     * manifest instead of re-downloading the file whole on
     * every open. No manifest entry keeps the cache.
     */
    fun fileStale(cachedSize: Long, cachedHash: String?, entrySize: Long?, entryHash: String?): Boolean = when {
        entrySize == null || entryHash == null -> false
        cachedSize != entrySize -> true
        else -> cachedHash != null && cachedHash != entryHash
    }

    /**
     * The chapters of an index (build 1.2.60, SPEC §6): a v2
     * index lists them inside its sections, in book order; a
     * v1 index (everything published before the flip) yields
     * exactly one chapter synthesised from its flat chapter
     * fields — so the course map renders both shapes and no
     * published content breaks.
     */
    fun chaptersOf(index: DavidsonIndexDto): List<DavidsonChapterDto> {
        val fromSections = index.sections.orEmpty().flatMap { it.chapters.orEmpty() }
        val firstUnit = index.units.orEmpty().firstOrNull()
        return when {
            fromSections.isNotEmpty() -> fromSections
            index.units.isNullOrEmpty() && index.chapter == null -> emptyList()
            else -> listOf(
                DavidsonChapterDto(
                    track = index.track,
                    chapter = index.chapter ?: firstUnit?.chapter,
                    chapterTitle = index.chapterTitle ?: firstUnit?.chapterTitle,
                    bookPages = index.bookPages ?: firstUnit?.bookPages,
                    units = index.units,
                    layers = index.layers,
                    booklet = index.booklet,
                    approxSizeKB = index.approxSizeKB
                )
            )
        }
    }

    /** Every unit summary of an index, across all its
     * chapters, in book order (v1: the flat list itself). */
    fun unitsOf(index: DavidsonIndexDto): List<DavidsonUnitSummaryDto> =
        chaptersOf(index).flatMap { it.units.orEmpty() }

    /** One chapter of an index by its book number. */
    fun chapterByNumber(index: DavidsonIndexDto, chapter: Int): DavidsonChapterDto? =
        chaptersOf(index).firstOrNull { it.chapter == chapter }

    /** The chapter a layer item belongs to: its own `chapter`
     * when the content sets it, else the layer file's chapter
     * (the v1 single-chapter layer files carry no per-item
     * chapter). */
    fun itemChapter(item: DavidsonLayerItemDto, layerChapter: Int?): Int? =
        item.chapter ?: layerChapter

    /**
     * One chapter's items of a layer file (build 1.2.60, SPEC
     * §4), each paired with its GLOBAL index in the file:
     * progress (seen items, drill assessments) is recorded by
     * global index, so filtering must never renumber. A null
     * [chapter] keeps the whole file — the legacy unfiltered
     * view the resume path still uses.
     */
    fun layerItemsForChapter(
        layer: DavidsonLayerDto,
        chapter: Int?
    ): List<IndexedValue<DavidsonLayerItemDto>> {
        val items = layer.items.orEmpty()
        return when (chapter) {
            null -> items.withIndex().toList()
            else -> items.withIndex().filter { itemChapter(it.value, layer.chapter) == chapter }
        }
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

/**
 * Build 1.2.73 (private update) — one Davidson-style course
 * track's fixed wiring: its content base, its offline cache
 * root, its progress prefs, its languages and which of the
 * Davidson extras it carries. The Davidson track is the
 * original (two languages, layers, booklets, cumulative
 * test); the Wadih track is Arabic-only, with no layer files
 * and no booklets — the store and the screens read these
 * flags instead of assuming the Davidson shape, so a track
 * without layers or booklets renders without ever touching
 * a URL that does not exist.
 *
 * The Wadih content lives under `v1/wadih/` on the same
 * content host ([AppEndpoints.CONTENT_V1_URL]), so the track
 * points at the test host in the private build and at the
 * live host in production with no hardcoded host anywhere.
 */
data class DavTrack(
    val id: String,
    val baseUrl: String,
    val rootDirName: String,
    val prefsName: String,
    val progressKeyPrefix: String,
    val langs: List<String>,
    val defaultLang: String,
    val titleAr: String,
    val titleEn: String,
    /** The chapter layer files (problems / emergency /
     * skills) exist for this track. Wadih has none. */
    val hasLayers: Boolean,
    /** A booklet PDF per chapter exists for this track.
     * Wadih has none. */
    val hasBooklets: Boolean,
    /** The generated cumulative test (exit questions of
     * done units) is offered for this track. Not ordered
     * for Wadih. */
    val hasCumulative: Boolean
) {
    /** The track's display title in [lang]'s language. */
    fun title(lang: String): String =
        if (lang == DavidsonAccess.LANG_AR) titleAr else titleEn

    fun indexUrl(lang: String): String = baseUrl + "index_" + lang + ".json"

    fun unitUrl(lang: String, unitId: String): String =
        baseUrl + lang + "/units/" + unitId + ".json"

    fun layerUrl(lang: String, layerFile: String): String =
        baseUrl + lang + "/" + layerFile

    fun bookletUrl(lang: String, chapter: Int): String =
        baseUrl + lang + "/booklets/ch" + chapter + ".pdf"

    /**
     * The full URL of a figure image a block references —
     * the same contract as [DavidsonAccess.figureUrl]: an
     * absolute URL passes through, a base-relative path
     * (Wadih blocks carry e.g. `figs/ch12/fig-12-01.webp`)
     * resolves against this track's base.
     */
    fun figureUrl(image: String?): String? {
        val path = image?.trim().orEmpty()
        if (path.isBlank()) return null
        return if (path.startsWith("http://") || path.startsWith("https://")) {
            path
        } else {
            baseUrl + path.trimStart('/')
        }
    }

    /** The content-manifest key of a track-base-relative
     * path (the manifest's keys are relative to v1/). */
    fun manifestKey(baseRelativePath: String): String =
        id + "/" + baseRelativePath.trim().trimStart('/')

    /** The content-manifest key of a figure image path. */
    fun figureManifestKey(image: String): String = manifestKey(image)

    /** Cache-relative path of one content file (the offline
     * store mirrors the server layout under its own root). */
    fun unitCachePath(lang: String, unitId: String): String =
        lang + "/units/" + unitId + ".json"

    fun bookletCachePath(lang: String, chapter: Int): String =
        lang + "/booklets/ch" + chapter + ".pdf"

    fun indexCachePath(lang: String): String = "index_" + lang + ".json"

    companion object {
        val DAVIDSON = DavTrack(
            id = "davidson",
            baseUrl = DavidsonAccess.BASE_URL,
            rootDirName = "davidson",
            prefsName = "davidson_progress",
            progressKeyPrefix = "davidson",
            langs = listOf(DavidsonAccess.LANG_EN, DavidsonAccess.LANG_AR),
            defaultLang = DavidsonAccess.LANG_AR,
            titleAr = "دافيدسون — العربية",
            titleEn = "Davidson — English",
            hasLayers = true,
            hasBooklets = true,
            hasCumulative = true
        )

        /** «الواضح في طب الأطفال» — the Arabic Illustrated
         * Textbook of Paediatrics, 5th ed: 31 chapters, 250
         * units, Arabic only, figures inside the units,
         * no layers, no booklets, no cumulative test. */
        val WADIH = DavTrack(
            id = "wadih",
            baseUrl = AppEndpoints.CONTENT_V1_URL_EFFECTIVE + "wadih/",
            rootDirName = "wadih",
            prefsName = "wadih_progress",
            progressKeyPrefix = "wadih",
            langs = listOf(DavidsonAccess.LANG_AR),
            defaultLang = DavidsonAccess.LANG_AR,
            titleAr = "الواضح في طب الأطفال",
            titleEn = "الواضح في طب الأطفال",
            hasLayers = false,
            hasBooklets = false,
            hasCumulative = false
        )
    }
}

/**
 * Build 1.2.73 (private update) — Wadih access rules,
 * mirroring [DavidsonAccess] exactly: the same owner
 * account, the same owner-only HIDDEN visibility, the same
 * entry decision, the same URL contract — only the track
 * ([DavTrack.WADIH]) and the section key differ. The Wadih
 * index and units use the identical Davidson schema, so the
 * Davidson DTOs parse them with no new DTOs.
 */
object WadihAccess {

    /** The owner's sign-in email — the ONLY account that sees
     * the section while its switch is HIDDEN (same account
     * as Davidson). */
    const val OWNER_EMAIL = DavidsonAccess.OWNER_EMAIL

    /** Content base: `v1/wadih/` on the single content host —
     * the test host in the private build, the live host in
     * production. */
    val BASE_URL: String get() = DavTrack.WADIH.baseUrl

    fun isOwner(signedInEmail: String?): Boolean =
        DavidsonAccess.isOwner(signedInEmail)

    /**
     * Does the Wadih entry exist for this user at all? In the
     * HIDDEN state only the owner sees it; in every other state
     * the section exists for everyone.
     */
    fun isVisible(state: SwitchState, signedInEmail: String?): Boolean =
        state != SwitchState.HIDDEN || isOwner(signedInEmail)

    /** The live gate decision at the app's tab entry: the stored
     * switch state + the live activation + the signed-in email. */
    fun gateDecision(
        context: android.content.Context,
        isActivated: Boolean
    ): SectionSwitches.EntryDecision = entryDecision(
        SectionSwitchStore.state(context, SectionKey.WADIH),
        isActivated,
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
    )

    /** Is the live switch state HIDDEN right now? (The entry
     * point needs it to refuse silently instead of showing the
     * lock message.) */
    fun isHiddenNow(context: android.content.Context): Boolean =
        SectionSwitchStore.state(context, SectionKey.WADIH) == SwitchState.HIDDEN

    /** Entry decision for the Wadih section, owner-aware. */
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

    fun indexUrl(lang: String): String = DavTrack.WADIH.indexUrl(lang)

    fun unitUrl(lang: String, unitId: String): String =
        DavTrack.WADIH.unitUrl(lang, unitId)

    /** The full URL of a figure image a Wadih block
     * references (base-relative `figs/chNN/…` paths resolve
     * against the Wadih base). */
    fun figureUrl(image: String?): String? = DavTrack.WADIH.figureUrl(image)

    /** The content-manifest key of a Wadih-base-relative
     * path. */
    fun manifestKey(baseRelativePath: String): String =
        DavTrack.WADIH.manifestKey(baseRelativePath)

    /** The content-manifest key of a figure image path. */
    fun figureManifestKey(image: String): String =
        DavTrack.WADIH.figureManifestKey(image)

    /** Cache-relative path of one unit file. */
    fun unitCachePath(lang: String, unitId: String): String =
        DavTrack.WADIH.unitCachePath(lang, unitId)

    fun indexCachePath(lang: String): String =
        DavTrack.WADIH.indexCachePath(lang)
}
