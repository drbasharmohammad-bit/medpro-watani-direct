package sy.medpro.watani

import android.content.Context
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.WadihAccess
import sy.medpro.watani.data.SectionKey
import sy.medpro.watani.data.SectionSwitchStore
import sy.medpro.watani.data.SectionSwitches
import sy.medpro.watani.ui.host.DrawerGateEffects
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
    AppTab.WADIH -> SectionKey.WADIH
    AppTab.UWORLD -> SectionKey.UWORLD
    AppTab.LIBRARY -> SectionKey.LIBRARY
    else -> null
}

/** Build 1.2.79 — the Library carve-out predicate: a signed-in
 * student enters the Library tab during the free-national
 * window, or while the stored payment mode is 'free'. Signed
 * out, the tab stays activation-gated exactly as before. */
private fun libraryCarveOutApplies(context: Context): Boolean {
    val signedIn = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null
    return signedIn && (sy.medpro.watani.data.PaymentModeStore.isFree(context) ||
        sy.medpro.watani.data.FreeNationalStore.isActive(context))
}

/**
 * The pure gate decision behind requestTab (extracted so the
 * local function keeps a single return): the section switches
 * decide first, the device-integrity gate guards the two
 * fully-restricted tabs, and the caller applies the side effects
 * (dialog message / activation prompt / tab switch).
 */
@Suppress("CyclomaticComplexMethod") // 1.2.73-private: the gate branches per tab (Davidson + Wadih owner-aware gates); the branches ARE the gate decision.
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
    } else if (tab == AppTab.WADIH) {
        // Wadih (1.2.73-private): owner-aware like Davidson — while
        // its switch is HIDDEN only the owner's account may enter.
        val wadihDecision = WadihAccess.gateDecision(context, isActivated)
        if (wadihDecision == SectionSwitches.EntryDecision.LOCKED) {
            decision = if (!WadihAccess.isHiddenNow(context)) {
                TabGateDecision(TabGateOutcome.LOCKED, SectionSwitches.LOCKED_MESSAGE)
            } else {
                TabGateDecision(TabGateOutcome.SILENT_LOCKED)
            }
        } else if (wadihDecision == SectionSwitches.EntryDecision.NEEDS_ACTIVATION) {
            decision = TabGateDecision(TabGateOutcome.NEEDS_ACTIVATION)
        }
    } else {
        val sectionKey = sectionKeyOf(tab)
        if (sectionKey != null) {
            // Build 1.2.79 — the free-national-month carve-out:
            // when the Library switch would refuse a non-activated
            // student, the tab still opens during the free window
            // (or while paymentMode is 'free') — but ONLY for a
            // signed-in student. The carve-out opens the TAB
            // entry alone: videos keep their own VIDEOS switch
            // gate, Davidson/Wadih keep their owner-aware gates,
            // and books/HLS stay fetch-gated (contentRequest
            // returns null without a token); the concepts card is
            // the only thing that opens freely, and concepts.json
            // itself is not a restricted path at all.
            val switchDecision = SectionSwitchStore.decision(context, sectionKey, isActivated)
            val effectiveDecision =
                if (tab == AppTab.LIBRARY && switchDecision == SectionSwitches.EntryDecision.NEEDS_ACTIVATION &&
                    libraryCarveOutApplies(context)
                ) {
                    SectionSwitches.EntryDecision.ALLOW
                } else {
                    switchDecision
                }
            when (effectiveDecision) {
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

/** The side-effect surface [applyTabGate] writes through: the
 * MainActivity composition state stays owned by MainActivity; the
 * lifted gate only calls these. */
internal class TabGateEffects(
    val onGateMessage: (String?) -> Unit,
    val onPendingTab: (AppTab?) -> Unit,
    val onShowActivationPrompt: () -> Unit,
    val onBankSection: (sy.medpro.watani.ui.home.BankSection) -> Unit,
    val onSetTab: (AppTab) -> Unit
)

// Gating point (UI): UWORLD and Library require
// activation at the TAB level (both are locked in full).
// BANK and UNIVERSITIES no longer gate here (1.2.47,
// the doctor's free-subjects policy): every signed-in
// student enters them — the three free subjects
// (القلبية / التوليد / الكلية والشوارد) are open inside,
// and every other subject gates itself at the quiz and
// download layers (MainViewModel + repository), which
// enforce the device gate, activation and lease per
// subject. A gated tab tap shows the activation prompt
// instead of switching; on success the pending tab opens.
// (The fetch layer enforces the same rule independently:
// restricted paths without a token are never fetched.)
// M8: the device-integrity gate is checked here too, so a
// blocked device cannot enter fully-locked tabs at all.
internal fun applyTabGate(context: Context, tab: AppTab, effects: TabGateEffects): Boolean {
    // Build 1.2.53 — section switches (the doctor's
    // «مرونة» order): the tab's section state from
    // the admin panel (SectionSwitchStore, defaults
    // == the pre-1.2.53 behaviour) decides FIRST:
    // LOCKED refuses everyone with the lock message,
    // ACTIVATED routes a non-activated student to
    // the activation prompt, OPEN lets the tap
    // through. The device-integrity and lease checks
    // below are security checks, independent of the
    // switches, and keep applying to the two
    // fully-restricted tabs exactly as before.
    // The decision itself lives in tabGateDecision
    // (TabGate.kt); this local function only applies
    // its side effects.
    val isActivated = sy.medpro.watani.data.WorkerActivationApi.isActivated(context)
    val decision = tabGateDecision(context, tab, isActivated)
    val allowed = when (decision.outcome) {
        TabGateOutcome.LOCKED -> {
            effects.onGateMessage(decision.message)
            false
        }
        TabGateOutcome.SILENT_LOCKED -> false
        TabGateOutcome.NEEDS_ACTIVATION -> {
            effects.onPendingTab(tab)
            effects.onShowActivationPrompt()
            false
        }
        TabGateOutcome.DEVICE_BLOCKED -> {
            effects.onGateMessage(decision.message)
            false
        }
        TabGateOutcome.ALLOW -> true
    }
    if (allowed) {
        // Explicit tab entries preset the bank section
        // (1.2.22 hoisting): a UNIVERSITIES/UWORLD entry
        // opens the bank on that section; any other entry
        // keeps the section the student left it on.
        when (tab) {
            AppTab.UNIVERSITIES -> effects.onBankSection(sy.medpro.watani.ui.home.BankSection.UNIVERSITIES)
            AppTab.UWORLD -> effects.onBankSection(sy.medpro.watani.ui.home.BankSection.UWORLD)
            else -> Unit
        }
        effects.onSetTab(tab)
    }
    return allowed
}

// Shared guarded entry for restricted drawer screens,
// used by drawer taps AND home shortcuts alike:
// device gate first, then activation; on success the
// screen opens, else the prompt (with a pending drawer
// target) or the gate message.
internal fun openRestrictedDrawer(context: Context, title: String, effects: DrawerGateEffects) {
    val drawerGate = sy.medpro.watani.ui.security.RestrictedContentGate.check(context)
    if (!drawerGate.allowed) {
        effects.onGateMessage(drawerGate.userMessage)
    } else if (!sy.medpro.watani.data.WorkerActivationApi.isActivated(context)) {
        effects.onPendingDrawer(title)
        effects.onShowActivationPrompt()
    } else {
        effects.onDrawerScreen(title)
    }
}

// بوابة الأدوات (1.2.54، أمر الدكتور): كل أداة تمنح
// عددًا من الاستخدامات المجانية (من إعدادات البوابة،
// افتراضي 10) ثم تصير للمفعّلين فقط. القرار محلي
// بالكامل (عدّاد محلي + حالة تفعيل محلية) فلا يُحرم
// مفعّل أوف لاين أبدًا. الأدوات المرجعية (ENTRY)
// يُحتسب استخدامها عند الفتح نفسه؛ أدوات الإتمام
// (COMPLETION) تُحتسب من شاشاتها عند الإتمام.
// العنوان غير المعروف كأداة يفتح كما كان دائمًا.
// ملاحظة مقصودة: بلاطتا «المراجعة الذكية» و«محاكاة
// الامتحان» كانتا مقفلتين كليًا لغير المفعّل، وصارتا
// ضمن بوابة الأدوات بأمر الدكتور (10 استخدامات
// مجانية ثم التفعيل). 1.2.82: «المراجعة الذكية»
// دُمجت مع «بنك أخطائي» و«سجل أخطائي والاختبارات»
// في أداة واحدة «أخطائي» (ENTRY — الفتح هو الاستخدام)؛
// العناوين القديمة تصل لنفس الأداة عبر خريطة
// الأسماء المستعارة في ToolGate.
internal fun openToolOrDrawer(context: Context, title: String, effects: DrawerGateEffects) {
    val def = sy.medpro.watani.data.ToolGate.byTitle(title)
    if (def == null) {
        effects.onDrawerScreen(title)
        return
    }
    val activated = sy.medpro.watani.data.WorkerActivationApi.isActivated(context)
    val decision = sy.medpro.watani.data.ToolGate.decide(
        sy.medpro.watani.data.ToolUsageStore.count(context, def.id),
        sy.medpro.watani.data.ToolsLimitStore.current(context),
        activated
    )
    if (decision.access == sy.medpro.watani.data.ToolGate.Access.LOCKED) {
        effects.onPendingDrawer(title)
        effects.onShowActivationPrompt()
        return
    }
    if (def.usageKind == sy.medpro.watani.data.ToolUsageKind.ENTRY && !activated) {
        sy.medpro.watani.data.ToolUsageStore.recordUse(context, def.id)
    }
    effects.onDrawerScreen(title)
}
