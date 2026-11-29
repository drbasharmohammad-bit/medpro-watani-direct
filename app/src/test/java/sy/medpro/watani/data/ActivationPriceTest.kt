package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Build 1.2.61 — the subscription card's price follows the gateway
 * config (`activationPrice` from GET /v1/config; the admin panel is
 * the single source of truth). Behaviour pinned here:
 *  - the built-in defaults reproduce the card's long-standing
 *    display byte-for-byte (1500 / 18 → «1,500», «≈ 83 …», 18 شهرًا);
 *  - a price the doctor changes at the panel flows parse → stored
 *    value → the exact texts the card composes;
 *  - offline / missing / invalid config keeps the last known value,
 *    and a never-learned install shows the defaults.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActivationPriceTest {

    @Test
    fun defaultsReproduceTheCardsLongStandingDisplay() {
        val d = ActivationPrices.DEFAULT
        assertEquals(1500, d.price)
        assertEquals(18, d.months)
        assertEquals("اشتراك كامل لمدة 18 شهرًا", ActivationPrices.durationLine(d))
        assertEquals("1,500", ActivationPrices.formatGrouped(d.price))
        assertEquals("≈ 83 ليرة شهريًا فقط", ActivationPrices.monthlyLine(d))
    }

    @Test
    fun modifiedGatewayValueReflectsInComposedTexts() {
        val config = JSONObject("""{"activationPrice":{"price":2000,"months":12}}""")
        val parsed = ActivationPrices.parse(config)
        assertEquals(ActivationPrice(2000, 12), parsed)
        assertEquals("اشتراك كامل لمدة 12 شهرًا", ActivationPrices.durationLine(parsed!!))
        assertEquals("2,000", ActivationPrices.formatGrouped(parsed.price))
        // 2000 / 12 = 166.67 → 167.
        assertEquals("≈ 167 ليرة شهريًا فقط", ActivationPrices.monthlyLine(parsed))
    }

    @Test
    fun groupingAndMonthlyRounding() {
        assertEquals("999", ActivationPrices.formatGrouped(999))
        assertEquals("1,000", ActivationPrices.formatGrouped(1000))
        assertEquals("12,500", ActivationPrices.formatGrouped(12500))
        assertEquals("1,000,000", ActivationPrices.formatGrouped(1_000_000))
        assertEquals(83, ActivationPrices.monthly(1500, 18))
        assertEquals(333, ActivationPrices.monthly(1000, 3))
        assertEquals(88, ActivationPrices.monthly(1050, 12))
        assertEquals(0, ActivationPrices.monthly(1500, 0))
    }

    @Test
    fun parseAbsentOrInvalidReturnsNullSoLastKnownSurvives() {
        assertNull(ActivationPrices.parse(null))
        assertNull(ActivationPrices.parse(JSONObject()))
        assertNull(ActivationPrices.parse(JSONObject("""{"activationPrice":{}}""")))
        assertNull(ActivationPrices.parse(JSONObject("""{"activationPrice":42}""")))
        assertNull(ActivationPrices.parse(JSONObject("""{"activationPrice":{"price":0,"months":18}}""")))
        assertNull(ActivationPrices.parse(JSONObject("""{"activationPrice":{"price":-5,"months":18}}""")))
        assertNull(ActivationPrices.parse(JSONObject("""{"activationPrice":{"price":1000001,"months":18}}""")))
        assertNull(ActivationPrices.parse(JSONObject("""{"activationPrice":{"price":1500,"months":0}}""")))
        assertNull(ActivationPrices.parse(JSONObject("""{"activationPrice":{"price":1500,"months":121}}""")))
    }

    @Test
    fun storeKeepsLastKnownOfflineAndDefaultsWhenNeverLearned() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Never learned → the built-in defaults (today's display).
        assertEquals(ActivationPrices.DEFAULT, WorkerActivationApi.knownActivationPrice(context))
        // A learned panel value is what later offline reads return.
        WorkerActivationApi.saveKnownActivationPrice(context, ActivationPrice(2000, 12))
        assertEquals(ActivationPrice(2000, 12), WorkerActivationApi.knownActivationPrice(context))
        // An invalid value never overwrites the last known one.
        WorkerActivationApi.saveKnownActivationPrice(context, ActivationPrice(0, 0))
        assertEquals(ActivationPrice(2000, 12), WorkerActivationApi.knownActivationPrice(context))
    }
}
