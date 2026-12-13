@file:Suppress(
    "MagicNumber", "ReturnCount", "LongMethod",
    "CyclomaticComplexMethod", "TooManyFunctions", "ComplexCondition"
)

package sy.medpro.watani.ui.mascot

import kotlin.math.atan2
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * «ميدو» sensor brain (owner order 2026-12-13): she is smart and
 * reacts to the phone itself — a shake makes her wobble and say
 * «هزيتني حيل» with replies that grow with the strength and the
 * repetition, tilting the phone tilts/slides her gently, flipping
 * it turns her over, dim light makes her sleepy and close her
 * eyes, and a hand very close to the proximity sensor surprises
 * her. Pure Kotlin, JVM-testable: Android sensor plumbing lives in
 * [MeedoSensorHub], which only registers sensors while ميدو is
 * actually visible and enabled.
 *
 * Anti-annoyance is built into every detector: thresholds well
 * above walking/handling noise, sustained-condition timers for
 * tilt/flip/dark/near, a cooldown per kind, and re-arm hysteresis
 * so one long condition speaks once, never in a loop. Every line
 * has a feminine form for female-doctors mode.
 */
enum class MeedoSensorKind {
    SHAKE, TILT, FLIP, FACE_DOWN_WAKE, DARK, LIGHT_WAKE, NEAR,
    HUG, CHARGING, CHARGED_FULL, WALKING
}

/**
 * Her continuous body pose from the sensors, separate from the
 * one-shot spoken reactions: [slideX] -1..1 (downhill slide),
 * [tiltDegrees] gentle display tilt (already capped), [sleepiness]
 * 0..1 from ambient light (eyelids + head droop), [flipped] when
 * the phone is upside down, [near] when something is very close.
 */
data class MeedoSensorPose(
    val slideX: Float = 0f,
    val tiltDegrees: Float = 0f,
    val sleepiness: Float = 0f,
    val flipped: Boolean = false,
    val near: Boolean = false,
    val walking: Boolean = false
) {
    companion object {
        val NEUTRAL = MeedoSensorPose()
    }
}

/** One spoken sensor reaction. [id] is offset far from the quiz
 * brain's ids so both can drive the same presentation slot. */
data class MeedoSensorReaction(
    val id: Long,
    val kind: MeedoSensorKind,
    val state: CatState,
    val message: String,
    val durationMs: Long,
    val level: Int,
    val intensity: Float
) {
    fun toPresentation(): CatPresentation =
        CatPresentation(id, state, message, durationMs, level, intensity)
}

class MeedoSensorBrain {

    var pose: MeedoSensorPose = MeedoSensorPose.NEUTRAL
        private set

    private var nextId = ID_OFFSET

    // Gravity low-pass estimate; linear acceleration is what shakes.
    private var gravityReady = false
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f

    // Shake: peaks of linear acceleration inside a short window.
    private val shakePeaks = mutableListOf<Pair<Long, Float>>()
    private var lastPeakAtMs = Long.MIN_VALUE / 2
    private var lastShakeAtMs = Long.MIN_VALUE / 2
    private var lastShakeReactionAtMs = Long.MIN_VALUE / 2
    private var shakeEpisodes = 0

    // Tilt / flip / face-down sustained timers + re-arm flags.
    private var tiltSinceMs: Long? = null
    private var tiltArmed = true
    private var pendingTilt = false
    private var lastTiltReactionAtMs = Long.MIN_VALUE / 2
    private var tiltCount = 0

    private var flipSinceMs: Long? = null
    private var flipActive = false
    private var pendingFlip = false
    private var lastFlipReactionAtMs = Long.MIN_VALUE / 2
    private var flipCount = 0

    private var faceDownSinceMs: Long? = null
    private var faceDownActive = false
    private var faceDownStartedAtMs = 0L
    private var pendingFaceDownWakeAtMs: Long? = null
    private var lastWakeReactionAtMs = Long.MIN_VALUE / 2

    // Light: smoothed sleepiness + dark entry with hysteresis.
    private var sleepiness = 0f
    private var darkSinceMs: Long? = null
    private var darkActive = false
    private var darkStartedAtMs = 0L
    private var lastDarkReactionAtMs = Long.MIN_VALUE / 2
    private var darkCount = 0

    // Proximity.
    private var nearSinceMs: Long? = null
    private var nearActive = false
    private var lastNearReactionAtMs = Long.MIN_VALUE / 2
    private var nearCount = 0


    // Long-press hug + leaf-dance pulses.
    private var lastHugReactionAtMs = Long.MIN_VALUE / 2
    private var hugCount = 0

    // Charging transitions (seeded silently on first sample).
    private var chargingSeeded = false
    private var wasPlugged = false
    private var fullAnnounced = false
    private var lastChargingReactionAtMs = Long.MIN_VALUE / 2
    private var chargingCount = 0

    // Walking inferred from the accelerometer only — the step
    // counter would need the ACTIVITY_RECOGNITION permission.
    private var previousTotalDeviation = 0f
    private var lastStepAtMs = Long.MIN_VALUE / 2
    private var stepCount = 0
    private var lastWalkReactionAtMs = Long.MIN_VALUE / 2
    private var walkCount = 0

    /**
     * Sensors were unregistered (ميدو hid / app paused): forget the
     * transient physical state so a stale tilt or a half-finished
     * shake never fires on return, but KEEP cooldowns and episode
     * counts so hiding and re-showing her cannot be used to spam.
     */
    fun resetTransient() {
        gravityReady = false
        shakePeaks.clear()
        tiltSinceMs = null
        pendingTilt = false
        flipSinceMs = null
        flipActive = false
        pendingFlip = false
        faceDownSinceMs = null
        faceDownActive = false
        pendingFaceDownWakeAtMs = null
        darkSinceMs = null
        nearSinceMs = null
        nearActive = false
        chargingSeeded = false
        fullAnnounced = false
        previousTotalDeviation = 0f
        stepCount = 0
        sleepiness = 0f
        pose = MeedoSensorPose.NEUTRAL
    }

    /**
     * One accelerometer sample (m/s², gravity included). Returns a
     * spoken reaction when a detector fires, else null; [pose] is
     * updated on every sample for the gentle continuous motion.
     */
    fun onAccelerometer(
        x: Float,
        y: Float,
        z: Float,
        nowMs: Long,
        feminine: Boolean = false
    ): MeedoSensorReaction? {
        if (!gravityReady) {
            // First sample after registering only seeds gravity, so
            // picking the phone up to look at her is never a "shake".
            gravityX = x
            gravityY = y
            gravityZ = z
            gravityReady = true
            updatePose()
            return null
        }
        val linearX = x - gravityX
        val linearY = y - gravityY
        val linearZ = z - gravityZ
        gravityX += GRAVITY_ALPHA * linearX
        gravityY += GRAVITY_ALPHA * linearY
        gravityZ += GRAVITY_ALPHA * linearZ
        val linearMagnitude = sqrt(
            linearX * linearX + linearY * linearY + linearZ * linearZ
        )
        val totalMagnitude = sqrt(x * x + y * y + z * z)
        val previousDeviation = previousTotalDeviation
        previousTotalDeviation = totalMagnitude - GRAVITY_MS2

        updatePose()
        updateTilt(nowMs)
        updateFlip(nowMs)
        updateFaceDown(nowMs)

        // Shake wins over the gentler reactions on the same sample;
        // the others stay pending and speak on a following sample.
        detectShake(linearMagnitude, totalMagnitude, nowMs, feminine)?.let { return it }
        if (pendingFlip) {
            pendingFlip = false
            if (nowMs - lastFlipReactionAtMs >= FLIP_COOLDOWN_MS) {
                lastFlipReactionAtMs = nowMs
                flipCount++
                return reaction(
                    MeedoSensorKind.FLIP, CatState.FLIPPED,
                    rotating(MeedoSensorLines.FLIP_MESSAGES, flipCount).pick(feminine),
                    DUR_FLIP, flipCount, 0.8f
                )
            }
        }
        pendingFaceDownWakeAtMs?.let { wakeAt ->
            pendingFaceDownWakeAtMs = null
            if (nowMs - wakeAt <= WAKE_PENDING_MS &&
                nowMs - lastWakeReactionAtMs >= WAKE_COOLDOWN_MS
            ) {
                lastWakeReactionAtMs = nowMs
                return reaction(
                    MeedoSensorKind.FACE_DOWN_WAKE, CatState.SLEEPY,
                    MeedoSensorLines.FACE_DOWN_WAKE_MESSAGE.pick(feminine),
                    DUR_WAKE, 1, 0.55f
                )
            }
        }
        if (pendingTilt) {
            pendingTilt = false
            if (nowMs - lastTiltReactionAtMs >= TILT_COOLDOWN_MS) {
                lastTiltReactionAtMs = nowMs
                tiltCount++
                return reaction(
                    MeedoSensorKind.TILT, CatState.GIGGLE,
                    rotating(MeedoSensorLines.TILT_MESSAGES, tiltCount).pick(feminine),
                    DUR_TILT, tiltCount, 0.5f
                )
            }
        }
        return detectWalking(linearMagnitude, totalMagnitude, previousDeviation, nowMs, feminine)
    }

    /**
     * One ambient-light sample (lux). Sleepiness follows the light
     * continuously; the spoken line fires once per dark spell.
     */
    fun onLight(lux: Float, nowMs: Long, feminine: Boolean = false): MeedoSensorReaction? {
        val target = sleepinessForLux(lux)
        sleepiness += (target - sleepiness) * SLEEPINESS_SMOOTHING
        pose = pose.copy(sleepiness = effectiveSleepiness())

        if (lux < DARK_LUX) {
            if (darkSinceMs == null) darkSinceMs = nowMs
            if (!darkActive && nowMs - (darkSinceMs ?: nowMs) >= DARK_SUSTAIN_MS) {
                darkActive = true
                darkStartedAtMs = nowMs
                if (nowMs - lastDarkReactionAtMs >= DARK_COOLDOWN_MS) {
                    lastDarkReactionAtMs = nowMs
                    darkCount++
                    return reaction(
                        MeedoSensorKind.DARK, CatState.SLEEPY,
                        rotating(MeedoSensorLines.DARK_MESSAGES, darkCount).pick(feminine),
                        DUR_DARK, darkCount, 0.45f
                    )
                }
            }
        } else if (lux > BRIGHT_LUX) {
            darkSinceMs = null
            if (darkActive) {
                darkActive = false
                // Only greet the light back after a real dark spell,
                // and under the same long cooldown as the dark line.
                if (nowMs - darkStartedAtMs >= LONG_DARK_MS &&
                    nowMs - lastDarkReactionAtMs >= DARK_COOLDOWN_MS
                ) {
                    lastDarkReactionAtMs = nowMs
                    return reaction(
                        MeedoSensorKind.LIGHT_WAKE, CatState.WELCOME,
                        MeedoSensorLines.LIGHT_WAKE_MESSAGE.pick(feminine),
                        DUR_WAKE, 1, 0.6f
                    )
                }
            }
        } else {
            // Between the thresholds: hysteresis band, keep state.
            darkSinceMs = null
        }
        return null
    }

    /**
     * One proximity sample. No permission exists for this sensor;
     * a hand must stay very close for a moment before she speaks,
     * and she speaks once per approach.
     */
    fun onProximity(
        distanceCm: Float,
        maxRangeCm: Float,
        nowMs: Long,
        feminine: Boolean = false
    ): MeedoSensorReaction? {
        if (maxRangeCm <= 0f) return null
        val threshold = minOf(NEAR_MAX_CM, maxRangeCm * NEAR_RANGE_FRACTION)
        val near = distanceCm <= threshold
        if (!near) {
            nearSinceMs = null
            nearActive = false
            pose = pose.copy(near = false)
            return null
        }
        if (nearSinceMs == null) nearSinceMs = nowMs
        if (!nearActive && nowMs - (nearSinceMs ?: nowMs) >= NEAR_SUSTAIN_MS) {
            nearActive = true
            pose = pose.copy(near = true)
            if (nowMs - lastNearReactionAtMs >= NEAR_COOLDOWN_MS) {
                lastNearReactionAtMs = nowMs
                nearCount++
                return reaction(
                    MeedoSensorKind.NEAR, CatState.NEAR,
                    rotating(MeedoSensorLines.NEAR_MESSAGES, nearCount).pick(feminine),
                    DUR_NEAR, nearCount, 0.7f
                )
            }
        }
        return null
    }

    /** Long-press hug: she hugs back, leaves dancing (haptic in the UI). */
    fun onHug(nowMs: Long, feminine: Boolean = false): MeedoSensorReaction? {
        if (nowMs - lastHugReactionAtMs < HUG_COOLDOWN_MS) return null
        lastHugReactionAtMs = nowMs
        hugCount++
        return reaction(
            MeedoSensorKind.HUG, CatState.HUGGED,
            rotating(MeedoSensorLines.HUG_MESSAGES, hugCount).pick(feminine),
            DUR_HUG, hugCount, 0.85f
        )
    }

    /**
     * Charging state from the sticky battery intent (no permission).
     * The first sample only seeds, so opening the app already plugged
     * in is silent; plugging in while she is visible speaks, and a
     * full battery speaks once per plug session. Unplugging is silent.
     */
    fun onCharging(
        plugged: Boolean,
        levelPercent: Int,
        nowMs: Long,
        feminine: Boolean = false
    ): MeedoSensorReaction? {
        if (!chargingSeeded) {
            chargingSeeded = true
            wasPlugged = plugged
            fullAnnounced = plugged && levelPercent >= 100
            return null
        }
        if (!plugged) {
            wasPlugged = false
            fullAnnounced = false
            return null
        }
        val justPlugged = !wasPlugged
        wasPlugged = true
        if (levelPercent >= 100 && !fullAnnounced) {
            fullAnnounced = true
            if (nowMs - lastChargingReactionAtMs >= CHARGING_COOLDOWN_MS) {
                lastChargingReactionAtMs = nowMs
                chargingCount++
                return reaction(
                    MeedoSensorKind.CHARGED_FULL, CatState.CHARGING,
                    MeedoSensorLines.CHARGED_FULL_MESSAGE.pick(feminine),
                    DUR_CHARGING, chargingCount, 0.9f
                )
            }
            return null
        }
        if (justPlugged && nowMs - lastChargingReactionAtMs >= CHARGING_COOLDOWN_MS) {
            lastChargingReactionAtMs = nowMs
            chargingCount++
            return reaction(
                MeedoSensorKind.CHARGING, CatState.CHARGING,
                rotating(MeedoSensorLines.CHARGING_MESSAGES, chargingCount).pick(feminine),
                DUR_CHARGING, chargingCount, 0.75f
            )
        }
        return null
    }

    // -------------------------------------------------------------
    // Detectors
    // -------------------------------------------------------------

    private fun detectShake(
        linearMagnitude: Float,
        totalMagnitude: Float,
        nowMs: Long,
        feminine: Boolean
    ): MeedoSensorReaction? {
        if (linearMagnitude < SHAKE_PEAK_THRESHOLD) return null
        // Pure rotation (tilting/flipping the phone) keeps the total
        // magnitude at gravity while the lagging gravity estimate
        // makes "linear" acceleration look large. A real shake is
        // translational: the total magnitude swings away from g.
        if (kotlin.math.abs(totalMagnitude - GRAVITY_MS2) < SHAKE_TOTAL_DEVIATION) {
            return null
        }
        // Peaks must be separate swings, not one long jolt sampled
        // many times; walking and handling stay far below threshold.
        if (nowMs - lastPeakAtMs < SHAKE_PEAK_GAP_MS) return null
        lastPeakAtMs = nowMs
        shakePeaks.removeAll { nowMs - it.first > SHAKE_WINDOW_MS }
        shakePeaks.add(nowMs to linearMagnitude)
        if (shakePeaks.size < SHAKE_MIN_PEAKS) return null
        if (nowMs - lastShakeReactionAtMs < SHAKE_COOLDOWN_MS) return null

        val strength = shakePeaks.maxOf { it.second }
        shakePeaks.clear()
        lastShakeReactionAtMs = nowMs
        shakeEpisodes = if (nowMs - lastShakeAtMs <= SHAKE_EPISODE_WINDOW_MS) {
            shakeEpisodes + 1
        } else {
            1
        }
        lastShakeAtMs = nowMs
        val line = shakeLine(strength, shakeEpisodes)
        return reaction(
            MeedoSensorKind.SHAKE, CatState.SHAKEN, line.pick(feminine),
            DUR_SHAKE + shakeEpisodes.coerceAtMost(4) * 150L,
            shakeEpisodes, shakeIntensity(strength)
        )
    }

    /**
     * Walking from rhythmic accelerometer pulses (no step-counter
     * permission): regular threshold crossings at a walking cadence
     * set her walking pose, and a dozen steps earn one line, then a
     * long cooldown. Irregular handling resets the count.
     */
    private fun detectWalking(
        linearMagnitude: Float,
        totalMagnitude: Float,
        previousDeviation: Float,
        nowMs: Long,
        feminine: Boolean
    ): MeedoSensorReaction? {
        if (linearMagnitude >= SHAKE_PEAK_THRESHOLD) {
            stepCount = 0
            if (pose.walking) pose = pose.copy(walking = false)
            return null
        }
        // Each step swings the total magnitude above gravity; the
        // upward crossing is the step, at a walking cadence.
        val deviation = totalMagnitude - GRAVITY_MS2
        val crossing = deviation > STEP_THRESHOLD &&
            previousDeviation <= STEP_THRESHOLD
        if (crossing && nowMs - lastStepAtMs >= STEP_MIN_GAP_MS) {
            stepCount = if (nowMs - lastStepAtMs > STEP_MAX_GAP_MS) 1 else stepCount + 1
            lastStepAtMs = nowMs
            if (stepCount >= WALKING_POSE_STEPS && !pose.walking) {
                pose = pose.copy(walking = true)
            }
            if (stepCount >= WALKING_MESSAGE_STEPS &&
                nowMs - lastWalkReactionAtMs >= WALK_COOLDOWN_MS
            ) {
                lastWalkReactionAtMs = nowMs
                walkCount++
                stepCount = 0
                return reaction(
                    MeedoSensorKind.WALKING, CatState.WALKING,
                    rotating(MeedoSensorLines.WALKING_MESSAGES, walkCount).pick(feminine),
                    DUR_WALKING, walkCount, 0.65f
                )
            }
            return null
        }
        if (stepCount > 0 && nowMs - lastStepAtMs > STEP_MAX_GAP_MS + 500L) {
            stepCount = 0
            if (pose.walking) pose = pose.copy(walking = false)
        }
        return null
    }

    private fun updatePose() {
        val rawTilt = Math.toDegrees(atan2(-gravityX.toDouble(), gravityY.toDouble())).toFloat()
        val uprightEnough = gravityY > FLAT_GRAVITY_FLOOR
        val displayTilt = if (!uprightEnough || kotlin.math.abs(rawTilt) < TILT_DEADZONE_DEG) {
            0f
        } else {
            rawTilt.coerceIn(-TILT_DISPLAY_CAP_DEG, TILT_DISPLAY_CAP_DEG)
        }
        val slide = if (displayTilt == 0f) {
            0f
        } else {
            (-gravityX / GRAVITY_MS2).coerceIn(-1f, 1f)
        }
        pose = pose.copy(
            slideX = slide,
            tiltDegrees = displayTilt,
            sleepiness = effectiveSleepiness(),
            flipped = flipActive
        )
    }

    private fun updateTilt(nowMs: Long) {
        val rawTilt = Math.toDegrees(atan2(-gravityX.toDouble(), gravityY.toDouble())).toFloat()
        val strongTilt = gravityY > FLAT_GRAVITY_FLOOR &&
            kotlin.math.abs(rawTilt) >= TILT_MESSAGE_DEG
        if (kotlin.math.abs(rawTilt) < TILT_REARM_DEG) {
            tiltArmed = true
            tiltSinceMs = null
            return
        }
        if (!strongTilt || !tiltArmed) {
            if (!strongTilt) tiltSinceMs = null
            return
        }
        if (tiltSinceMs == null) tiltSinceMs = nowMs
        if (nowMs - (tiltSinceMs ?: nowMs) >= TILT_SUSTAIN_MS) {
            tiltArmed = false
            tiltSinceMs = null
            pendingTilt = true
        }
    }

    private fun updateFlip(nowMs: Long) {
        if (gravityY < FLIP_GRAVITY_Y) {
            if (flipSinceMs == null) flipSinceMs = nowMs
            if (!flipActive && nowMs - (flipSinceMs ?: nowMs) >= FLIP_SUSTAIN_MS) {
                flipActive = true
                pendingFlip = true
                pose = pose.copy(flipped = true)
            }
        } else if (gravityY > FLIP_REARM_Y) {
            flipSinceMs = null
            flipActive = false
            pendingFlip = false
            pose = pose.copy(flipped = false)
        }
    }

    private fun updateFaceDown(nowMs: Long) {
        if (gravityZ < FACE_DOWN_GRAVITY_Z) {
            if (faceDownSinceMs == null) faceDownSinceMs = nowMs
            if (!faceDownActive &&
                nowMs - (faceDownSinceMs ?: nowMs) >= FACE_DOWN_SUSTAIN_MS
            ) {
                faceDownActive = true
                faceDownStartedAtMs = faceDownSinceMs ?: nowMs
                pose = pose.copy(sleepiness = effectiveSleepiness())
            }
        } else if (gravityZ > FACE_UP_GRAVITY_Z) {
            if (faceDownActive && nowMs - faceDownStartedAtMs >= FACE_DOWN_MIN_MS) {
                // She says nothing while face down (nobody can see
                // her); she comments when picked back up.
                pendingFaceDownWakeAtMs = nowMs
            }
            faceDownSinceMs = null
            faceDownActive = false
            pose = pose.copy(sleepiness = effectiveSleepiness())
        }
    }

    private fun effectiveSleepiness(): Float =
        if (faceDownActive) maxOf(sleepiness, FACE_DOWN_SLEEPINESS) else sleepiness

    private fun reaction(
        kind: MeedoSensorKind,
        state: CatState,
        message: String,
        durationMs: Long,
        level: Int,
        intensity: Float
    ): MeedoSensorReaction =
        MeedoSensorReaction(
            nextId++, kind, state, message, durationMs,
            level.coerceAtLeast(1), intensity.coerceIn(0f, 1f)
        )

    companion object {
        const val ID_OFFSET = 1_000_000L
        const val GRAVITY_MS2 = 9.81f
        const val GRAVITY_ALPHA = 0.18f

        // Shake: ~1.15g of linear acceleration, two separate swings.
        const val SHAKE_PEAK_THRESHOLD = 11.5f
        const val SHAKE_TOTAL_DEVIATION = 3f
        const val SHAKE_STRONG = 17f
        const val SHAKE_VIOLENT = 25f
        const val SHAKE_MIN_PEAKS = 2
        const val SHAKE_PEAK_GAP_MS = 110L
        const val SHAKE_WINDOW_MS = 1_100L
        const val SHAKE_COOLDOWN_MS = 2_600L
        const val SHAKE_EPISODE_WINDOW_MS = 15_000L

        const val TILT_DEADZONE_DEG = 6f
        const val TILT_DISPLAY_CAP_DEG = 20f
        const val TILT_MESSAGE_DEG = 38f
        const val TILT_REARM_DEG = 22f
        const val TILT_SUSTAIN_MS = 900L
        const val TILT_COOLDOWN_MS = 25_000L
        const val FLAT_GRAVITY_FLOOR = 3f

        const val FLIP_GRAVITY_Y = -6.5f
        const val FLIP_REARM_Y = -2f
        const val FLIP_SUSTAIN_MS = 700L
        const val FLIP_COOLDOWN_MS = 12_000L

        const val FACE_DOWN_GRAVITY_Z = -7f
        const val FACE_UP_GRAVITY_Z = -2f
        const val FACE_DOWN_SUSTAIN_MS = 900L
        const val FACE_DOWN_MIN_MS = 1_500L
        const val FACE_DOWN_SLEEPINESS = 0.85f
        const val WAKE_PENDING_MS = 3_000L
        const val WAKE_COOLDOWN_MS = 20_000L

        const val DARK_LUX = 8f
        const val BRIGHT_LUX = 35f
        const val DARK_SUSTAIN_MS = 2_500L
        const val LONG_DARK_MS = 20_000L
        const val DARK_COOLDOWN_MS = 90_000L
        // Light is an on-change sensor (few events), so each event
        // moves sleepiness most of the way; the UI animates the rest.
        const val SLEEPINESS_SMOOTHING = 0.55f

        const val NEAR_MAX_CM = 4f
        const val NEAR_RANGE_FRACTION = 0.9f
        const val NEAR_SUSTAIN_MS = 700L
        const val NEAR_COOLDOWN_MS = 30_000L

        const val HUG_COOLDOWN_MS = 6_000L
        const val CHARGING_COOLDOWN_MS = 45_000L

        const val STEP_THRESHOLD = 1.3f
        const val STEP_MIN_GAP_MS = 320L
        const val STEP_MAX_GAP_MS = 1_100L
        const val WALKING_POSE_STEPS = 6
        const val WALKING_MESSAGE_STEPS = 12
        const val WALK_COOLDOWN_MS = 180_000L

        const val DUR_SHAKE = 2_800L
        const val DUR_TILT = 2_600L
        const val DUR_FLIP = 3_000L
        const val DUR_DARK = 3_400L
        const val DUR_NEAR = 2_600L
        const val DUR_WAKE = 3_000L
        const val DUR_HUG = 3_400L
        const val DUR_CHARGING = 3_000L
        const val DUR_WALKING = 3_000L

        /** Shake wobble strength 0..1 from peak linear acceleration. */
        fun shakeIntensity(strength: Float): Float =
            (0.45f + (strength - SHAKE_PEAK_THRESHOLD) / 30f).coerceIn(0.45f, 1f)

        /**
         * The shake sentence: strength decides the first shake,
         * repetition escalates beyond it. The owner's exact line
         * «هزيتني حيل» leads every strength tier.
         */
        fun shakeLine(strength: Float, episodes: Int): MeedoLine = when {
            episodes >= 4 -> MeedoLine(
                "خلاص خلاص! هزيتني حيل ورأسي عم يدور، رحمتك",
                "خلاص خلاص! هزيتني حيل ورأسي عم يدور، رحمتكِ يا دكتورة"
            )
            episodes == 3 -> MeedoLine(
                "ثالث مرة! أنا ميدو مو خلاط، هزيتني حيل",
                "ثالث مرة! أنا ميدو مو خلاط، هزيتني حيل يا دكتورة"
            )
            episodes == 2 -> MeedoLine(
                "مرة ثانية؟ هزيتني حيل، صرت أدوخ وأضحك سوا",
                "مرة ثانية؟ هزيتني حيل، صرت أدوخ وأضحك سوا معكِ"
            )
            strength >= SHAKE_VIOLENT -> MeedoLine(
                "هزيتني حيل حيل حيل! عيوني صارت نجوم",
                "هزيتني حيل حيل حيل! عيوني صارت نجوم يا دكتورة"
            )
            strength >= SHAKE_STRONG -> MeedoLine(
                "هزيتني حيل! يا ساتر، دوّختني",
                "هزيتني حيل! يا ساتر، دوّختيني يا دكتورة"
            )
            else -> MeedoLine(
                "هزيتني حيل!",
                "هزيتني حيل يا دكتورة!"
            )
        }

        /** Sleepiness 0..1 from lux, log scale between dim and lit. */
        fun sleepinessForLux(lux: Float): Float {
            if (lux >= 60f) return 0f
            if (lux <= 2f) return 1f
            val value = (ln(60f) - ln(lux)) / (ln(60f) - ln(2f))
            return value.coerceIn(0f, 1f)
        }

        private fun rotating(messages: List<MeedoLine>, count: Int): MeedoLine =
            messages[(count - 1).coerceAtLeast(0) % messages.size]

    }
}
