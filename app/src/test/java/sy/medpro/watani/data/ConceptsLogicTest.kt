package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Build 1.2.13 («ادرس مع ميد برو»): the pure concepts logic the
 * screens rely on — Arabic text normalization, subject grouping,
 * quiz-question -> unit matching, and the self-test key resolution.
 * Build 1.2.14 pins the ordering contract: subjects and topics sort
 * WATANI-first (national-exam counts lead, damascus breaks ties,
 * the combined pack weight is the last tiebreak). Each test pins
 * one branch of the display contract: the section exists only for
 * downloaded units, a question links only on an exact normalized
 * topic match, and no key is ever invented.
 */
class ConceptsLogicTest {

    /** Bank question counts of one fixture unit (bundled — the
     * helper's parameter list is the detekt-flagged structure). */
    private data class BankCounts(val watani: Int?, val damascus: Int?)

    private fun unit(
        id: String,
        subject: String?,
        topic: String?,
        weight: Int?,
        counts: BankCounts? = null
    ) = ConceptUnitDto(
        id = id, subject = subject, topic = topic, weight = weight,
        watani = counts?.watani, damascus = counts?.damascus, explanation = null, traps = null,
        selfTest = null, diffTable = null, crossLinks = null, mnemonic = null
    )

    @Test
    fun normalizationFoldsArabicVariants() {
        assertEquals(
            normalizeConceptText("قصور  القلب"),
            normalizeConceptText("قصور القلب")
        )
        assertEquals(
            normalizeConceptText("الإقفار"),
            normalizeConceptText("الاقفار")
        )
        assertEquals(
            normalizeConceptText("المتلازمة الكلوية"),
            normalizeConceptText("المتلازمه الكلويه")
        )
        assertEquals("", normalizeConceptText(null))
        assertEquals("", normalizeConceptText("   "))
    }

    @Test
    fun groupingSortsSubjectsByWataniFirstThenDamascus() {
        val units = listOf(
            // Cardiology: the heavier unit is damascus-driven; the
            // watani-heavier topic must still lead the subject.
            unit("a1", "القلبية", "موضوع دمشق", 500, BankCounts(10, 490)),
            unit("a2", "القلبية", "موضوع وطني", 40, BankCounts(30, 10)),
            // Nephrology: small pack weight, biggest watani total.
            unit("b1", "الكلية والشوارد", "موضوع كلوي", 100, BankCounts(50, 5)),
            // Endocrine: ties nephrology on watani, wins on damascus.
            unit("c1", "الغدية", "موضوع غدي", 250, BankCounts(50, 200))
        )
        val groups = groupConceptsBySubject(units)
        assertEquals(3, groups.size)
        // Watani totals: endocrine 50 = nephrology 50 > cardiology 40;
        // the tie breaks on damascus totals (200 > 5).
        assertEquals("الغدية", groups[0].subject)
        assertEquals(50, groups[0].totalWatani)
        assertEquals(200, groups[0].totalDamascus)
        assertEquals("الكلية والشوارد", groups[1].subject)
        assertEquals("القلبية", groups[2].subject)
        assertEquals(40, groups[2].totalWatani)
        assertEquals(500, groups[2].totalDamascus)
        // Topics inside cardiology: watani 30 beats watani 10 despite
        // the far smaller pack weight.
        assertEquals(listOf("a2", "a1"), groups[2].units.map { it.id })
    }

    @Test
    fun groupingFallsBackToWeightWhenBankCountsTie() {
        val units = listOf(
            unit("a", "القلبية", "قصور القلب", 100),
            unit("b", "القلبية", "الذبحة", 60),
            unit("c", "الكلية والشوارد", "القصور الكلوي", 120),
            unit("d", "الكلية والشوارد", "اضطراب البوتاسيوم", 10)
        )
        val groups = groupConceptsBySubject(units)
        assertEquals(2, groups.size)
        // No bank counts anywhere: cardiology total weight 160 beats
        // nephrology total 130, topics by weight descending.
        assertEquals("القلبية", groups[0].subject)
        assertEquals(160, groups[0].totalWeight)
        assertEquals(listOf("a", "b"), groups[0].units.map { it.id })
        assertEquals("الكلية والشوارد", groups[1].subject)
    }

    @Test
    fun groupingDropsUnitsWithoutSubjectOrTopic() {
        val groups = groupConceptsBySubject(
            listOf(
                unit("a", "القلبية", "قصور القلب", 100),
                unit("b", null, "بلا مادة", 999),
                unit("c", "القلبية", "  ", 999)
            )
        )
        assertEquals(1, groups.size)
        assertEquals(100, groups[0].totalWeight)
        assertTrue(groupConceptsBySubject(emptyList()).isEmpty())
    }

    @Test
    fun matchingUsesNormalizedExactTopic() {
        val units = listOf(
            unit("u1", "القلبية", "قصور القلب", 162),
            unit("u2", "الصدرية", "الربو", 90)
        )
        assertEquals(
            "u1",
            findConceptUnit(units, "القلبية", listOf("قصور  القلب"))?.id
        )
        // A question-level topic candidate matches too.
        assertEquals(
            "u2",
            findConceptUnit(units, null, listOf(null, "الربو"))?.id
        )
        // Uncovered topic: no link.
        assertNull(findConceptUnit(units, "القلبية", listOf("التهاب الكبد")))
        assertNull(findConceptUnit(units, "القلبية", emptyList()))
        assertNull(findConceptUnit(emptyList(), "القلبية", listOf("قصور القلب")))
    }

    @Test
    fun matchingPrefersSubjectWhenTopicIsShared() {
        val units = listOf(
            unit("cardio", "القلبية", "الوذمة", 50),
            unit("nephro", "الكلية والشوارد", "الوذمة", 80)
        )
        assertEquals(
            "cardio",
            findConceptUnit(units, "القلبية", listOf("الوذمة"))?.id
        )
        // No subject to disambiguate: the heaviest unit wins.
        assertEquals(
            "nephro",
            findConceptUnit(units, null, listOf("الوذمة"))?.id
        )
    }

    @Test
    fun selfTestKeyResolution() {
        // 0-based inside the range passes through.
        assertEquals(4, resolveSelfTestCorrectIndex(4, 5))
        assertEquals(0, resolveSelfTestCorrectIndex(0, 5))
        // The 1-based boundary value (== option count) is read 1-based.
        assertEquals(4, resolveSelfTestCorrectIndex(5, 5))
        // Anything else out of range resolves to null — never invented.
        assertNull(resolveSelfTestCorrectIndex(7, 5))
        assertNull(resolveSelfTestCorrectIndex(-1, 5))
        assertNull(resolveSelfTestCorrectIndex(null, 5))
        assertNull(resolveSelfTestCorrectIndex(0, 0))
    }

    @Test
    fun conceptsEnvelopeParsesThePublishedContract() {
        val moshi = com.squareup.moshi.Moshi.Builder()
            .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val json = """
            {"version":1,"units":[{"id":"concept-001","subject":"القلبية",
            "topic":"قصور القلب","weight":162,"watani":73,"damascus":89,
            "watani_topics":["قصور القلب"],
            "explanation":[{"h":"التعريف","body":"نص **مهم** هنا"}],
            "traps":["فخ أول"],
            "self_test":[{"qid":"NAT-QLB-0085","bank":"watani","text":"سؤال؟",
            "options":["أ","ب","ج","د","ه"],"correct_index":4,"note":"تعليل"}],
            "diff_table":{"columns":["وجه المقارنة","أ","ب"],
            "rows":[["السبب","س1","س2"]]},
            "cross_links":[{"subject":"الكلية والشوارد","text":"رابط"}],
            "mnemonic":{"body":"جسم الحيلة","hook":"خطاف"}}]}
        """.trimIndent()
        val envelope = moshi.adapter(ConceptsEnvelope::class.java).fromJson(json)
        assertEquals(1, envelope?.units?.size)
        val parsed = envelope!!.units!![0]
        assertEquals("concept-001", parsed.id)
        assertEquals(162, parsed.weight)
        assertEquals("NAT-QLB-0085", parsed.selfTest!![0].qid)
        assertEquals(4, parsed.selfTest!![0].correctIndex)
        assertEquals("خطاف", parsed.mnemonic!!.hook)
        assertEquals(1, parsed.diffTable!!.rows!!.size)
    }

    @Test
    fun highlightsAndGuideParseAndLocate() {
        val envelope = parseEnvelope(
            """{"version":1,"units":[{"id":"u1","subject":"أذنية","topic":"التهاب",
            "explanation":[{"h":"ح","body":"جوار الأذن يفسر مضاعفاتها هنا"}],
            "highlights":[{"text":"جوار الأذن يفسر مضاعفاتها",
            "qids":["10117","NAT-OZN-0013"],"watani_count":3,
            "last_course":"تشرين 2024"}],
            "guide":{"system":"الجهاز","weight_questions":24,
            "section":"Rheumatologic Conditions","guide_topics":["Gout"]}}]}"""
        )
        val unit = envelope.units!![0]
        assertEquals(3, unit.highlights!![0].wataniCount)
        assertEquals("تشرين 2024", unit.highlights!![0].lastCourse)
        assertEquals(24, unit.guide!!.weightQuestions)
        val spans = conceptHighlightSpans(
            "جوار الأذن يفسر مضاعفاتها هنا", unit.highlights!!
        )
        assertEquals(1, spans.size)
        assertEquals(0, spans[0].start)
        assertEquals(
            "وطني ×3 — آخر دورة تشرين 2024",
            conceptHighlightBadge(unit.highlights!![0])
        )
        // Nested phrase never splits the longer highlight.
        val nested = conceptHighlightSpans(
            "جوار الأذن يفسر مضاعفاتها هنا",
            unit.highlights!! + ConceptHighlightDto("الأذن", listOf("1"), 1, null)
        )
        assertEquals(1, nested.size)
        assertEquals("وطني ×1", conceptHighlightBadge(
            ConceptHighlightDto("الأذن", listOf("1"), 1, null)
        ))
    }

    @Test
    fun cardKindAlwaysRendersExactlyOneCard() {
        // Build 1.2.21 (root-cause fix): the Library ALWAYS renders
        // one concepts card in the entries state — the pre-fix
        // «render nothing» outcomes are what made the section vanish
        // on slow connections. An installed pack wins over every
        // server-check outcome (the section then works offline);
        // without a pack, a completed check yields the download
        // card and a failed check yields the unverified card.
        assertEquals(
            ConceptsCardKind.ENTRY,
            conceptsCardKind(hasPack = true, serverKnown = true)
        )
        assertEquals(
            ConceptsCardKind.ENTRY,
            conceptsCardKind(hasPack = true, serverKnown = false)
        )
        assertEquals(
            ConceptsCardKind.DOWNLOAD,
            conceptsCardKind(hasPack = false, serverKnown = true)
        )
        assertEquals(
            ConceptsCardKind.UNVERIFIED,
            conceptsCardKind(hasPack = false, serverKnown = false)
        )
    }

    // ---------------------------------------------------------------
    // 1.2.70 IMG: the optional `image` field — parse compatibility
    // (old packs without it, new packs with it) and the pure path
    // acceptance rules the download/display layers share.
    // ---------------------------------------------------------------

    private fun parseEnvelope(json: String): ConceptsEnvelope {
        val moshi = com.squareup.moshi.Moshi.Builder()
            .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        return moshi.adapter(ConceptsEnvelope::class.java).fromJson(json)!!
    }

    @Test
    fun imageFieldParsesWhenPresentAndDefaultsNullWhenAbsent() {
        val withImage = parseEnvelope(
            """{"version":1,"units":[{"id":"a","image":"concept-images/x.jpg"}]}"""
        )
        assertEquals("concept-images/x.jpg", withImage.units!!.single().image)
        // A pack published before the field existed: same parse,
        // image simply null — full backward compatibility.
        val withoutImage = parseEnvelope(
            """{"version":1,"units":[{"id":"a"}]}"""
        )
        assertNull(withoutImage.units!!.single().image)
        val blankImage = parseEnvelope(
            """{"version":1,"units":[{"id":"a","image":"  "}]}"""
        )
        assertNull(conceptImageRelativePath(blankImage.units!!.single().image))
    }

    @Test
    fun imagePathAcceptanceRules() {
        assertEquals(
            "concept-images/gen_048_ecg_stemi.png",
            conceptImageRelativePath("concept-images/gen_048_ecg_stemi.png")
        )
        assertEquals(
            "gen_048_ecg_stemi.png",
            conceptImageFileName("concept-images/gen_048_ecg_stemi.png")
        )
        // Absent / blank = no image.
        assertNull(conceptImageRelativePath(null))
        assertNull(conceptImageRelativePath(""))
        assertNull(conceptImageRelativePath("   "))
        assertNull(conceptImageFileName(null))
        // Anything that is not a plain relative pack path is dropped.
        assertNull(conceptImageRelativePath("/concept-images/x.png"))
        assertNull(conceptImageRelativePath("https://example.com/x.png"))
        assertNull(conceptImageRelativePath("../secret.png"))
        assertNull(conceptImageRelativePath("concept-images/../secret.png"))
        assertNull(conceptImageRelativePath("concept-images\\x.png"))
    }

    @Test
    fun imagePathsCollectDistinctInUnitOrder() {
        val units = listOf(
            unit("a", "s", "t", 1).copy(image = "concept-images/1.png"),
            unit("b", "s", "t", 1),
            unit("c", "s", "t", 1).copy(image = "concept-images/2.png"),
            unit("d", "s", "t", 1).copy(image = "concept-images/1.png"),
            unit("e", "s", "t", 1).copy(image = "../escape.png")
        )
        assertEquals(
            listOf("concept-images/1.png", "concept-images/2.png"),
            conceptImagePaths(units)
        )
        assertEquals(emptyList<String>(), conceptImagePaths(emptyList()))
    }

    @Test
    fun sectionVerificationCountsConceptsUnits() {
        val moshi = com.squareup.moshi.Moshi.Builder()
            .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val json = """{"version":1,"units":[{"id":"a"},{"id":"b"}]}"""
        assertEquals(
            2,
            SectionVerification.verifySectionCount("concepts.json", json, moshi)
        )
        var threw = false
        try {
            SectionVerification.verifySectionCount(
                "concepts.json", """{"version":1,"units":[]}""", moshi
            )
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue(threw)
    }
}
