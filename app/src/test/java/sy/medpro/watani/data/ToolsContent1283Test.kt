package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.83 — the four server-driven tools (tools-content-format
 * v1.0): index parsing, sync planning (sha256 diff), case
 * validation, max-points formula, radiology hit-zone rule,
 * content-token refresh rule, and the §1 gate classification
 * (the app/gateway prefix contract — the gateway's own test
 * table mirrors this one).
 *
 * Fixtures are minimal but shape-faithful: every field the
 * player reads is present, exactly as the converter writes it.
 */
// One cohesive format-contract suite, like ToolsContent itself.
@Suppress("TooManyFunctions")
class ToolsContent1283Test {

    private val indexJson = """
        {
          "format_version": "1.0",
          "generated": "2026-12-10T21:00:00+03:00",
          "tools": {
            "forensic": {
              "title_ar": "المحقّق الشرعيّ", "status": "live", "version": 1,
              "case_count": 1,
              "files": [
                {"id": "forensic-01", "path": "tools/forensic/01-stair-fall.json",
                 "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "size": 100}
              ]
            },
            "radiology": {
              "title_ar": "اعثر على الآفة", "status": "live", "version": 1,
              "case_count": 1,
              "files": [
                {"id": "radiology-01", "path": "tools/radiology/01-pneumothorax-left.json",
                 "sha256": "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "size": 200}
              ]
            }
          }
        }
    """.trimIndent()

    private val forensicJson = """
        {
          "format_version": "1.0", "tool": "forensic", "id": "forensic-01",
          "number": 1, "slug": "stair-fall", "title": "السقوط القاتل من الدرج",
          "intro": "عُثر على رجل…",
          "source": {"text": "Fukuda et al., Cureus 2025", "licence": "CC-BY 4.0"},
          "steps": [
            {"n": 1, "title": "المسرح", "evidence": "رجل أسفل درج",
             "question": "ما التفسير الأرجح؟",
             "options": ["اعتداء", "سقوط عرضي", "انتحار", "مرض"],
             "correct_index": 1, "why": "الإصابات على السطح الظهري…", "points": 10}
          ],
          "final": {
            "cause": {"label": "سبب الوفاة",
                      "options": ["إصابات داخل الجمجمة", "احتشاء", "نزف", "تسمم"],
                      "correct_index": 0, "why": "…", "points": 20},
            "manner": {"label": "نمط الوفاة",
                       "options": ["حادث", "قتل", "انتحار", "طبيعي"],
                       "correct_index": 0, "why": "…", "points": 10},
            "weapon": null
          },
          "reveal": "سبب الوفاة إصابات داخل الجمجمة…",
          "reveal_url": "https://doi.org/10.7759/cureus.81580",
          "max_points": 40,
          "review_status": "pending_reviewer",
          "permission_status": "ok"
        }
    """.trimIndent()

    private val radiologyJson = """
        {
          "format_version": "1.0", "tool": "radiology", "id": "radiology-01",
          "number": 1, "slug": "pneumothorax-left", "title": "استرواح صدري أيسر",
          "request": {"age": 25, "sex": "male", "story": "ألم صدري أيسر مفاجئ",
                      "modality": "CXR"},
          "image": {"file": "tools/radiology/images/radiology-01.jpg",
                    "downloaded": true, "width": 877, "height": 807,
                    "sha256": "eed90e23b2b222a8ef175033c64f8a76e9c7f23c10909fc399e33b09c849d897"},
          "annotated_image": {"file": "tools/radiology/images/radiology-01-annotated.jpg",
                    "downloaded": false, "sha256": null},
          "target": {"description": "حافة الجنب الحشوي…",
                     "hit_zone": "شريط على طول الحافة اليسرى…",
                     "hit_zone_status": "described_not_pinned",
                     "x": null, "y": null, "r": null},
          "options": ["استرواح صدري أيسر", "انصباب جنبي", "وذمة", "ذات رئة"],
          "correct_index": 0,
          "why": "النصف الأيسر مفرط الشفافية…",
          "reveal": "التشخيص هو استرواح صدري أيسر…",
          "reveal_url": "https://radiopaedia.org/cases/pneumothorax-29",
          "points": {"tap_first": 20, "tap_second": 10, "diagnosis": 20, "max": 40},
          "max_points": 40,
          "free_forever": true,
          "review_status": "pending_reviewer",
          "permission_status": "ok"
        }
    """.trimIndent()

    // A radiology reading lesson (01–07 shape): type="lesson",
    // body with ### headings / "- " bullets / **bold**, image and
    // intro — and NO options, points, target or request.
    private val radiologyLessonJson = """
        {
          "format_version": "1.0", "tool": "radiology", "id": "radiology-01",
          "number": 1, "slug": "lesson-cxr-systematic", "type": "lesson",
          "title": "قراءة صورة الصدر منهجياً",
          "intro": "منهج ثابت لقراءة كل صورة صدر…",
          "body": "### المنهج\nابدأ بـ**الهوية والجودة** ثم امضِ بترتيب ثابت.\n- مجرى الهواء\n- الرئتان والجنب",
          "image": {"file": "tools/radiology/images/radiology-01.jpg",
                    "downloaded": true, "width": 877, "height": 807,
                    "sha256": "eed90e23b2b222a8ef175033c64f8a76e9c7f23c10909fc399e33b09c849d897"},
          "free_forever": true,
          "review_status": "pending_reviewer",
          "permission_status": "ok"
        }
    """.trimIndent()

    @Test
    fun indexParsesAndSyncPlansOnlyChangedFiles() {
        val index = ToolsContent.parseIndex(indexJson)
        assertNotNull(index)
        assertEquals("1.0", index!!.formatVersion)
        assertEquals(2, index.tools!!.size)
        assertEquals(1, index.tools["forensic"]!!.files!!.size)
        // Nothing local: both files wanted.
        val wantedNone = ToolsContent.planSync(index, emptyMap())
        assertEquals(2, wantedNone.size)
        // One file already local with the same sha: only the other is wanted.
        val local = mapOf(
            "tools/forensic/01-stair-fall.json" to
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        )
        val wantedOne = ToolsContent.planSync(index, local)
        assertEquals(1, wantedOne.size)
        assertEquals("radiology-01", wantedOne[0].id)
        // Everything local: nothing wanted.
        val localAll = mapOf(
            "tools/forensic/01-stair-fall.json" to
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            "tools/radiology/01-pneumothorax-left.json" to
                "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        )
        assertTrue(ToolsContent.planSync(index, localAll).isEmpty())
        // A changed sha is wanted again.
        val localStale = mapOf(
            "tools/forensic/01-stair-fall.json" to
                "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc",
            "tools/radiology/01-pneumothorax-left.json" to
                "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        )
        val wantedStale = ToolsContent.planSync(index, localStale)
        assertEquals(1, wantedStale.size)
        assertEquals("forensic-01", wantedStale[0].id)
    }

    @Test
    fun forensicCaseParsesValidatesAndScores() {
        val c = ToolsContent.parseCase(forensicJson)
        assertNotNull(c)
        assertEquals("forensic-01", c!!.id)
        assertEquals(1, c.steps!!.size)
        assertEquals(1, c.steps[0].correctIndex)
        assertTrue(ToolsContent.validateCase(c).isEmpty())
        // 1 step × 10 + cause 20 + manner 10 (no weapon) = 40.
        assertEquals(40, ToolsContent.expectedMaxPoints(c))
        assertEquals(40, c.maxPoints)
    }

    @Test
    fun validationCatchesABadKey() {
        val broken = forensicJson.replace("\"correct_index\": 1", "\"correct_index\": 9")
        val c = ToolsContent.parseCase(broken)
        assertNotNull(c)
        assertTrue(ToolsContent.validateCase(c!!).isNotEmpty())
    }

    @Test
    fun radiologyCaseParsesWithUnpinnedHitZone() {
        val c = ToolsContent.parseCase(radiologyJson)
        assertNotNull(c)
        assertEquals("radiology-01", c!!.id)
        assertTrue(ToolsContent.validateCase(c).isEmpty())
        assertEquals(40, ToolsContent.expectedMaxPoints(c))
        // v1.0: hit zone described, never pinned — the tap is
        // recorded but unscored until a radiologist pins it.
        assertFalse(ToolsContent.radiologyHitZonePinned(c))
        assertTrue(c.freeForever == true)
    }

    @Test
    fun radiologyLessonParsesValidatesAndScoresZero() {
        val c = ToolsContent.parseCase(radiologyLessonJson)
        assertNotNull(c)
        assertEquals("lesson", c!!.type)
        assertTrue(c.body!!.contains("### المنهج"))
        assertTrue(ToolsContent.isLesson(c))
        // No options/points/target/request — still valid, and a
        // lesson is read, not scored.
        assertNull(c.options)
        assertNull(c.points)
        assertTrue(ToolsContent.validateCase(c).isEmpty())
        assertEquals(0, ToolsContent.expectedMaxPoints(c))
    }

    @Test
    fun lessonWithoutBodyUsesRevealAndOldContentStaysACase() {
        // Lesson with no body: the reveal text is the fallback.
        val revealOnly = radiologyLessonJson
            .replace(
                "\"body\": \"### المنهج\\nابدأ بـ**الهوية والجودة** ثم امضِ بترتيب ثابت.\\n- مجرى الهواء\\n- الرئتان والجنب\",",
                "\"reveal\": \"شرح الدرس في الكشف…\","
            )
        assertFalse(revealOnly.contains("\"body\""))
        val lesson = ToolsContent.parseCase(revealOnly)
        assertNotNull(lesson)
        assertTrue(ToolsContent.isLesson(lesson!!))
        assertNull(lesson.body)
        assertTrue(ToolsContent.validateCase(lesson).isEmpty())
        assertEquals(0, ToolsContent.expectedMaxPoints(lesson))
        // Neither body nor reveal: not a readable lesson.
        val empty = ToolsContent.parseCase(
            revealOnly.replace("\"reveal\": \"شرح الدرس في الكشف…\",", "")
        )
        assertNotNull(empty)
        assertTrue(ToolsContent.validateCase(empty!!).isNotEmpty())
        // Backward compatibility: content without a type is a case.
        val oldCase = ToolsContent.parseCase(radiologyJson)
        assertNotNull(oldCase)
        assertNull(oldCase!!.type)
        assertNull(oldCase.body)
        assertFalse(ToolsContent.isLesson(oldCase))
        assertTrue(ToolsContent.validateCase(oldCase).isEmpty())
        assertEquals(40, ToolsContent.expectedMaxPoints(oldCase))
    }

    @Test
    fun radiologyHitZonePinnedOnlyWhenCoordinatesPresent() {
        val pinned = radiologyJson
            .replace("\"hit_zone_status\": \"described_not_pinned\"", "\"hit_zone_status\": \"pinned\"")
            .replace("\"x\": null, \"y\": null, \"r\": null", "\"x\": 0.3, \"y\": 0.5, \"r\": 0.12")
        val c = ToolsContent.parseCase(pinned)
        assertNotNull(c)
        assertTrue(ToolsContent.radiologyHitZonePinned(c!!))
    }

    @Test
    fun radiologyWithoutMaxPointsValidatesFromPointsMax() {
        // Real radiology cases carry NO max_points — the max is
        // points.max. Requiring max_points filtered out all 30.
        val json = radiologyJson.replace("\"max_points\": 40,\n", "")
        assertFalse(json.contains("max_points"))
        val c = ToolsContent.parseCase(json)
        assertNotNull(c)
        assertNull(c!!.maxPoints)
        assertTrue(ToolsContent.validateCase(c).isEmpty())
        assertEquals(40, ToolsContent.expectedMaxPoints(c))
        // Without points.max either, the case is invalid.
        val noMax = json.replace("\"max\": 40", "\"max\": null")
        val broken = ToolsContent.parseCase(noMax)
        assertNotNull(broken)
        assertTrue(ToolsContent.validateCase(broken!!).isNotEmpty())
    }

    @Test
    fun partialSourceLineForensicPublisherAndLicenceOnly() {
        val json = forensicJson
            .replace(
                "\"source\": {\"text\": \"Fukuda et al., Cureus 2025\", \"licence\": \"CC-BY 4.0\"}",
                "\"source\": {\"publisher\": \"Cureus 17(4): e81580, 2025\", " +
                    "\"doi\": \"10.7759/cureus.81580\", " +
                    "\"url\": \"https://doi.org/10.7759/cureus.81580\", " +
                    "\"licence\": \"CC-BY 4.0\"}"
            )
            .replace(
                "\"max_points\": 40,",
                "\"images\": [{\"figure\": \"Fig 1\", " +
                    "\"file\": \"tools/forensic/images/forensic-01-fig1.jpg\", " +
                    "\"sha256\": \"abc123\", \"downloaded\": true}],\n" +
                    "          \"max_points\": 40,"
            )
        val c = ToolsContent.parseCase(json)
        assertNotNull(c)
        assertEquals("abc123", c!!.images!![0].sha256)
        assertEquals(true, c.images[0].downloaded)
        val line = ToolsContent.partialSourceLine(c)
        assertEquals("المصدر: Cureus 17(4): e81580, 2025 — CC-BY 4.0", line)
        assertFalse(line!!.contains("http"))
        assertFalse(line.contains("doi"))
    }

    @Test
    fun partialSourceLineOutbreakAndRadiology() {
        val outbreakJson = forensicJson
            .replace("\"tool\": \"forensic\"", "\"tool\": \"outbreak\"")
            .replace(
                "\"source\": {\"text\": \"Fukuda et al., Cureus 2025\", \"licence\": \"CC-BY 4.0\"}",
                "\"source\": {\"publisher\": \"CDC\", \"title\": \"Solve the Outbreak\", " +
                    "\"url\": \"https://www.cdc.gov/solve-the-outbreak\", " +
                    "\"licence\": \"Public domain\"}"
            )
        val outbreak = ToolsContent.parseCase(outbreakJson)
        assertNotNull(outbreak)
        assertEquals(
            "المصدر: CDC «Solve the Outbreak» — ملكية عامة",
            ToolsContent.partialSourceLine(outbreak!!)
        )
        val radiologySourceJson = radiologyJson.replace(
            "\"request\":",
            "\"source\": {\"authors\": \"Smith J\", \"publisher\": \"Radiopaedia\", " +
                "\"licence\": \"CC BY-NC-SA 3.0 " +
                "(https://creativecommons.org/licenses/by-nc-sa/3.0/)\"},\n" +
                "          \"request\":"
        )
        val radiology = ToolsContent.parseCase(radiologySourceJson)
        assertNotNull(radiology)
        val line = ToolsContent.partialSourceLine(radiology!!)
        assertEquals("المصدر: Smith J، Radiopaedia — CC-BY-NC-SA 3.0", line)
        assertFalse(line!!.contains("http"))
    }

    @Test
    fun partialSourceLineNullWhenNothingUsableAndCapped() {
        val noSource = forensicJson.replace(
            "\"source\": {\"text\": \"Fukuda et al., Cureus 2025\", \"licence\": \"CC-BY 4.0\"},",
            ""
        )
        val c = ToolsContent.parseCase(noSource)
        assertNotNull(c)
        assertNull(ToolsContent.partialSourceLine(c!!))
        // A very long publisher is truncated; the licence survives.
        val longJson = forensicJson.replace(
            "\"source\": {\"text\": \"Fukuda et al., Cureus 2025\", \"licence\": \"CC-BY 4.0\"}",
            "\"source\": {\"publisher\": \"Cureus " + "x".repeat(200) +
                "\", \"licence\": \"CC-BY 4.0\"}"
        )
        val longCase = ToolsContent.parseCase(longJson)
        assertNotNull(longCase)
        val line = ToolsContent.partialSourceLine(longCase!!)
        assertNotNull(line)
        assertTrue(line!!.length <= ToolsContent.MAX_SOURCE_LINE_CHARS)
        assertTrue(line.endsWith("CC-BY 4.0"))
    }

    @Test
    fun sha256MatchesKnownVector() {
        val bytes = "abc".toByteArray(Charsets.UTF_8)
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ToolsContent.sha256Hex(bytes)
        )
    }

    @Test
    fun contentTokenRefreshRule() {
        val now = 1_000_000L
        // No token: refresh. Fresh token: no refresh. 12-min-old: refresh.
        assertTrue(ToolsContentToken.needsRefresh(now, 0L, null))
        assertFalse(ToolsContentToken.needsRefresh(now, now, "tok"))
        assertFalse(ToolsContentToken.needsRefresh(now, now - 11L * 60L * 1000L, "tok"))
        assertTrue(ToolsContentToken.needsRefresh(now, now - 12L * 60L * 1000L, "tok"))
        assertTrue(ToolsContentToken.needsRefresh(now, now - 20L * 60L * 1000L, "tok"))
        assertEquals(15L * 60L * 1000L, ToolsContentToken.TOKEN_TTL_MS)
        assertEquals(12L * 60L * 1000L, ToolsContentToken.RENEW_AFTER_MS)
    }

    @Test
    fun gateClassificationForToolsAndSectionOne() {
        // The 1.2.83 additions (§1): tools + the gated sections.
        assertTrue(WorkerContentGate.isRestrictedPath("tools/index.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("tools/forensic/01-stair-fall.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("tools/radiology/images/radiology-01.jpg"))
        assertTrue(WorkerContentGate.isRestrictedPath("davidson/01.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("firstaid/book.pdf"))
        assertTrue(WorkerContentGate.isRestrictedPath("wadih/01.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("uworlden/01.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("uwenrich/index.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("uwenrich/media/fig1.jpg"))
        assertTrue(WorkerContentGate.isRestrictedPath("booklets/01.pdf"))
        assertTrue(WorkerContentGate.isRestrictedPath("concept-images/fig1.jpg"))
        assertTrue(WorkerContentGate.isRestrictedPath("auscultation/clip1.mp3"))
        assertTrue(WorkerContentGate.isRestrictedPath("anki/anki.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("tips/heart.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("concepts.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("questions.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("courses.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("dosing_drills.json"))
        // The old paths stay restricted.
        assertTrue(WorkerContentGate.isRestrictedPath("questions/heart.json"))
        assertTrue(WorkerContentGate.isRestrictedPath("library.json"))
        // Rejections: the manifest is never a contentRequest path,
        // dead content stays direct.
        assertFalse(WorkerContentGate.isRestrictedPath("manifest.json"))
        assertFalse(WorkerContentGate.isRestrictedPath("v1/manifest.json"))
        assertFalse(WorkerContentGate.isRestrictedPath("pilot/demo.json"))
        assertFalse(WorkerContentGate.isRestrictedPath("practice_models/m1.json"))
        assertFalse(WorkerContentGate.isRestrictedPath("seasonal/winter.json"))
    }

    @Test
    fun radiologyIsFreeForeverForAnySignedInStudent() {
        assertTrue(WorkerContentGate.isFreeForeverPath("tools/radiology/01-pneumothorax-left.json"))
        assertTrue(WorkerContentGate.isFreeForeverPath("tools/radiology/images/radiology-01.jpg"))
        assertTrue(WorkerContentGate.isFreeForeverPath("v1/tools/radiology/01-pneumothorax-left.json"))
        assertFalse(WorkerContentGate.isFreeForeverPath("tools/forensic/01-stair-fall.json"))
        assertFalse(WorkerContentGate.isFreeForeverPath("tools/index.json"))
        assertFalse(WorkerContentGate.isFreeForeverPath("questions/heart.json"))
    }

    @Test
    fun newToolKindsResolveByIndexKey() {
        assertEquals(NewToolKind.FORENSIC, NewToolKind.fromKey("forensic"))
        assertEquals(NewToolKind.OUTBREAK, NewToolKind.fromKey("outbreak"))
        assertEquals(NewToolKind.POISON, NewToolKind.fromKey("poison"))
        assertEquals(NewToolKind.RADIOLOGY, NewToolKind.fromKey("radiology"))
        assertNull(NewToolKind.fromKey("unknown"))
        assertNull(NewToolKind.fromKey(null))
    }
}
