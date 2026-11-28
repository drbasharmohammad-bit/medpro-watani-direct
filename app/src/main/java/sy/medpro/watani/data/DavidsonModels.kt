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
    @Json(name = "units") val units: List<DavidsonUnitSummaryDto>?
)

@JsonClass(generateAdapter = true)
data class DavidsonUnitSummaryDto(
    @Json(name = "id") val id: String?,
    @Json(name = "chapter") val chapter: Int?,
    @Json(name = "chapterTitle") val chapterTitle: String?,
    @Json(name = "bookPages") val bookPages: String?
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
    @Json(name = "terms") val terms: List<DavidsonTermDto>?
)

@JsonClass(generateAdapter = true)
data class DavidsonBlockDto(
    @Json(name = "type") val type: String?,
    @Json(name = "boxKind") val boxKind: String?,
    @Json(name = "title") val title: String?,
    @Json(name = "text") val text: String?,
    @Json(name = "rows") val rows: List<List<String>>?,
    @Json(name = "source") val source: DavidsonSourceDto?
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
    @Json(name = "unitId") val unitId: String?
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

    fun indexUrl(lang: String): String = BASE_URL + "index_" + lang + ".json"

    fun unitUrl(lang: String, unitId: String): String =
        BASE_URL + lang + "/units/" + unitId + ".json"

    fun layerUrl(lang: String, layerFile: String): String =
        BASE_URL + lang + "/" + layerFile

    fun bookletUrl(chapter: Int): String =
        BASE_URL + "booklets/ch" + chapter + ".pdf"

    /** Cache-relative path of one content file (the offline store
     * mirrors the server layout under its own root). */
    fun unitCachePath(lang: String, unitId: String): String =
        lang + "/units/" + unitId + ".json"

    fun indexCachePath(lang: String): String = "index_" + lang + ".json"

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

    private const val PERCENT_WHOLE = 100
}
