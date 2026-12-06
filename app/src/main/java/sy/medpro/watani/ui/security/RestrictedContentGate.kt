package sy.medpro.watani.ui.security

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.AppVersionGate

/**
 * The single gating point for restricted content — Team 3, device-protection.
 *
 * RESTRICTED = the Questions section + the Library (question banks,
 * explanations, books, library files). FREE sections are never gated by
 * this object and keep working on any device.
 *
 * EXPECTED HOOK (for Team 1 / MainActivity integration):
 *  - Call [isRestrictedContentAllowed] (or [check]) before opening a
 *    restricted screen or starting a restricted download: QuizScreen,
 *    LibraryScreen, ExamSimulatorScreen, and the section-download entry
 *    points in MainViewModel. On a Blocked result, show
 *    [GateDecision.userMessage] and do NOT open the screen / start the
 *    download. Re-check on every entry, not only at launch, so a debugger
 *    attached mid-session is caught at the next entry.
 *  - If Team 1's auth-gate region provides a shared pre-screen hook, call
 *    this gate from that hook; the gate itself is standalone and does not
 *    depend on Team 1's code existing, so either wiring order works.
 *  - NOTE: this gate is NOT yet called from any screen in this branch —
 *    screens are Team 1 / MainActivity territory and this branch was
 *    limited to one MainActivity line (SecurityChecks.install). Wiring
 *    the gate into Quiz/Library entry points is the named follow-up in
 *    the report. The pre-existing library-download gate
 *    (DeviceIntegrityCheck in WataniRepository.downloadLibraryItem) keeps
 *    blocking library downloads on compromised devices in the meantime.
 *
 * EVALUATION ORDER (first hit wins, so the message names one cause):
 * emulator -> rooted -> debugger -> tamper-blocked. Tamper warnings that
 * do not block (unconfigured pin, unknown installer, debug build) never
 * produce a Blocked decision on their own.
 */
object RestrictedContentGate {

    enum class BlockReason { EMULATOR, ROOTED, DEBUGGER, TAMPERED }

    data class GateDecision(
        val allowed: Boolean,
        val reason: BlockReason?,
        val userMessage: String?,
    ) {
        companion object {
            fun allowed() = GateDecision(true, null, null)
        }
    }

    /** User-facing Arabic messages: name the cause, name what still works. */
    fun messageFor(reason: BlockReason): String = when (reason) {
        BlockReason.EMULATOR ->
            "المحتوى المحمي (الأسئلة والمكتبة) غير متاح على المحاكيات — " +
                "الأقسام المجانية تعمل كالمعتاد."
        BlockReason.ROOTED ->
            "المحتوى المحمي (الأسئلة والمكتبة) غير متاح على الأجهزة " +
                "المجذّرة (root) — الأقسام المجانية تعمل كالمعتاد."
        BlockReason.DEBUGGER ->
            "المحتوى المحمي (الأسئلة والمكتبة) غير متاح أثناء اتصال " +
                "أداة تنقيح (debugger) — افصلها ثم أعد المحاولة؛ " +
                "الأقسام المجانية تعمل كالمعتاد."
        BlockReason.TAMPERED ->
            "تعذّرت مطابقة توقيع التطبيق، فالمحتوى المحمي (الأسئلة " +
                "والمكتبة) غير متاح — الأقسام المجانية تعمل كالمعتاد."
    }

    /** Pure aggregation over the four layer verdicts (testable, no Android). */
    fun evaluate(
        isEmulator: Boolean,
        isRooted: Boolean,
        isDebuggerAttached: Boolean,
        tamperBlocked: Boolean,
    ): GateDecision {
        val reason = when {
            isEmulator -> BlockReason.EMULATOR
            isRooted -> BlockReason.ROOTED
            isDebuggerAttached -> BlockReason.DEBUGGER
            tamperBlocked -> BlockReason.TAMPERED
            else -> null
        }
        return if (reason == null) {
            GateDecision.allowed()
        } else {
            GateDecision(false, reason, messageFor(reason))
        }
    }

    /** Android entry point: runs all four layer adapters and aggregates. */
    fun check(context: Context): GateDecision {
        return evaluate(
            isEmulator = EmulatorCheckAndroid.isEmulator(),
            isRooted = RootCheckAndroid.isRooted(),
            isDebuggerAttached = DebuggerCheckAndroid.isDebuggerAttached(),
            tamperBlocked = TamperCheckAndroid.evaluate(context).blocked,
        )
    }

    /**
     * 1.2.77 (lag fix 3) — cached verdict: [check] runs
     * PackageManager IPC plus ~20 root-path file probes, and quiz
     * entry used to pay that on the Main thread on EVERY tap. The
     * verdict only changes when the app itself changes, so it is
     * evaluated ONCE, on [Dispatchers.IO], at app start ([warmUp],
     * called from MainViewModel's init) and cached in memory;
     * quiz taps read the cached verdict through [checkCached] and
     * never touch the package manager or the disk on Main. A
     * different versionCode (update / reinstall) re-evaluates. The
     * checks themselves are unchanged — same layers, same verdicts,
     * only the timing moved. (A debugger attached mid-session is
     * therefore caught at the next app start, not at the next tap
     * — the deliberate cost of never blocking a tap on the gate.)
     * The version stamp is the only per-tap PackageManager read,
     * and it runs on IO, never on Main.
     */
    @Volatile
    private var cachedDecision: GateDecision? = null

    @Volatile
    private var cachedVersionCode: Long? = null

    private val cacheMutex = Mutex()

    /** Warms the cached verdict once, on IO; a no-op once cached. */
    suspend fun warmUp(context: Context) {
        checkCached(context)
    }

    /** The cached verdict for this build — the one quiz taps read.
     * Evaluates on IO when nothing is cached yet (or the build
     * changed since the cached verdict), and returns the cached
     * verdict otherwise. Concurrent first taps share the one
     * evaluation instead of each running the checks. */
    suspend fun checkCached(context: Context): GateDecision {
        val currentVersion = withContext(Dispatchers.IO) {
            AppVersionGate.currentVersionCode(context)
        }
        cachedDecision?.let { decision ->
            if (cachedVersionCode == currentVersion) return decision
        }
        return cacheMutex.withLock {
            cachedDecision?.let { decision ->
                if (cachedVersionCode == currentVersion) return@withLock decision
            }
            val fresh = withContext(Dispatchers.IO) { check(context) }
            cachedDecision = fresh
            cachedVersionCode = currentVersion
            fresh
        }
    }

    /**
     * Standalone hook for MainActivity / screens / Team 1's auth gate:
     * true when restricted content may be opened or downloaded.
     */
    fun isRestrictedContentAllowed(context: Context): Boolean =
        check(context).allowed
}
