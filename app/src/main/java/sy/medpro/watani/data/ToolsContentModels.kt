package sy.medpro.watani.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import java.security.MessageDigest
import sy.medpro.watani.security.NetworkFactory

/**
 * 1.2.83 — server-driven tools content (tools-content-format v1.0).
 *
 * NO case content is hard-coded in the APK: every case is a JSON
 * file under `tools/` on watani-content, listed in
 * `tools/index.json` with sha256 + size. The app syncs the index,
 * downloads only changed files, verifies each sha256, and plays
 * everything offline afterwards. Adding a case is a content
 * deploy only — no app update (format §6).
 *
 * Moshi DTOs mirror the format exactly; unknown fields are
 * ignored, so a future format 1.1 stays readable. Nullable
 * everywhere a source may omit a field — never a guessed value.
 */

// ------------------------------------------------------------------
// tools/index.json
// ------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class ToolsIndexDto(
    @Json(name = "format_version") val formatVersion: String?,
    @Json(name = "generated") val generated: String?,
    @Json(name = "tools") val tools: Map<String, ToolsIndexToolDto>?
)

@JsonClass(generateAdapter = true)
data class ToolsIndexToolDto(
    @Json(name = "title_ar") val titleAr: String?,
    @Json(name = "status") val status: String?,
    @Json(name = "version") val version: Int?,
    @Json(name = "case_count") val caseCount: Int?,
    @Json(name = "files") val files: List<ToolsIndexFileDto>?,
    @Json(name = "note") val note: String?
)

@JsonClass(generateAdapter = true)
data class ToolsIndexFileDto(
    @Json(name = "id") val id: String?,
    @Json(name = "path") val path: String?,
    @Json(name = "sha256") val sha256: String?,
    @Json(name = "size") val size: Long?
)

// ------------------------------------------------------------------
// One case (all four tools share this envelope)
// ------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class ToolSourceDto(
    @Json(name = "text") val text: String?,
    @Json(name = "title") val title: String?,
    @Json(name = "authors") val authors: String?,
    @Json(name = "publisher") val publisher: String?,
    @Json(name = "doi") val doi: String?,
    @Json(name = "url") val url: String?,
    @Json(name = "licence") val licence: String?,
    @Json(name = "rid") val rid: String?
)

@JsonClass(generateAdapter = true)
data class ToolSeriesPointDto(
    @Json(name = "label") val label: String?,
    @Json(name = "count") val count: Int?
)

@JsonClass(generateAdapter = true)
data class ToolInteractionDto(
    @Json(name = "type") val type: String?,
    @Json(name = "data_text") val dataText: String?,
    @Json(name = "series") val series: List<ToolSeriesPointDto>?,
    @Json(name = "series_complete") val seriesComplete: Boolean?,
    @Json(name = "note") val note: String?
)

@JsonClass(generateAdapter = true)
data class ToolVitalsDto(
    @Json(name = "text") val text: String?,
    @Json(name = "status") val status: String?
)

@JsonClass(generateAdapter = true)
data class ToolStepDto(
    @Json(name = "n") val n: Int?,
    @Json(name = "title") val title: String?,
    @Json(name = "evidence") val evidence: String?,
    @Json(name = "question") val question: String?,
    @Json(name = "options") val options: List<String>?,
    @Json(name = "correct_index") val correctIndex: Int?,
    @Json(name = "why") val why: String?,
    @Json(name = "points") val points: Int?,
    @Json(name = "interaction") val interaction: ToolInteractionDto?,
    @Json(name = "vitals") val vitals: ToolVitalsDto?,
    @Json(name = "deterioration_on_wrong") val deteriorationOnWrong: String?
)

@JsonClass(generateAdapter = true)
data class ToolFinalPersonDto(
    @Json(name = "who") val who: String?,
    @Json(name = "options") val options: List<String>?,
    @Json(name = "correct_index") val correctIndex: Int?,
    @Json(name = "why") val why: String?,
    @Json(name = "points") val points: Int?
)

@JsonClass(generateAdapter = true)
data class ToolFinalCardDto(
    @Json(name = "label") val label: String?,
    @Json(name = "options") val options: List<String>?,
    @Json(name = "correct_index") val correctIndex: Int?,
    @Json(name = "why") val why: String?,
    @Json(name = "points") val points: Int?,
    @Json(name = "dose_value") val doseValue: String?,
    @Json(name = "dose_note") val doseNote: String?,
    @Json(name = "dose_status") val doseStatus: String?,
    @Json(name = "dual") val dual: Boolean?,
    @Json(name = "persons") val persons: List<ToolFinalPersonDto>?
)

@JsonClass(generateAdapter = true)
data class ToolFinalDto(
    @Json(name = "cause") val cause: ToolFinalCardDto?,
    @Json(name = "manner") val manner: ToolFinalCardDto?,
    @Json(name = "weapon") val weapon: ToolFinalCardDto?,
    @Json(name = "source") val source: ToolFinalCardDto?,
    @Json(name = "route") val route: ToolFinalCardDto?,
    @Json(name = "control") val control: ToolFinalCardDto?,
    @Json(name = "poison") val poison: ToolFinalCardDto?,
    @Json(name = "antidote") val antidote: ToolFinalCardDto?,
    @Json(name = "dose") val dose: ToolFinalCardDto?
)

@JsonClass(generateAdapter = true)
data class ToolRequestDto(
    @Json(name = "age") val age: Int?,
    @Json(name = "sex") val sex: String?,
    @Json(name = "story") val story: String?,
    @Json(name = "modality") val modality: String?
)

@JsonClass(generateAdapter = true)
data class ToolImageDto(
    @Json(name = "file") val file: String?,
    @Json(name = "source_url") val sourceUrl: String?,
    @Json(name = "downloaded") val downloaded: Boolean?,
    @Json(name = "width") val width: Int?,
    @Json(name = "height") val height: Int?,
    @Json(name = "sha256") val sha256: String?
)

@JsonClass(generateAdapter = true)
data class ToolTargetDto(
    @Json(name = "description") val description: String?,
    @Json(name = "hit_zone") val hitZone: String?,
    @Json(name = "confidence") val confidence: String?,
    @Json(name = "hit_zone_status") val hitZoneStatus: String?,
    @Json(name = "x") val x: Double?,
    @Json(name = "y") val y: Double?,
    @Json(name = "r") val r: Double?
)

@JsonClass(generateAdapter = true)
data class ToolPointsDto(
    @Json(name = "tap_first") val tapFirst: Int?,
    @Json(name = "tap_second") val tapSecond: Int?,
    @Json(name = "diagnosis") val diagnosis: Int?,
    @Json(name = "max") val max: Int?
)

@JsonClass(generateAdapter = true)
data class ToolCaseImageDto(
    @Json(name = "figure") val figure: String?,
    @Json(name = "description") val description: String?,
    @Json(name = "usage") val usage: String?,
    @Json(name = "file") val file: String?,
    @Json(name = "status") val status: String?,
    @Json(name = "sha256") val sha256: String? = null,
    @Json(name = "downloaded") val downloaded: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class ToolAudioDto(
    @Json(name = "file") val file: String?,
    @Json(name = "sha256") val sha256: String?,
    @Json(name = "size") val size: Long?,
    @Json(name = "duration_sec") val durationSec: Int?,
    // Audio packs (200 cases): `file` is a pack MP3 holding 25
    // narrations back to back (Pages file limit — 200 separate
    // MP3s do not fit); this case's narration is the byte slice
    // [packOffset, packOffset+packLength) of the pack, verified
    // against `sha256` (the slice) and `packSha256` (the pack),
    // extracted once to `extractedFile` and kept offline. Absent
    // pack fields = the old separate-MP3 behaviour, unchanged.
    @Json(name = "pack_offset") val packOffset: Long? = null,
    @Json(name = "pack_length") val packLength: Long? = null,
    @Json(name = "pack_sha256") val packSha256: String? = null,
    @Json(name = "pack_size") val packSize: Long? = null,
    @Json(name = "extracted_file") val extractedFile: String? = null
)

/**
 * German-case narration index (`tools/cases_de_audio/index.json`,
 * 436 cases): each case's German narration (title + presentation)
 * is a byte slice of one of 9 bundle MP3s — same pack idea as the
 * English audio cases, because the Pages file limit leaves no
 * room for 436 separate MP3s. The bundles live under `tools/`
 * (already a restricted gateway prefix, mirror list on the
 * gateway) so they are fetched through the gateway with the
 * content token exactly like the tools content — never as open
 * Pages files. `narrationText` is the spoken German text, shown
 * as the transcript.
 */
@JsonClass(generateAdapter = true)
data class GermanAudioIndexDto(
    @Json(name = "format_version") val formatVersion: String?,
    @Json(name = "kind") val kind: String?,
    @Json(name = "count") val count: Int?,
    @Json(name = "bundles") val bundles: List<GermanAudioBundleDto>?,
    @Json(name = "cases") val cases: List<GermanAudioCaseDto>?
)

@JsonClass(generateAdapter = true)
data class GermanAudioBundleDto(
    @Json(name = "file") val file: String?,
    @Json(name = "bytes") val bytes: Long?,
    @Json(name = "sha256") val sha256: String?
)

@JsonClass(generateAdapter = true)
data class GermanAudioCaseDto(
    @Json(name = "id") val id: String?,
    @Json(name = "title") val title: String?,
    @Json(name = "duration_sec") val durationSec: Double?,
    @Json(name = "byte_length") val byteLength: Long?,
    @Json(name = "sha256") val sha256: String?,
    @Json(name = "narration_text") val narrationText: String?,
    @Json(name = "bundle") val bundle: String?,
    @Json(name = "byte_start") val byteStart: Long?
)

@JsonClass(generateAdapter = true)
data class ToolInvestigationDto(
    @Json(name = "title") val title: String?,
    @Json(name = "body") val body: String?
)

/**
 * Audio cases ship as ONE bundle file (`tools/audio_cases/cases.json`)
 * instead of one JSON per case: the watani-content Pages project is
 * at 19,957 of its 20,000-file limit, so 30 case JSONs + 30 MP3s
 * would not fit — one bundle + 30 MP3s does. The other tools keep
 * their per-case files; the repository expands a bundle into cases.
 */
@JsonClass(generateAdapter = true)
data class ToolCaseBundleDto(
    @Json(name = "format_version") val formatVersion: String?,
    @Json(name = "tool") val tool: String?,
    @Json(name = "count") val count: Int?,
    @Json(name = "cases") val cases: List<ToolCaseDto>?
)

@JsonClass(generateAdapter = true)
data class ToolCaseDto(
    @Json(name = "format_version") val formatVersion: String?,
    @Json(name = "tool") val tool: String?,
    @Json(name = "id") val id: String?,
    @Json(name = "number") val number: Int?,
    @Json(name = "slug") val slug: String?,
    @Json(name = "title") val title: String?,
    @Json(name = "intro") val intro: String?,
    @Json(name = "source") val source: ToolSourceDto?,
    @Json(name = "attribution") val attribution: String?,
    @Json(name = "content_warning") val contentWarning: String?,
    @Json(name = "steps") val steps: List<ToolStepDto>?,
    @Json(name = "final") val final: ToolFinalDto?,
    @Json(name = "reveal") val reveal: String?,
    @Json(name = "reveal_url") val revealUrl: String?,
    @Json(name = "gaps") val gaps: List<String>?,
    @Json(name = "max_points") val maxPoints: Int?,
    @Json(name = "review_status") val reviewStatus: String?,
    @Json(name = "permission_status") val permissionStatus: String?,
    @Json(name = "manner_not_asked") val mannerNotAsked: String?,
    @Json(name = "deterioration_map") val deteriorationMap: String?,
    @Json(name = "images") val images: List<ToolCaseImageDto>?,
    @Json(name = "request") val request: ToolRequestDto?,
    @Json(name = "image") val image: ToolImageDto?,
    @Json(name = "annotated_image") val annotatedImage: ToolImageDto?,
    @Json(name = "target") val target: ToolTargetDto?,
    @Json(name = "options") val options: List<String>?,
    @Json(name = "correct_index") val correctIndex: Int?,
    @Json(name = "why") val why: String?,
    @Json(name = "points") val points: ToolPointsDto?,
    @Json(name = "free_forever") val freeForever: Boolean?,
    // Lesson items (radiology reading lessons 01–07): type="lesson"
    // with a markdown-ish `body` (### headings, "- " bullets,
    // **bold**) and no options/points/target/request. Absent in
    // older content — a missing type is a playable case, as before.
    @Json(name = "type") val type: String? = null,
    @Json(name = "body") val body: String? = null,
    // Audio cases (audioCasesTool): English narration + transcript
    // + requestable investigations. Absent in older content.
    @Json(name = "specialty") val specialty: String? = null,
    @Json(name = "audio") val audio: ToolAudioDto? = null,
    @Json(name = "transcript") val transcript: String? = null,
    @Json(name = "investigations") val investigations: List<ToolInvestigationDto>? = null,
    @Json(name = "investigation_cost") val investigationCost: Int? = null
)

/** The four server-driven tools, keyed exactly as in tools/index.json. */
enum class NewToolKind(val key: String, val titleAr: String) {
    FORENSIC("forensic", "المحقّق الشرعيّ"),
    OUTBREAK("outbreak", "محقّق الأوبئة"),
    POISON("poison", "كاشف السموم"),
    RADIOLOGY("radiology", "اعثر على الآفة"),
    AUDIO_CASES("audio_cases", "حالات سريرية صوتية");

    companion object {
        fun fromKey(key: String?): NewToolKind? =
            entries.firstOrNull { it.key == key }
    }
}

/** Pure parsing + validation + sync planning for the tools content. */
/** Format helpers for the server-driven tools (tools-content-format
 * v1.0): parse, validate, score, plan a sync. One cohesive bundle —
 * the format contract lives in one place on purpose. */
@Suppress("TooManyFunctions")
object ToolsContent {

    const val INDEX_PATH = "tools/index.json"

    /** Read chunk for the streaming sha256 below. */
    private const val SHA_STREAM_BUFFER_BYTES = 64 * 1024

    const val FORMAT_VERSION = "1.0"

    /** `type` value marking a reading lesson instead of a playable case. */
    const val LESSON_TYPE = "lesson"

    /** Points per step decision (§4.3). */
    const val POINTS_PER_STEP = 10

    /** Cap for [partialSourceLine] — a short image credit, never a source. */
    const val MAX_SOURCE_LINE_CHARS = 120

    // Anything link-shaped is stripped from a source credit: the
    // student sees WHO published it, never a path back to the
    // original (no URL, no DOI, no bare domain).
    private val URL_REGEX = Regex("""(?i)\b(?:https?://|www\.)\S+""")
    private val DOI_REGEX = Regex("""(?i)\bdoi:\s*\S+|\b10\.\d{4,9}/\S+""")
    private val DOMAIN_REGEX =
        Regex("""(?i)\b[\w-]+\.(?:org|com|net|edu|gov|io)(?:/\S*)?""")
    private val CC_LICENCE_REGEX =
        Regex("""(?i)\bCC[\s-]?BY(?:[\s-]?(?:NC|ND|SA))*(?:[\s-]?\d(?:\.\d)?)?""")

    private val indexAdapter = NetworkFactory.moshi.adapter(ToolsIndexDto::class.java)
    private val caseAdapter = NetworkFactory.moshi.adapter(ToolCaseDto::class.java)
    private val bundleAdapter = NetworkFactory.moshi.adapter(ToolCaseBundleDto::class.java)
    private val germanAudioAdapter =
        NetworkFactory.moshi.adapter(GermanAudioIndexDto::class.java)

    fun parseIndex(json: String): ToolsIndexDto? =
        runCatching { indexAdapter.fromJson(json) }.getOrNull()

    fun parseCase(json: String): ToolCaseDto? =
        runCatching { caseAdapter.fromJson(json) }.getOrNull()

    /** Cases of a bundle file (audio cases), or null when [json] is not a bundle. */
    fun parseBundle(json: String): List<ToolCaseDto>? =
        runCatching { bundleAdapter.fromJson(json)?.cases }.getOrNull()
            ?.takeIf { it.isNotEmpty() }

    /** German narration index, or null when [json] is not one. */
    fun parseGermanAudioIndex(json: String): GermanAudioIndexDto? =
        runCatching { germanAudioAdapter.fromJson(json) }.getOrNull()
            ?.takeIf { !it.cases.isNullOrEmpty() }

    /**
     * One narration slice out of a pack/bundle MP3: the bytes
     * [offset, offset+length), or null when the range is invalid
     * or the slice sha256 does not match [expectedSha256] (when
     * given). Pure — unit-tested; the repository writes the
     * result atomically and keeps it offline.
     */
    fun extractPackSlice(
        pack: ByteArray,
        offset: Long,
        length: Long,
        expectedSha256: String?
    ): ByteArray? {
        val slice = if (offset < 0 || length <= 0 || offset + length > pack.size) {
            null
        } else {
            pack.copyOfRange(offset.toInt(), (offset + length).toInt())
        }
        return slice?.takeIf {
            expectedSha256 == null || sha256Hex(it) == expectedSha256
        }
    }

    fun sha256Hex(bytes: ByteArray): String =
        hexOf(MessageDigest.getInstance("SHA-256").digest(bytes))

    /** Streaming sha256: a pack/bundle file is hashed in chunks,
     * never read whole into memory. Caller owns (and closes) the
     * stream. */
    fun sha256Hex(input: java.io.InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(SHA_STREAM_BUFFER_BYTES)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return hexOf(digest.digest())
    }

    private fun hexOf(digest: ByteArray): String {
        val out = StringBuilder(digest.size * 2)
        for (b in digest) out.append(String.format(java.util.Locale.ROOT, "%02x", b))
        return out.toString()
    }

    /**
     * Which index files still need downloading: missing locally, or
     * the local sha256 differs. [localSha] maps server path ->
     * sha256 of the file on disk. Only `live` tools are synced.
     */
    fun planSync(
        remote: ToolsIndexDto,
        localSha: Map<String, String>
    ): List<ToolsIndexFileDto> {
        val wanted = mutableListOf<ToolsIndexFileDto>()
        for ((_, tool) in remote.tools.orEmpty()) {
            if (tool.status != "live") continue
            for (file in tool.files.orEmpty()) {
                val path = file.path
                val sha = file.sha256
                if (path.isNullOrBlank() || sha.isNullOrBlank()) continue
                if (localSha[path] != sha) wanted.add(file)
            }
        }
        return wanted
    }

    /** Local sha map for [planSync], from a parsed local index + disk presence. */
    fun localShaMap(
        localIndex: ToolsIndexDto?,
        existsOnDisk: (String) -> Boolean
    ): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for ((_, tool) in localIndex?.tools.orEmpty()) {
            for (file in tool.files.orEmpty()) {
                val path = file.path
                val sha = file.sha256
                if (!path.isNullOrBlank() && !sha.isNullOrBlank() && existsOnDisk(path)) {
                    map[path] = sha
                }
            }
        }
        return map
    }

    /**
     * A reading lesson (`type="lesson"`): explanatory body + image,
     * no options, points or progress. Content without a `type`
     * (everything published before lessons existed) is a case.
     */
    fun isLesson(c: ToolCaseDto): Boolean =
        c.type?.trim()?.equals(LESSON_TYPE, ignoreCase = true) == true

    /** Structural validation of one parsed case — returns error strings, empty = valid. */
    fun validateCase(c: ToolCaseDto): List<String> {
        val errors = mutableListOf<String>()
        if (c.tool.isNullOrBlank() || NewToolKind.fromKey(c.tool) == null) {
            errors.add("tool غير معروف: ${c.tool}")
        }
        if (c.id.isNullOrBlank()) errors.add("id مفقود")
        if (c.title.isNullOrBlank()) errors.add("title مفقود")
        // Lessons carry no options/points/target/request — the
        // case rules below would reject every one of them and the
        // repository would silently drop them from the list.
        if (isLesson(c)) {
            validateLesson(c, errors)
            return errors
        }
        when (c.tool) {
            "forensic", "outbreak", "poison" -> {
                if (c.maxPoints == null) errors.add("max_points مفقود")
                validateStepCase(c, errors)
            }
            // Radiology cases carry no `max_points` — their max
            // lives in the points table (`points.max`, §4.3).
            "radiology" -> {
                if (c.points?.max == null) errors.add("points.max مفقود")
                validateRadiologyCase(c, errors)
            }
            // Audio cases: steps + audio + reveal; transcript and
            // investigations are optional and never block listing.
            "audio_cases" -> {
                if (c.maxPoints == null) errors.add("max_points مفقود")
                validateAudioCase(c, errors)
            }
        }
        return errors
    }

    /**
     * A lesson needs readable text: its `body`, or the older
     * `reveal` as a fallback (the lesson screen shows reveal when
     * body is absent). The image is optional — a lesson without
     * one still reads fine, so it never blocks listing.
     */
    private fun validateLesson(c: ToolCaseDto, errors: MutableList<String>) {
        if (c.body.isNullOrBlank() && c.reveal.isNullOrBlank()) {
            errors.add("درس بلا body ولا reveal")
        }
    }

    private fun validateSteps(c: ToolCaseDto, errors: MutableList<String>): Boolean {
        val steps = c.steps
        if (steps.isNullOrEmpty()) {
            errors.add("steps فارغة")
            return false
        }
        for (step in steps) {
            val options = step.options
            if (options.isNullOrEmpty()) {
                errors.add("خطوة ${step.n}: بلا خيارات")
            } else if (step.correctIndex == null || step.correctIndex !in options.indices) {
                errors.add("خطوة ${step.n}: correct_index خارج الخيارات")
            }
            if (step.question.isNullOrBlank()) errors.add("خطوة ${step.n}: بلا سؤال")
        }
        return true
    }

    private fun validateAudioCase(c: ToolCaseDto, errors: MutableList<String>) {
        validateSteps(c, errors)
        if (c.audio?.file.isNullOrBlank()) errors.add("ملف الصوت مفقود")
        if (c.reveal.isNullOrBlank()) errors.add("reveal مفقود")
    }

    private fun validateStepCase(c: ToolCaseDto, errors: MutableList<String>) {
        if (!validateSteps(c, errors)) return
        val final = c.final
        if (final == null) {
            errors.add("final مفقود")
            return
        }
        val cards = listOfNotNull(
            final.cause, final.manner, final.weapon,
            final.source, final.route, final.control,
            final.poison, final.antidote, final.dose
        )
        if (cards.isEmpty()) errors.add("final بلا بطاقات")
        for (card in cards) validateFinalCard(card, errors)
        if (c.reveal.isNullOrBlank()) errors.add("reveal مفقود")
    }

    private fun validateFinalCard(card: ToolFinalCardDto, errors: MutableList<String>) {
        if (card.dual == true) {
            val persons = card.persons
            if (persons.isNullOrEmpty()) {
                errors.add("بطاقة مزدوجة بلا أشخاص: ${card.label}")
                return
            }
            for (person in persons) {
                val options = person.options
                if (options.isNullOrEmpty() || person.correctIndex == null ||
                    person.correctIndex !in options.indices
                ) {
                    errors.add("بطاقة مزدوجة (${person.who}): خيارات/إجابة غير صالحة")
                }
            }
            return
        }
        val options = card.options
        if (options.isNullOrEmpty()) {
            errors.add("بطاقة نهائية بلا خيارات: ${card.label}")
        } else if (card.correctIndex == null || card.correctIndex !in options.indices) {
            errors.add("بطاقة نهائية (${card.label}): correct_index خارج الخيارات")
        }
    }

    private fun validateRadiologyCase(c: ToolCaseDto, errors: MutableList<String>) {
        val options = c.options
        if (options.isNullOrEmpty()) {
            errors.add("خيارات التشخيص فارغة")
        } else if (c.correctIndex == null || c.correctIndex !in options.indices) {
            errors.add("correct_index خارج خيارات التشخيص")
        }
        if (c.image?.file.isNullOrBlank()) errors.add("ملف الصورة مفقود")
        if (c.target == null) errors.add("target مفقود")
        if (c.request == null) errors.add("request مفقود")
        if (c.reveal.isNullOrBlank()) errors.add("reveal مفقود")
    }

    /**
     * Expected max points from the format rules (§4.3), or null
     * when the shape is unknown. A mismatch against the file's
     * `max_points` means the content — not the player — is wrong.
     */
    fun expectedMaxPoints(c: ToolCaseDto): Int? {
        // Lessons are read, not scored — always zero, whatever
        // stale points fields a lesson file might still carry.
        if (isLesson(c)) return 0
        return when (c.tool) {
            "forensic", "outbreak", "poison" -> {
                val final = c.final
                val steps = c.steps?.size
                if (final == null || steps == null) {
                    null
                } else {
                    val cards = listOfNotNull(
                        final.cause, final.manner, final.weapon,
                        final.source, final.route, final.control,
                        final.poison, final.antidote, final.dose
                    )
                    var total = steps * POINTS_PER_STEP
                    for (card in cards) total += card.points ?: 0
                    total
                }
            }
            // Radiology has no `final` envelope — its max comes
            // from the points table (tap_first + diagnosis, §4.3).
            "radiology" -> c.points?.max
            // Audio: one scored question (100), minus the per-
            // investigation cost at play time — max is the step sum.
            "audio_cases" -> c.steps?.sumOf { it.points ?: 0 }
            else -> null
        }
    }

    /**
     * Student-facing credit line. Owner order 2026-12-11: NO
     * source details in student text for any tool — the only
     * exception is the old radiology CC images, credited as
     * «الصورة: [author] — [licence]» with nothing else (no
     * publisher, title, URL or DOI). Every other tool, and
     * radiology items without an author, get null.
     */
    fun partialSourceLine(c: ToolCaseDto): String? {
        val author = if (c.tool == "radiology") {
            cleanSourcePart(c.source?.authors)
        } else {
            null
        }
        return author?.let {
            capSourceLine(listOfNotNull(it, licenceName(c.source?.licence)))
        }
    }

    /** Join credit parts under the cap, truncating the head — never the licence. */
    private fun capSourceLine(parts: List<String>): String {
        val prefix = "الصورة: "
        val licence = parts.last().takeIf { parts.size > 1 }
        val head = parts.first()
        val suffix = licence?.let { " — $it" }.orEmpty()
        val budget = MAX_SOURCE_LINE_CHARS - prefix.length - suffix.length
        val shownHead = if (head.length <= budget) {
            head
        } else {
            head.take((budget - 1).coerceAtLeast(0)).trimEnd() + "…"
        }
        return (prefix + shownHead + suffix).take(MAX_SOURCE_LINE_CHARS)
    }

    /** Licence as a short name only («CC-BY 4.0», «ملكية عامة») — never a link. */
    private fun licenceName(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        val cc = CC_LICENCE_REGEX.find(text)?.value
        return when {
            text.isBlank() -> null
            text.contains("public domain", ignoreCase = true) ||
                text.contains("ملكية عامة") -> "ملكية عامة"
            cc != null -> {
                // «CC BY-NC-SA 3.0» -> «CC-BY-NC-SA 3.0» (version keeps its space).
                val version = Regex("""\d(?:\.\d)?$""").find(cc)?.value
                val name = cc.removeSuffix(version.orEmpty())
                    .trim().uppercase().replace(Regex("""[\s-]+"""), "-")
                listOfNotNull(name, version).joinToString(" ")
            }
            else -> cleanSourcePart(text)
        }
    }

    /** One credit component with every link-shaped substring removed. */
    private fun cleanSourcePart(raw: String?): String? {
        val cleaned = raw.orEmpty()
            .replace(URL_REGEX, " ")
            .replace(DOI_REGEX, " ")
            .replace(DOMAIN_REGEX, " ")
            .replace("()", " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', ',', ';', ':', '-', '—', '(', ')', '[', ']')
        return cleaned.ifBlank { null }
    }

    // Organ keywords for [radiologyCategoryLabel], first match
    // wins — specific organs before the broad chest/abdomen ones.
    private val RADIOLOGY_CATEGORY_KEYWORDS = listOf(
        "أوعية رئوية" to "صورة أوعية رئوية",
        "دماغ" to "صورة دماغ",
        "وجه" to "صورة وجه",
        "حجاج" to "صورة وجه",
        "فكين" to "صورة وجه",
        "رقبة" to "صورة رقبة",
        "رقبي" to "صورة رقبة",
        "قطني" to "صورة قطنية",
        "صدر" to "صورة صدر",
        "بطن" to "صورة بطن",
        "حوض" to "صورة حوض",
        "كتف" to "صورة كتف",
        "ترقوة" to "صورة ترقوة",
        "ساعد" to "صورة ساعد",
        "مرفق" to "صورة مرفق",
        "رسغ" to "صورة رسغ",
        "إبهام" to "صورة إبهام",
        "يد" to "صورة يد",
        "ورك" to "صورة ورك",
        "ركبة" to "صورة ركبة",
        "كاحل" to "صورة كاحل",
        "قدم" to "صورة قدم",
        "ساق" to "صورة ساق"
    )

    /**
     * Safe organ/category label for a radiology case, derived
     * from the request modality by keyword whitelist only. The
     * raw modality is never shown in a list: some modalities
     * name the finding itself («…علامة الشريان عالي الكثافة +
     * الاحتشاء»), which would give the diagnosis away.
     */
    fun radiologyCategoryLabel(modality: String?): String {
        val text = modality.orEmpty()
        val chest = "صدر" in text
        val abdomen = "بطن" in text
        val pelvis = "حوض" in text
        return when {
            chest && abdomen -> "صورة صدر وبطن"
            abdomen && pelvis -> "صورة بطن وحوض"
            else -> RADIOLOGY_CATEGORY_KEYWORDS
                .firstOrNull { it.first in text }?.second ?: "حالة أشعة"
        }
    }

    /**
     * Headline of one case in a tool's case list — file
     * category only, never the case title or intro. Content
     * titles name the answer (radiology: the diagnosis itself,
     * poison: the poison, forensic: cause/manner), so showing
     * them in the list gives the answer before the case is even
     * opened (owner report 2026-12-18). The title stays inside
     * the reveal/mistakes flow, after answering. This function
     * deliberately never receives the title or intro, so no
     * future content can leak through the list.
     */
    fun caseListHeadline(tool: NewToolKind, modality: String?): String =
        when (tool) {
            NewToolKind.RADIOLOGY -> radiologyCategoryLabel(modality)
            NewToolKind.FORENSIC -> "ملف قضية شرعية"
            NewToolKind.OUTBREAK -> "ملف تفشٍّ وبائي"
            NewToolKind.POISON -> "ملف حالة تسمم"
            NewToolKind.AUDIO_CASES -> "حالة سريرية صوتية"
        }

    /** A radiology hit zone is scorable only once pinned (x/y/r present). */
    fun radiologyHitZonePinned(c: ToolCaseDto): Boolean {
        val t = c.target ?: return false
        return t.x != null && t.y != null && t.r != null &&
            t.hitZoneStatus == "pinned"
    }
}
