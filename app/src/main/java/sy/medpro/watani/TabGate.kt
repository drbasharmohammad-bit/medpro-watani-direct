package sy.medpro.watani

import android.content.Context
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.SectionKey
import sy.medpro.watani.data.SectionSwitchStore
import sy.medpro.watani.data.SectionSwitches
import sy.medpro.watani.ui.security.RestrictedContentGate
import sy.medpro.watani.ui.viewmodel.AppTab

/** The outcome of a tab-entry gate decision (see [tabGateDecision]). */
internal enum class TabGateOutcome { ALLOW, LOCKED, SILENT_LOCKED, NEEDS_ACTIVATION, DEVICE_BLOCKED }

/** A gate decision: the outcome plus the user message for the
 * outcomes that show one (LOCKED / DEVICE_BLOCKED). */
internal class TabGateDecision(
    val outcome: TabGateOutcome,
    val message: String? = null
)

/** The section-switch key of a tab, or null when the tab has no
 * admin-panel switch (the requestTab mapping, verbatim). */
internal fun sectionKeyOf(tab: AppTab): SectionKey? = when (tab) {
    AppTab.BANK, AppTab.UNIVERSITIES -> SectionKey.BANKS
    AppTab.CASES -> SectionKey.CASES
    AppTab.FIRSTAID -> SectionKey.FIRSTAID
    AppTab.DAVIDSON -> SectionKey.DAVIDSON
    AppTab.UWORLD -> SectionKey.UWORLD
    AppTab.LIBRARY -> SectionKey.LIBRARY
    else -> null
}

/**
 * The pure gate decision behind requestTab (extracted so the
 * local function keeps a single return): the section switches
 * decide first, the device-integrity gate guards the two
 * fully-restricted tabs, and the caller applies the side effects
 * (dialog message / activation prompt / tab switch).
 */
internal fun tabGateDecision(context: Context, tab: AppTab, isActivated: Boolean): TabGateDecision {
    var decision: TabGateDecision? = null
    // Build 1.2.56 — Davidson is owner-aware: while
    // its switch is HIDDEN only the owner's account
    // may enter, and everyone else is refused
    // SILENTLY (the section does not exist for them
    // — no lock message, no prompt). In any other
    // state the usual three-state decision applies
    // to everyone, the owner included.
    if (tab == AppTab.DAVIDSON) {
        val davDecision = DavidsonAccess.gateDecision(context, isActivated)
        if (davDecision == SectionSwitches.EntryDecision.LOCKED) {
            decision = if (!DavidsonAccess.isHiddenNow(context)) {
                TabGateDecision(TabGateOutcome.LOCKED, SectionSwitches.LOCKED_MESSAGE)
            } else {
                TabGateDecision(TabGateOutcome.SILENT_LOCKED)
            }
        } else if (davDecision == SectionSwitches.EntryDecision.NEEDS_ACTIVATION) {
            decision = TabGateDecision(TabGateOutcome.NEEDS_ACTIVATION)
        }
    } else {
        val sectionKey = sectionKeyOf(tab)
        if (sectionKey != null) {
            when (SectionSwitchStore.decision(context, sectionKey, isActivated)) {
                SectionSwitches.EntryDecision.LOCKED ->
                    decision = TabGateDecision(TabGateOutcome.LOCKED, SectionSwitches.LOCKED_MESSAGE)
                SectionSwitches.EntryDecision.NEEDS_ACTIVATION ->
                    decision = TabGateDecision(TabGateOutcome.NEEDS_ACTIVATION)
                SectionSwitches.EntryDecision.ALLOW -> Unit
            }
        }
    }
    if (decision == null) {
        val restricted = tab == AppTab.UWORLD || tab == AppTab.LIBRARY
        if (restricted) {
            val gate = RestrictedContentGate.check(context)
            if (!gate.allowed) {
                decision = TabGateDecision(TabGateOutcome.DEVICE_BLOCKED, gate.userMessage)
            }
        }
    }
    return decision ?: TabGateDecision(TabGateOutcome.ALLOW)
}
