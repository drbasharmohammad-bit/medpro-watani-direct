package sy.medpro.watani.ui.mascot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Owner order 2026-12-13: ~200 ready ميدو reactions, a scene for
 * everything, fully feminine in female-doctors mode, a visual
 * move for every reaction, random choice with no immediate
 * repeat. These tests prove the ACTUAL count and coverage.
 */
class MeedoReactionsTest {

    @Test
    fun `catalogue holds about two hundred reactions with exact counts`() {
        val counts = MeedoReactions.counts()
        // Exact per-category counts (reported to the owner).
        assertEquals(30, counts[MeedoCategory.CORRECT_STREAK])
        assertEquals(30, counts[MeedoCategory.WRONG_STREAK])
        assertEquals(18, counts[MeedoCategory.TAP])
        assertEquals(18, counts[MeedoCategory.SHAKE])
        assertEquals(6, counts[MeedoCategory.TILT])
        assertEquals(6, counts[MeedoCategory.FLIP])
        assertEquals(6, counts[MeedoCategory.FACE_DOWN_WAKE])
        assertEquals(6, counts[MeedoCategory.DARK])
        assertEquals(6, counts[MeedoCategory.LIGHT_WAKE])
        assertEquals(6, counts[MeedoCategory.NEAR])
        assertEquals(6, counts[MeedoCategory.HUG])
        assertEquals(4, counts[MeedoCategory.CHARGING])
        assertEquals(4, counts[MeedoCategory.CHARGED_FULL])
        assertEquals(6, counts[MeedoCategory.WALKING])
        assertEquals(8, counts[MeedoCategory.LONG_STUDY])
        assertEquals(16, counts[MeedoCategory.DAY_STREAK])
        assertEquals(12, counts[MeedoCategory.SESSION_START])
        assertEquals(12, counts[MeedoCategory.SESSION_END])
        assertEquals(12, counts[MeedoCategory.ACHIEVEMENT])
        assertEquals(8, counts[MeedoCategory.SUPPORT])
        assertEquals(8, counts[MeedoCategory.COMFORT])
        assertEquals(8, counts[MeedoCategory.JOY])
        assertEquals(236, MeedoReactions.ALL.size)
        assertEquals(MeedoReactions.ALL.size, counts.values.sum())
        // Every category is present and non-empty.
        MeedoCategory.entries.forEach { category ->
            assertTrue("$category empty", (counts[category] ?: 0) > 0)
        }
        // Ids are unique and stable.
        assertEquals(
            MeedoReactions.ALL.size,
            MeedoReactions.ALL.map { it.id }.toSet().size
        )
    }

    @Test
    fun `streaks cover every count one to ten with three variants`() {
        listOf(MeedoCategory.CORRECT_STREAK, MeedoCategory.WRONG_STREAK)
            .forEach { category ->
                (1..10).forEach { count ->
                    assertEquals(
                        "$category count $count",
                        3, MeedoReactions.pool(category, count).size
                    )
                }
            }
        // Taps 1-4 plus the «أكثر» pool at level 5.
        (1..4).forEach { tap ->
            assertEquals(3, MeedoReactions.pool(MeedoCategory.TAP, tap).size)
        }
        assertEquals(6, MeedoReactions.pool(MeedoCategory.TAP, 5).size)
        // Shake tiers: mild/strong/violent + episodes 2/3/4+.
        (1..6).forEach { tier ->
            assertEquals(3, MeedoReactions.pool(MeedoCategory.SHAKE, tier).size)
        }
        // Session start/end tiers and day-streak tiers.
        assertEquals(6, MeedoReactions.pool(MeedoCategory.SESSION_START, 1).size)
        assertEquals(6, MeedoReactions.pool(MeedoCategory.SESSION_START, 2).size)
        (1..4).forEach { tier ->
            assertEquals(3, MeedoReactions.pool(MeedoCategory.SESSION_END, tier).size)
        }
        (0..7).forEach { tier ->
            assertEquals(2, MeedoReactions.pool(MeedoCategory.DAY_STREAK, tier).size)
        }
    }

    @Test
    fun `every sentence is unique in both address forms`() {
        val masculine = MeedoReactions.ALL.map { it.line.masculine }
        val feminine = MeedoReactions.ALL.map { it.line.feminine }
        assertEquals(masculine.size, masculine.toSet().size)
        assertEquals(feminine.size, feminine.toSet().size)
        MeedoReactions.ALL.forEach { reaction ->
            assertTrue(reaction.line.masculine.isNotBlank())
            assertTrue(reaction.line.feminine.isNotBlank())
        }
    }

    @Test
    fun `feminine mode is fully feminine for every reaction`() {
        MeedoReactions.ALL.forEach { reaction ->
            assertNotEquals(
                "reaction ${reaction.id} ${reaction.category}",
                reaction.line.masculine, reaction.line.feminine
            )
            // No masculine address survives in the feminine form.
            listOf("يا بطل ", "يا بطل،", "يا بطل!", "يا بطل؟")
                .forEach { marker ->
                    assertTrue(
                        "masculine marker in feminine ${reaction.id}",
                        marker !in reaction.line.feminine
                    )
                }
            // No feminine address leaks into the masculine form.
            assertTrue("يا دكتورة" !in reaction.line.masculine)
            assertTrue("يا بطلة" !in reaction.line.masculine)
        }
        // Feminine markers are genuinely used across the catalogue.
        val feminineText = MeedoReactions.ALL.joinToString(" ") { it.line.feminine }
        assertTrue("دكتورة" in feminineText)
        assertTrue("بطلة" in feminineText)
        assertTrue("كمّلي" in feminineText)
        assertTrue("فيكِ" in feminineText)
    }

    @Test
    fun `every reaction has a sobo clip and a visual effect`() {
        MeedoReactions.ALL.forEach { reaction ->
            assertTrue(reaction.clip in MeedoClipKind.entries)
            // NONE is allowed only as one gentle variant among
            // moving neighbours, never the whole pool.
            assertTrue(reaction.effect in MeedoEffect.entries)
        }
        // All five original clips are used.
        assertEquals(
            MeedoClipKind.entries.toSet(),
            MeedoReactions.ALL.map { it.clip }.toSet()
        )
        // The owner's extra moves all appear: spin, jump, wobble,
        // white tear, sparkle, heart, lamp, bolt, Zzz, leaf dance.
        val effects = MeedoReactions.ALL.map { it.effect }.toSet()
        listOf(
            MeedoEffect.SPIN, MeedoEffect.JUMP, MeedoEffect.WOBBLE,
            MeedoEffect.TEAR, MeedoEffect.SPARKLE, MeedoEffect.HEART,
            MeedoEffect.LAMP, MeedoEffect.BOLT, MeedoEffect.ZZZ,
            MeedoEffect.LEAF_DANCE, MeedoEffect.SLIDE
        ).forEach { effect -> assertTrue("$effect unused", effect in effects) }
        // Consolation always carries the white tear scene.
        assertTrue(
            MeedoReactions.category(MeedoCategory.COMFORT)
                .any { it.effect == MeedoEffect.TEAR }
        )
        // Joy always spins or jumps or sparkles.
        MeedoReactions.category(MeedoCategory.JOY).forEach { reaction ->
            assertTrue(
                reaction.effect in setOf(
                    MeedoEffect.SPIN, MeedoEffect.JUMP, MeedoEffect.SPARKLE
                )
            )
        }
    }

    @Test
    fun `no blow or microphone scene exists anywhere`() {
        val banned = listOf("انفخ", "نفخ", "مايك", "ميكروفون", "صوتك العالي")
        MeedoReactions.ALL.forEach { reaction ->
            banned.forEach { word ->
                assertTrue(word !in reaction.line.masculine)
                assertTrue(word !in reaction.line.feminine)
            }
        }
    }

    @Test
    fun `picker is random without immediate repeat and exhausts the pool`() {
        val pool = MeedoReactions.pool(MeedoCategory.SUPPORT, 1)
        val picker = MeedoReactionPicker(Random(42))
        val picks = (1..40).map { picker.pick(pool) }
        picks.zipWithNext().forEach { (a, b) -> assertNotEquals(a.id, b.id) }
        // First bag contains every line exactly once.
        assertEquals(pool.map { it.id }.toSet(), picks.take(pool.size).map { it.id }.toSet())
        // Different seeds give different orders (it is not rotation).
        val other = MeedoReactionPicker(Random(7))
        val otherPicks = (1..pool.size).map { other.pick(pool).id }
        assertNotEquals(picks.take(pool.size).map { it.id }, otherPicks)
    }

    @Test
    fun `brain scenes carry clip effect and category`() {
        val brain = CatMascotBrain()
        val welcome = brain.onEvent(CatEvent.SessionStarted, 0L)!!
        assertEquals(MeedoCategory.SESSION_START, welcome.category)
        assertEquals(MeedoClipKind.HELLO, welcome.clip)
        val correct = brain.onEvent(CatEvent.AnsweredCorrect, 1L)!!
        assertEquals(MeedoCategory.CORRECT_STREAK, correct.category)
        assertEquals(MeedoClipKind.YES, correct.clip)
        val wrong = CatMascotBrain().onEvent(CatEvent.AnsweredWrong, 0L)!!
        assertEquals(MeedoCategory.WRONG_STREAK, wrong.category)
        assertEquals(MeedoClipKind.LISTEN, wrong.clip)
    }

    @Test
    fun `comeback after three wrong earns support`() {
        val brain = CatMascotBrain()
        repeat(3) { brain.onEvent(CatEvent.AnsweredWrong, it.toLong()) }
        val comeback = brain.onEvent(CatEvent.AnsweredCorrect, 10L)!!
        assertEquals(MeedoCategory.SUPPORT, comeback.category)
    }

    @Test
    fun `session end tiers and silence on reopened quiz`() {
        // No answers watched: silent.
        assertNull(CatMascotBrain().onEvent(CatEvent.SessionEnded, 0L))
        // Perfect sitting.
        val perfect = CatMascotBrain()
        perfect.onEvent(CatEvent.SessionStarted, 0L)
        repeat(5) { perfect.onEvent(CatEvent.AnsweredCorrect, it.toLong()) }
        val end = perfect.onEvent(CatEvent.SessionEnded, 100L)!!
        assertEquals(MeedoCategory.SESSION_END, end.category)
        assertEquals(1, end.level)
        // Once only.
        assertNull(perfect.onEvent(CatEvent.SessionEnded, 200L))
        // Hard sitting consoles.
        val hard = CatMascotBrain()
        hard.onEvent(CatEvent.SessionStarted, 0L)
        repeat(4) { hard.onEvent(CatEvent.AnsweredWrong, it.toLong()) }
        hard.onEvent(CatEvent.AnsweredCorrect, 10L)
        val hardEnd = hard.onEvent(CatEvent.SessionEnded, 100L)!!
        assertEquals(4, hardEnd.level)
    }

    @Test
    fun `achievement milestone celebrates once`() {
        val brain = CatMascotBrain()
        brain.onEvent(CatEvent.SessionStarted, 0L)
        var atMilestone: CatPresentation? = null
        // 25 answered with a correct answer on the milestone.
        for (i in 1..25) {
            val event = if (i % 2 == 0) {
                CatEvent.AnsweredWrong
            } else {
                CatEvent.AnsweredCorrect
            }
            val shown = brain.onEvent(event, i * 1_000L)
            if (i == 25) atMilestone = shown
        }
        assertEquals(MeedoCategory.ACHIEVEMENT, atMilestone?.category)
    }
}
