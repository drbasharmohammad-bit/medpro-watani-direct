package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.data.SectionSwitches.EntryDecision

/**
 * Build 1.2.56 — layer 2 for the Davidson section: the hidden
 * switch state, the owner-only visibility, the flip behaviour
 * (the usual three states for everyone once flipped), the
 * content URLs, the exit-test 60% rule, and the unit JSON
 * contract exactly as the content pipeline produces it.
 */
class DavidsonAccessTest {

    @Test
    fun davidsonDefaultsToHidden() {
        assertEquals(SwitchState.HIDDEN, SectionSwitches.DEFAULTS[SectionKey.DAVIDSON])
        assertEquals("davidson", SectionKey.DAVIDSON.configName)
        assertEquals(SectionKey.DAVIDSON, SectionKey.fromConfigName("davidson"))
        assertEquals(SwitchState.HIDDEN, SwitchState.fromConfigValue("hidden"))
        assertEquals(SwitchState.HIDDEN, SwitchState.fromConfigValue(" HIDDEN "))
    }

    @Test
    fun existingDefaultsUnchanged() {
        val d = SectionSwitches.DEFAULTS
        assertEquals(SwitchState.OPEN, d[SectionKey.BANKS])
        assertEquals(SwitchState.OPEN, d[SectionKey.CASES])
        assertEquals(SwitchState.OPEN, d[SectionKey.FIRSTAID])
        assertEquals(SwitchState.ACTIVATED, d[SectionKey.VIDEOS])
        assertEquals(SwitchState.ACTIVATED, d[SectionKey.UWORLD])
        assertEquals(SwitchState.ACTIVATED, d[SectionKey.LIBRARY])
        assertEquals(SwitchState.OPEN, d[SectionKey.TIPS])
    }

    @Test
    fun genericEntryDecisionFailsClosedOnHidden() {
        assertEquals(EntryDecision.LOCKED, SectionSwitches.entryDecision(SwitchState.HIDDEN, true))
        assertEquals(EntryDecision.LOCKED, SectionSwitches.entryDecision(SwitchState.HIDDEN, false))
    }

    @Test
    fun ownerMatchIsCaseInsensitiveAndTrimmed() {
        assertTrue(DavidsonAccess.isOwner("drbasharmohammad@gmail.com"))
        assertTrue(DavidsonAccess.isOwner("DrBasharMohammad@Gmail.com"))
        assertTrue(DavidsonAccess.isOwner("  drbasharmohammad@gmail.com  "))
        assertFalse(DavidsonAccess.isOwner("student@gmail.com"))
        assertFalse(DavidsonAccess.isOwner(null))
        assertFalse(DavidsonAccess.isOwner(""))
    }

    @Test
    fun hiddenVisibilityIsOwnerOnly() {
        assertTrue(DavidsonAccess.isVisible(SwitchState.HIDDEN, DavidsonAccess.OWNER_EMAIL))
        assertFalse(DavidsonAccess.isVisible(SwitchState.HIDDEN, "student@gmail.com"))
        assertFalse(DavidsonAccess.isVisible(SwitchState.HIDDEN, null))
        // Every other state: the section exists for everyone.
        for (state in listOf(SwitchState.OPEN, SwitchState.ACTIVATED, SwitchState.LOCKED)) {
            assertTrue(DavidsonAccess.isVisible(state, "student@gmail.com"))
            assertTrue(DavidsonAccess.isVisible(state, null))
        }
    }

    @Test
    fun hiddenEntryIsOwnerOnly() {
        assertEquals(
            EntryDecision.ALLOW,
            DavidsonAccess.entryDecision(SwitchState.HIDDEN, false, DavidsonAccess.OWNER_EMAIL)
        )
        assertEquals(
            EntryDecision.LOCKED,
            DavidsonAccess.entryDecision(SwitchState.HIDDEN, true, "student@gmail.com")
        )
        assertEquals(
            EntryDecision.LOCKED,
            DavidsonAccess.entryDecision(SwitchState.HIDDEN, true, null)
        )
    }

    @Test
    fun flippedStatesApplyToEveryoneOwnerIncluded() {
        // OPEN: everyone in, owner too.
        assertEquals(EntryDecision.ALLOW, DavidsonAccess.entryDecision(SwitchState.OPEN, false, null))
        assertEquals(EntryDecision.ALLOW, DavidsonAccess.entryDecision(SwitchState.OPEN, false, DavidsonAccess.OWNER_EMAIL))
        // ACTIVATED: activation decides — the owner is NOT exempt.
        assertEquals(
            EntryDecision.NEEDS_ACTIVATION,
            DavidsonAccess.entryDecision(SwitchState.ACTIVATED, false, DavidsonAccess.OWNER_EMAIL)
        )
        assertEquals(EntryDecision.ALLOW, DavidsonAccess.entryDecision(SwitchState.ACTIVATED, true, DavidsonAccess.OWNER_EMAIL))
        // LOCKED: closed for everyone, owner included.
        assertEquals(EntryDecision.LOCKED, DavidsonAccess.entryDecision(SwitchState.LOCKED, true, DavidsonAccess.OWNER_EMAIL))
    }

    @Test
    fun revalidationReplacesOnlyOnRealDifference() {
        // Build 1.2.58 — the whole-track silent revalidation
        // decision: a stale phase-0 copy (old layer keys) is
        // replaced by the differing fresh copy…
        assertTrue(DavidsonAccess.revalidationReplaces("{\"items\":[]}", "{\"stations\":[]}"))
        assertTrue(DavidsonAccess.revalidationReplaces(null, "{\"stations\":[]}"))
        // …identical bytes keep the cache untouched…
        assertFalse(DavidsonAccess.revalidationReplaces("{\"stations\":[]}", "{\"stations\":[]}"))
        // …and a failed fetch never wipes the cache.
        assertFalse(DavidsonAccess.revalidationReplaces("{\"stations\":[]}", null))
        assertFalse(DavidsonAccess.revalidationReplaces(null as String?, null))
        // Bytes overload (booklet / figures): same rules.
        assertTrue(
            DavidsonAccess.revalidationReplaces(byteArrayOf(1, 2), byteArrayOf(1, 3))
        )
        assertTrue(DavidsonAccess.revalidationReplaces(null, byteArrayOf(1)))
        assertFalse(
            DavidsonAccess.revalidationReplaces(byteArrayOf(1, 2), byteArrayOf(1, 2))
        )
        assertFalse(DavidsonAccess.revalidationReplaces(byteArrayOf(1, 2), null))
    }

    private fun davUnit(id: String, stems: List<String>): DavidsonUnitDto = DavidsonUnitDto(
        id = id, lang = "en", chapter = 27, chapterTitle = null, bookPages = null,
        blocks = null,
        exitTest = stems.map {
            DavidsonExitQuestionDto(stem = it, options = listOf("a", "b"), key = 0, sourcePages = null)
        },
        case = null, cards = null, terms = null, zubda = null, checks = null,
        bigCase = null, related = null
    )

    @Test
    fun cumulativePoolDrawsOnlyFromCompletedChapters() {
        // Proposal 11 (build 1.2.58): the pool is the exit
        // questions of DONE units only — a chapter the student
        // has not completed contributes nothing.
        val done = davUnit("ch27-u01", listOf("q1", "q2"))
        val notDone = davUnit("ch26-u01", listOf("x1", "x2", "x3"))
        val pool = DavidsonAccess.cumulativePool(listOf(done, notDone), setOf("ch27-u01"))
        assertEquals(listOf("q1", "q2"), pool.map { it.stem })
        assertTrue(DavidsonAccess.cumulativePool(listOf(done, notDone), emptySet()).isEmpty())
    }

    @Test
    fun cumulativeSampleCapsAndStaysInsideThePool() {
        val pool = (1..30).map {
            DavidsonExitQuestionDto("q$it", listOf("a"), 0, null)
        }
        val sample = DavidsonAccess.cumulativeSample(pool, seed = 42L)
        assertEquals(DavidsonAccess.CUMULATIVE_SIZE, sample.size)
        assertTrue(pool.containsAll(sample))
        // Same seed regenerates the same set; a pool smaller
        // than the cap is used whole.
        assertEquals(sample, DavidsonAccess.cumulativeSample(pool, seed = 42L))
        assertEquals(3, DavidsonAccess.cumulativeSample(pool.take(3), seed = 7L).size)
    }

    @Test
    fun contentUrlsFollowTheContract() {
        assertEquals(
            "https://watani-content.pages.dev/v1/davidson/index_en.json",
            DavidsonAccess.indexUrl("en")
        )
        assertEquals(
            "https://watani-content.pages.dev/v1/davidson/index_ar.json",
            DavidsonAccess.indexUrl("ar")
        )
        assertEquals(
            "https://watani-content.pages.dev/v1/davidson/en/units/ch27-u1.json",
            DavidsonAccess.unitUrl("en", "ch27-u1")
        )
        assertEquals(
            "https://watani-content.pages.dev/v1/davidson/ar/units/ch27-u1.json",
            DavidsonAccess.unitUrl("ar", "ch27-u1")
        )
        // Build 1.2.57: booklets live under the language track —
        // the phase-0 URL without the language 404'd.
        assertEquals(
            "https://watani-content.pages.dev/v1/davidson/en/booklets/ch27.pdf",
            DavidsonAccess.bookletUrl("en", 27)
        )
        assertEquals(
            "https://watani-content.pages.dev/v1/davidson/ar/booklets/ch27.pdf",
            DavidsonAccess.bookletUrl("ar", 27)
        )
        assertEquals("ar/booklets/ch27.pdf", DavidsonAccess.bookletCachePath("ar", 27))
        assertEquals("en/booklets/ch3.pdf", DavidsonAccess.bookletCachePath("en", 3))
    }

    @Test
    fun boxNumberAndTitleSplit() {
        assertEquals("27.7", DavidsonAccess.boxNumber("27.7 Emergency imaging"))
        assertEquals("Emergency imaging", DavidsonAccess.boxTitle("27.7 Emergency imaging"))
        assertEquals("27.14", DavidsonAccess.boxNumber("  27.14 أسباب الخثار"))
        assertEquals("أسباب الخثار", DavidsonAccess.boxTitle("27.14 أسباب الخثار"))
        assertEquals(null, DavidsonAccess.boxNumber("No number here"))
        assertEquals("No number here", DavidsonAccess.boxTitle("No number here"))
        assertEquals("", DavidsonAccess.boxTitle(null))
        assertEquals(null, DavidsonAccess.boxNumber(null))
    }

    @Test
    fun boxRefExtraction() {
        assertEquals("27.7", DavidsonAccess.boxRefOf("According to Box 27.7, scan now"))
        assertEquals("27.10", DavidsonAccess.boxRefOf("وفق الإطار 27.10 افحص البلع"))
        assertEquals(null, DavidsonAccess.boxRefOf("No reference at all"))
        assertEquals(null, DavidsonAccess.boxRefOf(null))
    }

    @Test
    fun figureStaleOnlyOnProvenChange() {
        // Identical size + fingerprint: fresh, no re-download.
        assertEquals(false, DavidsonAccess.figureStale(100L, "abc123", 100L, "abc123"))
        // A different size proves a change on its own.
        assertEquals(true, DavidsonAccess.figureStale(99L, "abc123", 100L, "abc123"))
        // Same size, different fingerprint: stale.
        assertEquals(true, DavidsonAccess.figureStale(100L, "xyz999", 100L, "abc123"))
        // No manifest entry: the cache is kept, never re-fetched blind.
        assertEquals(false, DavidsonAccess.figureStale(100L, "abc123", null, null))
        // Unreadable local fingerprint at a matching size: kept.
        assertEquals(false, DavidsonAccess.figureStale(100L, null, 100L, "abc123"))
    }

    @Test
    fun layerItemsForChapterFiltersKeepingGlobalIndices() {
        // Build 1.2.60 (SPEC §4): a layer file accumulates
        // every chapter's items; the chapter view keeps only
        // its own — each with its GLOBAL index, because
        // progress is recorded by global index.
        fun item(chapter: Int?) = DavidsonLayerItemDto("t", "x", "u", chapter = chapter)
        val layer = DavidsonLayerDto(
            chapter = null,
            title = "Problems",
            items = listOf(item(27), item(18), item(27), item(null))
        )
        val for27 = DavidsonAccess.layerItemsForChapter(layer, 27)
        assertEquals(listOf(0, 2), for27.map { it.index })
        assertEquals(listOf(1), DavidsonAccess.layerItemsForChapter(layer, 18).map { it.index })
        // No chapter: the whole file, unfiltered (resume path).
        assertEquals(listOf(0, 1, 2, 3), DavidsonAccess.layerItemsForChapter(layer, null).map { it.index })
        // An item without its own chapter inherits the FILE's
        // chapter (the v1 single-chapter layer files).
        val v1Layer = DavidsonLayerDto(chapter = 27, title = "P", items = listOf(item(null), item(18)))
        assertEquals(listOf(0), DavidsonAccess.layerItemsForChapter(v1Layer, 27).map { it.index })
        assertEquals(27, DavidsonAccess.itemChapter(item(null), 27))
        assertEquals(18, DavidsonAccess.itemChapter(item(18), 27))
    }

    @Test
    fun fileStaleSharesTheFigureRule() {
        // Build 1.2.60: the manifest freshness rule now covers
        // every content file, with figureStale delegating.
        assertEquals(false, DavidsonAccess.fileStale(100L, "abc123", 100L, "abc123"))
        assertEquals(true, DavidsonAccess.fileStale(99L, "abc123", 100L, "abc123"))
        assertEquals(true, DavidsonAccess.fileStale(100L, "xyz999", 100L, "abc123"))
        assertEquals(false, DavidsonAccess.fileStale(100L, "abc123", null, null))
        assertEquals(
            DavidsonAccess.figureStale(100L, "xyz999", 100L, "abc123"),
            DavidsonAccess.fileStale(100L, "xyz999", 100L, "abc123")
        )
        assertEquals(
            "davidson/en/units/ch27-u1.json",
            DavidsonAccess.manifestKey("en/units/ch27-u1.json")
        )
    }

    @Test
    fun figureManifestKeyPrefixesDavidson() {
        assertEquals(
            "davidson/figs/ch27/fig-27-01.webp",
            DavidsonAccess.figureManifestKey("figs/ch27/fig-27-01.webp")
        )
        assertEquals(
            "davidson/figs/ch27/fig-27-01.webp",
            DavidsonAccess.figureManifestKey("/figs/ch27/fig-27-01.webp")
        )
    }

    @Test
    fun chapterProgressAveragesExistingComponents() {
        assertEquals(0, DavidsonAccess.chapterProgress(emptyList()))
        assertEquals(0, DavidsonAccess.chapterProgress(listOf(0 to 0, 0 to -3)))
        assertEquals(100, DavidsonAccess.chapterProgress(listOf(8 to 8, 3 to 3)))
        assertEquals(50, DavidsonAccess.chapterProgress(listOf(4 to 8, 0 to 0)))
        assertEquals(75, DavidsonAccess.chapterProgress(listOf(8 to 8, 1 to 2)))
        // Done counts are clamped to their totals.
        assertEquals(100, DavidsonAccess.chapterProgress(listOf(9 to 8)))
        assertEquals(-1, DavidsonAccess.componentPercent(3, 0))
        assertEquals(33, DavidsonAccess.componentPercent(1, 3))
    }

    @Test
    fun exitPassRuleIsSixtyPercent() {
        assertTrue(DavidsonAccess.exitPassed(3, 5))
        assertTrue(DavidsonAccess.exitPassed(60, 100))
        assertFalse(DavidsonAccess.exitPassed(59, 100))
        assertFalse(DavidsonAccess.exitPassed(2, 5))
        assertFalse(DavidsonAccess.exitPassed(0, 0))
        assertEquals(60, DavidsonAccess.exitScorePercent(3, 5))
        assertEquals(0, DavidsonAccess.exitScorePercent(0, 0))
    }

    @Test
    fun gradeExitTestCountsOnlyKeyMatches() {
        val questions = listOf(
            DavidsonExitQuestionDto("s1", listOf("a", "b"), 1, "1"),
            DavidsonExitQuestionDto("s2", listOf("a", "b"), 0, "2"),
            DavidsonExitQuestionDto("s3", listOf("a", "b"), null, "3")
        )
        assertEquals(2, DavidsonAccess.gradeExitTest(questions, listOf(1, 0, 0)))
        assertEquals(1, DavidsonAccess.gradeExitTest(questions, listOf(1, null, null)))
        assertEquals(0, DavidsonAccess.gradeExitTest(questions, emptyList()))
    }
}
