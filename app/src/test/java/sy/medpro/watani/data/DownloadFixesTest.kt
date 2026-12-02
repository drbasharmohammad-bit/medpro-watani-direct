package sy.medpro.watani.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.70 download-hardening (package D) pure-logic proofs. Each
 * test names the plan item it closes; the red state of every item
 * is recorded in its commit body (the pre-fix code either lacked
 * the seam entirely or decided the opposite).
 */
class DownloadFixesTest {

    // D1 — a downloaded APK whose versionCode does not exceed the
    // installed build's must be refused inside the trust check:
    // the pinned certificate is the same for every release, so it
    // cannot distinguish an old mirror file from a real update.
    @Test
    fun d1_onlyStrictlyNewerArchiveVersionsAreTrusted() {
        assertTrue(AppUpdate.isNewerThanInstalled(74344L, 74343L))
        assertFalse(AppUpdate.isNewerThanInstalled(74343L, 74343L))
        assertFalse(AppUpdate.isNewerThanInstalled(74300L, 74343L))
        assertFalse(AppUpdate.isNewerThanInstalled(0L, 74343L))
    }
}
