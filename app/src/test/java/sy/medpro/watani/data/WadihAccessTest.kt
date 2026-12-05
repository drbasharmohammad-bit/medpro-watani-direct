package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.SectionSwitches.EntryDecision

/**
 * Build 1.2.73 (private update) — layer 2 for the Wadih
 * section («الواضح في طب الأطفال»), mirroring
 * DavidsonAccessTest: the HIDDEN default, the owner-only
 * visibility, the flip behaviour, the content URLs, and —
 * the point of the track — that the Wadih index and units
 * parse with the Davidson DTOs unchanged (identical schema:
 * v2 sections, Arabic-only, figures inside the units, empty
 * `related`, nullable case/big_case), plus the track-shape
 * facts the store and screens rely on (separate cache root
 * and prefs, no layers, no booklets, no cumulative test).
 */
class WadihAccessTest {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    @Test
    fun wadihDefaultsToHidden() {
        assertEquals(SwitchState.HIDDEN, SectionSwitches.DEFAULTS[SectionKey.WADIH])
        assertEquals("wadih", SectionKey.WADIH.configName)
        assertEquals(SectionKey.WADIH, SectionKey.fromConfigName("wadih"))
        assertEquals(SwitchState.HIDDEN, SwitchState.fromConfigValue("hidden"))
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
        assertEquals(SwitchState.HIDDEN, d[SectionKey.DAVIDSON])
        assertEquals(SwitchState.HIDDEN, d[SectionKey.WADIH])
    }

    @Test
    fun genericEntryDecisionFailsClosedOnHidden() {
        assertEquals(EntryDecision.LOCKED, SectionSwitches.entryDecision(SwitchState.HIDDEN, true))
        assertEquals(EntryDecision.LOCKED, SectionSwitches.entryDecision(SwitchState.HIDDEN, false))
    }

    @Test
    fun ownerMatchIsCaseInsensitiveAndTrimmed() {
        assertTrue(WadihAccess.isOwner("drbasharmohammad@gmail.com"))
        assertTrue(WadihAccess.isOwner("DrBasharMohammad@Gmail.com"))
        assertTrue(WadihAccess.isOwner("  drbasharmohammad@gmail.com  "))
        assertFalse(WadihAccess.isOwner("student@gmail.com"))
        assertFalse(WadihAccess.isOwner(null))
        assertFalse(WadihAccess.isOwner(""))
        // Same owner account as Davidson.
        assertEquals(DavidsonAccess.OWNER_EMAIL, WadihAccess.OWNER_EMAIL)
    }

    @Test
    fun hiddenVisibilityIsOwnerOnly() {
        assertTrue(WadihAccess.isVisible(SwitchState.HIDDEN, WadihAccess.OWNER_EMAIL))
        assertFalse(WadihAccess.isVisible(SwitchState.HIDDEN, "student@gmail.com"))
        assertFalse(WadihAccess.isVisible(SwitchState.HIDDEN, null))
        // Every other state: the section exists for everyone.
        for (state in listOf(SwitchState.OPEN, SwitchState.ACTIVATED, SwitchState.LOCKED)) {
            assertTrue(WadihAccess.isVisible(state, "student@gmail.com"))
            assertTrue(WadihAccess.isVisible(state, null))
        }
    }

    @Test
    fun hiddenEntryIsOwnerOnly() {
        assertEquals(
            EntryDecision.ALLOW,
            WadihAccess.entryDecision(SwitchState.HIDDEN, false, WadihAccess.OWNER_EMAIL)
        )
        assertEquals(
            EntryDecision.LOCKED,
            WadihAccess.entryDecision(SwitchState.HIDDEN, true, "student@gmail.com")
        )
        assertEquals(
            EntryDecision.LOCKED,
            WadihAccess.entryDecision(SwitchState.HIDDEN, true, null)
        )
    }

    @Test
    fun flippedStatesApplyToEveryoneOwnerIncluded() {
        // OPEN: everyone in, owner too.
        assertEquals(EntryDecision.ALLOW, WadihAccess.entryDecision(SwitchState.OPEN, false, null))
        assertEquals(
            EntryDecision.ALLOW,
            WadihAccess.entryDecision(SwitchState.OPEN, false, WadihAccess.OWNER_EMAIL)
        )
        // ACTIVATED: activation decides — the owner is NOT exempt.
        assertEquals(
            EntryDecision.NEEDS_ACTIVATION,
            WadihAccess.entryDecision(SwitchState.ACTIVATED, false, WadihAccess.OWNER_EMAIL)
        )
        assertEquals(
            EntryDecision.ALLOW,
            WadihAccess.entryDecision(SwitchState.ACTIVATED, true, WadihAccess.OWNER_EMAIL)
        )
        // LOCKED: closed for everyone, owner included.
        assertEquals(
            EntryDecision.LOCKED,
            WadihAccess.entryDecision(SwitchState.LOCKED, true, WadihAccess.OWNER_EMAIL)
        )
    }

    @Test
    fun contentUrlsFollowTheContract() {
        assertEquals(
            "https://watani-content.pages.dev/v1/wadih/index_ar.json",
            WadihAccess.indexUrl("ar")
        )
        assertEquals(
            "https://watani-content.pages.dev/v1/wadih/ar/units/ch01-u01.json",
            WadihAccess.unitUrl("ar", "ch01-u01")
        )
        // Figures are base-relative `figs/chNN/…` paths in the
        // unit blocks and resolve against the Wadih base.
        assertEquals(
            "https://watani-content.pages.dev/v1/wadih/figs/ch12/fig-12-01.webp",
            WadihAccess.figureUrl("figs/ch12/fig-12-01.webp")
        )
        assertEquals(
            "https://watani-content.pages.dev/v1/wadih/figs/ch12/fig-12-01.webp",
            WadihAccess.figureUrl("/figs/ch12/fig-12-01.webp")
        )
        assertEquals(
            "https://example.com/fig.webp",
            WadihAccess.figureUrl("https://example.com/fig.webp")
        )
        assertNull(WadihAccess.figureUrl(null))
        assertNull(WadihAccess.figureUrl("   "))
        assertEquals("wadih/ar/units/ch01-u01.json", WadihAccess.manifestKey("ar/units/ch01-u01.json"))
        assertEquals(
            "wadih/figs/ch12/fig-12-01.webp",
            WadihAccess.figureManifestKey("figs/ch12/fig-12-01.webp")
        )
        assertEquals("ar/units/ch01-u01.json", WadihAccess.unitCachePath("ar", "ch01-u01"))
        assertEquals("index_ar.json", WadihAccess.indexCachePath("ar"))
    }

    @Test
    fun trackShapeIsArabicOnlyWithoutLayersOrBooklets() {
        val wadih = DavTrack.WADIH
        assertEquals("wadih", wadih.id)
        assertEquals(listOf("ar"), wadih.langs)
        assertEquals("ar", wadih.defaultLang)
        assertEquals("الواضح في طب الأطفال", wadih.title("ar"))
        assertFalse(wadih.hasLayers)
        assertFalse(wadih.hasBooklets)
        assertFalse(wadih.hasCumulative)
        assertEquals("wadih", wadih.rootDirName)
        assertEquals("wadih_progress", wadih.prefsName)
        assertEquals("wadih", wadih.progressKeyPrefix)
        assertEquals(WadihAccess.BASE_URL, wadih.baseUrl)
        // The Davidson track is untouched by the parameterisation.
        val davidson = DavTrack.DAVIDSON
        assertEquals(DavidsonAccess.BASE_URL, davidson.baseUrl)
        assertEquals(listOf("en", "ar"), davidson.langs)
        assertTrue(davidson.hasLayers)
        assertTrue(davidson.hasBooklets)
        assertTrue(davidson.hasCumulative)
        assertEquals("davidson", davidson.rootDirName)
        assertEquals("davidson_progress", davidson.prefsName)
    }

    @Test
    fun wadihIndexParsesWithTheDavidsonIndexDto() {
        // A v2 index in the Wadih shape (sections holding
        // chapters; Arabic only; no top-level chapter fields,
        // no layers, no booklet) parses with the Davidson DTOs
        // and yields its chapters and units in book order.
        val json = """
            {
              "lang": "ar",
              "title": "الواضح في طب الأطفال — العربية",
              "sections": [
                {"id": "principles", "title": "مبادئ طب الأطفال", "chapters": [
                  {"track": "wadih", "chapter": 1, "chapterTitle": "الطفل في المجتمع",
                   "bookPages": "1-8", "units": [
                    {"id": "ch01-u01", "chapter": 1, "chapterTitle": "الطفل في المجتمع",
                     "title": "الطفل في المجتمع", "bookPages": "1-5", "blocks": 38,
                     "exit_test_questions": 6, "cards": 8, "terms": 6,
                     "file": "units/ch01-u01.json"},
                    {"id": "ch01-u02", "chapter": 1, "chapterTitle": "الطفل في المجتمع",
                     "title": "الرفاهية", "bookPages": "5", "blocks": 4,
                     "exit_test_questions": 3, "cards": 4, "terms": 2,
                     "file": "units/ch01-u02.json"}
                  ]}
                ]},
                {"id": "systems", "title": "الأجهزة", "chapters": [
                  {"track": "wadih", "chapter": 17, "chapterTitle": "الاضطرابات التنفسية",
                   "bookPages": "294-319", "units": [
                    {"id": "ch17-u01", "chapter": 17, "chapterTitle": "الاضطرابات التنفسية",
                     "title": "التهاب القصيبات", "bookPages": "294-296", "blocks": 12,
                     "exit_test_questions": 4, "cards": 5, "terms": 3,
                     "file": "units/ch17-u01.json"}
                  ]}
                ]}
              ]
            }
        """.trimIndent()
        val index = moshi.adapter(DavidsonIndexDto::class.java).fromJson(json)
        assertNotNull(index)
        index!!
        assertEquals("ar", index.lang)
        assertEquals(2, index.sections!!.size)
        assertEquals("مبادئ طب الأطفال", index.sections[0].title)
        val chapters = DavidsonAccess.chaptersOf(index)
        assertEquals(2, chapters.size)
        assertEquals(1, chapters[0].chapter)
        assertEquals(17, chapters[1].chapter)
        val units = DavidsonAccess.unitsOf(index)
        assertEquals(listOf("ch01-u01", "ch01-u02", "ch17-u01"), units.map { it.id })
        assertEquals("units/ch01-u01.json", units[0].file)
        assertEquals(38, units[0].blocksCount)
        assertEquals("wadih", chapters[0].track)
    }

    @Test
    fun wadihUnitParsesWithTheDavidsonUnitDto() {
        // A Wadih unit in the Davidson schema: figure block
        // with a base-relative image + recorded dimensions,
        // null case/big_case (chapters without case boxes),
        // empty related (no question links invented yet).
        val json = """
            {
              "id": "ch01-u01", "lang": "ar", "chapter": 1,
              "chapterTitle": "الطفل في المجتمع", "bookPages": "1-5",
              "blocks": [
                {"type": "heading", "title": "الطفل في المجتمع",
                 "text": null, "source": {"chapter": 1, "pages": "1", "chunks": ["wadih-p001"]}},
                {"type": "figure_ref", "title": "نمو الطفل",
                 "caption": "منحنى النمو", "image": "figs/ch01/fig-01-01.webp",
                 "w": 800, "h": 600,
                 "source": {"chapter": 1, "pages": "2", "chunks": ["wadih-p002"]}}
              ],
              "exit_test": [
                {"stem": "ما الأهم؟", "options": ["أ", "ب"], "key": 0, "source_pages": "3"}
              ],
              "case": null,
              "cards": [{"front": "س؟", "back": "ج"}],
              "terms": [{"en": "Child", "ar": "طفل", "note": null}],
              "zubda": [{"heading": "الخلاصة", "points": ["نقطة"]}],
              "checks": [],
              "big_case": null,
              "related": []
            }
        """.trimIndent()
        val unit = moshi.adapter(DavidsonUnitDto::class.java).fromJson(json)
        assertNotNull(unit)
        unit!!
        assertEquals("ch01-u01", unit.id)
        assertEquals("ar", unit.lang)
        assertEquals(1, unit.chapter)
        assertEquals(2, unit.blocks!!.size)
        assertEquals("figs/ch01/fig-01-01.webp", unit.blocks[1].image)
        assertEquals(800, unit.blocks[1].w)
        assertEquals(600, unit.blocks[1].h)
        assertNull(unit.case)
        assertNull(unit.bigCase)
        assertTrue(unit.related!!.isEmpty())
        assertEquals(1, unit.exitTest!!.size)
        assertEquals(1, unit.cards!!.size)
        assertEquals(1, unit.terms!!.size)
        assertEquals(1, unit.zubda!!.size)
    }
}

/**
 * Build 1.2.73 (private update) — the Wadih store reuses the
 * Davidson store with a separate cache root and separate
 * progress prefs, so the two tracks can never collide.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WadihStoreSeparationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun wadihStoreHasItsOwnCacheRootAndProgressKeys() {
        val wadih = DavidsonStore(context, DavTrack.WADIH)
        assertEquals("wadih", wadih.track.rootDirName)
        assertEquals("wadih", wadih.rootDir().name)
        assertEquals("wadih_ar", wadih.progressKey("ar"))
        assertTrue(wadih.doneUnits("ar").isEmpty())

        val davidson = DavidsonStore(context)
        assertEquals(DavTrack.DAVIDSON, davidson.track)
        assertEquals("davidson", davidson.rootDir().name)
        assertEquals("davidson_ar", davidson.progressKey("ar"))
        assertEquals("davidson_en", davidson.progressKey("en"))
        assertFalse(wadih.rootDir().absolutePath == davidson.rootDir().absolutePath)
    }

    @Test
    fun wadihProgressDoesNotLeakIntoDavidson() {
        val wadih = DavidsonStore(context, DavTrack.WADIH)
        val davidson = DavidsonStore(context)
        assertTrue(wadih.recordExitResult("ar", "ch01-u01", 6, 6))
        assertTrue(wadih.doneUnits("ar").contains("ch01-u01"))
        assertFalse(davidson.doneUnits("ar").contains("ch01-u01"))
        assertFalse(davidson.doneUnits("en").contains("ch01-u01"))
    }
}
