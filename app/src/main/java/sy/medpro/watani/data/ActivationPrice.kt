package sy.medpro.watani.data

import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Activation price display values (build 1.2.61): the gateway is the
 * single source of truth — GET /v1/config serves `activationPrice`
 * ({price, months}) from app_config `activation_price`, which the
 * doctor adjusts in the admin panel with no app update. The app
 * learns the value on every successful config fetch (persisted via
 * [WorkerActivationApi], in the same activation prefs as the learned
 * minVersion/apkUrl), reads the last known value offline, and falls
 * back to the built-in defaults — exactly the hero card's display
 * before this build (1500 / 18) — when nothing valid was ever
 * learned. Display only: no activation logic reads these values.
 */
data class ActivationPrice(val price: Int, val months: Int)

object ActivationPrices {

    const val DEFAULT_PRICE = 1500
    const val DEFAULT_MONTHS = 18
    val DEFAULT = ActivationPrice(DEFAULT_PRICE, DEFAULT_MONTHS)

    // Same validation bounds as the gateway's PUT /v1/admin/config.
    const val MAX_PRICE = 1_000_000
    const val MAX_MONTHS = 120

    fun isValid(price: Int, months: Int): Boolean =
        price in 1..MAX_PRICE && months in 1..MAX_MONTHS

    /** Parses `activationPrice` out of a GET /v1/config body; null
     * when the field is absent or invalid (older gateway / corrupt
     * payload) — callers then keep their last known value untouched. */
    fun parse(config: JSONObject?): ActivationPrice? {
        val obj = config?.optJSONObject("activationPrice") ?: return null
        val price = obj.optInt("price", 0)
        val months = obj.optInt("months", 0)
        return if (isValid(price, months)) ActivationPrice(price, months) else null
    }

    /** Latin-style thousands grouping, exactly the hero card's
     * long-standing look (1500 → "1,500"). */
    fun formatGrouped(price: Int): String = String.format(Locale.US, "%,d", price)

    /** Per-month figure of the hero card: round(price / months)
     * (1500 / 18 = 83, as displayed before this build). */
    fun monthly(price: Int, months: Int): Int =
        if (months <= 0) 0 else (price.toDouble() / months).roundToInt()

    /** Hero card duration line, composed from the learned months. */
    fun durationLine(value: ActivationPrice): String =
        "اشتراك كامل لمدة ${value.months} شهرًا"

    /** Hero card per-month line, composed from the same two values. */
    fun monthlyLine(value: ActivationPrice): String =
        "≈ ${monthly(value.price, value.months)} ليرة شهريًا فقط"
}
