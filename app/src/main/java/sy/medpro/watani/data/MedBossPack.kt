@file:Suppress("TooGenericExceptionCaught", "SwallowedException", "ReturnCount") // 1.2.109 pack parsers
package sy.medpro.watani.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * «ادرس مع MEDBOSS» (1.2.109): the whole section lives on the
 * server — nothing of its data is bundled in the APK. The app
 * downloads `medboss/index.json` (series -> books, missing-book
 * subjects as placeholders), then one book file per book
 * (topics in the book index order, each topic carrying question
 * references into the existing content files), and board
 * question files under `medboss/board/`. Publishing a new book
 * index is a server publish only; the app picks it up through
 * the manifest like every other section.
 */
object MedBossPack {
    const val INDEX_PATH = "medboss/index.json"
    const val MARKER = "ادرس مع MEDBOSS"
}

@JsonClass(generateAdapter = true)
data class MedBossCounts(
    @Json(name = "national") val national: Int = 0,
    @Json(name = "damascus") val damascus: Int = 0,
    @Json(name = "others") val others: Int = 0,
    @Json(name = "board") val board: Int = 0
) {
    val total: Int get() = national + damascus + others + board
}

@JsonClass(generateAdapter = true)
data class MedBossBookEntry(
    @Json(name = "subject") val subject: String,
    @Json(name = "file") val file: String? = null,
    @Json(name = "placeholder") val placeholder: Boolean = false,
    @Json(name = "topics_count") val topicsCount: Int = 0,
    @Json(name = "counts") val counts: MedBossCounts = MedBossCounts()
)

@JsonClass(generateAdapter = true)
data class MedBossSeries(
    @Json(name = "key") val key: String,
    @Json(name = "label") val label: String,
    @Json(name = "books") val books: List<MedBossBookEntry> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MedBossIndex(
    @Json(name = "version") val version: String? = null,
    @Json(name = "series") val series: List<MedBossSeries> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MedBossRef(
    @Json(name = "id") val id: String,
    @Json(name = "file") val file: String
)

@JsonClass(generateAdapter = true)
data class MedBossTopicRefs(
    @Json(name = "national") val national: List<MedBossRef> = emptyList(),
    @Json(name = "damascus") val damascus: List<MedBossRef> = emptyList(),
    // Universities grouped inside the topic, never mixed:
    // university name -> its questions, in the published order.
    @Json(name = "others") val others: Map<String, List<MedBossRef>> = emptyMap(),
    @Json(name = "board") val board: List<MedBossRef> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MedBossTopic(
    @Json(name = "order") val order: Int = 0,
    @Json(name = "title") val title: String,
    @Json(name = "repeat") val repeat: String? = null,
    @Json(name = "counts") val counts: MedBossCounts = MedBossCounts(),
    @Json(name = "refs") val refs: MedBossTopicRefs = MedBossTopicRefs()
)

@JsonClass(generateAdapter = true)
data class MedBossBook(
    @Json(name = "series") val series: String? = null,
    @Json(name = "subject") val subject: String? = null,
    @Json(name = "topics") val topics: List<MedBossTopic> = emptyList()
)

/** Board question files of the section: full questions by id. */
@JsonClass(generateAdapter = true)
data class MedBossBoardFile(
    @Json(name = "section") val section: String? = null,
    @Json(name = "count") val count: Int? = null,
    @Json(name = "questions") val questions: List<QuestionDto> = emptyList()
)

private val medBossMoshi = sy.medpro.watani.security.NetworkFactory.moshi

fun parseMedBossIndex(json: String): MedBossIndex? = try {
    medBossMoshi.adapter(MedBossIndex::class.java).fromJson(json)
} catch (e: Exception) {
    null
}

fun parseMedBossBook(json: String): MedBossBook? = try {
    medBossMoshi.adapter(MedBossBook::class.java).fromJson(json)
} catch (e: Exception) {
    null
}

fun parseMedBossBoard(json: String): MedBossBoardFile? = try {
    medBossMoshi.adapter(MedBossBoardFile::class.java).fromJson(json)
} catch (e: Exception) {
    null
}

/** Verification count of a medboss file (manifest count mirror):
 * index = books across both series (placeholders included),
 * book = its topics, board file = its questions. */
fun medBossFileCount(path: String, json: String): Int = when {
    path == MedBossPack.INDEX_PATH ->
        parseMedBossIndex(json)?.series?.sumOf { it.books.size }
            ?: error("ملف فهرس MEDBOSS غير صالح — أعد التحميل.")
    path.startsWith("medboss/board/") ->
        parseMedBossBoard(json)?.questions?.size
            ?: error("ملف بورد MEDBOSS غير صالح — أعد التحميل.")
    path.startsWith("medboss/") ->
        parseMedBossBook(json)?.topics?.size
            ?: error("ملف كتاب MEDBOSS غير صالح — أعد التحميل.")
    else -> error("عائلة ملف غير معروفة لهذا القسم — أعد التحميل.")
}
