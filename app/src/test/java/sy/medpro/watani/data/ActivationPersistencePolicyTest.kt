package sy.medpro.watani.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Owner rule 2026-12-13: a bound code leaves the device ONLY by the
 * owner's manual release (or the code's own expiry). Token expiry,
 * offline time, failed server checks and app updates never end it.
 */
class ActivationPersistencePolicyTest {

    private val now = 1_800_000_000_000L
    private val day = 24L * 3600 * 1000
    private val eighteenMonths = now + 540L * day

    @Test
    fun staysActivatedTwoDaysAndAYearIntoCodeLife() {
        assertTrue(
            ActivationPersistencePolicy.isActivatedLocally(
                true, "token", eighteenMonths, now + 2 * day
            )
        )
        assertTrue(
            ActivationPersistencePolicy.isActivatedLocally(
                true, "token", eighteenMonths, now + 365 * day
            )
        )
    }

    @Test
    fun preFixInstallWithoutLearnedCodeExpiryStaysActivatedOffline() {
        // codeExpiresAtMs = 0: activated before the server reported it.
        // A year offline with an expired 24h token must not switch off.
        assertTrue(
            ActivationPersistencePolicy.isActivatedLocally(true, "token", 0L, now + 365 * day)
        )
    }

    @Test
    fun endsOnlyAtCodeExpiry() {
        assertFalse(
            ActivationPersistencePolicy.isActivatedLocally(
                true, "token", eighteenMonths, eighteenMonths + day
            )
        )
    }

    @Test
    fun neverActivatedOrReleasedStaysOff() {
        assertFalse(ActivationPersistencePolicy.isActivatedLocally(false, "token", eighteenMonths, now))
        assertFalse(ActivationPersistencePolicy.isActivatedLocally(true, null, eighteenMonths, now))
        assertFalse(ActivationPersistencePolicy.isActivatedLocally(true, "", eighteenMonths, now))
    }
}
