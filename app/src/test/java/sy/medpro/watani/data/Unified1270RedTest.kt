package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unified 1.2.70 build — RED tests written BEFORE the fixes
 * (hardening phase 2 + lease removal, doctor's orders 2 Dec 2026).
 *
 * Each test proves one audited defect on the pre-fix code: it must
 * FAIL on the tree as of 1.2.69 and pass only when its fix lands in
 * the same change. Closure lines live in UNIFIED_1_2_70_PLAN.md and
 * RELEASE_1_2_70.md.
 *
 * Note on B1: the older HardeningLogicTest.lease_expiresOnlyAfterThirtyDays
 * asserts the lease policy the doctor has since ABOLISHED
 * (DECISIONS.md item 1). The fix commit replaces that test; until
 * then the two policies' tests intentionally disagree — that
 * disagreement IS the red state of the lease item.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Unified1270RedTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    // ----------------------------------------------------------------
    // D1 — the GitHub update mirror is pinned to v1.2.46 while the
    // tree builds 1.2.69+: a student whose primary host is throttled
    // downloads a whole OLDER apk that the installer then rejects.
    // The mirror must track the build it ships in.
    // ----------------------------------------------------------------
    @Test
    fun d1_githubMirrorNamesTheCurrentBuild() {
        val ownVersion = context.packageManager
            .getPackageInfo(context.packageName, 0).versionName
        assertNotNull("test app must carry a versionName", ownVersion)
        assertTrue(
            "update mirror must name the current build ($ownVersion), " +
                "was: ${AppUpdate.GITHUB_APK_URL}",
            AppUpdate.GITHUB_APK_URL.contains(ownVersion!!)
        )
    }

    @Test
    fun d1_candidateListEndsWithTheMirror() {
        // Guard (green before and after): the mirror stays the last
        // resort of the candidate list.
        val urls = AppUpdate.candidateUrls(null)
        assertEquals(AppUpdate.GITHUB_APK_URL, urls.last())
    }

    // ----------------------------------------------------------------
    // M1 — five independent EnvelopeCache instances each allow
    // 64M chars of parsed JSON (~320M total) on low-end heaps.
    // The per-instance default budget must come down to the audited
    // 8–12M band (or be replaced by a shared budget whose default
    // constant obeys the same bound).
    // ----------------------------------------------------------------
    @Test
    fun m1_envelopeCacheDefaultBudgetIsBounded() {
        assertTrue(
            "per-instance envelope budget must be <= 12M chars, " +
                "was ${EnvelopeCache.DEFAULT_MAX_WEIGHT}",
            EnvelopeCache.DEFAULT_MAX_WEIGHT <= 12_000_000
        )
    }

    // ----------------------------------------------------------------
    // B1 — the 30-day activation lease (doctor's DECISIONS item 1:
    // REMOVED — an activated install stays activated offline,
    // without any time limit). The pure lease decision must never
    // expire, however long the install has been offline.
    // ----------------------------------------------------------------
    @Test
    fun b1_leaseNeverExpiresOffline() {
        val now = 2_000_000_000_000L
        assertFalse(WorkerActivationApi.isLeaseExpired(0L, now))
        assertFalse(
            WorkerActivationApi.isLeaseExpired(now - 31L * 24 * 3600 * 1000, now)
        )
        assertFalse(
            WorkerActivationApi.isLeaseExpired(now - 365L * 24 * 3600 * 1000, now)
        )
    }

    // ----------------------------------------------------------------
    // D3 — a failed auscultation-clip UPDATE deletes the working
    // copy the student already had: downloadAuscultationClip's
    // catch block deletes the target file along with the temp.
    // The malformed file name makes the request build throw inside
    // the try (deterministic, no network involved); a previously
    // downloaded clip of a now-stale size must survive the failure.
    // ----------------------------------------------------------------
    @Test
    fun d3_failedClipUpdateKeepsTheWorkingCopy() = runBlocking {
        val repository = WataniRepository(context)
        val name = "bad name.mp3"
        val target = repository.getAuscultationClipFile(name)
        target.writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(target.exists())

        val result = repository.downloadAuscultationClip(
            fileName = name,
            expectedSize = 999L
        )

        assertTrue("the update attempt must fail", result.isFailure)
        assertTrue(
            "a failed update must never delete the working copy",
            target.exists()
        )
        assertEquals(3L, target.length())
    }

    // D3, the biting variant: the plain bad-name test above takes
    // the HTTP-error early return on a networked runner and never
    // reaches the failure cleanup at all (it passed even on the
    // pre-fix code — proven by run 46828842783). This variant uses
    // a REAL clip (HTTP 200 from the content host) and sabotages
    // the temp path with a directory, so opening the temp stream
    // throws INSIDE the try — the exact path whose cleanup used
    // to delete the working copy with the temp.
    @Test
    fun d3_failedClipUpdateKeepsTheWorkingCopy_sabotagedTemp() = runBlocking {
        val repository = WataniRepository(context)
        val name = "auscultation/heart_circor_46778_MV.wav"
        val target = repository.getAuscultationClipFile(name)
        target.writeBytes(byteArrayOf(1, 2, 3))
        val tempAsDir = java.io.File(target.parentFile, "${target.name}.tmp")
        tempAsDir.mkdirs()
        assertTrue(tempAsDir.isDirectory)

        val result = repository.downloadAuscultationClip(
            fileName = name,
            expectedSize = 999L
        )

        assertTrue("the sabotaged update attempt must fail", result.isFailure)
        assertTrue(
            "a failed update must never delete the working copy",
            target.exists()
        )
        assertEquals(3L, target.length())
        tempAsDir.delete()
    }
}
