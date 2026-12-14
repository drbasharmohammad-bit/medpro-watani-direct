@file:Suppress("LongParameterList")

package sy.medpro.watani.ui.mascot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * Sensor detection/response logic (owner order 2026-12-13):
 * shake «هزيتني حيل» by strength and repetition, gentle tilt pose,
 * flip, dim-light sleepiness, proximity — all with thresholds,
 * sustain timers and cooldowns so she never nags.
 */
class MeedoSensorBrainTest {

    private fun settledBrain(): MeedoSensorBrain {
        val brain = MeedoSensorBrain()
        // First sample only seeds gravity.
        assertNull(brain.onAccelerometer(0f, G, 0f, 0L))
        assertNull(brain.onAccelerometer(0f, G, 0f, 50L))
        return brain
    }

    /** Two opposite horizontal swings; returns the second sample's reaction. */
    private fun shake(
        brain: MeedoSensorBrain,
        startMs: Long,
        amplitude: Float = 14f,
        feminine: Boolean = false
    ): MeedoSensorReaction? {
        brain.onAccelerometer(amplitude, G, 0f, startMs, feminine)
        return brain.onAccelerometer(-amplitude, G, 0f, startMs + 150L, feminine)
    }

    private fun feed(
        brain: MeedoSensorBrain,
        x: Float,
        y: Float,
        z: Float,
        fromMs: Long,
        samples: Int,
        stepMs: Long = 100L
    ): List<MeedoSensorReaction> {
        val reactions = mutableListOf<MeedoSensorReaction>()
        repeat(samples) { index ->
            brain.onAccelerometer(x, y, z, fromMs + index * stepMs)?.let {
                reactions.add(it)
            }
        }
        return reactions
    }

    @Test
    fun `shake makes her say hazzaytni hayl`() {
        val brain = settledBrain()
        val reaction = shake(brain, 1_000L)
        assertNotNull(reaction)
        assertEquals(MeedoSensorKind.SHAKE, reaction?.kind)
        assertEquals(CatState.SHAKEN, reaction?.state)
        assertTrue("هزيتني حيل" in (reaction?.message ?: ""))
        assertEquals(MeedoCategory.SHAKE, reaction?.category)
        assertTrue(reaction?.effect in setOf(MeedoEffect.WOBBLE, MeedoEffect.SPIN))
        assertEquals(1, reaction?.level)
    }

    @Test
    fun `stronger shake gets a stronger line and intensity`() {
        val mild = shake(settledBrain(), 1_000L, amplitude = 14f)!!
        val strong = shake(settledBrain(), 1_000L, amplitude = 20f)!!
        val violent = shake(settledBrain(), 1_000L, amplitude = 30f)!!
        assertTrue("هزيتني حيل" in strong.message)
        assertTrue("هزيتني حيل" in violent.message)
        assertEquals(3, setOf(mild.message, strong.message, violent.message).size)
        assertTrue(mild.intensity < strong.intensity)
        assertTrue(strong.intensity <= violent.intensity)
        assertEquals(1f, MeedoSensorBrain.shakeIntensity(80f), 0.001f)
    }

    @Test
    fun `repeated shakes escalate and cooldown blocks spam`() {
        val brain = settledBrain()
        val first = shake(brain, 1_000L)!!
        // Immediate re-shake inside the cooldown: silence.
        assertNull(shake(brain, 1_600L))
        val second = shake(brain, 4_500L)!!
        val third = shake(brain, 8_000L)!!
        val fourth = shake(brain, 11_500L)!!
        assertEquals(listOf(1, 2, 3, 4), listOf(first, second, third, fourth).map { it.level })
        assertEquals(
            4,
            setOf(first.message, second.message, third.message, fourth.message).size
        )
        // Each episode speaks from its own escalating pool.
        assertTrue(second.message in MeedoReactions.pool(MeedoCategory.SHAKE, 4)
            .map { it.line.masculine })
        assertTrue(fourth.message in MeedoReactions.pool(MeedoCategory.SHAKE, 6)
            .map { it.line.masculine })
        // Long pause resets the episode count; the shuffle-bag
        // never repeats the previous mild line immediately.
        val afterPause = shake(brain, 60_000L)!!
        assertEquals(1, afterPause.level)
        assertNotEquals(first.message, afterPause.message)
    }

    @Test
    fun `walking and handling noise never shakes her`() {
        val brain = settledBrain()
        var reaction: MeedoSensorReaction? = null
        for (step in 0 until 200) {
            val t = step * 50L
            reaction = brain.onAccelerometer(
                1.5f * sin(step * 0.6f), G + 1f * cos(step * 0.6f), 0.5f, 1_000L + t
            ) ?: reaction
        }
        assertNull(reaction)
    }

    @Test
    fun `one jolt alone is not a shake`() {
        val brain = settledBrain()
        assertNull(brain.onAccelerometer(25f, G, 0f, 1_000L))
        assertNull(brain.onAccelerometer(0f, G, 0f, 1_200L))
        // A second jolt outside the peak window still is not a shake.
        assertNull(brain.onAccelerometer(-25f, G, 0f, 3_000L))
    }

    @Test
    fun `tilt slides and tilts her gently with a deadzone and cap`() {
        val brain = settledBrain()
        // 3 degrees: inside the deadzone, she stays level.
        feed(brain, -G * sin(Math.toRadians(3.0)).toFloat(),
            G * cos(Math.toRadians(3.0)).toFloat(), 0f, 1_000L, 25)
        assertEquals(0f, brain.pose.tiltDegrees, 0.01f)
        assertEquals(0f, brain.pose.slideX, 0.01f)
        // 30 degrees right: display tilt capped at 20, slide downhill.
        val reactions = feed(
            brain, -G * 0.5f, G * 0.866f, 0f, 4_000L, 25
        )
        assertTrue(reactions.isEmpty())
        assertEquals(20f, brain.pose.tiltDegrees, 0.5f)
        assertTrue(brain.pose.slideX > 0.35f)
        // 30 degrees left mirrors her.
        feed(brain, G * 0.5f, G * 0.866f, 0f, 7_000L, 25)
        assertEquals(-20f, brain.pose.tiltDegrees, 0.5f)
        assertTrue(brain.pose.slideX < -0.35f)
    }

    @Test
    fun `strong sustained tilt speaks once then cools down`() {
        val brain = settledBrain()
        // 45 degrees held: one tilt line, not a stream.
        val reactions = feed(brain, -G * 0.707f, G * 0.707f, 0f, 1_000L, 40)
        assertEquals(1, reactions.size)
        assertEquals(MeedoSensorKind.TILT, reactions[0].kind)
        // Back upright re-arms, but the 25 s cooldown still holds.
        feed(brain, 0f, G, 0f, 6_000L, 25)
        val second = feed(brain, -G * 0.707f, G * 0.707f, 0f, 9_000L, 40)
        assertTrue(second.isEmpty())
        // After the cooldown she may comment again, with a new line.
        feed(brain, 0f, G, 0f, 14_000L, 25)
        val third = feed(brain, -G * 0.707f, G * 0.707f, 0f, 40_000L, 40)
        assertEquals(1, third.size)
        assertNotEquals(reactions[0].message, third[0].message)
    }

    @Test
    fun `flip turns her over without a false shake`() {
        val brain = settledBrain()
        val reactions = feed(brain, 0f, -G, 0f, 1_000L, 40)
        assertEquals(1, reactions.size)
        assertEquals(MeedoSensorKind.FLIP, reactions[0].kind)
        assertEquals(CatState.FLIPPED, reactions[0].state)
        assertTrue(brain.pose.flipped)
        // Returning upright clears the pose silently.
        val back = feed(brain, 0f, G, 0f, 6_000L, 40)
        assertTrue(back.none { it.kind == MeedoSensorKind.FLIP })
        assertTrue(!brain.pose.flipped)
    }

    @Test
    fun `face down she sleeps silently and comments when picked up`() {
        val brain = settledBrain()
        val down = feed(brain, 0f, 0f, -G, 1_000L, 40)
        assertTrue(down.isEmpty())
        assertTrue(brain.pose.sleepiness >= 0.85f)
        val up = feed(brain, 0f, G, 0f, 6_000L, 40)
        assertEquals(1, up.size)
        assertEquals(MeedoSensorKind.FACE_DOWN_WAKE, up[0].kind)
        assertEquals(CatState.SLEEPY, up[0].state)
    }

    @Test
    fun `dim light makes her sleepy once per dark spell`() {
        val brain = MeedoSensorBrain()
        assertNull(brain.onLight(3f, 0L))
        // Not sustained yet.
        assertNull(brain.onLight(3f, 1_000L))
        val dark = brain.onLight(3f, 2_600L)
        assertNotNull(dark)
        assertEquals(MeedoSensorKind.DARK, dark?.kind)
        assertEquals(CatState.SLEEPY, dark?.state)
        assertTrue(brain.pose.sleepiness > 0.5f)
        // Still dark: no repeat.
        assertNull(brain.onLight(2f, 10_000L))
        assertTrue(brain.pose.sleepiness > 0.8f)
        // Bright again inside the long cooldown: wake line held back,
        // but her eyes open (sleepiness falls).
        assertNull(brain.onLight(300f, 40_000L))
        assertTrue(brain.pose.sleepiness < 0.5f)
    }

    @Test
    fun `light returning after a long dark spell wakes her`() {
        val brain = MeedoSensorBrain()
        brain.onLight(2f, 0L)
        assertNotNull(brain.onLight(2f, 2_600L))
        val wake = brain.onLight(300f, 100_000L)
        assertEquals(MeedoSensorKind.LIGHT_WAKE, wake?.kind)
        assertEquals(CatState.WELCOME, wake?.state)
    }

    @Test
    fun `brief shadow and hysteresis band never trigger dark`() {
        val brain = MeedoSensorBrain()
        assertNull(brain.onLight(4f, 0L))
        // Shadow passes before the sustain window.
        assertNull(brain.onLight(120f, 1_000L))
        assertNull(brain.onLight(4f, 2_000L))
        assertNull(brain.onLight(4f, 3_500L))
        // Hysteresis band (8..35 lux) resets the dark timer.
        assertNull(brain.onLight(20f, 4_000L))
        assertNull(brain.onLight(4f, 4_500L))
        assertNull(brain.onLight(4f, 6_000L))
    }

    @Test
    fun `sleepiness follows lux on a log scale`() {
        assertEquals(0f, MeedoSensorBrain.sleepinessForLux(500f), 0.001f)
        assertEquals(0f, MeedoSensorBrain.sleepinessForLux(60f), 0.001f)
        assertEquals(1f, MeedoSensorBrain.sleepinessForLux(2f), 0.001f)
        assertEquals(1f, MeedoSensorBrain.sleepinessForLux(0f), 0.001f)
        val dim = MeedoSensorBrain.sleepinessForLux(20f)
        val darker = MeedoSensorBrain.sleepinessForLux(6f)
        assertTrue(dim in 0.1f..0.9f)
        assertTrue(darker > dim)
    }

    @Test
    fun `proximity surprises her once per approach`() {
        val brain = MeedoSensorBrain()
        assertNull(brain.onProximity(0f, 5f, 0L))
        // Brief pass-by: not sustained.
        assertNull(brain.onProximity(5f, 5f, 300L))
        assertNull(brain.onProximity(0f, 5f, 1_000L))
        val near = brain.onProximity(0f, 5f, 1_800L)
        assertNotNull(near)
        assertEquals(MeedoSensorKind.NEAR, near?.kind)
        assertEquals(CatState.NEAR, near?.state)
        assertTrue(brain.pose.near)
        // Still near: no repeat.
        assertNull(brain.onProximity(0f, 5f, 5_000L))
        // Far clears the pose; a quick re-approach is cooled down.
        assertNull(brain.onProximity(5f, 5f, 6_000L))
        assertTrue(!brain.pose.near)
        assertNull(brain.onProximity(0f, 5f, 7_000L))
        assertNull(brain.onProximity(0f, 5f, 7_800L))
        // After the cooldown a new approach speaks with a new line.
        assertNull(brain.onProximity(5f, 5f, 8_000L))
        assertNull(brain.onProximity(0f, 5f, 40_000L))
        val again = brain.onProximity(0f, 5f, 40_800L)
        assertNotNull(again)
        assertNotEquals(near?.message, again?.message)
    }

    @Test
    fun `proximity threshold adapts to the sensor range`() {
        val brain = MeedoSensorBrain()
        // Analog sensor, 10 cm range: 4.5 cm is not "very close".
        assertNull(brain.onProximity(4.5f, 10f, 0L))
        assertNull(brain.onProximity(4.5f, 10f, 2_000L))
        // Broken/absent sensor values never trigger.
        assertNull(brain.onProximity(0f, 0f, 3_000L))
    }

    @Test
    fun `feminine mode addresses the doctor in every sensor line`() {
        MeedoSensorLines.ALL_LINES.forEach { line ->
            assertNotEquals(line.masculine, line.feminine)
        }
        val shaken = shake(settledBrain(), 1_000L, feminine = true)!!
        assertTrue("هزيتني حيل" in shaken.message)
        assertTrue(shaken.message in MeedoReactions.pool(MeedoCategory.SHAKE, 1)
            .map { it.line.feminine })
        val darkBrain = MeedoSensorBrain()
        darkBrain.onLight(2f, 0L, feminine = true)
        val dark = darkBrain.onLight(2f, 2_600L, feminine = true)!!
        assertTrue(dark.message in MeedoReactions.category(MeedoCategory.DARK)
            .map { it.line.feminine })
        val nearBrain = MeedoSensorBrain()
        nearBrain.onProximity(0f, 5f, 0L, feminine = true)
        val near = nearBrain.onProximity(0f, 5f, 800L, feminine = true)!!
        assertTrue(near.message in MeedoReactions.category(MeedoCategory.NEAR)
            .map { it.line.feminine })
    }

    @Test
    fun `reset transient keeps cooldowns so hiding cannot spam`() {
        val brain = settledBrain()
        assertNotNull(shake(brain, 1_000L))
        brain.resetTransient()
        assertEquals(MeedoSensorPose.NEUTRAL, brain.pose)
        // Re-registering seeds gravity again; an immediate shake is
        // still inside the previous shake's cooldown.
        assertNull(brain.onAccelerometer(0f, G, 0f, 1_400L))
        assertNull(shake(brain, 1_600L))
        // And after the cooldown she reacts normally again.
        assertNotNull(shake(brain, 5_000L))
    }

    @Test
    fun `waving over proximity never becomes a blow`() {
        // Blow/mic feature cancelled by the owner 2026-12-13: quick
        // near entries must produce no reaction at all.
        val brain = MeedoSensorBrain()
        assertNull(brain.onProximity(0f, 5f, 0L))
        assertNull(brain.onProximity(5f, 5f, 300L))
        assertNull(brain.onProximity(0f, 5f, 600L))
        assertNull(brain.onProximity(5f, 5f, 900L))
        assertNull(brain.onProximity(0f, 5f, 1_200L))
    }

    @Test
    fun `long press hug purrs with cooldown and rotation`() {
        val brain = MeedoSensorBrain()
        val first = brain.onHug(0L)!!
        assertEquals(MeedoSensorKind.HUG, first.kind)
        assertEquals(CatState.HUGGED, first.state)
        assertTrue("خر" in first.message)
        assertNull(brain.onHug(2_000L))
        val second = brain.onHug(7_000L)!!
        assertNotEquals(first.message, second.message)
        val feminine = MeedoSensorBrain().onHug(0L, feminine = true)!!
        assertTrue("دكتورة" in feminine.message)
    }

    @Test
    fun `charging speaks on plug and full only`() {
        val brain = MeedoSensorBrain()
        // Seeded already plugged: silent.
        assertNull(brain.onCharging(plugged = true, levelPercent = 40, nowMs = 0L))
        assertNull(brain.onCharging(plugged = true, levelPercent = 60, nowMs = 10_000L))
        // Unplug silent, replug speaks.
        assertNull(brain.onCharging(plugged = false, levelPercent = 60, nowMs = 20_000L))
        val plugged = brain.onCharging(plugged = true, levelPercent = 60, nowMs = 70_000L)
        assertEquals(MeedoSensorKind.CHARGING, plugged?.kind)
        assertEquals(CatState.CHARGING, plugged?.state)
        // Full speaks once per plug session.
        val full = brain.onCharging(plugged = true, levelPercent = 100, nowMs = 140_000L)
        assertEquals(MeedoSensorKind.CHARGED_FULL, full?.kind)
        assertNull(brain.onCharging(plugged = true, levelPercent = 100, nowMs = 220_000L))
        // Quick plug/unplug cycling is cooled down.
        assertNull(brain.onCharging(plugged = false, levelPercent = 90, nowMs = 230_000L))
        assertNull(brain.onCharging(plugged = true, levelPercent = 90, nowMs = 235_000L))
    }

    @Test
    fun `rhythmic steps walk her and irregular motion does not`() {
        val brain = settledBrain()
        var reaction: MeedoSensorReaction? = null
        var t = 1_000L
        // 14 step pulses at walking cadence (500 ms apart).
        repeat(14) {
            brain.onAccelerometer(0f, G + 3.4f, 0f, t)?.let { reaction = it }
            brain.onAccelerometer(0f, G, 0f, t + 200L)
            t += 500L
        }
        assertNotNull(reaction)
        assertEquals(MeedoSensorKind.WALKING, reaction?.kind)
        assertEquals(CatState.WALKING, reaction?.state)
        assertTrue(brain.pose.walking)
        // Stopping clears the walking pose.
        feed(brain, 0f, G, 0f, t + 2_000L, 10)
        assertTrue(!brain.pose.walking)
    }

    @Test
    fun `handling noise does not count as walking`() {
        val brain = settledBrain()
        var reaction: MeedoSensorReaction? = null
        // Irregular pulses with long gaps never reach a dozen steps.
        listOf(1_000L, 1_400L, 3_500L, 3_900L, 6_000L, 6_400L).forEach { t ->
            brain.onAccelerometer(0f, G + 3.4f, 0f, t)?.let { reaction = it }
            brain.onAccelerometer(0f, G, 0f, t + 200L)
        }
        assertNull(reaction)
        assertTrue(!brain.pose.walking)
    }

    @Test
    fun `sensor reaction ids never collide with the quiz brain`() {
        val reaction = shake(settledBrain(), 1_000L)!!
        assertTrue(reaction.id >= MeedoSensorBrain.ID_OFFSET)
        val presentation = reaction.toPresentation()
        assertEquals(reaction.message, presentation.message)
        assertEquals(CatState.SHAKEN, presentation.state)
    }

    private companion object {
        const val G = 9.81f
    }
}
