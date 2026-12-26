package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Owner's report: a download reached 100% but some downloaded
 * sections appeared only after closing and reopening the app.
 *
 * Two root causes, both pinned here:
 *  - every WataniRepository instance held its OWN
 *    downloaded-sections flow, so an install finished through a
 *    screen's / pack manager's instance never reached the main
 *    view model's list in the same session;
 *  - parallel installs each applied + reloaded + published with
 *    no lock, so the last assignment could be the oldest
 *    snapshot and a finished section vanished from the UI until
 *    the next app start (its registry entry was on disk all
 *    along — which is why a restart "fixed" it).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadedSectionsVisibleTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun entity(path: String) = DownloadedSectionEntity(
        sectionPath = path,
        version = "1.0",
        hash = "hash-$path",
        count = 10,
        downloadedAt = 1L
    )

    private fun clearRegistry() {
        context.getSharedPreferences("watani_downloaded_sections", Context.MODE_PRIVATE)
            .edit().clear().apply()
        WataniRepository(context).refreshDownloadedSections()
    }

    @Before
    fun setUp() = clearRegistry()

    @After
    fun tearDown() = clearRegistry()

    @Test
    fun installThroughAnotherInstanceIsVisibleImmediately() {
        val mainRepo = WataniRepository(context)
        val packRepo = WataniRepository(context)

        packRepo.saveDownloadedSection(entity("questions/القلبية.json"))

        // No restart, no re-entry: the main instance's state —
        // the one the home/bank screens collect — already holds
        // the finished download.
        assertTrue(
            mainRepo.downloadedSectionsState.value
                .any { it.sectionPath == "questions/القلبية.json" }
        )
    }

    @Test
    fun parallelInstallsNeverLoseAFinishedSection() {
        val paths = (1..24).map { "questions/subject-$it.json" }
        val pool = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        val done = CountDownLatch(paths.size)
        paths.forEach { path ->
            pool.execute {
                start.await()
                WataniRepository(context).saveDownloadedSection(entity(path))
                done.countDown()
            }
        }
        start.countDown()
        assertTrue(done.await(30, TimeUnit.SECONDS))
        pool.shutdownNow()

        val published = WataniRepository(context)
            .downloadedSectionsState.value.map { it.sectionPath }.toSet()
        assertEquals(paths.toSet(), published)
    }
}
