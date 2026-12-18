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
    fun caseListHeadlineNeverNamesTheAnswer() {
        // Owner report 2026-12-18: the radiology list showed
        // the diagnosis («سرطان رئة صغير الخلايا») before the
        // case was opened. List headlines are category only —
        // the function never even receives title/intro.
        assertEquals(
            "صورة صدر",
            ToolsContent.caseListHeadline(
                NewToolKind.RADIOLOGY, "صورة صدر بالأشعة السينية (أمامية-خلفية)"
            )
        )
        assertEquals(
            "صورة صدر وبطن",
            ToolsContent.caseListHeadline(
                NewToolKind.RADIOLOGY, "طبقي صدر وبطن مع حقن (أربع لوحات)"
            )
        )
        assertEquals(
            "صورة بطن وحوض",
            ToolsContent.caseListHeadline(
                NewToolKind.RADIOLOGY, "طبقي بطن وحوض مع حقن (إكليلي)"
            )
        )
        // A modality that names the finding itself still maps
        // to the organ only.
        assertEquals(
            "صورة دماغ",
            ToolsContent.caseListHeadline(
                NewToolKind.RADIOLOGY,
                "طبقي دماغ بدون حقن (محوري) — صورة من لوحتين: " +
                    "علامة الشريان عالي الكثافة + الاحتشاء"
            )
        )
        assertEquals(
            "حالة أشعة",
            ToolsContent.caseListHeadline(NewToolKind.RADIOLOGY, null)
        )
        // Same leak in the sibling tools: poison titles name
        // the poison, forensic titles name cause/manner.
        assertEquals(
            "ملف حالة تسمم",
            ToolsContent.caseListHeadline(NewToolKind.POISON, null)
        )
        assertEquals(
            "ملف قضية شرعية",
            ToolsContent.caseListHeadline(NewToolKind.FORENSIC, null)
        )
        assertEquals(
            "ملف تفشٍّ وبائي",
            ToolsContent.caseListHeadline(NewToolKind.OUTBREAK, null)
        )
    }

    @Test
    fun partialSourceLineNullForNonRadiologyTools() {
        // Owner order 2026-12-11: no source details in student
        // text — forensic/outbreak/poison never show a source
        // line, whatever the content carries.
        val json = forensicJson
            .replace(
                "\"source\": {\"text\": \"Fukuda et al., Cureus 2025\", \"licence\": \"CC-BY 4.0\"}",
                "\"source\": {\"publisher\": \"Cureus 17(4): e81580, 2025\", " +
                    "\"doi\": \"10.7759/cureus.81580\", " +
                    "\"url\": \"https://doi.org/10.7759/cureus.81580\", " +
                    "\"licence\": \"CC-BY 4.0\"}"
            )
        val forensic = ToolsContent.parseCase(json)
        assertNotNull(forensic)
        assertNull(ToolsContent.partialSourceLine(forensic!!))
        for (tool in listOf("outbreak", "poison")) {
            val other = ToolsContent.parseCase(
                json.replace("\"tool\": \"forensic\"", "\"tool\": \"$tool\"")
            )
            assertNotNull(other)
            assertNull(ToolsContent.partialSourceLine(other!!))
        }
    }

    @Test
    fun partialSourceLineRadiologyImageCreditOnly() {
        // Old radiology CC images keep author + licence only:
        // «الصورة: [author] — [licence]», never publisher/title/link.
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
        assertEquals("الصورة: Smith J — CC-BY-NC-SA 3.0", line)
        assertFalse(line!!.contains("http"))
        assertFalse(line.contains("Radiopaedia"))
        // No author (book cases, lessons) -> no line at all.
        val noAuthor = ToolsContent.parseCase(radiologyJson)
        assertNotNull(noAuthor)
        assertNull(ToolsContent.partialSourceLine(noAuthor!!))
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
        // A very long author is truncated; the licence survives.
        val longJson = radiologyJson.replace(
            "\"request\":",
            "\"source\": {\"authors\": \"Smith " + "x".repeat(200) +
                "\", \"licence\": \"CC-BY 4.0\"},\n          \"request\":"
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
        assertEquals(NewToolKind.AUDIO_CASES, NewToolKind.fromKey("audio_cases"))
        assertNull(NewToolKind.fromKey("unknown"))
        assertNull(NewToolKind.fromKey(null))
    }

    private val audioCaseJson = """
        {
          "format_version": "1.0", "tool": "audio_cases", "id": "audio-01",
          "number": 1, "slug": "weakness-slow-pulse",
          "title": "Weakness and a Slow Pulse After Missed Dialysis",
          "specialty": "Cardiology / ECG",
          "intro": "Cardiology / ECG — English listening case.",
          "audio": {"file": "tools/audio_cases/audio/01-weakness-slow-pulse.mp3",
                    "sha256": "8fd2017bab5057be073fdb57da49ab98c401dc72ca08e2cc481fe55c7f13bd57",
                    "size": 355248, "duration_sec": 59},
          "transcript": "A 68-year-old man with end-stage kidney disease…",
          "investigations": [
            {"title": "Serum potassium", "body": "7.1 mmol/L (reference 3.5-5.1)."}
          ],
          "steps": [
            {"n": 1, "title": "Question",
             "question": "What is the most appropriate immediate treatment?",
             "options": ["Intravenous calcium gluconate", "Oral potassium"],
             "correct_index": 0, "why": "Life-threatening hyperkalaemia…", "points": 100}
          ],
          "reveal": "Intravenous calcium stabilises the cardiac membrane…",
          "max_points": 100, "investigation_cost": 5
        }
    """.trimIndent()

    @Test
    fun audioCaseParsesValidatesAndScores() {
        val case = ToolsContent.parseCase(audioCaseJson)
        assertNotNull(case)
        assertEquals("audio_cases", case!!.tool)
        assertEquals("tools/audio_cases/audio/01-weakness-slow-pulse.mp3", case.audio?.file)
        assertEquals(1, case.investigations?.size)
        assertTrue(ToolsContent.validateCase(case).isEmpty())
        assertEquals(100, ToolsContent.expectedMaxPoints(case))
        assertEquals(case.maxPoints, ToolsContent.expectedMaxPoints(case))
        // No source line in student text for audio cases.
        assertNull(ToolsContent.partialSourceLine(case))
    }

    @Test
    fun audioBundleParsesIntoCases() {
        val bundle = "{\"format_version\":\"1.0\",\"tool\":\"audio_cases\"," +
            "\"count\":1,\"cases\":[" + audioCaseJson + "]}"
        val cases = ToolsContent.parseBundle(bundle)
        assertNotNull(cases)
        assertEquals(1, cases!!.size)
        assertEquals("audio-01", cases[0].id)
        assertTrue(ToolsContent.validateCase(cases[0]).isEmpty())
        // A plain case file is not a bundle.
        assertNull(ToolsContent.parseBundle(audioCaseJson))
        assertNull(ToolsContent.parseBundle(forensicJson))
    }

    @Test
    fun audioCaseWithoutAudioFileIsInvalid() {
        val broken = audioCaseJson.replace(
            "tools/audio_cases/audio/01-weakness-slow-pulse.mp3", ""
        )
        val case = ToolsContent.parseCase(broken)
        assertNotNull(case)
        assertTrue(ToolsContent.validateCase(case!!).isNotEmpty())
    }

    @Test
    fun audioPackFieldsParseAndOldContentHasNone() {
        val packed = audioCaseJson.replace(
            "\"size\": 355248, \"duration_sec\": 59}",
            "\"size\": 355248, \"duration_sec\": 59, " +
                "\"pack_offset\": 0, \"pack_length\": 355248, " +
                "\"pack_sha256\": \"52df544bc47dd1ce76768cec67fff695865a172e14e6d211904c13cb86b32209\", " +
                "\"pack_size\": 8645616, " +
                "\"extracted_file\": \"tools/audio_cases/audio/001-weakness.mp3\"}"
        )
        val case = ToolsContent.parseCase(packed)
        assertNotNull(case)
        assertEquals(0L, case!!.audio?.packOffset)
        assertEquals(355248L, case.audio?.packLength)
        assertEquals(8645616L, case.audio?.packSize)
        assertEquals(
            "tools/audio_cases/audio/001-weakness.mp3",
            case.audio?.extractedFile
        )
        assertTrue(ToolsContent.validateCase(case).isEmpty())
        // Old separate-MP3 content: no pack fields, unchanged.
        val old = ToolsContent.parseCase(audioCaseJson)
        assertNull(old!!.audio?.packOffset)
        assertNull(old.audio?.extractedFile)
    }

    @Test
    fun packSliceExtractionVerifiesRangeAndSha() {
        val pack = "aaaabbbbcccc".toByteArray()
        val sliceSha = ToolsContent.sha256Hex("bbbb".toByteArray())
        val slice = ToolsContent.extractPackSlice(pack, 4, 4, sliceSha)
        assertNotNull(slice)
        assertEquals("bbbb", String(slice!!))
        // Wrong sha, out-of-range and empty slices are refused.
        assertNull(ToolsContent.extractPackSlice(pack, 4, 4, "00"))
        assertNull(ToolsContent.extractPackSlice(pack, 10, 4, null))
        assertNull(ToolsContent.extractPackSlice(pack, -1, 4, null))
        assertNull(ToolsContent.extractPackSlice(pack, 0, 0, null))
        // No sha given: range alone decides.
        assertEquals(
            "cccc",
            String(ToolsContent.extractPackSlice(pack, 8, 4, null)!!)
        )
    }

    @Test
    fun germanAudioIndexParsesAndGateCoversItsPath() {
        val json = """
            {"format_version": "1.0", "kind": "cases_de_audio", "count": 1,
             "bundles": [{"file": "bundle-01.mp3", "bytes": 19052064,
                          "sha256": "41ee1aaf"}],
             "cases": [{"id": "vp-pt-0023", "title": "Neugeborenes",
                        "duration_sec": 55.8, "byte_length": 335088,
                        "sha256": "7311a956", "narration_text": "Neugeborenes …",
                        "bundle": "bundle-01.mp3", "byte_start": 0}]}
        """.trimIndent()
        val index = ToolsContent.parseGermanAudioIndex(json)
        assertNotNull(index)
        assertEquals("vp-pt-0023", index!!.cases?.firstOrNull()?.id)
        assertEquals(335088L, index.cases?.firstOrNull()?.byteLength)
        assertEquals(
            "bundle-01.mp3", index.bundles?.firstOrNull()?.file
        )
        assertNull(ToolsContent.parseGermanAudioIndex(audioCaseJson))
        // Under tools/ the bundles are gateway-restricted, like
        // every tools file — never open Pages files.
        assertTrue(
            WorkerContentGate.isRestrictedPath(
                "tools/cases_de_audio/bundle-01.mp3"
            )
        )
        assertTrue(
            WorkerContentGate.isRestrictedPath(
                ToolsContentRepository.GERMAN_AUDIO_INDEX_PATH
            )
        )
    }
}
