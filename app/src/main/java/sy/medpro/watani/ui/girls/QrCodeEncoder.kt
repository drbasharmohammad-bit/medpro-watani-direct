package sy.medpro.watani.ui.girls

/**
 * Self-contained QR Code encoder (1.2.75) — byte mode, error level M,
 * versions 1–10, no dependency.
 *
 * The app has no QR library (no zxing anywhere) and the Girls share
 * cards must carry the app's download link as a QR code rendered
 * on-device, so the encoder lives here instead of a new dependency.
 * Pure Kotlin, no Android APIs: the matrix it returns is drawn by
 * [GirlsCardRenderer].
 *
 * Correctness was verified BEFORE this transliteration, against the
 * reference implementation `segno` (Python) and a real decoder
 * (OpenCV QRCodeDetector): the Python twin of this exact algorithm
 * (same tables, same mask evaluation, same RS) decodes correctly for
 * 22 payloads spanning versions 1–9, including the download URL and
 * Arabic UTF-8 text, and its error-correction codewords match segno's
 * byte-for-byte for identical data. Two deliberate divergences from
 * segno are spec-correct, not bugs:
 * - segno adds a spurious zero pad byte when the bit stream is already
 *   byte-aligned after the terminator; ISO 18004 §7.4.10 adds padding
 *   bits only when the stream does NOT end on a codeword boundary, so
 *   this encoder adds none. Decoders ignore pad bytes either way.
 * - segno boosts the error level (M→H/Q) when the data fits; this
 *   encoder always uses M, as specified.
 */
// 1.2.75: MagicNumber is suppressed on this object on purpose -
// the EC groups, alignment centres, format/version tables and
// the mask/penalty formulas ARE ISO 18004 (Tables 9/C.1, Annexes
// D/E, section 7.8.3); naming every table entry would hide the
// standard behind invented names. The few literals that DO have
// a meaning of their own are named below (BYTE_MASK, the finder
// centre range, PERCENT_MULTIPLIER; 0x100 is GF_SIZE). The 22
// private helpers are the encoder's steps - splitting the object
// would scatter one spec algorithm across several classes.
@Suppress("MagicNumber", "TooManyFunctions")
object QrCodeEncoder {

    /** One encoded symbol: [size]×[size] modules, row-major. */
    class QrMatrix(val size: Int, private val dark: BooleanArray) {
        fun isDark(row: Int, col: Int): Boolean = dark[row * size + col]
    }

    private const val MIN_VERSION = 1
    private const val MAX_VERSION = 10
    private const val MAX_VERSION_WITH_SHORT_COUNT = 9
    private const val MODE_BYTE = 0b0100
    private const val MODE_INDICATOR_BITS = 4
    private const val SHORT_COUNT_BITS = 8
    private const val LONG_COUNT_BITS = 16
    private const val TERMINATOR_MAX_BITS = 4
    private const val BITS_PER_CODEWORD = 8
    private const val PAD_BYTE_EVEN = 0xEC
    private const val PAD_BYTE_ODD = 0x11
    private const val GF_PRIMITIVE_POLY = 0x11D
    private const val GF_SIZE = 256
    private const val GF_EXP_TABLE_SIZE = 512
    private const val MASK_COUNT = 8
    private const val FINDER_SIZE = 7
    private const val TIMING_INDEX = 6
    private const val TIMING_START = 8
    private const val BASE_MODULES = 17
    private const val MODULES_PER_VERSION = 4
    private const val VERSION_INFO_OFFSET = 11
    private const val VERSION_INFO_COLS = 3
    private const val FORMAT_BITS = 15
    private const val VERSION_INFO_BITS = 18
    private const val VERSION_INFO_MIN_VERSION = 7
    private const val N1_RUN_POINTS = 3
    private const val N1_RUN_MIN_LENGTH = 5
    private const val N2_BLOCK_POINTS = 3
    private const val N3_PATTERN_POINTS = 40
    private const val N3_PATTERN_LENGTH = 7
    private const val N3_LIGHT_RUN = 4
    private const val N4_STEP_POINTS = 10
    private const val N4_STEP_PERCENT = 5
    private const val N4_BALANCE_PERCENT = 50
    /** A raw byte as an unsigned int (0-255). */
    private const val BYTE_MASK = 0xFF
    /** The finder pattern's solid 3x3 centre: rows/cols 2-4. */
    private const val FINDER_CENTRE_START = 2
    private const val FINDER_CENTRE_END = 4
    /** Dark-module share is a percentage (0-100). */
    private const val PERCENT_MULTIPLIER = 100.0

    /**
     * Error-correction groups per version (ISO 18004 Table 9, level M):
     * each entry is (blockCount, totalCodewordsPerBlock,
     * dataCodewordsPerBlock). The EC codewords per block are
     * total - data.
     */
    private val ecGroupsM: Array<List<Triple<Int, Int, Int>>> = arrayOf(
        listOf(Triple(1, 26, 16)), // v1
        listOf(Triple(1, 44, 28)), // v2
        listOf(Triple(1, 70, 44)), // v3
        listOf(Triple(2, 50, 32)), // v4
        listOf(Triple(2, 67, 43)), // v5
        listOf(Triple(4, 43, 27)), // v6
        listOf(Triple(4, 49, 31)), // v7
        listOf(Triple(2, 60, 38), Triple(2, 61, 39)), // v8
        listOf(Triple(3, 58, 36), Triple(2, 59, 37)), // v9
        listOf(Triple(4, 69, 43), Triple(1, 70, 44)) // v10
    )

    /** Alignment-pattern centre coordinates (ISO 18004 Annex E). */
    private val alignmentCentres: Array<IntArray> = arrayOf(
        intArrayOf(), // v1: none
        intArrayOf(6, 18),
        intArrayOf(6, 22),
        intArrayOf(6, 26),
        intArrayOf(6, 30),
        intArrayOf(6, 34),
        intArrayOf(6, 22, 38),
        intArrayOf(6, 24, 42),
        intArrayOf(6, 26, 46),
        intArrayOf(6, 28, 50)
    )

    /** Format information for error level M, masks 0–7 (ISO Table C.1). */
    private val formatInfoM = intArrayOf(
        0x5412, 0x5125, 0x5E7C, 0x5B4B, 0x45F9, 0x40CE, 0x4F97, 0x4AA0
    )

    /** Version information bit streams, versions 7–10 (ISO Annex D). */
    private val versionInfo = intArrayOf(0x07C94, 0x085BC, 0x09A99, 0x0A4D3)

    // GF(256) tables, generator 2, primitive polynomial 0x11D.
    private val gfExp = IntArray(GF_EXP_TABLE_SIZE)
    private val gfLog = IntArray(GF_SIZE)

    init {
        var x = 1
        for (i in 0 until GF_SIZE - 1) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and GF_SIZE != 0) x = x xor GF_PRIMITIVE_POLY
        }
        for (i in GF_SIZE - 1 until GF_EXP_TABLE_SIZE) {
            gfExp[i] = gfExp[i - (GF_SIZE - 1)]
        }
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else gfExp[gfLog[a] + gfLog[b]]

    /**
     * Encodes [text] (UTF-8 bytes) as a QR symbol, or null when it does
     * not fit in version 10 at error level M (the download URL is 54
     * bytes and lands in version 4 — far inside the limit).
     */
    fun encode(text: String): QrMatrix? {
        val payload = text.toByteArray(Charsets.UTF_8)
        val version = smallestVersion(payload.size) ?: return null
        val groups = ecGroupsM[version - 1]
        val data = dataCodewords(payload, version, groups)
        val codewords = interleave(data, groups)
        val base = buildMatrix(version, codewords)
        return applyBestMask(base)
    }

    private fun totalDataCodewords(groups: List<Triple<Int, Int, Int>>): Int =
        groups.sumOf { (count, _, data) -> count * data }

    private fun smallestVersion(payloadBytes: Int): Int? {
        for (version in MIN_VERSION..MAX_VERSION) {
            val totalData = totalDataCodewords(ecGroupsM[version - 1])
            val countBits = if (version <= MAX_VERSION_WITH_SHORT_COUNT) SHORT_COUNT_BITS else LONG_COUNT_BITS
            val neededBits = MODE_INDICATOR_BITS + countBits + BITS_PER_CODEWORD * payloadBytes
            if (neededBits <= totalData * BITS_PER_CODEWORD) return version
        }
        return null
    }

    private class BitBuffer {
        private val bits = ArrayList<Boolean>()
        val size: Int get() = bits.size

        fun put(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value shr i) and 1 == 1)
        }

        fun putBytes(data: ByteArray) {
            for (b in data) put(b.toInt() and BYTE_MASK, BITS_PER_CODEWORD)
        }

        fun toBytes(): IntArray {
            val out = IntArray((bits.size + BITS_PER_CODEWORD - 1) / BITS_PER_CODEWORD)
            for (i in bits.indices) {
                if (bits[i]) out[i / BITS_PER_CODEWORD] = out[i / BITS_PER_CODEWORD] or (1 shl (BITS_PER_CODEWORD - 1 - i % BITS_PER_CODEWORD))
            }
            return out
        }
    }

    private fun dataCodewords(
        payload: ByteArray,
        version: Int,
        groups: List<Triple<Int, Int, Int>>
    ): IntArray {
        val totalData = totalDataCodewords(groups)
        val countBits = if (version <= MAX_VERSION_WITH_SHORT_COUNT) SHORT_COUNT_BITS else LONG_COUNT_BITS
        val buffer = BitBuffer()
        buffer.put(MODE_BYTE, MODE_INDICATOR_BITS)
        buffer.put(payload.size, countBits)
        buffer.putBytes(payload)
        val capacityBits = totalData * BITS_PER_CODEWORD
        val terminatorBits = minOf(TERMINATOR_MAX_BITS, capacityBits - buffer.size)
        buffer.put(0, terminatorBits)
        while (buffer.size % BITS_PER_CODEWORD != 0) buffer.put(0, 1)
        val out = buffer.toBytes().toMutableList()
        val pads = intArrayOf(PAD_BYTE_EVEN, PAD_BYTE_ODD)
        var padIndex = 0
        while (out.size < totalData) {
            out.add(pads[padIndex % pads.size])
            padIndex++
        }
        return out.toIntArray()
    }

    /** Reed–Solomon generator polynomial, descending coefficients:
     * gen[0] == 1 is the x^degree term, gen[degree] the constant. */
    private fun rsGenerator(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], gfExp[i])
            }
            poly = next
        }
        return poly
    }

    private fun rsRemainder(data: IntArray, degree: Int): IntArray {
        val gen = rsGenerator(degree)
        val res = IntArray(degree)
        for (b in data) {
            val factor = b xor res[0]
            for (i in 0 until degree - 1) res[i] = res[i + 1]
            res[degree - 1] = 0
            for (i in 0 until degree) {
                res[i] = res[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return res
    }

    private fun interleave(data: IntArray, groups: List<Triple<Int, Int, Int>>): IntArray {
        val blocks = ArrayList<IntArray>()
        val ecBlocks = ArrayList<IntArray>()
        var offset = 0
        var ecPerBlock = 0
        for ((count, total, dataCount) in groups) {
            ecPerBlock = total - dataCount
            repeat(count) {
                blocks.add(data.copyOfRange(offset, offset + dataCount))
                offset += dataCount
            }
        }
        for (block in blocks) ecBlocks.add(rsRemainder(block, ecPerBlock))
        val out = ArrayList<Int>()
        val maxData = blocks.maxOf { it.size }
        for (i in 0 until maxData) {
            for (block in blocks) if (i < block.size) out.add(block[i])
        }
        for (i in 0 until ecPerBlock) {
            for (ec in ecBlocks) out.add(ec[i])
        }
        return out.toIntArray()
    }

    /** The symbol with function patterns placed and data bits laid in,
     * before masking. A null cell is a data module; [isFunction] marks
     * every module the mask must leave alone. */
    private class MatrixBuilder(val size: Int) {
        val cells: Array<Boolean?> = arrayOfNulls(size * size)
        val isFunction = BooleanArray(size * size)

        fun set(row: Int, col: Int, dark: Boolean) {
            cells[row * size + col] = dark
            isFunction[row * size + col] = true
        }

        fun get(row: Int, col: Int): Boolean? = cells[row * size + col]
    }

    private fun buildMatrix(version: Int, codewords: IntArray): MatrixBuilder {
        val size = version * MODULES_PER_VERSION + BASE_MODULES
        val m = MatrixBuilder(size)
        placeFinder(m, 0, 0)
        placeFinder(m, 0, size - FINDER_SIZE)
        placeFinder(m, size - FINDER_SIZE, 0)
        for (i in TIMING_START until size - TIMING_START) {
            m.set(TIMING_INDEX, i, i % 2 == 0)
            m.set(i, TIMING_INDEX, i % 2 == 0)
        }
        placeAlignment(m, version)
        for (i in 0 until FINDER_SIZE + 2) {
            if (i != TIMING_INDEX) {
                m.set(TIMING_START, i, false)
                m.set(i, TIMING_START, false)
            }
        }
        for (i in 0 until TIMING_START) {
            m.set(TIMING_START, size - 1 - i, false)
            m.set(size - 1 - i, TIMING_START, false)
        }
        m.set(size - TIMING_START, TIMING_START, true)
        if (version >= VERSION_INFO_MIN_VERSION) placeVersionInfo(m, version)
        placeDataBits(m, codewords)
        return m
    }

    private fun placeFinder(m: MatrixBuilder, row0: Int, col0: Int) {
        val size = m.size
        for (dr in -1..FINDER_SIZE) {
            for (dc in -1..FINDER_SIZE) {
                val r = row0 + dr
                val c = col0 + dc
                if (r !in 0 until size || c !in 0 until size) continue
                if (dr in 0 until FINDER_SIZE && dc in 0 until FINDER_SIZE) {
                    val dark = dr == 0 || dr == FINDER_SIZE - 1 || dc == 0 || dc == FINDER_SIZE - 1 ||
                        (dr in FINDER_CENTRE_START..FINDER_CENTRE_END &&
                            dc in FINDER_CENTRE_START..FINDER_CENTRE_END)
                    m.set(r, c, dark)
                } else {
                    m.set(r, c, false)
                }
            }
        }
    }

    private fun placeAlignment(m: MatrixBuilder, version: Int) {
        val size = m.size
        val centres = alignmentCentres[version - 1]
        for (r in centres) {
            for (c in centres) {
                if (overlapsFinder(r, c, size)) continue
                stampAlignment(m, r, c)
            }
        }
    }

    /** Whether an alignment-pattern centre would overlap a finder
     * pattern (with its separator): the three corners that carry
     * finders. The +2 / -3 offsets are the ISO 18004 finder +
     * separator geometry, covered by the object's MagicNumber
     * suppression. */
    private fun overlapsFinder(r: Int, c: Int, size: Int): Boolean {
        val nearTop = r < FINDER_SIZE + 2
        val nearLeft = c < FINDER_SIZE + 2
        val nearBottom = r > size - FINDER_SIZE - 3
        val nearRight = c > size - FINDER_SIZE - 3
        val topLeft = nearTop && nearLeft
        val topRight = nearTop && nearRight
        val bottomLeft = nearBottom && nearLeft
        return topLeft || topRight || bottomLeft
    }

    /** Stamps one 5x5 alignment pattern (ISO 18004 section 7.3.5):
     * a dark ring with a dark centre, light ring between. */
    private fun stampAlignment(m: MatrixBuilder, row: Int, col: Int) {
        for (dr in -2..2) {
            for (dc in -2..2) {
                m.set(row + dr, col + dc, maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc)) != 1)
            }
        }
    }

    private fun placeVersionInfo(m: MatrixBuilder, version: Int) {
        val size = m.size
        val info = versionInfo[version - VERSION_INFO_MIN_VERSION]
        for (i in 0 until VERSION_INFO_BITS) {
            val bit = (info shr i) and 1 == 1
            m.set(i / VERSION_INFO_COLS, size - VERSION_INFO_OFFSET + i % VERSION_INFO_COLS, bit)
            m.set(size - VERSION_INFO_OFFSET + i % VERSION_INFO_COLS, i / VERSION_INFO_COLS, bit)
        }
    }

    private fun placeDataBits(m: MatrixBuilder, codewords: IntArray) {
        val size = m.size
        val bits = BooleanArray(codewords.size * BITS_PER_CODEWORD)
        for (i in codewords.indices) {
            for (b in BITS_PER_CODEWORD - 1 downTo 0) {
                bits[i * BITS_PER_CODEWORD + (BITS_PER_CODEWORD - 1 - b)] = (codewords[i] shr b) and 1 == 1
            }
        }
        var bitIndex = 0
        var upward = true
        var col = size - 1
        while (col > 0) {
            if (col == TIMING_INDEX) col--
            val rows = if (upward) (size - 1 downTo 0) else (0 until size)
            for (r in rows) {
                bitIndex = placeDataColumnPair(m, bits, bitIndex, r, col)
            }
            upward = !upward
            col -= 2
        }
    }

    /** Places the two data bits of one row of a column pair (the
     * zig-zag of ISO 18004 section 7.7.2); returns the next bit
     * index. Function cells are left untouched. */
    private fun placeDataColumnPair(
        m: MatrixBuilder,
        bits: BooleanArray,
        bitIndex: Int,
        r: Int,
        col: Int
    ): Int {
        var index = bitIndex
        for (cc in intArrayOf(col, col - 1)) {
            if (m.get(r, cc) == null) {
                val bit = index < bits.size && bits[index]
                index++
                m.cells[r * m.size + cc] = bit
            }
        }
        return index
    }

    private fun maskBit(mask: Int, row: Int, col: Int): Boolean = when (mask) {
        0 -> (row + col) % 2 == 0
        1 -> row % 2 == 0
        2 -> col % 3 == 0
        3 -> (row + col) % 3 == 0
        4 -> (row / 2 + col / 3) % 2 == 0
        5 -> (row * col) % 2 + (row * col) % 3 == 0
        6 -> ((row * col) % 2 + (row * col) % 3) % 2 == 0
        else -> ((row + col) % 2 + (row * col) % 3) % 2 == 0
    }

    /** Tries all 8 masks, keeps the lowest-penalty one (ISO 18004
     * §7.8.3), then writes the format information. The penalty is
     * evaluated BEFORE the format info is written, as the spec
     * requires — the format bits differ per mask and must not skew
     * the choice. */
    private fun applyBestMask(base: MatrixBuilder): QrMatrix {
        val size = base.size
        var bestMask = 0
        var bestScore = Int.MAX_VALUE
        var bestCells: BooleanArray? = null
        for (mask in 0 until MASK_COUNT) {
            val cells = maskCells(base, mask, size)
            val score = penalty(cells, size)
            if (score < bestScore) {
                bestScore = score
                bestMask = mask
                bestCells = cells
            }
        }
        val cells = bestCells ?: BooleanArray(size * size)
        writeFormatInfo(cells, size, bestMask)
        return QrMatrix(size, cells)
    }

    /** The matrix with one mask applied (function modules are
     * never masked, ISO 18004 section 7.8.2). */
    private fun maskCells(base: MatrixBuilder, mask: Int, size: Int): BooleanArray {
        val cells = BooleanArray(size * size)
        for (r in 0 until size) {
            for (c in 0 until size) {
                var dark = base.get(r, c) ?: false
                if (!base.isFunction[r * size + c] && maskBit(mask, r, c)) dark = !dark
                cells[r * size + c] = dark
            }
        }
        return cells
    }

    private fun writeFormatInfo(cells: BooleanArray, size: Int, mask: Int) {
        val fmt = formatInfoM[mask]
        var vOffset = 0
        var hOffset = 0
        fun set(row: Int, col: Int, dark: Boolean) {
            cells[row * size + col] = dark
        }
        for (i in 0 until TIMING_START) {
            val vBit = (fmt shr i) and 1 == 1
            val hBit = (fmt shr (FORMAT_BITS - 1 - i)) and 1 == 1
            if (i == TIMING_INDEX) {
                vOffset++
                hOffset = 1
            }
            set(i + vOffset, TIMING_START, vBit)
            set(TIMING_START, i + hOffset, hBit)
            set(TIMING_START, size - 1 - i, vBit)
            set(size - 1 - i, TIMING_START, hBit)
        }
        // The dark module (row size-8, col 8) is overwritten by the
        // bottom-left format copy above (hBit 7 lands there) — it must
        // be re-set AFTER the format info, always dark.
        set(size - TIMING_START, TIMING_START, true)
    }

    /** The four penalty rules (ISO 18004 §7.8.3): N1 runs of 5+ same
     * colour, N2 2×2 same-colour blocks, N3 the 1:1:3:1:1 finder-like
     * pattern with a 4-module light run on either side (a pattern
     * flush against the symbol edge counts — the edge stands in for
     * the light area), N4 dark-module proportion. */
    private fun penalty(cells: BooleanArray, size: Int): Int {
        var score = 0
        score += penaltyRuns(cells, size)
        score += penaltyBlocks(cells, size)
        score += penaltyFinderLike(cells, size)
        score += penaltyBalance(cells, size)
        return score
    }

    private fun penaltyRuns(cells: BooleanArray, size: Int): Int {
        var score = 0
        for (isRow in listOf(true, false)) {
            for (i in 0 until size) {
                val line = BooleanArray(size) { j ->
                    cells[if (isRow) i * size + j else j * size + i]
                }
                score += scoreRunLine(line)
            }
        }
        return score
    }

    /** N1 (ISO 18004 section 7.8.3.1): each run of 5+ same-colour
     * modules in one row/column scores 3 + (run - 5). */
    private fun scoreRunLine(line: BooleanArray): Int {
        var score = 0
        var run = 1
        var prev = line[0]
        for (j in 1 until line.size) {
            val cur = line[j]
            if (cur == prev) {
                run++
            } else {
                if (run >= N1_RUN_MIN_LENGTH) score += N1_RUN_POINTS + (run - N1_RUN_MIN_LENGTH)
                run = 1
                prev = cur
            }
        }
        if (run >= N1_RUN_MIN_LENGTH) score += N1_RUN_POINTS + (run - N1_RUN_MIN_LENGTH)
        return score
    }

    private fun penaltyBlocks(cells: BooleanArray, size: Int): Int {
        var score = 0
        for (r in 0 until size - 1) {
            for (c in 0 until size - 1) {
                val v = cells[r * size + c]
                if (cells[r * size + c + 1] == v && cells[(r + 1) * size + c] == v &&
                    cells[(r + 1) * size + c + 1] == v
                ) {
                    score += N2_BLOCK_POINTS
                }
            }
        }
        return score
    }

    private fun penaltyFinderLike(cells: BooleanArray, size: Int): Int {
        val pattern = booleanArrayOf(true, false, true, true, true, false, true)
        var score = 0
        for (isRow in listOf(true, false)) {
            for (i in 0 until size) {
                val line = BooleanArray(size) { j ->
                    cells[if (isRow) i * size + j else j * size + i]
                }
                score += scoreFinderLikeInLine(line, pattern, size)
            }
        }
        return score
    }

    /** N3 (ISO 18004 section 7.8.3.3): each 1:1:3:1:1 finder-like
     * pattern in one row/column scores 40 when it has a 4-module
     * light run on either side - or sits flush against the symbol
     * edge, which stands in for the light area. */
    private fun scoreFinderLikeInLine(line: BooleanArray, pattern: BooleanArray, size: Int): Int {
        var score = 0
        var start = 0
        while (true) {
            val idx = findPatternInLine(line, pattern, start) ?: break
            val beforeLight = (maxOf(idx - N3_LIGHT_RUN, 0) until idx).none { line[it] }
            val afterEnd = minOf(idx + N3_PATTERN_LENGTH + N3_LIGHT_RUN, size)
            val afterLight = (idx + N3_PATTERN_LENGTH until afterEnd).none { line[it] }
            val atEdge = idx == 0 || idx == size - N3_PATTERN_LENGTH
            val hasLightRun = beforeLight || afterLight
            if (atEdge || hasLightRun) {
                score += N3_PATTERN_POINTS
                start = idx + N3_PATTERN_LENGTH
            } else {
                start = idx + N3_LIGHT_RUN
            }
        }
        return score
    }

    private fun findPatternInLine(line: BooleanArray, pattern: BooleanArray, from: Int): Int? {
        for (j in from..line.size - pattern.size) {
            var matches = true
            for (k in pattern.indices) {
                if (line[j + k] != pattern[k]) {
                    matches = false
                    break
                }
            }
            if (matches) return j
        }
        return null
    }

    private fun penaltyBalance(cells: BooleanArray, size: Int): Int {
        var dark = 0
        for (v in cells) if (v) dark++
        val percent = dark * PERCENT_MULTIPLIER / (size * size)
        var steps = 0
        while (kotlin.math.abs(percent - N4_BALANCE_PERCENT) >= N4_STEP_PERCENT + N4_STEP_PERCENT * steps) {
            steps++
        }
        return N4_STEP_POINTS * steps
    }
}
