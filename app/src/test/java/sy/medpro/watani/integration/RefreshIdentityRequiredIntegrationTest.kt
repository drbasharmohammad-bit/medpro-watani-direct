package sy.medpro.watani.integration

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import sy.medpro.watani.data.RefreshOutcome
import sy.medpro.watani.data.RefreshResponse
import sy.medpro.watani.data.RefreshVerdict
import sy.medpro.watani.data.WorkerActivationApi

/**
 * Layer 3 — D-01 app side (Wave 1, protocol v2 step 1).
 *
 * Two behaviours are pinned end-to-end through the production
 * decision chain ([RefreshResponse] is the very classifier
 * `WorkerActivationApi.refreshInternal` runs on every answer):
 *
 *  1. identity_required (HTTP 428) NEVER surfaces as REVOKED —
 *     with or without an ID token on the attempt — so no caller
 *     can wipe a valid activation on this path; a tokenless first
 *     attempt earns exactly one retry, a token-carrying attempt
 *     settles as UNAVAILABLE.
 *  2. The offline boundary of the real API: with no signed-in
 *     user, `tryRefresh` is UNAVAILABLE (never REVOKED) and the
 *     local activation state is untouched.
 *
 * The gateway round trip itself stays behind the documented
 * offline boundary (compile-time WORKER_BASE + pinned client —
 * docs/RELEASE_CHECKLIST.md, D-13); the fail-closed half that
 * protects students is what runs here.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class RefreshIdentityRequiredIntegrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
    }

    @Test
    fun signedOutRefreshIsUnavailableNeverRevoked() = runBlocking {
        val outcome = WorkerActivationApi.tryRefresh(context)
        assertEquals(RefreshOutcome.UNAVAILABLE, outcome)
        assertFalse(WorkerActivationApi.isActivated(context))
    }

    @Test
    fun tokenlessAttemptEarnsOneRetryThenSettlesUnavailable() {
        // First attempt carried no ID token: the gateway's
        // identity-required answer triggers exactly one retry.
        val first = RefreshResponse.classify(
            httpCode = 428,
            httpSuccessful = false,
            bodyText = """{"ok":false,"error":"identity_required"}"""
        )
        assertEquals(RefreshVerdict.IdentityRequired, first)
        assertEquals(
            true,
            RefreshResponse.shouldRetryWithIdentity(
                first, idTokenWasIncluded = false, alreadyRetried = false
            )
        )
        // The retry DID carry a fresh ID token and the gateway
        // still demands identity: the chain settles UNAVAILABLE —
        // the activation is kept, never wiped.
        val second = RefreshResponse.classify(
            httpCode = 428,
            httpSuccessful = false,
            bodyText = """{"ok":false,"error":"identity_required"}"""
        )
        assertEquals(
            false,
            RefreshResponse.shouldRetryWithIdentity(
                second, idTokenWasIncluded = true, alreadyRetried = true
            )
        )
        assertEquals(RefreshOutcome.UNAVAILABLE, RefreshResponse.outcomeFor(second))
    }

    @Test
    fun tokenCarryingAttemptThatStillDemandsIdentityIsUnavailable() {
        val verdict = RefreshResponse.classify(
            httpCode = 428,
            httpSuccessful = false,
            bodyText = """{"ok":false,"error":"identity_required"}"""
        )
        assertEquals(
            false,
            RefreshResponse.shouldRetryWithIdentity(
                verdict, idTokenWasIncluded = true, alreadyRetried = false
            )
        )
        assertEquals(RefreshOutcome.UNAVAILABLE, RefreshResponse.outcomeFor(verdict))
    }

    @Test
    fun retryWithIdentityCanSucceed() {
        val verdict = RefreshResponse.classify(
            httpCode = 200,
            httpSuccessful = true,
            bodyText = """{"ok":true,"token":"fresh-tok","expiresAt":1893456000000}"""
        )
        assertEquals(RefreshOutcome.REFRESHED, RefreshResponse.outcomeFor(verdict))
    }
}
