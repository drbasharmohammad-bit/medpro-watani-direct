package sy.medpro.watani.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Build 1.2.56 — layer 2: the Davidson unit JSON contract, field
 * for field as the content pipeline produces it (blocks with
 * box kinds and internal source anchors, exit test, stepped
 * case, cards, terms), plus the index shape.
 */
class DavidsonUnitContractTest {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    @Test
    fun unitParsesEveryContractField() {
        val json = """
            {
              "id": "ch27-u1", "lang": "en", "chapter": 27,
              "chapterTitle": "Stroke", "bookPages": "1187-1210",
              "blocks": [
                {"type": "heading", "boxKind": null, "title": "Stroke",
                 "text": null, "rows": null,
                 "source": {"chapter": 27, "pages": "1187", "chunks": ["c1"]}},
                {"type": "box", "boxKind": "emergency", "title": "27.7 Emergency",
                 "text": "Thrombolyse fast", "columns": ["A", "B"], "rows": [["a", "b"]],
                 "source": {"chapter": 27, "pages": "1190", "chunks": ["c2", "c3"]}},
                {"type": "figure_ref", "title": "Clock drawing",
                 "caption": "A drawn by the doctor, B by a patient"}
              ],
              "exit_test": [
                {"stem": "First step?", "options": ["CT", "MRI"], "key": 0,
                 "source_pages": "1191"}
              ],
              "case": {"title": "A case", "steps": [
                {"text": "Patient arrives", "source_pages": "1192",
                 "choices": [{"text": "CT head", "correct": true,
                              "feedback": "Exclude bleed first"}]}
              ]},
              "cards": [{"front": "FAST?", "back": "Face Arm Speech Time"}],
              "terms": [{"en": "Stroke", "ar": "سكتة", "note": "CVA"}]
            }
        """.trimIndent()
        val unit = moshi.adapter(DavidsonUnitDto::class.java).fromJson(json)
        assertNotNull(unit)
        unit!!
        assertEquals("ch27-u1", unit.id)
        assertEquals("en", unit.lang)
        assertEquals(27, unit.chapter)
        assertEquals("Stroke", unit.chapterTitle)
        assertEquals("1187-1210", unit.bookPages)
        assertEquals(3, unit.blocks!!.size)
        assertEquals("emergency", unit.blocks[1].boxKind)
        assertEquals(listOf("A", "B"), unit.blocks[1].columns)
        assertEquals(listOf(listOf("a", "b")), unit.blocks[1].rows)
        assertEquals(listOf("c2", "c3"), unit.blocks[1].source!!.chunks)
        assertEquals("A drawn by the doctor, B by a patient", unit.blocks[2].caption)
        assertEquals(0, unit.exitTest!![0].key)
        assertTrue(unit.case!!.steps!![0].choices!![0].correct!!)
        assertEquals("Face Arm Speech Time", unit.cards!![0].back)
        assertEquals("سكتة", unit.terms!![0].ar)
    }

    @Test
    fun unitParsesFinaleFields() {
        // Build 1.2.58 — the approved finale: the chapter
        // zubda, in-reading checks anchored to blocks, the big
        // chapter case, the book's own cross-referenced
        // chapters, and a figure block carrying its image.
        val json = """
            {
              "id": "ch27-u1", "lang": "en", "chapter": 27,
              "chapterTitle": "Stroke", "bookPages": "1231-1248",
              "blocks": [
                {"type": "figure_ref", "title": "Clock drawing",
                 "caption": "A by the doctor, B by a patient",
                 "image": "figures/ch27/clock.webp"}
              ],
              "exit_test": [],
              "case": {"title": "Short", "intro": "Intro text",
                       "steps": []},
              "cards": [], "terms": [],
              "zubda": [{"heading": "In numbers",
                         "points": ["85% infarction", "ROSIER > 0"]}],
              "checks": [{"after_block": 0, "stem": "First step?",
                          "options": ["CT", "MRI"], "key": 0,
                          "explain": "Exclude bleed first"}],
              "big_case": {"title": "The big case", "intro": "One patient",
                           "steps": [{"text": "Arrives", "choices": [
                               {"text": "CT", "correct": true,
                                "feedback": "Right"}]}]},
              "related": [{"chapter": 26, "title": "Neurological disease",
                           "note": "Named for dementia", "unitId": null},
                          {"chapter": 18, "title": "Cardiovascular disease",
                           "note": "Endocarditis", "unitId": "ch18-u1"}]
            }
        """.trimIndent()
        val unit = moshi.adapter(DavidsonUnitDto::class.java).fromJson(json)
        assertNotNull(unit)
        unit!!
        assertEquals("figures/ch27/clock.webp", unit.blocks!![0].image)
        assertEquals("Intro text", unit.case!!.intro)
        assertEquals("In numbers", unit.zubda!![0].heading)
        assertEquals(listOf("85% infarction", "ROSIER > 0"), unit.zubda[0].points)
        assertEquals(0, unit.checks!![0].afterBlock)
        assertEquals("Exclude bleed first", unit.checks[0].explain)
        assertEquals("The big case", unit.bigCase!!.title)
        assertTrue(unit.bigCase.steps!![0].choices!![0].correct!!)
        assertEquals(26, unit.related!![0].chapter)
        assertEquals(null, unit.related[0].unitId)
        assertEquals("ch18-u1", unit.related[1].unitId)
    }

    @Test
    fun finalePureRules() {
        // Figure URLs: blank stays absent, a base-relative path
        // resolves under the Davidson base, an absolute URL
        // passes through untouched.
        assertEquals(null, DavidsonAccess.figureUrl(null))
        assertEquals(null, DavidsonAccess.figureUrl("  "))
        assertEquals(
            DavidsonAccess.BASE_URL + "figures/ch27/clock.webp",
            DavidsonAccess.figureUrl("figures/ch27/clock.webp")
        )
        assertEquals(
            "https://example.com/f.webp",
            DavidsonAccess.figureUrl("https://example.com/f.webp")
        )
        // Check grading and block anchoring.
        val checks = listOf(
            DavidsonCheckDto(0, "a", listOf("x", "y"), 1, "why"),
            DavidsonCheckDto(2, "b", listOf("x", "y"), 0, "why"),
            DavidsonCheckDto(0, "c", listOf("x", "y"), 0, "why")
        )
        assertTrue(DavidsonAccess.gradeCheck(checks[0], 1))
        assertTrue(!DavidsonAccess.gradeCheck(checks[0], 0))
        assertTrue(!DavidsonAccess.gradeCheck(checks[0], null))
        assertEquals(listOf(0, 2), DavidsonAccess.checkIndicesForBlock(checks, 0))
        assertEquals(listOf(1), DavidsonAccess.checkIndicesForBlock(checks, 2))
        assertEquals(emptyList<Int>(), DavidsonAccess.checkIndicesForBlock(checks, 1))
    }

    @Test
    fun indexParses() {
        // The pipeline's real index shape (build 1.2.57 fields
        // included): per-unit counts the track home renders, the
        // layer map and the per-language booklet path.
        val json = """
            {"lang": "ar", "title": "دافيدسون", "track": "practice",
             "chapter": 27, "chapterTitle": "السكتة", "bookPages": "1232-1249",
             "booklet": "booklets/ch27.pdf", "approxSizeKB": 83,
             "layers": {"problems": "problems.json", "emergency": "emergency.json",
                        "skills": "skills.json"},
             "units": [{"id": "ch27-u1", "chapter": 27,
                        "chapterTitle": "السكتة", "bookPages": "1187-1210",
                        "title": "السكتة — وحدة الفصل الكاملة",
                        "blocks": 53, "exit_test_questions": 25,
                        "cards": 28, "terms": 26}]}
        """.trimIndent()
        val index = moshi.adapter(DavidsonIndexDto::class.java).fromJson(json)
        assertNotNull(index)
        assertEquals("ar", index!!.lang)
        assertEquals("practice", index.track)
        assertEquals(27, index.chapter)
        assertEquals("booklets/ch27.pdf", index.booklet)
        assertEquals(83, index.approxSizeKB)
        assertEquals("emergency.json", index.layers!!["emergency"])
        val summary = index.units!![0]
        assertEquals("ch27-u1", summary.id)
        assertEquals(27, summary.chapter)
        assertEquals("السكتة — وحدة الفصل الكاملة", summary.title)
        assertEquals(53, summary.blocksCount)
        assertEquals(25, summary.exitQuestions)
        assertEquals(28, summary.cardsCount)
        assertEquals(26, summary.termsCount)
    }

    @Test
    fun indexV2ParsesSectionsChaptersUnits() {
        // Build 1.2.60 (SPEC §6) — the multi-section index:
        // sections in book order, each holding its chapters
        // with their units, layers and booklet.
        val json = """
            {"lang": "en", "title": "Davidson",
             "sections": [
               {"id": "cardiovascular", "title": "Cardiovascular disease",
                "chapters": [
                  {"chapter": 18, "chapterTitle": "Cardiovascular disease",
                   "bookPages": "500-560", "booklet": "booklets/ch18.pdf",
                   "layers": {"problems": "problems.json"},
                   "units": [{"id": "ch18-u1", "chapter": 18, "title": "Chest pain",
                              "file": "en/units/ch18-u1.json"},
                             {"id": "ch18-u2", "chapter": 18, "title": "Heart failure"}]}
                ]},
               {"id": "neurology", "title": "Neurology",
                "chapters": [
                  {"chapter": 26, "chapterTitle": "Neurological disease",
                   "units": [{"id": "ch26-u1", "chapter": 26}]},
                  {"chapter": 27, "chapterTitle": "Stroke disease",
                   "units": [{"id": "ch27-u1", "chapter": 27}]}
                ]}
             ]}
        """.trimIndent()
        val index = moshi.adapter(DavidsonIndexDto::class.java).fromJson(json)
        assertNotNull(index)
        index!!
        assertEquals(2, index.sections!!.size)
        assertEquals("Cardiovascular disease", index.sections[0].title)
        val chapters = DavidsonAccess.chaptersOf(index)
        assertEquals(listOf(18, 26, 27), chapters.map { it.chapter })
        assertEquals("booklets/ch18.pdf", chapters[0].booklet)
        assertEquals("problems.json", chapters[0].layers!!["problems"])
        assertEquals("en/units/ch18-u1.json", chapters[0].units!![0].file)
        assertEquals(
            listOf("ch18-u1", "ch18-u2", "ch26-u1", "ch27-u1"),
            DavidsonAccess.unitsOf(index).map { it.id }
        )
        assertEquals("Stroke disease", DavidsonAccess.chapterByNumber(index, 27)!!.chapterTitle)
        assertEquals(null, DavidsonAccess.chapterByNumber(index, 99))
    }

    @Test
    fun indexV1SynthesisesItsSingleChapter() {
        // Backward compatibility: the published v1 index (flat
        // chapter fields, no sections) yields exactly one
        // chapter carrying those fields — and a sparse v1
        // index without flat fields falls back to its first
        // unit's, so the course map renders both.
        val full = moshi.adapter(DavidsonIndexDto::class.java).fromJson(
            """{"lang": "en", "chapter": 27, "chapterTitle": "Stroke disease",
                "bookPages": "1232-1249", "booklet": "booklets/ch27.pdf",
                "units": [{"id": "ch27-u1", "chapter": 27}]}"""
        )!!
        val chapters = DavidsonAccess.chaptersOf(full)
        assertEquals(1, chapters.size)
        assertEquals(27, chapters[0].chapter)
        assertEquals("Stroke disease", chapters[0].chapterTitle)
        assertEquals("booklets/ch27.pdf", chapters[0].booklet)
        assertEquals(listOf("ch27-u1"), DavidsonAccess.unitsOf(full).map { it.id })

        val sparse = moshi.adapter(DavidsonIndexDto::class.java).fromJson(
            """{"lang": "en", "units": [{"id": "ch27-u1", "chapter": 27,
                "chapterTitle": "Stroke", "bookPages": "1187-1210"}]}"""
        )!!
        val sparseChapters = DavidsonAccess.chaptersOf(sparse)
        assertEquals(1, sparseChapters.size)
        assertEquals(27, sparseChapters[0].chapter)
        assertEquals("Stroke", sparseChapters[0].chapterTitle)
        assertEquals("1187-1210", sparseChapters[0].bookPages)
    }
}
