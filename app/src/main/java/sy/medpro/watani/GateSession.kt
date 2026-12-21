package sy.medpro.watani

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import sy.medpro.watani.data.SectionKey
import sy.medpro.watani.data.SectionSwitchStore
import sy.medpro.watani.data.SectionSwitches
import sy.medpro.watani.data.SwitchState
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.security.RestrictedContentGate

/**
 * Owner order 2026-12-21: the locked half of the app must be
 * inspected too — give the automated inspection its own
 * activated test session and let it enter and fix.
 *
 * A gate session is the snapshot every ENTRY gate reads:
 * signed-in email, activation, device decision and section
 * switch states. Production always builds it from the real
 * sources via [realGateSession]; the only other constructor
 * call lives in androidTest, where a fake activated student
 * session is seeded so the crawl can tap through the locked
 * tabs/drawer/tools and press back for real. There is no
 * external trigger (no intent extra, no prefs key, no debug
 * branch): nothing outside the process can supply a session,
 * and the fake class itself ships only in the test APK.
 */
internal class GateSession(
    val email: String?,
    val isActivated: Boolean,
    val deviceAllowed: Boolean,
    val deviceMessage: String?,
    private val sectionStates: Map<SectionKey, SwitchState>
) {
    fun sectionState(key: SectionKey): SwitchState =
        SectionSwitches.stateOf(sectionStates, key)

    fun sectionDecision(key: SectionKey): SectionSwitches.EntryDecision =
        SectionSwitches.entryDecision(sectionState(key), isActivated)
}

/** The production session, read from the live sources exactly
 * as the gates read them before this seam existed. */
internal fun realGateSession(context: Context): GateSession {
    val device = RestrictedContentGate.check(context)
    return GateSession(
        email = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email,
        isActivated = WorkerActivationApi.isActivated(context),
        deviceAllowed = device.allowed,
        deviceMessage = device.userMessage,
        sectionStates = SectionKey.entries.associateWith {
            SectionSwitchStore.state(context, it)
        }
    )
}

/** The session entry gates below the root read. Null means
 * "no session supplied" and every reader falls back to
 * [realGateSession] — the production behaviour. */
internal val LocalGateSession = compositionLocalOf<GateSession?> { null }
