package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * D-01 app side (Wave 1, protocol v2 step 1): the refresh decision
 * the app makes from a gateway answer, extracted pure like
 * [RestoreResponse] so the EXACT verdicts are unit-testable
 * off-device. The load-bearing contract: the gateway's new
 * identity-required answer (HTTP 428, error `identity_required`)
 * is NEVER a revocation — it maps to UNAVAILABLE (keep the local
 * activation) and earns exactly ONE retry carrying a fresh
 * Firebase ID token, and only when the first attempt carried none.
 *
 * Robolectric runner: org.json needs its real implementation
 * (the plain android.jar stubs throw "not mocked" — diagnosed
 * from run 47018368460; same reason RestoreResponseTest runs
 * under Robolectric). The sdk is pinned to 34 like every other
 * Robolectric class here: unpinned, Robolectric picks SDK 36,
 * whose sandbox needs Java 21 while CI runs Java 17 (diagnosed
 * from run 47022877477).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RefreshResponseTest {

    @Test
    fun successAnswerYieldsTokenAndExpiry() {
        val verdict = RefreshResponse.classify(
            httpCode = 200,
            httpSuccessful = true,
            bodyText = """{"ok":true,"token":"fresh-tok","expiresAt":1893456000000}"""
        )
        assertTrue(verdict is RefreshVerdict.Success)
        verdict as RefreshVerdict.Success
        assertEquals("fresh-tok", verdict.token)
        assertEquals(1893456000000L, verdict.expiresAtMillis)
        assertEquals(RefreshOutcome.REFRESHED, RefreshResponse.outcomeFor(verdict))
    }

    @Test
    fun unauthorizedAndForbiddenAreRevocations() {
        for (code in listOf(401, 403)) {
            val verdict = RefreshResponse.classify(
                httpCode = code,
                httpSuccessful = false,
                bodyText = """{"ok":false,"error":"revoked"}"""
            )
            assertEquals(RefreshVerdict.Revoked, verdict)
            assertEquals(RefreshOutcome.REVOKED, RefreshResponse.outcomeFor(verdict))
        }
    }

    @Test
    fun identityRequiredIsDistinctAndNeverARevocation() {
        val verdict = RefreshResponse.classify(
            httpCode = 428,
            httpSuccessful = false,
            bodyText = """{"ok":false,"error":"identity_required"}"""
        )
        assertEquals(RefreshVerdict.IdentityRequired, verdict)
        // The whole point of the distinct error: the caller must
        // keep the local activation — UNAVAILABLE, never REVOKED.
        assertEquals(RefreshOutcome.UNAVAILABLE, RefreshResponse.outcomeFor(verdict))
    }

    @Test
    fun status428WithAnotherErrorIsUnavailableNotRevoked() {
        val verdict = RefreshResponse.classify(
            httpCode = 428,
            httpSuccessful = false,
            bodyText = """{"ok":false,"error":"something_else"}"""
        )
        assertEquals(RefreshVerdict.Unavailable, verdict)
        assertEquals(RefreshOutcome.UNAVAILABLE, RefreshResponse.outcomeFor(verdict))
    }

    @Test
    fun serverAndShapeFailuresAreUnavailable() {
        assertEquals(
            RefreshVerdict.Unavailable,
            RefreshResponse.classify(500, false, """{"ok":false}""")
        )
        assertEquals(
            RefreshVerdict.Unavailable,
            RefreshResponse.classify(200, true, """{"ok":false,"error":"nope"}""")
        )
        assertEquals(
            RefreshVerdict.Unavailable,
            RefreshResponse.classify(200, true, """{"ok":true,"token":""}""")
        )
        assertEquals(
            RefreshVerdict.Unavailable,
            RefreshResponse.classify(200, true, "not json")
        )
    }

    @Test
    fun retryWithIdentityOnlyWhenTokenWasAbsentAndNotYetRetried() {
        assertTrue(
            RefreshResponse.shouldRetryWithIdentity(
                RefreshVerdict.IdentityRequired,
                idTokenWasIncluded = false,
                alreadyRetried = false
            )
        )
        // A token WAS sent and the gateway still demands identity:
        // no second attempt — UNAVAILABLE semantics.
        assertFalse(
            RefreshResponse.shouldRetryWithIdentity(
                RefreshVerdict.IdentityRequired,
                idTokenWasIncluded = true,
                alreadyRetried = false
            )
        )
        // Exactly one retry, never a loop.
        assertFalse(
            RefreshResponse.shouldRetryWithIdentity(
                RefreshVerdict.IdentityRequired,
                idTokenWasIncluded = false,
                alreadyRetried = true
            )
        )
        // Other verdicts never retry.
        assertFalse(
            RefreshResponse.shouldRetryWithIdentity(
                RefreshVerdict.Revoked,
                idTokenWasIncluded = false,
                alreadyRetried = false
            )
        )
        assertFalse(
            RefreshResponse.shouldRetryWithIdentity(
                RefreshVerdict.Unavailable,
                idTokenWasIncluded = false,
                alreadyRetried = false
            )
        )
    }

    // ── driveRefresh: the retry behaviour itself, driven with
    // fake attempts (the production caller injects the real
    // network attempt + the Firebase token bridge).

    @Test
    fun driveRetriesOnceWithFreshTokenAfterTokenlessIdentityRequired() {
        val seenTokens = mutableListOf<String?>()
        var stored: RefreshVerdict.Success? = null
        var mintCount = 0
        val verdict = RefreshResponse.driveRefresh(
            fetchIdToken = { mintCount++; if (mintCount == 1) null else "fresh-id-token" },
            attempt = { token ->
                seenTokens += token
                if (token == null) RefreshVerdict.IdentityRequired
                else RefreshVerdict.Success("new-tok", 42L)
            },
            store = { stored = it }
        )
        assertEquals(listOf(null, "fresh-id-token"), seenTokens)
        assertTrue(verdict is RefreshVerdict.Success)
        assertEquals("new-tok", stored?.token)
    }

    @Test
    fun driveDoesNotRetryWhenTokenWasAlreadyIncluded() {
        var attempts = 0
        val verdict = RefreshResponse.driveRefresh(
            fetchIdToken = { "id-token" },
            attempt = { attempts++; RefreshVerdict.IdentityRequired },
            store = { }
        )
        assertEquals(1, attempts)
        assertEquals(RefreshVerdict.IdentityRequired, verdict)
        assertEquals(RefreshOutcome.UNAVAILABLE, RefreshResponse.outcomeFor(verdict))
    }

    @Test
    fun driveStopsAfterOneRetryEvenIfIdentityStillRequired() {
        var attempts = 0
        var mintCount = 0
        val verdict = RefreshResponse.driveRefresh(
            fetchIdToken = { mintCount++; if (mintCount == 1) null else "tok-$mintCount" },
            attempt = { attempts++; RefreshVerdict.IdentityRequired },
            store = { }
        )
        // Tokenless first attempt + exactly one token-carrying
        // retry — never a loop — and the final verdict still maps
        // to UNAVAILABLE, not REVOKED.
        assertEquals(2, attempts)
        assertEquals(RefreshVerdict.IdentityRequired, verdict)
        assertEquals(RefreshOutcome.UNAVAILABLE, RefreshResponse.outcomeFor(verdict))
    }

    @Test
    fun driveRetryAbortsUnavailableWhenSecondMintFails() {
        var attempts = 0
        var mintCount = 0
        val verdict = RefreshResponse.driveRefresh(
            fetchIdToken = { mintCount++; null },
            attempt = { attempts++; RefreshVerdict.IdentityRequired },
            store = { }
        )
        assertEquals(1, attempts)
        assertEquals(2, mintCount)
        assertEquals(RefreshVerdict.Unavailable, verdict)
    }

    @Test
    fun drivePassesRevocationThroughUntouched() {
        var stored = false
        val verdict = RefreshResponse.driveRefresh(
            fetchIdToken = { "id-token" },
            attempt = { RefreshVerdict.Revoked },
            store = { stored = true }
        )
        assertEquals(RefreshVerdict.Revoked, verdict)
        assertFalse(stored)
    }
}
