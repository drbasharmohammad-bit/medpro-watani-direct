@file:Suppress("ReturnCount") // 1.2.85 new-feature UI/logic bundles; reviewed against detekt report.

package sy.medpro.watani.ui.crossword

import android.content.Context
import com.google.firebase.auth.FirebaseAuth

/**
 * Saved progress, local-first and per account (the same shape as
 * ToolsProgressStore): entered letters, hint-revealed cells and
 * awarded words per board, plus the game's points balance.
 * Leaving mid-board and coming back — offline included — resumes
 * exactly where the student stopped.
 */
object CrosswordProgressStore {

    private const val KEY_POINTS = "points"
    private const val KEY_STARTER_GRANTED = "starter_granted"

    private fun prefs(context: Context) =
        context.getSharedPreferences(
            FirebaseAuth.getInstance().currentUser?.uid
                ?.takeIf { it.isNotBlank() }
                ?.let { "crossword_progress_$it" } ?: "crossword_progress",
            Context.MODE_PRIVATE
        )

    private fun boardKey(subjectId: Int, boardIndex: Int, part: String) =
        "s${subjectId}b$boardIndex:$part"

    fun loadBoard(context: Context, subjectId: Int, boardIndex: Int): CrosswordBoardProgress {
        val prefs = prefs(context)
        return CrosswordBoardProgress(
            entries = CrosswordProgressCodec.decodeEntries(
                prefs.getString(boardKey(subjectId, boardIndex, "entries"), null)
            ),
            revealed = CrosswordProgressCodec.decodeCells(
                prefs.getString(boardKey(subjectId, boardIndex, "revealed"), null)
            ),
            awardedWords = CrosswordProgressCodec.decodeInts(
                prefs.getString(boardKey(subjectId, boardIndex, "awarded"), null)
            ),
            completionAwarded = prefs.getBoolean(
                boardKey(subjectId, boardIndex, "done"), false
            )
        )
    }

    fun saveBoard(
        context: Context,
        subjectId: Int,
        boardIndex: Int,
        progress: CrosswordBoardProgress
    ) {
        prefs(context).edit()
            .putString(
                boardKey(subjectId, boardIndex, "entries"),
                CrosswordProgressCodec.encodeEntries(progress.entries)
            )
            .putString(
                boardKey(subjectId, boardIndex, "revealed"),
                CrosswordProgressCodec.encodeCells(progress.revealed)
            )
            .putString(
                boardKey(subjectId, boardIndex, "awarded"),
                CrosswordProgressCodec.encodeInts(progress.awardedWords)
            )
            .putBoolean(boardKey(subjectId, boardIndex, "done"), progress.completionAwarded)
            .apply()
    }

    /** Board indexes of [subjectId] the student has completed. */
    fun completedBoards(context: Context, subjectId: Int): Set<Int> =
        boardIndexesWith(context, subjectId, ":done")

    /** Board indexes of [subjectId] started but not completed. */
    fun startedBoards(context: Context, subjectId: Int): Set<Int> =
        boardIndexesWith(context, subjectId, ":entries") - completedBoards(context, subjectId)

    private fun boardIndexesWith(context: Context, subjectId: Int, suffix: String): Set<Int> {
        val prefix = "s${subjectId}b"
        val result = mutableSetOf<Int>()
        for ((key, value) in prefs(context).all) {
            if (!key.startsWith(prefix) || !key.endsWith(suffix)) continue
            val present = when (value) {
                is Boolean -> value
                is String -> value.isNotEmpty()
                else -> false
            }
            if (present) {
                key.removePrefix(prefix).removeSuffix(suffix).toIntOrNull()
                    ?.let { result.add(it) }
            }
        }
        return result
    }

    /** Current balance; the one-time starter grant lands on the
     * first read so a first hint is never blocked at zero. */
    fun pointsBalance(context: Context): Int {
        val prefs = prefs(context)
        if (!prefs.getBoolean(KEY_STARTER_GRANTED, false)) {
            prefs.edit()
                .putBoolean(KEY_STARTER_GRANTED, true)
                .putInt(KEY_POINTS, prefs.getInt(KEY_POINTS, 0) + CrosswordScoring.STARTER_POINTS)
                .apply()
        }
        return prefs.getInt(KEY_POINTS, 0)
    }

    /** Adds [delta] (negative spends) and returns the new balance,
     * floored at zero — a balance never goes negative. */
    fun addPoints(context: Context, delta: Int): Int {
        val prefs = prefs(context)
        val next = maxOf(0, pointsBalance(context) + delta)
        prefs.edit().putInt(KEY_POINTS, next).apply()
        return next
    }
}

/** Compact text codec for the prefs values. Pure and unit-tested;
 * malformed fragments are skipped, never crash a resume. */
object CrosswordProgressCodec {

    fun encodeEntries(entries: Map<CellPos, Char>): String =
        entries.entries.joinToString(";") { "${it.key.row},${it.key.col}=${it.value}" }

    fun decodeEntries(raw: String?): Map<CellPos, Char> {
        if (raw.isNullOrEmpty()) return emptyMap()
        val result = mutableMapOf<CellPos, Char>()
        for (part in raw.split(";")) {
            val sides = part.split("=")
            if (sides.size != 2 || sides[1].length != 1) continue
            parseCell(sides[0])?.let { result[it] = sides[1][0] }
        }
        return result
    }

    fun encodeCells(cells: Set<CellPos>): String =
        cells.joinToString(";") { "${it.row},${it.col}" }

    fun decodeCells(raw: String?): Set<CellPos> {
        if (raw.isNullOrEmpty()) return emptySet()
        return raw.split(";").mapNotNull { parseCell(it) }.toSet()
    }

    fun encodeInts(values: Set<Int>): String = values.joinToString(",")

    fun decodeInts(raw: String?): Set<Int> {
        if (raw.isNullOrEmpty()) return emptySet()
        return raw.split(",").mapNotNull { it.toIntOrNull() }.toSet()
    }

    private fun parseCell(raw: String): CellPos? {
        val parts = raw.split(",")
        if (parts.size != 2) return null
        val row = parts[0].toIntOrNull() ?: return null
        val col = parts[1].toIntOrNull() ?: return null
        return CellPos(row, col)
    }
}
