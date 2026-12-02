package sy.medpro.watani.ui.theme

import java.util.concurrent.atomic.AtomicBoolean

/**
 * 1.2.70 S-BAR — the single CONDITIONAL owner of the window's
 * status/navigation bar colours while a seasonal entry is in
 * force.
 *
 * The bug (the doctor's real device, after the 1.2.69 fix): the
 * seasonal entry still showed a MAROON status bar. Root cause,
 * verified in code: [WataniTheme]'s SideEffect re-applies
 * `window.statusBarColor = MaroonPrimary` after EVERY
 * recomposition, unconditionally — while BrandIntroScreen's
 * cream override was a one-shot DisposableEffect. On a real
 * device the first recomposition during the entry repainted
 * the bar maroon and nothing ever repainted it back. The
 * emulator proof missed it because it composed
 * BrandIntroScreen WITHOUT the production WataniTheme wrapper.
 *
 * The fix is ownership, not another competing writer: while a
 * seasonal entry is in force, the entry path CLAIMS the bars
 * through this holder and WataniTheme's SideEffect writes
 * NOTHING (see [StatusBarOwnership]). The claim is set
 *  - by MainActivity in onCreate, BEFORE setContent, when the
 *    synchronously resolved seasonal appearance is Active —
 *    so the very first frame is already cream, and
 *  - by BrandIntroScreen for the whole of its composition
 *    (set during composition itself, before any SideEffect of
 *    that frame is applied).
 * BrandIntroScreen stays the restore point: when the intro
 * leaves, the claim is released, its own DisposableEffect
 * restores the exact previous bar state, and the theme's next
 * SideEffect re-applies the maroon exactly as before.
 *
 * No claim (no seasonal entry in force): NOTHING changes —
 * the theme applies the maroon on every recomposition, byte
 * for byte as it always has, on every screen.
 *
 * Deliberately a plain process-wide holder, not Compose
 * state: MainActivity must set it before composition exists,
 * and the theme reads it inside a SideEffect (outside
 * composition tracking).
 */
object SeasonalStatusBarOverride {

    private val claimed = AtomicBoolean(false)

    /** The entry path's single write: `true` while a seasonal
     *  entry is in force, `false` otherwise / on release. */
    fun setClaimed(value: Boolean) {
        claimed.set(value)
    }

    fun isClaimed(): Boolean = claimed.get()
}

/**
 * The pure bar-ownership decision WataniTheme's SideEffect
 * consults on every recomposition (unit-tested, S-BAR): the
 * theme writes its maroon ONLY while no seasonal entry claims
 * the bars.
 */
object StatusBarOwnership {

    fun themeAppliesMaroon(claimedBySeasonalEntry: Boolean): Boolean =
        !claimedBySeasonalEntry

    fun themeAppliesMaroonNow(): Boolean =
        themeAppliesMaroon(SeasonalStatusBarOverride.isClaimed())
}
