package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.davidson.DavidsonTrackDownloadManager

/**
 * Build 1.2.72 — downloads audit fold-in (D1 + D2 + D4), tests
 * written BEFORE the fixes.
 *
 * D1: the «حزمة الإكمال» phase after a bank-section download
 * (explanation shards + UWorld figures) ran SILENT — no counter —
 * and aborted on the first failure. The decided end state must
 * name what remains, and the live phase line must carry a
 * (done/total) counter.
 *
 * D2: the Davidson whole-track download was bound to the track
 * screen's own coroutine scope (leaving the screen killed it),
 * showed no file counter, and had no decided failure state. The
 * download manager owns the round on a scope that outlives the
 * screen and publishes (done/total) + a decided end state.
 *
 * D4: auscultation clips fetched with a single attempt and the
 * partial temp was DELETED on failure — a dropped connection at
 * 90% restarted from zero. The clips now ride the resumable
 * fetch: the partial is kept, and a completed temp is installed
 * without a refetch.
 */
class Downloads1272Test {

    // ----------------------------------------------------------------
    // D1 — bundle messages + phase line.
    // ----------------------------------------------------------------

    @Test
    fun d1_explanationsIncomplete_namesTheRemainingShards() {
        val msg = explanationsIncompleteMessage(remaining = 3, total = 12)
        assertTrue(msg.contains("بقيت 3 من 12"))
        assertTrue(msg.contains("إعادة محاولة الشروحات"))
    }

    @Test
    fun d1_explanationsIncomplete_withoutCounts_keepsTheLegacyText() {
        assertEquals(
            "تم تحميل أسئلة القسم، لكن شروحاتها لم تكتمل — اضغط «إعادة محاولة الشروحات» لإكمالها.",
            explanationsIncompleteMessage(remaining = 0, total = 0)
        )
    }

    @Test
    fun d1_uworldMediaIncomplete_namesTheRemainingFigures() {
        val msg = uworldMediaIncompleteMessage(remaining = 2, total = 9)
        assertTrue(msg.contains("بقيت 2 من 9"))
        assertTrue(msg.contains("إعادة محاولة الأشكال"))
    }

    @Test
    fun d1_bundlePhaseText_carriesTheCounter() {
        assertEquals(
            "جارٍ إكمال الشروحات 4/12",
            bundlePhaseText(BundleCounter(BUNDLE_LABEL_EXPLANATIONS, done = 4, total = 12))
        )
        assertEquals(
            "جارٍ إكمال الأشكال 1/9",
            bundlePhaseText(BundleCounter(BUNDLE_LABEL_UWORLD_MEDIA, done = 1, total = 9))
        )
    }

    // ----------------------------------------------------------------
    // D2 — the track download manager: progress, decided states,
    // and a round that survives its caller.
    // ----------------------------------------------------------------

    @Test
    fun d2_manager_publishesProgressAndDecidedSuccess() = runTest {
        val manager = DavidsonTrackDownloadManager(this)
        manager.start("ar") { onProgress ->
            onProgress(3, 25)
            onProgress(25, 25)
            true
        }
        advanceUntilIdle()
        val s = manager.state.value
        assertFalse("run must be finished", s.running)
        assertFalse("run succeeded — no failure state", s.failed)
        assertEquals(25, s.done)
        assertEquals(25, s.total)
        assertEquals(1, s.completedRuns)
        assertEquals("ar", s.lang)
    }

    @Test
    fun d2_manager_falseReturn_isADecidedFailure() = runTest {
        val manager = DavidsonTrackDownloadManager(this)
        manager.start("en") { onProgress ->
            onProgress(4, 25)
            false
        }
        advanceUntilIdle()
        val s = manager.state.value
        assertFalse(s.running)
        assertTrue("a false return is a decided failure, not silence", s.failed)
        assertEquals(0, s.completedRuns)
        assertEquals(4, s.done)
    }

    @Test
    fun d2_manager_throwingRunner_isADecidedFailure() = runTest {
        val manager = DavidsonTrackDownloadManager(this)
        manager.start("ar") { throw java.io.IOException("network down") }
        advanceUntilIdle()
        val s = manager.state.value
        assertFalse(s.running)
        assertTrue(s.failed)
    }

    @Test
    fun d2_manager_secondStartWhileRunning_isIgnored() = runTest {
        val manager = DavidsonTrackDownloadManager(this)
        val gate = CompletableDeferred<Boolean>()
        var invocations = 0
        manager.start("ar") { invocations++; gate.await() }
        // Let the launched round actually begin (the test
        // scheduler runs it up to the gate suspension).
        advanceUntilIdle()
        assertTrue(manager.state.value.running)
        assertEquals(1, invocations)
        manager.start("ar") { invocations++; true }
        assertEquals("a running round is never doubled", 1, invocations)
        gate.complete(true)
        advanceUntilIdle()
        assertFalse(manager.state.value.running)
        assertFalse(manager.state.value.failed)
        assertEquals(1, manager.state.value.completedRuns)
    }
}

/**
 * D4 — Robolectric half: the repository contract against the
 * real file layout (the same style as Unified1270RedTest's
 * auscultation tests).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Downloads1272AuscultationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    /** A failed clip fetch keeps the partial temp for resume —
     * pre-1.2.72 every failure path deleted it. */
    @Test
    fun d4_failedFetch_keepsThePartialTemp() = runBlocking {
        val repository = WataniRepository(context)
        val name = "bad name.mp3"
        val target = repository.getAuscultationClipFile(name)
        val temp = java.io.File(target.parentFile, "${target.name}.tmp")
        temp.writeBytes(byteArrayOf(1, 2, 3, 4, 5))

        val result = repository.downloadAuscultationClip(
            fileName = name,
            expectedSize = 999L
        )

        assertTrue("the fetch must fail", result.isFailure)
        assertTrue(
            "the partial temp must survive a failed fetch (resume)",
            temp.exists()
        )
        assertEquals(5L, temp.length())
        assertTrue(temp.delete())
    }

    /** A temp that already holds the whole clip is installed
     * as-is — the resumable fetch's already-whole verdict — with
     * no refetch of bytes the device already has. */
    @Test
    fun d4_completedTemp_isInstalledWithoutRefetch() = runBlocking {
        val repository = WataniRepository(context)
        val name = "auscultation/heart_circor_46778_MV.wav"
        val target = repository.getAuscultationClipFile(name)
        if (target.exists()) target.delete()
        val temp = java.io.File(target.parentFile, "${target.name}.tmp")
        temp.writeBytes(ByteArray(64) { 9 })

        val result = repository.downloadAuscultationClip(
            fileName = name,
            expectedSize = 64L
        )

        assertTrue("a whole temp must install successfully", result.isSuccess)
        assertTrue(target.exists())
        assertEquals(64L, target.length())
        assertFalse("the temp is consumed by the install", temp.exists())
        assertTrue(target.delete())
    }
}
