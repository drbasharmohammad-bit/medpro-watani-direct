package sy.medpro.watani.ui.crossword

import android.content.Context
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream

/**
 * The board pack: one gzip file per subject under
 * assets/crossword/, generated from the verified data set
 * (2,800 boards / 28,810 words; every word+clue verbatim from
 * our sources, with source+ref kept per word).
 *
 * Why bundled instead of the downloadable section packs: a new
 * section file is rejected by the download verifier until its
 * family is registered (SectionVerification: UNKNOWN family =
 * rejected) AND the file is published to the content manifest
 * AND added to the gateway's restricted list — three changes
 * outside this package, on the server side. Until the coordinator
 * does that registration, the pack rides in the APK compressed:
 * 2,009,354 bytes total for all 28 subjects (≈1.9 MiB, measured
 * on the generated files), loaded one subject at a time, fully
 * offline. The loader is the single seam: when the server pack
 * lands, only [loadSubject] changes its source.
 *
 * Slim keys (s/b/r/c/w/a/l/d/q/src/ref/k) keep the pack small;
 * the mapping is pinned by CrosswordPackTest.
 *
 * 1.2.87: boards re-packed into compact classic grids (same
 * 2,800 boards, same words/clues/sources verbatim, positions
 * only): average board area 257 -> 164 cells, playable share
 * ~26% -> ~40%, so the big numbered grid reads like the
 * newspaper form instead of a sparse lattice. In-progress
 * letters from the private 1.2.85/1.2.86 builds keyed by cell
 * position do not carry over; awarded words (by index) do.
 */
@JsonClass(generateAdapter = true)
data class CrosswordPackDto(
    @Json(name = "s") val subject: String?,
    @Json(name = "b") val boards: List<CrosswordBoardDto>?
)

@JsonClass(generateAdapter = true)
data class CrosswordBoardDto(
    @Json(name = "r") val rows: Int?,
    @Json(name = "c") val cols: Int?,
    @Json(name = "w") val words: List<CrosswordWordDto>?
)

@JsonClass(generateAdapter = true)
data class CrosswordWordDto(
    @Json(name = "a") val answer: String?,
    @Json(name = "l") val letters: String?,
    @Json(name = "r") val row: Int?,
    @Json(name = "c") val col: Int?,
    // 0 = أفقي, 1 = عمودي
    @Json(name = "d") val direction: Int?,
    @Json(name = "q") val clue: String?,
    @Json(name = "src") val source: String?,
    @Json(name = "ref") val ref: String?,
    @Json(name = "k") val kind: String?
)

object CrosswordPack {

    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val cache = mutableMapOf<Int, List<CrosswordBoard>>()

    /** Parses one subject pack's JSON text; null on any defect —
     * a malformed pack shows the honest «غير متاحة» state, never
     * a half board. Pure: unit-tested without Android. */
    // Catch convention (docs/CATCH_CONVENTION.md §1.1): fail-closed
    // read — parse failure yields null and the screen shows its
    // unavailable state with retry; no state is written.
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    fun parse(json: String): List<CrosswordBoard>? = try {
        val dto = moshi.adapter(CrosswordPackDto::class.java).fromJson(json)
        dto?.boards?.map { board -> board.toDomain() }
            ?.takeIf { boards -> boards.isNotEmpty() && boards.all { it.words.isNotEmpty() } }
    } catch (_: Exception) {
        null
    }

    /** Loads (and caches) a subject's 100 boards from assets.
     * Call off the main thread. */
    // Catch convention (docs/CATCH_CONVENTION.md §1.1): fail-closed
    // read — an unreadable asset yields null and the screen shows
    // its unavailable state with retry; nothing is written.
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    fun loadSubject(context: Context, subject: CrosswordSubject): List<CrosswordBoard>? {
        cache[subject.id]?.let { return it }
        val boards = try {
            // AAPT decompresses .gz assets at packaging time and
            // strips the extension, so inside the APK the file is
            // plain .json; in the repo it is .json.gz. Accept both:
            // open whichever name exists, gunzip only on gzip magic.
            val assets = context.applicationContext.assets
            val raw = try {
                assets.open(subject.asset).use { it.readBytes() }
            } catch (_: Exception) {
                assets.open(subject.asset.removeSuffix(".gz")).use { it.readBytes() }
            }
            val text = if (raw.size > 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte()) {
                GZIPInputStream(raw.inputStream()).use { gzip ->
                    val out = ByteArrayOutputStream()
                    gzip.copyTo(out)
                    out.toString(Charsets.UTF_8.name())
                }
            } else {
                raw.toString(Charsets.UTF_8)
            }
            parse(text)
        } catch (_: Exception) {
            null
        }
        if (boards != null) cache[subject.id] = boards
        return boards
    }

    private fun CrosswordBoardDto.toDomain(): CrosswordBoard = CrosswordBoard(
        rows = rows ?: 0,
        cols = cols ?: 0,
        words = words.orEmpty().map { it.toDomain() }
    )

    private fun CrosswordWordDto.toDomain(): CrosswordWord = CrosswordWord(
        answer = answer.orEmpty(),
        letters = letters.orEmpty(),
        row = row ?: 0,
        col = col ?: 0,
        direction = if (direction == 1) CrosswordDirection.DOWN else CrosswordDirection.ACROSS,
        clue = clue.orEmpty(),
        source = source.orEmpty(),
        ref = ref.orEmpty(),
        kind = kind.orEmpty()
    )
}
