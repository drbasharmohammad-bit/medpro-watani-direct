package sy.medpro.watani.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Legacy device-info sync (prepared for the release after 1.2.62,
 * doctor's order 1 Dec 2026): subscribers whose devices were
 * registered before 1.2.62 never had their device info recorded —
 * activation/restore are the only calls that send it, and a saved
 * session never re-runs them after an update. The fix rides on the
 * /v1/devices/register upload (called at sign-in, activation and
 * onNewToken): the body now carries the device object, and the pure
 * [WorkerActivationApi.shouldUploadDeviceRegister] decision — tested
 * here — also fires when the APP VERSION changed since the last
 * successful upload, not only when the FCM token rotated. Each test
 * pins one branch: exactly one catch-up upload after an update, then
 * the old dedup behaviour resumes.
 *
 * Only the pure function is tested (no Android APIs, no Context), so
 * this test is JVM-safe.
 *
 * HONEST STATUS: written in this prep batch but NOT RUN locally —
 * this environment has no JVM (`java: command not found`, no JDK or
 * Android SDK installed), the same limitation documented in
 * [WorkerActivationApiUrlTest]. It runs in CI with the next build;
 * do not claim a local run.
 */
class DeviceRegisterUploadDecisionTest {

    @Test
    fun tokenChanged_sameVersion_uploads() {
        // The pre-existing behaviour: an FCM token rotation re-uploads.
        assertTrue(
            WorkerActivationApi.shouldUploadDeviceRegister(
                lastUploadedToken = "token-a",
                lastUploadedAppVersion = "1.2.63",
                currentToken = "token-b",
                currentAppVersion = "1.2.63"
            )
        )
    }

    @Test
    fun versionChanged_sameToken_uploads() {
        // The fix's core case: a legacy subscriber updates the app,
        // the FCM token does not rotate — the upload must still fire
        // once so the gateway learns the device info.
        assertTrue(
            WorkerActivationApi.shouldUploadDeviceRegister(
                lastUploadedToken = "token-a",
                lastUploadedAppVersion = "1.2.62",
                currentToken = "token-a",
                currentAppVersion = "1.2.63"
            )
        )
    }

    @Test
    fun tokenStoredButVersionNeverStored_uploads() {
        // The exact on-device state left by builds up to 1.2.62: the
        // token key exists, the version key was never written. The
        // first call after the fix ships must upload (once), not be
        // deduped away by the matching token.
        assertTrue(
            WorkerActivationApi.shouldUploadDeviceRegister(
                lastUploadedToken = "token-a",
                lastUploadedAppVersion = null,
                currentToken = "token-a",
                currentAppVersion = "1.2.63"
            )
        )
    }

    @Test
    fun nothingStoredYet_uploads() {
        // Fresh install / first sign-in: no successful upload so far.
        assertTrue(
            WorkerActivationApi.shouldUploadDeviceRegister(
                lastUploadedToken = null,
                lastUploadedAppVersion = null,
                currentToken = "token-a",
                currentAppVersion = "1.2.63"
            )
        )
    }

    @Test
    fun bothChanged_uploads() {
        assertTrue(
            WorkerActivationApi.shouldUploadDeviceRegister(
                lastUploadedToken = "token-a",
                lastUploadedAppVersion = "1.2.62",
                currentToken = "token-b",
                currentAppVersion = "1.2.63"
            )
        )
    }

    @Test
    fun nothingChanged_skips() {
        // Steady state after the catch-up upload: same token, same
        // version — the register call stays a no-op, exactly the
        // dedup behaviour the upload had before this fix.
        assertFalse(
            WorkerActivationApi.shouldUploadDeviceRegister(
                lastUploadedToken = "token-a",
                lastUploadedAppVersion = "1.2.63",
                currentToken = "token-a",
                currentAppVersion = "1.2.63"
            )
        )
    }
}
