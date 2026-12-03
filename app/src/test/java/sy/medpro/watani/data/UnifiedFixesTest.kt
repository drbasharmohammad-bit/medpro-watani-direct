package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.ui.clinical.evaluateCalcSpec
import sy.medpro.watani.ui.clinical.CalcOutcome

/**
 * Unified fixes build (Nov 2026) regression tests:
 * - Blake2b vectors generated with Python hashlib.blake2b (the exact
 *   call the publishing pipeline used for the questions/ manifest).
 * - MELD-Na OPTN floor rule (F-10).
 * - Answer-key resolution (F-08): valid keys resolve exactly as the
 *   legacy normalizer did; invalid keys are rejected, never mapped to 0.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S12: test scope
// — the swallow IS the assertion subject (rejection flag asserted right after).
@Suppress("SwallowedException")
class UnifiedFixesTest {

    @Test
    fun blake2b8VectorsMatchPython() {
        assertEquals("e4a6a0577479b2b4", Blake2b.hashHex(ByteArray(0)))
        assertEquals("d8bb14d833d59559", Blake2b.hashHex("abc".toByteArray(Charsets.UTF_8)))
        assertEquals(
            "572983d150ac98cb",
            Blake2b.hashHex(ByteArray(300) { (it % 251).toByte() })
        )
        assertEquals(
            "ba80a53f981c4d0d6a2797b69f12f6e94c212f14685ac4b74b12bb6fdbffa2d17d87" +
                "c5392aab792dc252d5de4533cc9518d38aa8dbf1925ab92386edd4009923",
            Blake2b.hashHex("abc".toByteArray(Charsets.UTF_8), digestSize = 64)
        )
    }

    @Test
    fun meldNaFloorRule() {
        // Below/at the floor: MELD-Na == MELD (OPTN), NOT the formula.
        val floored = evaluateCalcSpec("meld_na", mapOf("meld" to 8.0, "na" to 125.0))
        assertTrue(floored is CalcOutcome.Value && floored.text.startsWith("MELD-Na = 8 "))
        val floored10 = evaluateCalcSpec("meld_na", mapOf("meld" to 10.0, "na" to 130.0))
        assertTrue(floored10 is CalcOutcome.Value && floored10.text.startsWith("MELD-Na = 10 "))
        // Above the floor: the documented formula example, unchanged.
        val normal = evaluateCalcSpec("meld_na", mapOf("meld" to 20.0, "na" to 130.0))
        assertTrue(normal is CalcOutcome.Value && normal.text.startsWith("MELD-Na = 25 "))
    }

    private fun q(correct: Any?, indices: List<Any>? = null) = QuestionDto(
        id = "t", text = "q", options = listOf("a", "b", "c", "d"),
        optionLabels = null, correct = correct, correctIndices = indices,
        explanation = null, years = null, source = null, session = null,
        topics = null, free = null
    )

    private fun qL(correct: Any?, options: List<String>, labels: List<String>?) = QuestionDto(
        id = "t", text = "q", options = options,
        optionLabels = labels, correct = correct, correctIndices = null,
        explanation = null, years = null, source = null, session = null,
        topics = null, free = null
    )

    @Test
    fun validKeysResolveExactlyAsLegacy() {
        val opts = listOf("a", "b", "c", "d")
        assertEquals(listOf(2), getCorrectIndices(q(2.0), opts))
        assertEquals(listOf(1), getCorrectIndices(q("1"), opts))
        assertEquals(listOf(3), getCorrectIndices(q("د"), opts))
        assertEquals(listOf(0), getCorrectIndices(q("أ"), opts))
        assertEquals(listOf(2), getCorrectIndices(q("c"), opts))
        assertEquals(listOf(1, 3), getCorrectIndices(q(null, listOf(1.0, 3.0)), opts))
        // Option-text match path of the legacy normalizer.
        assertEquals(listOf(1), getCorrectIndices(q("b"), opts))
    }

    @Test
    fun labelKeyedQuestionsResolveViaLabelsAndExtendedMap() {
        // 1.2.52 (diagnosis 27 Nov 2026): content families whose
        // records carry their own optionLabels (UWorld) name keys
        // by those labels — «هـ» is ه + tatweel (U+0640), the
        // canonical fifth label (cf. DAWRA_OPTION_LABELS). The
        // legacy static map knew only plain «ه» and stopped at
        // index 4, so every such key fell through to null and the
        // question rendered with no answer reveal at all.
        val labels5 = listOf("أ", "ب", "ج", "د", "هـ")
        val opts5 = listOf("a", "b", "c", "d", "e")
        // Via the record's own labels.
        assertEquals(listOf(4), getCorrectIndices(qL("هـ", opts5, labels5), opts5))
        // Via the extended static map (no labels on the record).
        assertEquals(listOf(4), getCorrectIndices(qL("هـ", opts5, null), opts5))
        // Beyond the legacy ceiling: «و»/«ز»/«ح»/«ط» → 5/6/7/8.
        val opts6 = opts5 + "f"
        val opts7 = opts6 + "g"
        val opts8 = opts7 + "h"
        val opts9 = opts8 + "i"
        assertEquals(listOf(5), getCorrectIndices(qL("و", opts6, null), opts6))
        assertEquals(listOf(6), getCorrectIndices(qL("ز", opts7, null), opts7))
        assertEquals(listOf(7), getCorrectIndices(qL("ح", opts8, null), opts8))
        assertEquals(listOf(8), getCorrectIndices(qL("ط", opts9, null), opts9))
        // Labels beyond the map's letters resolve from the record
        // itself (a family-specific label the map cannot know).
        val opts4 = listOf("a", "b", "c", "d")
        assertEquals(
            listOf(2),
            getCorrectIndices(qL("خ3", opts4, listOf("خ1", "خ2", "خ3", "خ4")), opts4)
        )
        // A key the static map already knows resolves identically
        // with labels present (map step precedes the labels step).
        assertEquals(
            listOf(1),
            getCorrectIndices(qL("ب", opts4, listOf("أ", "ب", "ج", "د")), opts4)
        )
    }

    @Test
    fun unknownLabelKeyStaysRejected() {
        // A label key that is neither in the static map nor in the
        // record's own labels must stay null — never an invented
        // index (F-08 discipline, unchanged by the 1.2.52 steps).
        val opts4 = listOf("a", "b", "c", "d")
        val before = invalidCorrectKeyCount.get()
        assertTrue(
            getCorrectIndices(qL("خ", opts4, listOf("أ", "ب", "ج", "د")), opts4).isEmpty()
        )
        // «و» is index 5 in the extended map, but with only four
        // options it is out of range and stays rejected.
        assertTrue(getCorrectIndices(qL("و", opts4, null), opts4).isEmpty())
        assertEquals(before + 2, invalidCorrectKeyCount.get())
    }

    @Test
    fun uworldLabelShapesResolveWithoutInvalidCount() {
        // Representative shapes sampled from the published UWorld
        // bank (diagnosis 27 Nov 2026): label keys at the fifth
        // and sixth positions, resolved by the record's labels.
        val before = invalidCorrectKeyCount.get()
        val opts5 = listOf("a", "b", "c", "d", "e")
        assertEquals(
            listOf(4),
            getCorrectIndices(qL("هـ", opts5, listOf("أ", "ب", "ج", "د", "هـ")), opts5)
        )
        val opts6 = opts5 + "f"
        assertEquals(
            listOf(5),
            getCorrectIndices(qL("و", opts6, listOf("أ", "ب", "ج", "د", "هـ", "و")), opts6)
        )
        assertEquals(before, invalidCorrectKeyCount.get())
    }

    @Test
    fun invalidKeysAreRejectedNotMappedToZero() {
        val opts = listOf("a", "b", "c", "d")
        val before = invalidCorrectKeyCount.get()
        assertTrue(getCorrectIndices(q(null), opts).isEmpty())
        assertTrue(getCorrectIndices(q(9.0), opts).isEmpty())
        assertTrue(getCorrectIndices(q("غير موجود"), opts).isEmpty())
        // A partially corrupt correctIndices list rejects the question.
        assertTrue(getCorrectIndices(q(null, listOf(1.0, 9.0)), opts).isEmpty())
        assertEquals(before + 4, invalidCorrectKeyCount.get())
    }

    @Test
    fun libraryVideosOnlyStripsBooksAndBooksOnlySubjects() {
        // Doctor's order (11 Nov 2026): books are published outside the
        // app and must never surface in the in-app Library.
        fun item(id: String) = LibraryItem(id, id, "https://x/$id", 1L, null, null)
        val envelope = LibraryEnvelope(
            listOf(
                // Books-only subject (the real library.json shape: all 17
                // books live in one such subject) — must vanish entirely.
                LibrarySubject("books", "كتب", listOf(item("b1"), item("b2")), emptyList()),
                // Mixed subject — videos survive untouched, books dropped.
                LibrarySubject("cardio", "قلبية", listOf(item("b3")), listOf(item("v1"), item("v2"))),
                // Videos-only subject — unchanged.
                LibrarySubject("neuro", "عصبية", emptyList(), listOf(item("v3"))),
                // Null-books subject — unchanged.
                LibrarySubject("renal", "كلية", null, listOf(item("v4")))
            )
        )
        val filtered = envelope.videosOnly()
        assertEquals(listOf("cardio", "neuro", "renal"), filtered.subjects!!.map { it.id })
        assertTrue(filtered.subjects!!.all { it.books.isNullOrEmpty() })
        assertEquals(listOf("v1", "v2"), filtered.subjects!![0].videos!!.map { it.id })
        assertEquals(4, filtered.subjects!!.sumOf { it.videos!!.size })
        // Original envelope is not mutated (repository caches stay raw).
        assertEquals(4, envelope.subjects!!.size)
        assertEquals(2, envelope.subjects!![0].books!!.size)
    }
    // -----------------------------------------------------------------
    // بنك أخطائي (1.2.5): identity composition + SM-2-lite scheduling.
    // -----------------------------------------------------------------

    @Test
    fun mistakeKeyPrefersStableId() {
        assertEquals(
            "questions|questions/القلبية.json|id:NAT-CAR-0001",
            MistakeKeys.composeKey("questions", "questions/القلبية.json", "NAT-CAR-0001", 5, "نص السؤال")
        )
        // Blank/whitespace ids count as missing and fall through.
        assertEquals(
            "uworld|uworld/القلبية.json|idx:3",
            MistakeKeys.composeKey("uworld", "uworld/القلبية.json", "  ", 3, "stem")
        )
    }

    @Test
    fun mistakeKeyFallsBackToIndexThenStemHash() {
        assertEquals(
            "dawrat_jami3at|dawrat_jami3at/damascus/قلبية.json|idx:42",
            MistakeKeys.composeKey("dawrat_jami3at", "dawrat_jami3at/damascus/قلبية.json", null, 42, "أي نص")
        )
        val a = MistakeKeys.composeKey("daily", "", null, -1, "ما هو التشخيص؟")
        val b = MistakeKeys.composeKey("daily", "", null, -1, "ما هو التشخيص؟")
        val c = MistakeKeys.composeKey("daily", "", null, -1, "سؤال مختلف تمامًا")
        assertEquals(a, b) // deterministic for the same stem
        assertTrue(a.startsWith("daily||stem:"))
        assertTrue(a != c)
        // Normalization: extra whitespace does not change the hash key.
        assertEquals(
            a,
            MistakeKeys.composeKey("daily", "", null, -1, "  ما  هو   التشخيص؟ ")
        )
    }

    @Test
    fun mistakeBankOfSplitsSourcePath() {
        assertEquals(
            "dawrat_jami3at" to "dawrat_jami3at/hama/القلبية.json",
            MistakeKeys.bankOf("dawrat_jami3at/hama/القلبية.json", "عنوان")
        )
        assertEquals(
            "questions_en" to "questions_en/القلبية.json",
            MistakeKeys.bankOf("questions_en/القلبية.json", "عنوان")
        )
        assertEquals("quiz" to "اختبار سريع", MistakeKeys.bankOf(null, "اختبار سريع"))
        assertEquals("quiz" to "اختبار سريع", MistakeKeys.bankOf("  ", "اختبار سريع"))
    }

    @Test
    fun srsLadderGrowsThreeSevenTwentyOne() {
        var s = MistakesSrs.initial()
        assertEquals(MistakeSrsState(1, 0, false), s)
        s = MistakesSrs.onCorrect(s)
        assertEquals(MistakeSrsState(3, 0, false), s)
        s = MistakesSrs.onCorrect(s)
        assertEquals(MistakeSrsState(7, 0, false), s)
        // First correct at a >=7d interval: streak 1, interval grows to 21.
        s = MistakesSrs.onCorrect(s)
        assertEquals(MistakeSrsState(21, 1, false), s)
        // Second consecutive correct at a >=7d interval: mastered.
        s = MistakesSrs.onCorrect(s)
        assertEquals(MistakeSrsState(21, 2, true), s)
        // Mastered is terminal for scheduling.
        assertEquals(s, MistakesSrs.onCorrect(s))
    }

    @Test
    fun srsWrongResetsToOneDayAndUnmasters() {
        val progressed = MistakeSrsState(21, 1, false)
        assertEquals(MistakeSrsState(1, 0, false), MistakesSrs.onWrong(progressed))
        val mastered = MistakeSrsState(21, 2, true)
        assertEquals(MistakeSrsState(1, 0, false), MistakesSrs.onWrong(mastered))
        assertEquals(MistakeSrsState(1, 0, false), MistakesSrs.onWrong(MistakesSrs.initial()))
    }

    @Test
    fun srsDueMathAndQueueOrder() {
        val t0 = 1_700_000_000_000L
        assertEquals(t0 + MistakesSrs.DAY_MS, MistakesSrs.dueAtMillis(t0, 1))
        assertEquals(t0 + 21 * MistakesSrs.DAY_MS, MistakesSrs.dueAtMillis(t0, 21))

        fun entry(key: String, dueAt: Long, lastWrongAt: Long, mastered: Boolean = false) =
            MistakeEntry(
                key = key, bank = "questions", file = "questions/x.json", questionId = key,
                subject = "القلبية", stem = "stem $key", options = listOf("a", "b"),
                correctIndex = 0, explanation = "", whyCorrect = null, whyWrong = null,
                summary = null, ltr = false, firstWrongAt = lastWrongAt,
                lastWrongAt = lastWrongAt, wrongCount = 1, intervalDays = 1,
                longIntervalStreak = 0, mastered = mastered, dueAt = dueAt
            )

        val now = t0 + 10 * MistakesSrs.DAY_MS
        val overdueLong = entry("a", dueAt = t0 + 1 * MistakesSrs.DAY_MS, lastWrongAt = t0)
        val overdueShort = entry("b", dueAt = t0 + 5 * MistakesSrs.DAY_MS, lastWrongAt = t0)
        val futureRecent = entry("c", dueAt = t0 + 30 * MistakesSrs.DAY_MS, lastWrongAt = t0 + 9 * MistakesSrs.DAY_MS)
        val futureOld = entry("d", dueAt = t0 + 30 * MistakesSrs.DAY_MS, lastWrongAt = t0 + 2 * MistakesSrs.DAY_MS)
        val masteredOne = entry("e", dueAt = t0, lastWrongAt = t0, mastered = true)

        assertTrue(MistakesSrs.isDue(overdueLong, now))
        assertTrue(!MistakesSrs.isDue(futureRecent, now))
        assertTrue(!MistakesSrs.isDue(masteredOne, now))

        val queue = MistakesSrs.buildSessionQueue(
            listOf(futureOld, masteredOne, overdueShort, futureRecent, overdueLong),
            nowMillis = now,
            limit = 20
        )
        // Due first (most overdue first), then recent non-due; mastered out.
        assertEquals(listOf("a", "b", "c", "d"), queue.map { it.key })
        // Limit is honored.
        assertEquals(
            listOf("a", "b"),
            MistakesSrs.buildSessionQueue(listOf(overdueLong, overdueShort, futureRecent), now, limit = 2).map { it.key }
        )
    }
    // ---- Build 1.2.6: skills trainers (procedures ordering + dosing) ----

    @Test
    fun procedureOrderingPerfectScore() {
        val correct = (1..5).toList()
        val score = sy.medpro.watani.ui.osce.ProcedureScoring.score(
            correctOrders = correct,
            studentOrders = correct,
            criticalOrders = setOf(2, 4)
        )
        assertEquals(5, score.totalSteps)
        assertEquals(5, score.exactPositions)
        assertEquals(100, score.percent)
        assertTrue(score.positionCorrect.all { it })
        assertTrue(score.missedCriticalOrders.isEmpty())
        assertTrue(
            sy.medpro.watani.ui.osce.ProcedureScoring.isCompleteArrangement(correct, correct)
        )
    }

    @Test
    fun procedureOrderingSwappedCriticalStepIsFlagged() {
        // Steps 2 (critical) and 3 swapped; everything else exact.
        val score = sy.medpro.watani.ui.osce.ProcedureScoring.score(
            correctOrders = listOf(1, 2, 3, 4, 5),
            studentOrders = listOf(1, 3, 2, 4, 5),
            criticalOrders = setOf(2)
        )
        assertEquals(3, score.exactPositions)
        assertEquals(60, score.percent)
        assertEquals(listOf(true, false, false, true, true), score.positionCorrect)
        // The critical step 2 missed its position; step 3 is wrong but
        // not critical, so it must NOT appear in the critical list.
        assertEquals(listOf(2), score.missedCriticalOrders)
    }

    @Test
    fun procedureOrderingReversedScoresZero() {
        val score = sy.medpro.watani.ui.osce.ProcedureScoring.score(
            correctOrders = listOf(1, 2, 3, 4),
            studentOrders = listOf(4, 3, 2, 1),
            criticalOrders = setOf(1, 4)
        )
        assertEquals(0, score.exactPositions)
        assertEquals(0, score.percent)
        assertEquals(listOf(1, 4), score.missedCriticalOrders)
        // A partial arrangement (missing a step) is not complete.
        assertTrue(
            !sy.medpro.watani.ui.osce.ProcedureScoring.isCompleteArrangement(
                listOf(1, 2, 3, 4), listOf(4, 3, 2)
            )
        )
    }

    @Test
    fun dosingSessionScoringCountsAndMisses() {
        val answers = listOf(
            sy.medpro.watani.ui.dosing.DrillAnswer("dose-01", chosenIndex = 1, correctIndex = 1),
            sy.medpro.watani.ui.dosing.DrillAnswer("dose-02", chosenIndex = 0, correctIndex = 2),
            sy.medpro.watani.ui.dosing.DrillAnswer("dose-03", chosenIndex = 3, correctIndex = 3),
            sy.medpro.watani.ui.dosing.DrillAnswer("dose-04", chosenIndex = 2, correctIndex = 0)
        )
        val score = sy.medpro.watani.ui.dosing.DosingScoring.score(answers)
        assertEquals(4, score.total)
        assertEquals(2, score.correct)
        assertEquals(50, score.percent)
        assertEquals(listOf("dose-02", "dose-04"), score.missedDrillIds)

        val empty = sy.medpro.watani.ui.dosing.DosingScoring.score(emptyList())
        assertEquals(0, empty.total)
        assertEquals(0, empty.percent)
        assertTrue(empty.missedDrillIds.isEmpty())
    }

    @Test
    fun skillsPacksVerifyAsBareArrays() {
        val moshi = com.squareup.moshi.Moshi.Builder()
            .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val proceduresJson = """
            [{"id":"p1","ar":"إجراء","en":"Proc","category":"تشخيصي",
              "indicationsAr":[],"contraindicationsAr":[],"equipmentAr":[],
              "steps":[{"order":1,"ar":"خطوة","whyAr":"سبب","critical":true}],
              "aftercareAr":[],"complicationsAr":[],
              "sources":[{"name":"Src","url":"https://example.com"}],"sourceNote":"ملاحظة"}]
        """.trimIndent()
        assertEquals(
            1,
            SectionVerification.verifySectionCount("osce_procedures.json", proceduresJson, moshi)
        )
        val drillsJson = """
            [{"id":"dose-01","drug":"Drug","scenarioAr":"حالة",
              "patient":{"age":30,"sex":"M","weightKg":70},
              "focusAr":"سؤال","options":["a","b","c","d"],"correctIndex":1,
              "explanationAr":"شرح",
              "source":{"name":"Src","detail":"d","url":"https://example.com"}}]
        """.trimIndent()
        assertEquals(
            1,
            SectionVerification.verifySectionCount("dosing_drills.json", drillsJson, moshi)
        )
        // An empty pack must be rejected, never blessed as count 0.
        var rejected = false
        try {
            SectionVerification.verifySectionCount("osce_procedures.json", "[]", moshi)
        } catch (e: IllegalStateException) {
            rejected = true
        }
        assertTrue(rejected)
    }
}
