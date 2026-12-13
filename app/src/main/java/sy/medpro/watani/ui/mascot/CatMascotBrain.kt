@file:Suppress("MagicNumber", "ReturnCount")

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
 * rendered sprite sheets (see MeedoSoboFigure). The stored BROWN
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
    val intensity: Float = 0.4f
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
    private var messageCursor = 0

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
                when {
                    !welcomed -> {
                        welcomed = true
                        lastStartAtMs = nowMs
                        present(CatState.WELCOME, pick(WELCOME_MESSAGES, feminine), DUR_WELCOME, 1, 0.6f)
                    }
                    nowMs - lastStartAtMs >= START_COOLDOWN_MS -> {
                        lastStartAtMs = nowMs
                        present(CatState.ENCOURAGE, pick(START_MESSAGES, feminine), DUR_ENCOURAGE, 1, 0.5f)
                    }
                    else -> null
                }
            }

            CatEvent.AnsweredCorrect -> {
                wrongStreak = 0
                correctStreak++
                breakReminder(nowMs, feminine) ?: run {
                    val line = streakLine(CORRECT_MESSAGES, correctStreak)
                    val state = if (correctStreak >= CELEBRATE_STREAK) {
                        CatState.CELEBRATE
                    } else {
                        CatState.SMILE
                    }
                    present(
                        state, line.pick(feminine), DUR_SMILE + correctStreak * DUR_PER_STREAK,
                        correctStreak, intensityFor(correctStreak)
                    )
                }
            }

            CatEvent.AnsweredWrong -> {
                correctStreak = 0
                wrongStreak++
                breakReminder(nowMs, feminine) ?: run {
                    val line = streakLine(WRONG_MESSAGES, wrongStreak)
                    val state = when {
                        wrongStreak <= 1 -> CatState.COMFORT_1
                        wrongStreak == 2 -> CatState.COMFORT_2
                        else -> CatState.COMFORT_3
                    }
                    present(
                        state, line.pick(feminine), DUR_COMFORT + wrongStreak * DUR_PER_STREAK,
                        wrongStreak, intensityFor(wrongStreak)
                    )
                }
            }

            CatEvent.Tapped -> {
                // Rapid taps count up 1-2-3-4, each with its own
                // reaction; a pause (or a fifth tap) restarts at 1.
                tapCount = if (nowMs - lastTapAtMs <= TAP_WINDOW_MS) tapCount % MAX_TAPS + 1 else 1
                lastTapAtMs = nowMs
                present(
                    CatState.GIGGLE, TAP_MESSAGES[tapCount - 1].pick(feminine),
                    DUR_GIGGLE, tapCount, 0.35f + tapCount * 0.15f
                )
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
        val line = BREAK_MESSAGES[(breakCount - 1) % BREAK_MESSAGES.size]
        return present(CatState.SLEEPY, line.pick(feminine), DUR_BREAK, breakCount, 0.55f)
    }

    private fun present(
        state: CatState,
        message: String,
        durationMs: Long,
        level: Int,
        intensity: Float
    ): CatPresentation =
        CatPresentation(nextId++, state, message, durationMs, level, intensity.coerceIn(0f, 1f))

    private fun pick(messages: List<MeedoLine>, feminine: Boolean): String {
        val message = messages[messageCursor % messages.size].pick(feminine)
        messageCursor++
        return message
    }

    companion object {
        const val CELEBRATE_STREAK = 3
        const val MAX_TAPS = 4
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

        /** Long-study break lines, rotating. */
        val BREAK_MESSAGES: List<MeedoLine> = listOf(
            MeedoLine(
                "صار لنا وقت طويل ندرس سوا… ريّح عيونك دقيقة وارجع لي، أنا ناطرتك",
                "صار لنا وقت طويل ندرس سوا… ريّحي عيونكِ دقيقة وارجعي لي، أنا ناطرتكِ"
            ),
            MeedoLine(
                "استراحة قصيرة يا بطل: مدّد ظهرك واشرب ماء، الأسئلة ما رح تهرب",
                "استراحة قصيرة يا بطلة: مدّدي ظهركِ واشربي ماء، الأسئلة ما رح تهرب"
            ),
            MeedoLine(
                "عيونك تعبت؟ أنا ميدو وبأمرك بحب: دقيقة راحة وبعدها نكمل أقوى",
                "عيونكِ تعبت؟ أنا ميدو وبأمركِ بحب: دقيقة راحة وبعدها نكمل أقوى يا دكتورة"
            )
        )

        /** Excitement grows with the streak: 1 → gentle, 10 → full. */
        fun intensityFor(streak: Int): Float =
            (0.3f + streak.coerceIn(1, 10) * 0.07f).coerceIn(0f, 1f)

        /**
         * The sentence for a streak count: counts 1..10 each have
         * their OWN sentence (never a repeat inside 1..10); beyond
         * 10 she rotates through the three strongest lines so two
         * consecutive answers never repeat and the tone stays at
         * full strength instead of dropping back to the mild first
         * line.
         */
        fun streakLine(messages: List<MeedoLine>, streak: Int): MeedoLine {
            require(messages.size == 10) { "streak lines must cover counts 1..10" }
            val count = streak.coerceAtLeast(1)
            return if (count <= 10) {
                messages[count - 1]
            } else {
                messages[7 + (count - 11) % 3]
            }
        }

        /** Correct-streak sentences, count 1..10 — ميدو's voice. */
        val CORRECT_MESSAGES: List<MeedoLine> = listOf(
            MeedoLine("صح! أنا ميدو، وابتسامتي بلّشت تكبر", "صح! أنا ميدو، وابتسامتي بلّشت تكبر يا دكتورة"),
            MeedoLine("صحتين ورا بعض! هيك الشغل يا بطل", "صحتين ورا بعض! هيك الشغل يا بطلة"),
            MeedoLine("ثلاثة صح متتالية! عم أقفز من الفرح", "ثلاثة صح متتالية! عم أقفز من الفرح فيكِ"),
            MeedoLine("أربعة! ما عم توقف، وأنا ما عم أهدأ", "أربعة! ما عم توقفي، وأنا ما عم أهدأ"),
            MeedoLine("خمسة صح! نصف الطريق للعشرة، كمّل", "خمسة صح! نصف الطريق للعشرة، كمّلي"),
            MeedoLine("ستة متتالية! عيوني عم تلمع من الحماس", "ستة متتالية! عيوني عم تلمع من الحماس فيكِ"),
            MeedoLine("سبعة! صرت تخوف الأسئلة نفسها", "سبعة! صرتِ تخوفين الأسئلة نفسها"),
            MeedoLine("ثمانية صح ورا بعض! هذا مستوى الأوائل", "ثمانية صح ورا بعض! هذا مستوى الأوائل يا دكتورة"),
            MeedoLine("تسعة! وحدة بس وبتصير عشرة كاملة", "تسعة! وحدة بس وبتصير عشرة كاملة معكِ"),
            MeedoLine("عشرة صح متتالية! أنا ميدو وبشهد: أنت أسطورة", "عشرة صح متتالية! أنا ميدو وبشهد: أنتِ أسطورة")
        )

        /** Wrong-streak sentences, count 1..10 — comfort, never blame. */
        val WRONG_MESSAGES: List<MeedoLine> = listOf(
            MeedoLine("أوه! غلطة وحدة ما بتزعّل، الغلطة بتعلّم", "أوه! غلطة وحدة ما بتزعّل، الغلطة بتعلّم يا دكتورة"),
            MeedoLine("سؤالين صعبين ورا بعض… أنا جنبك، كمّل", "سؤالين صعبين ورا بعض… أنا جنبكِ، كمّلي"),
            MeedoLine("ثلاثة؟ أنا زعلانة معك، بس واثقة فيك أكثر", "ثلاثة؟ أنا زعلانة معكِ، بس واثقة فيكِ أكثر"),
            MeedoLine("أربعة أخطاء… خد نفس عميق، وراجع الشرح على مهل", "أربعة أخطاء… خدي نفس عميق، وراجعي الشرح على مهل"),
            MeedoLine("خمسة، وأنا بعدني هون ما رحت لمكان. وحدة وحدة", "خمسة، وأنا بعدني هون ما رحت لمكان. وحدة وحدة يا دكتورة"),
            MeedoLine("ستة صعبة، بعرف. بس كل غلطة عم تثبّت معلومة براسك", "ستة صعبة، بعرف. بس كل غلطة عم تثبّت معلومة براسكِ"),
            MeedoLine("سبعة… تعبّت؟ استراحة قصيرة وارجع، أنا ناطرتك", "سبعة… تعبّتِ؟ استراحة قصيرة وارجعي، أنا ناطرتكِ"),
            MeedoLine("ثمانية وما استسلمت! هذا بحد ذاته انتصار", "ثمانية وما استسلمتِ! هذا بحد ذاته انتصار"),
            MeedoLine("تسعة أخطاء وأنت بعدك عم تحاول… أنا فخورة فيك", "تسعة أخطاء وأنتِ بعدكِ عم تحاولين… أنا فخورة فيكِ"),
            MeedoLine("عشرة، ولسّا واقف! اللي ما بيوقف ما بيخسر، يلا نكسرها سوا", "عشرة، ولسّا واقفة! اللي ما بتوقف ما بتخسر، يلا نكسرها سوا")
        )

        /** Tap reactions 1..4 — each count its own joke. */
        val TAP_MESSAGES: List<MeedoLine> = listOf(
            MeedoLine("هيهي! أنا ميدو، دغدغتني", "هيهي! أنا ميدو، دغدغتني يا دكتورة"),
            MeedoLine("ضغطتين؟ صرت تعرف مكاني، يا بطل", "ضغطتين؟ صرتِ تعرفين مكاني، يا بطلة"),
            MeedoLine("ثلاث ضغطات! عم أدوخ من الضحك، بس كمّل أسئلة", "ثلاث ضغطات! عم أدوخ من الضحك، بس كمّلي أسئلة"),
            MeedoLine("أربع ضغطات! خلاص، أنا رسمياً صديقتك، يلا نرجع نكسر الأسئلة", "أربع ضغطات! خلاص، أنا رسمياً صديقتكِ، يلا نرجع نكسر الأسئلة")
        )

        private val WELCOME_MESSAGES = listOf(
            MeedoLine("أهلاً فيك! أنا ميدو، معك بهالأسئلة من أولها", "أهلاً فيكِ! أنا ميدو، معكِ بهالأسئلة من أولها"),
            MeedoLine("نوّرت! أنا ميدو، جاهز نحل سوا؟", "نوّرتِ! أنا ميدو، جاهزة نحل سوا؟")
        )
        private val START_MESSAGES = listOf(
            MeedoLine("يلا، أسئلة جديدة وطاقة جديدة! أنا ميدو وجاهزة", "يلا، أسئلة جديدة وطاقة جديدة! أنا ميدو وجاهزة معكِ"),
            MeedoLine("رجعت؟ أنا ميدو ناطرتك، وأنت قدّها", "رجعتِ؟ أنا ميدو ناطرتكِ، وأنتِ قدّها")
        )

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

        /** Home greeting for a study streak — the longer the run,
         * the bigger ميدو's smile and the stronger her push for more. */
        fun streakMessage(days: Int, feminine: Boolean): String {
            val line = when {
                days <= 0 -> MeedoLine(
                    "أنا ميدو! اليوم أول يوم بسلسلتك، حلّ كم سؤال ونبدأ العدّ سوا",
                    "أنا ميدو! اليوم أول يوم بسلسلتكِ، حلّي كم سؤال ونبدأ العدّ سوا"
                )
                days == 1 -> MeedoLine(
                    "يوم واحد من الدراسة! بداية السلسلة، بكرا منخليها يومين",
                    "يوم واحد من الدراسة! بداية السلسلة، بكرا منخليها يومين يا دكتورة"
                )
                days == 2 -> MeedoLine(
                    "يومان ورا بعض! ابتسامتي كبرت، كمّل لثلاثة",
                    "يومان ورا بعض! ابتسامتي كبرت، كمّلي لثلاثة"
                )
                days in 3..4 -> MeedoLine(
                    "${arabicDays(days)} متتالية! عم أقفز، لا توقف هون",
                    "${arabicDays(days)} متتالية! عم أقفز، لا توقفي هون"
                )
                days in 5..6 -> MeedoLine(
                    "${arabicDays(days)} بلا انقطاع! صرت عادة، وأنا عم أضحك كل يوم أكثر",
                    "${arabicDays(days)} بلا انقطاع! صرتِ عادة، وأنا عم أضحك كل يوم أكثر"
                )
                days in 7..13 -> MeedoLine(
                    "${arabicDays(days)} متتالية! أسبوع كامل وأكثر، أنت وحش دراسة",
                    "${arabicDays(days)} متتالية! أسبوع كامل وأكثر، أنتِ وحش دراسة"
                )
                days in 14..29 -> MeedoLine(
                    "${arabicDays(days)}! سلسلتك صارت أسطورة، وأنا ميدو شاهدة عليها",
                    "${arabicDays(days)}! سلسلتكِ صارت أسطورة، وأنا ميدو شاهدة عليها"
                )
                else -> MeedoLine(
                    "${arabicDays(days)} متتالية! ما عاد في شي يوقفك، ولا يوقفني عن الاحتفال فيك",
                    "${arabicDays(days)} متتالية! ما عاد في شي يوقفكِ، ولا يوقفني عن الاحتفال فيكِ"
                )
            }
            return line.pick(feminine)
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
