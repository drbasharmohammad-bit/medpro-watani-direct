package sy.medpro.watani.integration

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.data.WorkerActivationApi

/**
 * Layer 3 — B1 lease removal (1.2.70, doctor's DECISIONS item 1):
 * an install whose activation store carries a verification stamp
 * far older than the abolished 30-day lease — written here in the
 * store's real format (the production key `last_server_verified_at`,
 * a Long of epoch milliseconds, in the production prefs file) —
 * still opens its downloaded RESTRICTED section fully offline
 * through the REAL repository. Before B1 the repository consulted
 * the lease gate first on this exact path and returned null.
 *
 * The pure decision seam is asserted in the same journey: no stamp
 * age (31 days, a full year) ever expires. Revocation-on-reconnect
 * is a different, untouched path and is not exercised offline here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LeaseRemovalOfflineIntegrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        IntegrationTestSupport.seedSection(
            context,
            IntegrationTestSupport.DAWRA_PATH,
            IntegrationTestSupport.dawraSessionJson()
        )
        // The stamp, in the activation store's real format: same
        // prefs file the production API owns, same key it writes on
        // every successful verification, aged a full year.
        val oldStamp = System.currentTimeMillis() - YEAR_MS
        context.getSharedPreferences(WorkerActivationApi.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(STAMP_KEY, oldStamp)
            .commit()
    }

    @Test
    fun leaseDecisionNeverExpiresAtAnyStampAge() {
        val now = System.currentTimeMillis()
        assertFalse(WorkerActivationApi.isLeaseExpired(now - 31L * DAY_MS, now))
        assertFalse(WorkerActivationApi.isLeaseExpired(now - YEAR_MS, now))
        assertFalse(WorkerActivationApi.isLeaseExpired(0L, now))
    }

    @Test
    fun restrictedSeededSectionOpensFullyOfflineWithYearOldStamp() {
        runBlocking {
            val records = WataniRepository(context)
                .getDawraSessionRecords(IntegrationTestSupport.DAWRA_PATH)
            assertNotNull(
                "a year-old verification stamp must not gate downloaded restricted content",
                records
            )
            assertEquals(EXPECTED_QUESTIONS, records!!.size)
            assertEquals("TST-Q1", records[0].id)
        }
    }

    private companion object {
        const val STAMP_KEY = "last_server_verified_at"
        const val DAY_MS = 24L * 3600 * 1000
        const val YEAR_MS = 365L * DAY_MS
        const val EXPECTED_QUESTIONS = 4
    }
}
