package sy.medpro.watani.ui.crossword

/**
 * الكلمات المتقاطعة (1.2.85) — domain models + the subject index.
 *
 * The boards themselves are DATA, never code: 2,800 boards
 * (100 per subject × 27 subjects + 100 mixed «منوّعة», 28,810
 * words), every word and clue taken verbatim from our own
 * sources (بنك الوطني / شرحنا / ادرس مع ميد برو / ملخصات عالية
 * العائد) by the data generator — nothing here is invented, and
 * حماة is not part of the set. The pack ships compressed in
 * assets/crossword/ (see CrosswordPack for why, and its size);
 * this file only names the subjects and their pack files.
 */

enum class CrosswordDirection { ACROSS, DOWN }

data class CellPos(val row: Int, val col: Int)

data class CrosswordWord(
    val answer: String,
    val letters: String,
    val row: Int,
    val col: Int,
    val direction: CrosswordDirection,
    val clue: String,
    val source: String,
    val ref: String,
    val kind: String
)

data class CrosswordBoard(
    val rows: Int,
    val cols: Int,
    val words: List<CrosswordWord>
)

data class CrosswordSubject(
    val id: Int,
    val name: String,
    val asset: String,
    val boardCount: Int = CrosswordSubjects.BOARDS_PER_SUBJECT
)

/** One board's saved progress (see CrosswordProgressStore). */
data class CrosswordBoardProgress(
    val entries: Map<CellPos, Char> = emptyMap(),
    val revealed: Set<CellPos> = emptySet(),
    val awardedWords: Set<Int> = emptySet(),
    val completionAwarded: Boolean = false
)

// The subject ids are the pack's own index table (subject-01…28),
// named by the asset each row points at.
@Suppress("MagicNumber")
object CrosswordSubjects {

    const val BOARDS_PER_SUBJECT = 100

    /** The mixed pack («منوّعة») — also the daily board's source. */
    const val MIXED_SUBJECT_ID = 28

    val ALL: List<CrosswordSubject> = listOf(
        CrosswordSubject(1, "الأذنية", "crossword/subject-01.json.gz"),
        CrosswordSubject(2, "الأطفال 1", "crossword/subject-02.json.gz"),
        CrosswordSubject(3, "الأطفال 2", "crossword/subject-03.json.gz"),
        CrosswordSubject(4, "التوليد", "crossword/subject-04.json.gz"),
        CrosswordSubject(5, "الجراحة البولية", "crossword/subject-05.json.gz"),
        CrosswordSubject(6, "الجراحة التجميلية", "crossword/subject-06.json.gz"),
        CrosswordSubject(7, "الجراحة العامة", "crossword/subject-07.json.gz"),
        CrosswordSubject(8, "الجراحة العصبية", "crossword/subject-08.json.gz"),
        CrosswordSubject(9, "الجراحة العظمية", "crossword/subject-09.json.gz"),
        CrosswordSubject(10, "الجلدية", "crossword/subject-10.json.gz"),
        CrosswordSubject(11, "الخمجية", "crossword/subject-11.json.gz"),
        CrosswordSubject(12, "الدموية", "crossword/subject-12.json.gz"),
        CrosswordSubject(13, "الرثوية", "crossword/subject-13.json.gz"),
        CrosswordSubject(14, "الصدرية", "crossword/subject-14.json.gz"),
        CrosswordSubject(15, "الطب النفسي", "crossword/subject-15.json.gz"),
        CrosswordSubject(16, "العصبية", "crossword/subject-16.json.gz"),
        CrosswordSubject(17, "العينية", "crossword/subject-17.json.gz"),
        CrosswordSubject(18, "الغدية والسكري", "crossword/subject-18.json.gz"),
        CrosswordSubject(19, "القلبية", "crossword/subject-19.json.gz"),
        CrosswordSubject(20, "الكلية والشوارد", "crossword/subject-20.json.gz"),
        CrosswordSubject(21, "النسائية", "crossword/subject-21.json.gz"),
        CrosswordSubject(22, "الهضمية والكبد", "crossword/subject-22.json.gz"),
        CrosswordSubject(23, "جراحة الأطفال", "crossword/subject-23.json.gz"),
        CrosswordSubject(24, "جراحة الأورام", "crossword/subject-24.json.gz"),
        CrosswordSubject(25, "جراحة الأوعية", "crossword/subject-25.json.gz"),
        CrosswordSubject(26, "جراحة الصدر", "crossword/subject-26.json.gz"),
        CrosswordSubject(27, "جراحة القلب", "crossword/subject-27.json.gz"),
        CrosswordSubject(MIXED_SUBJECT_ID, "منوّعة", "crossword/subject-28.json.gz")
    )

    fun byId(id: Int): CrosswordSubject? = ALL.firstOrNull { it.id == id }

    fun mixed(): CrosswordSubject = ALL.last()

    /** لوحة اليوم: the mixed board of the day, rotating through
     * the 100 mixed boards by day-of-year — same board for every
     * student on the same day, no server round-trip. */
    fun dailyBoardIndex(dayOfYear: Int): Int =
        ((dayOfYear - 1) % BOARDS_PER_SUBJECT + BOARDS_PER_SUBJECT) % BOARDS_PER_SUBJECT
}

/** A cell is locked when it belongs to a solved word. */
internal fun CrosswordPlayState.isLocked(cell: CellPos): Boolean =
    CrosswordEngine.wordIndexesAt(board, cell).any { it in solvedWords }
