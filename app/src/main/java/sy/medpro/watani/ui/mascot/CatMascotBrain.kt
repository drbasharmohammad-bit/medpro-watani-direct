@file:Suppress("MagicNumber", "ReturnCount", "LongMethod", "CyclomaticComplexMethod")

package sy.medpro.watani.ui.mascot

/**
 * «ميدو» — the Med Pro Watani sprout. Pure Kotlin, JVM-testable.
 *
 * Owner orders (2026-12-13, final): her name is ميدو everywhere in
 * the UI; she is ON by default when the update reaches students and
 * the student may turn her off in Settings; natural green by default with
 * four tint colours; her own living animations (wave, nod,
 * talk, listen, idle; excitement grows with progress);
 * she greets the home screen with the study-day streak and says
 * the app's encouraging/support messages herself in her speech
 * bubble; taps 1-4 each get their own playful reaction; wrong and
 * correct streaks each get a DIFFERENT sentence for every count
 * 1..10 (no repeats, no blame, in ميدو's voice); in female-doctors
 * mode every sentence addresses the doctor in the feminine.
 *
 * The artwork is the licensed "Sobo" sprout by Patgrivet
 * (CC BY, Rive Marketplace 28761-54484), owner-chosen 2026-12-13
 * to replace the brown cat; her timeline animations ship as
 * original .riv on the real Rive runtime (see MeedoSoboFigure). The stored BROWN
 * colour value now means her natural green («طبيعي»). Attribution
 * lives ONLY in the credits block, never in student UI.
 */
enum class CatColor(val label: String) {
    BROWN("طبيعي"),
    GRAY("رمادي"),
    MAROON("عنابي"),
    BLUE("أزرق"),
    PINK("زهري");

    companion object {
        fun fromName(name: String?): CatColor =
            entries.firstOrNull { it.name == name } ?: BROWN
    }
}

enum class CatState {
    WELCOME, ENCOURAGE, SMILE, CELEBRATE, COMFORT_1, COMFORT_2, COMFORT_3, GIGGLE, STREAK,

    // Sensor reactions (owner order 2026-12-13, MeedoSensorBrain):
    // shaken dizzy, sleepy in dim light, flipped upside down, and
    // surprised by something very close to the proximity sensor.
    SHAKEN, SLEEPY, FLIPPED, NEAR,

    // Long-press hug (leaf-dance pulses), charging, walking. (Blow/mic feature
    // cancelled by the owner 2026-12-13 — never re-add it.)
    HUGGED, CHARGING, WALKING
}

sealed interface CatEvent {
    data object SessionStarted : CatEvent
    data object AnsweredCorrect : CatEvent
    data object AnsweredWrong : CatEvent
    data object Tapped : CatEvent

    /** Every question of the sitting is answered (quiz wiring). */
    data object SessionEnded : CatEvent
}

/**
 * One appearance of ميدو. [level] is the streak/tap count behind it
 * (1..10+), [intensity] 0..1 scales her smile, bounce and sparkles:
 * the longer the streak, the bigger the excitement.
 */
data class CatPresentation(
    val id: Long,
    val state: CatState,
    val message: String,
    val durationMs: Long,
    val level: Int = 1,
    val intensity: Float = 0.4f,
    /** Catalogue scene behind this appearance (clip + effect). */
    val clip: MeedoClipKind? = null,
    val effect: MeedoEffect = MeedoEffect.NONE,
    val category: MeedoCategory? = null
)

/** A sentence in both address forms: masculine (default) and the
 * feminine form used in female-doctors mode. */
data class MeedoLine(val masculine: String, val feminine: String) {
    fun pick(feminineMode: Boolean): String = if (feminineMode) feminine else masculine
}

/**
 * Streaks + anti-annoyance throttles. Answer reactions always show
 * (owner order: with the solving) but are short and self-hiding;
 * session-start encouragement is throttled so hopping between
 * quizzes never spams. [nowMs] is injected for tests.
 */
class CatMascotBrain {

    var wrongStreak: Int = 0
        private set
    var correctStreak: Int = 0
        private set
    var tapCount: Int = 0
        private set

    private var nextId = 1L
    private var welcomed = false
    private var lastStartAtMs = Long.MIN_VALUE / 2
    private var lastTapAtMs = Long.MIN_VALUE / 2

    // Shuffle-bag over the ~200-reaction catalogue: random order,
    // never the same line twice in a row from one pool.
    private val picker = MeedoReactionPicker()

    // Session totals for achievements and the session-end scene.
    private var sessionAnswered = 0
    private var sessionCorrect = 0
    private var sessionEnded = false
    private val achievementsShown = mutableSetOf<Int>()

    // Long-study care (owner's ten suggestions): continuous solving
    // time across quiz hops; a gap resets the clock.
    private var studyStartedAtMs: Long? = null
    private var lastAnswerAtMs: Long? = null
    private var lastBreakReminderAtMs = Long.MIN_VALUE / 2
    private var breakCount = 0

    fun onEvent(event: CatEvent, nowMs: Long, feminine: Boolean = false): CatPresentation? =
        when (event) {
            CatEvent.SessionStarted -> {
                wrongStreak = 0
                correctStreak = 0
                sessionAnswered = 0
                sessionCorrect = 0
                sessionEnded = false
                achievementsShown.clear()
                when {
                    !welcomed -> {
                        welcomed = true
                        lastStartAtMs = nowMs
                        present(
                            picker.pick(MeedoReactions.pool(MeedoCategory.SESSION_START, 1)),
                            feminine, DUR_WELCOME, 1, 0.6f
                        )
                    }
                    nowMs - lastStartAtMs >= START_COOLDOWN_MS -> {
                        lastStartAtMs = nowMs
                        present(
                            picker.pick(MeedoReactions.pool(MeedoCategory.SESSION_START, 2)),
                            feminine, DUR_ENCOURAGE, 1, 0.5f
                        )
                    }
                    else -> null
                }
            }

            CatEvent.AnsweredCorrect -> {
                val comeback = wrongStreak >= COMEBACK_WRONG_STREAK
                wrongStreak = 0
                correctStreak++
                sessionAnswered++
                sessionCorrect++
                breakReminder(nowMs, feminine) ?: run {
                    val reaction = when {
                        comeback -> picker.pick(
                            MeedoReactions.pool(MeedoCategory.SUPPORT, 1)
                        )
                        // Beyond ten: pure joy scenes, even when a
                        // session milestone lands inside the streak.
                        correctStreak > 10 ->
                            picker.pick(MeedoReactions.pool(MeedoCategory.JOY, 1))
                        achievementMilestone() ->
                            picker.pick(MeedoReactions.pool(MeedoCategory.ACHIEVEMENT, 1))
                        else -> picker.pick(
                            MeedoReactions.pool(
                                MeedoCategory.CORRECT_STREAK, correctStreak
                            )
                        )
                    }
                    present(
                        reaction, feminine,
                        DUR_SMILE + correctStreak.coerceAtMost(10) * DUR_PER_STREAK,
                        correctStreak, intensityFor(correctStreak)
                    )
                }
            }

            CatEvent.AnsweredWrong -> {
                correctStreak = 0
                wrongStreak++
                sessionAnswered++
                breakReminder(nowMs, feminine) ?: run {
                    // Beyond ten she stops counting and simply
                    // consoles — white tear and all (COMFORT pool).
                    val reaction = if (wrongStreak > 10) {
                        picker.pick(MeedoReactions.pool(MeedoCategory.COMFORT, 1))
                    } else {
                        picker.pick(
                            MeedoReactions.pool(MeedoCategory.WRONG_STREAK, wrongStreak)
                        )
                    }
                    present(
                        reaction, feminine,
                        DUR_COMFORT + wrongStreak.coerceAtMost(10) * DUR_PER_STREAK,
                        wrongStreak, intensityFor(wrongStreak)
                    )
                }
            }

            CatEvent.Tapped -> {
                // Rapid taps count up 1-2-3-4, each count its own
                // pool; beyond four she has a «نقرات أكثر» pool.
                // A pause restarts the count at one.
                tapCount = if (nowMs - lastTapAtMs <= TAP_WINDOW_MS) tapCount + 1 else 1
                lastTapAtMs = nowMs
                val level = tapCount.coerceAtMost(MAX_TAP_LEVEL)
                present(
                    picker.pick(MeedoReactions.pool(MeedoCategory.TAP, level)),
                    feminine, DUR_GIGGLE, tapCount,
                    0.35f + level * 0.13f
                )
            }

            CatEvent.SessionEnded -> {
                // Only a sitting she actually watched (answers in
                // this brain session) earns the end scene, once —
                // reopening a finished quiz stays silent.
                if (sessionEnded || sessionAnswered == 0) {
                    null
                } else {
                    sessionEnded = true
                    val ratio = sessionCorrect.toFloat() / sessionAnswered
                    val tier = when {
                        sessionCorrect == sessionAnswered -> 1
                        ratio >= 0.75f -> 2
                        ratio >= 0.45f -> 3
                        else -> 4
                    }
                    present(
                        picker.pick(MeedoReactions.pool(MeedoCategory.SESSION_END, tier)),
                        feminine, DUR_SESSION_END, tier,
                        if (tier <= 2) 0.95f else 0.6f
                    )
                }
            }
        }

    /**
     * Long-study care: after 25 minutes of continuous solving she
     * asks for a short break (eyes, back, water) instead of the
     * answer reaction — once per 25 minutes, streaks untouched.
     * A 10-minute gap between answers resets the study clock, so
     * hopping between quizzes keeps counting but a real break does
     * not get nagged about.
     */
    private fun breakReminder(nowMs: Long, feminine: Boolean): CatPresentation? {
        val started = studyStartedAtMs
        val lastAnswer = lastAnswerAtMs
        if (started == null || lastAnswer == null ||
            nowMs - lastAnswer > STUDY_GAP_RESET_MS
        ) {
            studyStartedAtMs = nowMs
            lastAnswerAtMs = nowMs
            return null
        }
        lastAnswerAtMs = nowMs
        if (nowMs - started < STUDY_BREAK_MS ||
            nowMs - lastBreakReminderAtMs < STUDY_BREAK_MS
        ) {
            return null
        }
        lastBreakReminderAtMs = nowMs
        breakCount++
        return present(
            picker.pick(MeedoReactions.pool(MeedoCategory.LONG_STUDY, 1)),
            feminine, DUR_BREAK, breakCount, 0.55f
        )
    }

    private fun present(
        reaction: MeedoReaction,
        feminine: Boolean,
        durationMs: Long,
        level: Int,
        intensity: Float
    ): CatPresentation = CatPresentation(
        id = nextId++,
        state = reaction.state,
        message = reaction.line.pick(feminine),
        durationMs = durationMs,
        level = level,
        intensity = intensity.coerceIn(0f, 1f),
        clip = reaction.clip,
        effect = reaction.effect,
        category = reaction.category
    )

    /** Session milestones worth an achievement scene, once each. */
    private fun achievementMilestone(): Boolean {
        val milestone = ACHIEVEMENT_ANSWERED.firstOrNull { it == sessionAnswered }
            ?: ACHIEVEMENT_CORRECT.firstOrNull { it == sessionCorrect }
            ?: return false
        return achievementsShown.add(milestone)
    }

    companion object {
        const val CELEBRATE_STREAK = 3
        /** Tap pools exist for counts 1..4 and «أكثر» (level 5). */
        const val MAX_TAP_LEVEL = 5
        const val COMEBACK_WRONG_STREAK = 3
        const val DUR_SESSION_END = 4_500L
        val ACHIEVEMENT_ANSWERED = listOf(25, 50, 100, 200)
        val ACHIEVEMENT_CORRECT = listOf(20, 40, 75, 150)
        const val TAP_WINDOW_MS = 1_600L
        const val START_COOLDOWN_MS = 120_000L
        const val DUR_WELCOME = 3_800L
        const val DUR_ENCOURAGE = 3_000L
        const val DUR_SMILE = 1_700L
        const val DUR_COMFORT = 2_400L
        const val DUR_PER_STREAK = 120L
        const val DUR_GIGGLE = 2_200L
        const val STUDY_BREAK_MS = 25L * 60_000L
        const val STUDY_GAP_RESET_MS = 10L * 60_000L
        const val DUR_BREAK = 4_200L

        /** Long-study break lines (catalogue pool). */
        val BREAK_MESSAGES: List<MeedoLine> =
            MeedoReactions.pool(MeedoCategory.LONG_STUDY, 1).map { it.line }

        /** Excitement grows with the streak: 1 → gentle, 10 → full. */
        fun intensityFor(streak: Int): Float =
            (0.3f + streak.coerceIn(1, 10) * 0.07f).coerceIn(0f, 1f)

        /** First sentence of each correct-streak count 1..10. */
        val CORRECT_MESSAGES: List<MeedoLine> = (1..10).map { count ->
            MeedoReactions.pool(MeedoCategory.CORRECT_STREAK, count).first().line
        }

        /** First sentence of each wrong-streak count 1..10. */
        val WRONG_MESSAGES: List<MeedoLine> = (1..10).map { count ->
            MeedoReactions.pool(MeedoCategory.WRONG_STREAK, count).first().line
        }

        /** First tap sentence for counts 1..4. */
        val TAP_MESSAGES: List<MeedoLine> = (1..4).map { count ->
            MeedoReactions.pool(MeedoCategory.TAP, count).first().line
        }

        // ---------------------------------------------------------
        // Study-day streak (home screen)
        // ---------------------------------------------------------

        /**
         * Consecutive study days from the app's existing local
         * daily-activity record (yyyy-MM-dd → answered count, kept
         * for the last 35 days by OfflineStudyVault — no new server,
         * no new tracking). The streak is alive if today OR
         * yesterday has activity, so opening the app in the morning
         * before answering still shows yesterday's run and invites
         * keeping it. [todayEpochDay] is injected for tests.
         */
        fun studyStreakDays(dailyActivity: Map<String, Int>, todayEpochDay: Long): Int {
            val activeDays = dailyActivity.entries
                .filter { it.value > 0 }
                .mapNotNull { parseEpochDay(it.key) }
                .toSet()
            var cursor = when {
                todayEpochDay in activeDays -> todayEpochDay
                todayEpochDay - 1 in activeDays -> todayEpochDay - 1
                else -> return 0
            }
            var streak = 0
            while (cursor in activeDays) {
                streak++
                cursor--
            }
            return streak
        }

        /** yyyy-MM-dd → epoch day, or null when malformed. Pure math
         * (Howard Hinnant's civil-from-days inverse) so unit tests
         * need no Android date APIs. */
        fun parseEpochDay(date: String): Long? {
            val parts = date.split("-")
            if (parts.size != 3) return null
            val year = parts[0].toIntOrNull() ?: return null
            val month = parts[1].toIntOrNull() ?: return null
            val day = parts[2].toIntOrNull() ?: return null
            if (month !in 1..12 || day !in 1..31) return null
            val y = if (month <= 2) year - 1 else year
            val era = if (y >= 0) y else y - 399
            val yoe = era / 400
            val mp = (month + 9) % 12
            val doy = (153 * mp + 2) / 5 + day - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            return era.toLong() * 146_097L + doe - 719_468L
        }

        /** Arabic day count: يوم واحد، يومان، ثلاثة أيام… */
        fun arabicDays(days: Int): String = when {
            days <= 0 -> "لا أيام بعد"
            days == 1 -> "يوم واحد"
            days == 2 -> "يومان"
            days in 3..10 -> "${arabicNumberWord(days)} أيام"
            days == 11 -> "أحد عشر يوماً"
            days == 12 -> "اثنا عشر يوماً"
            days in 13..19 -> "${arabicNumberWord(days - 10)} عشر يوماً"
            days % 10 == 0 -> "${arabicTensWord(days / 10)}ون يوماً"
            else -> "$days يوماً"
        }

        private fun arabicTensWord(tens: Int): String = when (tens) {
            2 -> "عشر"
            3 -> "ثلاث"
            else -> arabicNumberWord(tens)
        }

        private fun arabicNumberWord(n: Int): String = when (n) {
            3 -> "ثلاثة"
            4 -> "أربعة"
            5 -> "خمسة"
            6 -> "ستة"
            7 -> "سبعة"
            8 -> "ثمانية"
            9 -> "تسعة"
            10 -> "عشرة"
            2 -> "عشر"
            else -> n.toString()
        }

        /** Day-streak tier for a run length (catalogue levels). */
        fun dayStreakTier(days: Int): Int = when {
            days <= 0 -> 0
            days == 1 -> 1
            days == 2 -> 2
            days in 3..4 -> 3
            days in 5..6 -> 4
            days in 7..13 -> 5
            days in 14..29 -> 6
            else -> 7
        }

        /**
         * Home greeting for a study streak — the longer the run,
         * the bigger ميدو's smile. The variant rotates by the day
         * count itself, so recomposition never flickers between
         * sentences while different days hear different lines.
         */
        fun streakMessage(days: Int, feminine: Boolean): String {
            val pool = MeedoReactions.pool(
                MeedoCategory.DAY_STREAK, dayStreakTier(days)
            )
            val reaction = pool[days.coerceAtLeast(0) % pool.size]
            return reaction.line.pick(feminine)
                .replace("{days}", arabicDays(days))
        }

        /** Smile/bounce intensity for a study streak. */
        fun streakIntensity(days: Int): Float = when {
            days <= 0 -> 0.3f
            days == 1 -> 0.45f
            days == 2 -> 0.55f
            days in 3..4 -> 0.65f
            days in 5..6 -> 0.75f
            days in 7..13 -> 0.85f
            days in 14..29 -> 0.95f
            else -> 1f
        }

        /** Header ميدو says the support/encouraging messages under. */
        fun supportHeader(feminine: Boolean): String =
            if (feminine) "ميدو تقول لكِ" else "ميدو تقول لك"
    }
}
