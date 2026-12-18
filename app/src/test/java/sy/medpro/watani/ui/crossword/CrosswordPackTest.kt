package sy.medpro.watani.ui.crossword

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pack format + progress codec + kill-switch parsing. */
class CrosswordPackTest {

    private val sampleJson = """
        {"s":"القلبية","b":[{"r":4,"c":5,"w":[
          {"a":"قلب","l":"قلب","r":1,"c":1,"d":0,"q":"عضو الضخ",
           "src":"بنك الوطني","ref":"11891","k":"إجابة سؤال وطني"},
          {"a":"قمر","l":"قمر","r":1,"c":1,"d":1,"q":"دليل عمودي",
           "src":"شرحنا لسؤال وطني","ref":"11795","k":"مصطلح من الشرح"}
        ]}]}
    """.trimIndent()

    @Test
    fun parsesSlimPackKeepingProvenance() {
        val boards = CrosswordPack.parse(sampleJson)
        assertNotNull(boards)
        val board = boards!!.single()
        assertEquals(4, board.rows)
        assertEquals(5, board.cols)
        assertEquals(2, board.words.size)
        assertEquals(CrosswordDirection.ACROSS, board.words[0].direction)
        assertEquals(CrosswordDirection.DOWN, board.words[1].direction)
        assertEquals("بنك الوطني", board.words[0].source)
        assertEquals("11891", board.words[0].ref)
        assertEquals("عضو الضخ", board.words[0].clue)
    }

    @Test
    fun malformedPackParsesToNullNeverHalfBoard() {
        assertNull(CrosswordPack.parse("not json"))
        assertNull(CrosswordPack.parse("""{"s":"x","b":[]}"""))
        assertNull(CrosswordPack.parse("""{"s":"x","b":[{"r":2,"c":2,"w":[]}]}"""))
    }
}

class CrosswordProgressCodecTest {

    @Test
    fun entriesRoundTrip() {
        val entries = mapOf(CellPos(1, 2) to 'ق', CellPos(3, 0) to 'ة')
        assertEquals(
            entries,
            CrosswordProgressCodec.decodeEntries(CrosswordProgressCodec.encodeEntries(entries))
        )
        assertEquals(
            emptyMap<CellPos, Char>(),
            CrosswordProgressCodec.decodeEntries(null)
        )
    }

    @Test
    fun cellsAndIntsRoundTrip() {
        val cells = setOf(CellPos(0, 1), CellPos(9, 12))
        assertEquals(
            cells,
            CrosswordProgressCodec.decodeCells(CrosswordProgressCodec.encodeCells(cells))
        )
        val ints = setOf(0, 3, 11)
        assertEquals(
            ints,
            CrosswordProgressCodec.decodeInts(CrosswordProgressCodec.encodeInts(ints))
        )
    }

    @Test
    fun malformedFragmentsAreSkippedNotFatal() {
        assertEquals(
            mapOf(CellPos(1, 1) to 'ق'),
            CrosswordProgressCodec.decodeEntries("junk;1,1=ق;2,2=قلب;x,y=م")
        )
        assertEquals(setOf(2), CrosswordProgressCodec.decodeInts("a,2,"))
        assertEquals(emptySet<CellPos>(), CrosswordProgressCodec.decodeCells(""))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrosswordGateTest {

    @Test
    fun explicitDisableStopsTheGameBothShapes() {
        assertEquals(false, CrosswordGate.parseEnabled(JSONObject("""{"crosswordEnabled":false}""")))
        assertEquals(
            false,
            CrosswordGate.parseEnabled(JSONObject("""{"crossword":{"enabled":false}}"""))
        )
    }

    @Test
    fun explicitEnableAndSilenceAreDistinct() {
        assertEquals(true, CrosswordGate.parseEnabled(JSONObject("""{"crosswordEnabled":true}""")))
        assertNull(CrosswordGate.parseEnabled(JSONObject("""{"minVersion":120}""")))
        assertNull(CrosswordGate.parseEnabled(JSONObject("""{"crossword":{}}""")))
        assertNull(CrosswordGate.parseEnabled(null))
    }
}
