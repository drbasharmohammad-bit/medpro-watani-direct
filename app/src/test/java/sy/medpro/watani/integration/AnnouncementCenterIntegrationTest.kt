package sy.medpro.watani.integration

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.Announcement
import sy.medpro.watani.data.AnnouncementStore
import sy.medpro.watani.data.Announcements
import sy.medpro.watani.ui.announce.AnnouncementCenterScreen
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer 3 — مركز الإعلانات (build 1.2.70, package A2), driven
 * through the REAL [AnnouncementCenterScreen] composable and
 * the REAL [AnnouncementStore], with the network replaced by
 * the screen's scripted loader seam (the production default
 * fetches GET /v1/notifications through WorkerActivationApi):
 *
 *  1. Two seeded announcements render, newest first — their
 *     shape is parsed from a real GET /v1/notifications body.
 *  2. Opening one marks it read locally (read set + last-read
 *     watermark); the other stays unread.
 *  3. Reopening the centre OFFLINE (loader fails) renders the
 *     locally cached list — no error wall — with the read
 *     state intact.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp")
class AnnouncementCenterIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    /** A GET /v1/notifications body exactly as the gateway
     * serves it (newest first, expired already excluded). */
    private val serverBody = """
        {"notifications":[
          {"id":2,"title":"إعلان الاختبار الثاني","body":"نص الإعلان الثاني الأحدث",
           "created_at":1796500000000,"expires_at":null},
          {"id":1,"title":"إعلان الاختبار الأول","body":"نص الإعلان الأول الأقدم",
           "created_at":1796400000000,"expires_at":1796600000000}
        ]}
    """.trimIndent()

    private fun seeded(): List<Announcement> =
        Announcements.parseList(JSONObject(serverBody))

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        context.getSharedPreferences("announcements", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun twoAnnouncements_renderAndOpenMarksRead() {
        val seed = seeded()
        assertEquals(listOf(2L, 1L), seed.map { it.id })

        // Online open: the loader serves the two announcements.
        composeRule.setContent {
            WataniTheme {
                AnnouncementCenterScreen(onBack = {}, loader = { seed })
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("إعلان الاختبار الثاني").assertIsDisplayed()
        composeRule.onNodeWithText("إعلان الاختبار الأول").assertIsDisplayed()
        // The fetched list landed in the local cache.
        assertEquals(seed, AnnouncementStore.cached(context))
        assertFalse(AnnouncementStore.isRead(context, 2L))

        // Opening the newest marks ONLY it read.
        composeRule.onNodeWithText("إعلان الاختبار الثاني").performClick()
        composeRule.waitForIdle()
        assertTrue(AnnouncementStore.isRead(context, 2L))
        assertFalse(AnnouncementStore.isRead(context, 1L))
        assertEquals(2L, AnnouncementStore.lastReadId(context))
        assertEquals(setOf(2L), AnnouncementStore.readIds(context))
    }

    @Test
    fun offlineReopen_showsCachedListWithReadState() {
        // The state the online test above leaves behind, seeded
        // through the REAL store: the fetched list in the cache
        // and the newest announcement marked read. (Split from
        // the online test: the compose rule forbids a second
        // setContent in one test, so the reopen gets its own
        // composition — the scenario proven is unchanged.)
        val seed = seeded()
        AnnouncementStore.saveCache(context, seed)
        AnnouncementStore.markRead(context, 2L)
        assertEquals(seed, AnnouncementStore.cached(context))
        assertTrue(AnnouncementStore.isRead(context, 2L))

        // Offline reopen: the loader fails (null) and the centre
        // renders the cached list with its read state — no wall.
        composeRule.setContent {
            WataniTheme {
                AnnouncementCenterScreen(onBack = {}, loader = { null })
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("إعلان الاختبار الثاني").assertIsDisplayed()
        composeRule.onNodeWithText("إعلان الاختبار الأول").assertIsDisplayed()
        assertTrue(AnnouncementStore.isRead(context, 2L))
        assertFalse(AnnouncementStore.isRead(context, 1L))
    }

    @Test
    fun emptyCacheAndFailedFetch_showsPlainEmptyState() {
        composeRule.setContent {
            WataniTheme {
                AnnouncementCenterScreen(onBack = {}, loader = { null })
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("لا توجد إعلانات بعد").assertIsDisplayed()
    }
}
