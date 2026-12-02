package sy.medpro.watani.data

/** Where the drawer's «الاشتراك وتفعيل الحساب» entry leads. */
enum class ActivationEntryTarget { PAYMENT_PAGE, ACCOUNT_SCREEN }

/**
 * Drawer activation-entry policy (build 1.2.71, paywall package —
 * the doctor's order 2 Dec 2026): the drawer's activation entry
 * must open the SAME payment/activation page as every locked
 * surface (the Library model: the full-screen activation sheet
 * with the live price), not the old code-entry drawer screen
 * that showed no price and no subscription offer.
 *
 * A student who is not activated yet goes to the payment page.
 * An activated student keeps the account screen — it is their
 * subscription management surface (status, the code in use, and
 * removing the activation from this device), which the payment
 * page does not offer.
 */
object ActivationEntryPolicy {

    fun target(activated: Boolean): ActivationEntryTarget =
        if (activated) ActivationEntryTarget.ACCOUNT_SCREEN
        else ActivationEntryTarget.PAYMENT_PAGE
}
