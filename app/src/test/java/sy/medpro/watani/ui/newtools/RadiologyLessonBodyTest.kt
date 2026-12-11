package sy.medpro.watani.ui.newtools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lesson-body parser proof on the REAL lesson 02 body, before and
 * after content normalization (fixtures in src/test/resources).
 *
 * The shipped body was inline: 11 headings and 21 bullets embedded
 * inside paragraphs (5,817 chars, 32 newlines), so the old
 * line-start parser showed ### literally in packed paragraphs.
 * Both shapes must now parse to the same blocks: 11 headings,
 * 31 bullets, 14 numbered items, 1 intro paragraph — with no
 * literal ### or ** left in the rendered text.
 */
class RadiologyLessonBodyTest {

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/$name")) {
            "missing test fixture $name"
        }.bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun assertLesson02Blocks(blocks: List<LessonBlock>) {
        assertEquals(11, blocks.count { it.kind == LessonBlockKind.HEADING })
        assertEquals(31, blocks.count { it.kind == LessonBlockKind.BULLET })
        assertEquals(14, blocks.count { it.kind == LessonBlockKind.NUMBERED })
        assertEquals(1, blocks.count { it.kind == LessonBlockKind.PARAGRAPH })
        assertEquals(
            "الوضعية أولاً: PA أم AP؟",
            blocks.first { it.kind == LessonBlockKind.HEADING }.text
        )
        assertEquals(
            listOf(1, 2, 3, 4, 5, 6, 1, 2, 3, 4, 5, 6, 7, 8),
            blocks.filter { it.kind == LessonBlockKind.NUMBERED }.map { it.number }
        )
        for (block in blocks) {
            assertFalse("literal ### in block: ${block.text}", block.text.contains("###"))
            val rendered = lessonAnnotatedText(block.text).text
            assertFalse("literal ### rendered: $rendered", rendered.contains("###"))
            assertFalse("literal ** rendered: $rendered", rendered.contains("**"))
        }
    }

    @Test
    fun lesson02InlineBodyParsesToFullStructure() {
        val body = fixture("lesson02-body-inline.txt")
        assertEquals(5817, body.length)
        assertLesson02Blocks(parseLessonBody(body))
    }

    @Test
    fun lesson02NormalizedBodyParsesToSameStructure() {
        val body = fixture("lesson02-body-normalized.txt")
        assertLesson02Blocks(parseLessonBody(body))
        assertTrue(body.contains("علامة الجانب (يمين/يسار)"))
        assertFalse(body.contains("علامة الجهة"))
        assertTrue(body.contains("1. المريض والجانب والوضعية"))
    }

    @Test
    fun inlineMarkersSplitAnywhere() {
        val blocks = parseLessonBody(
            "مقدمة قصيرة. ### عنوان أول - بند أول. - بند ثانٍ فيه **عريض**. " +
                "### عنوان ثانٍ 1. أولاً. 2. ثانياً."
        )
        assertEquals(
            listOf(
                LessonBlockKind.PARAGRAPH,
                LessonBlockKind.HEADING,
                LessonBlockKind.BULLET,
                LessonBlockKind.BULLET,
                LessonBlockKind.HEADING,
                LessonBlockKind.NUMBERED,
                LessonBlockKind.NUMBERED
            ),
            blocks.map { it.kind }
        )
        assertEquals("عنوان أول", blocks[1].text)
        assertEquals("بند ثانٍ فيه عريض.", lessonAnnotatedText(blocks[3].text).text)
    }

    @Test
    fun rangesAndDecimalsDoNotSplit() {
        val blocks = parseLessonBody(
            "الطور بعد 60 - 70 ثانية، والطرف 3.5 سم فوق التفرع. " +
                "القطر حتى 3 سم والأعور حتى 9 سم."
        )
        assertEquals(1, blocks.size)
        assertEquals(LessonBlockKind.PARAGRAPH, blocks[0].kind)
    }

    @Test
    fun longParagraphSplitsIntoShortBlocks() {
        val blocks = parseLessonBody("أولى. ثانية. ثالثة. رابعة. خامسة.")
        assertEquals(3, blocks.size)
        assertTrue(blocks.all { it.kind == LessonBlockKind.PARAGRAPH })
    }
}
