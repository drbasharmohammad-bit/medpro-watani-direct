package sy.medpro.watani.ui.host

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.toArgb

// 1.2.70 S-BAR — pre-first-frame seasonal bars. The
// launch window (Theme.MyApplication) is maroon and, on
// Android 15+, window.statusBarColor is ignored in
// favour of what is drawn behind the bar — so the FIRST
// composed frame must already be the entry's cream.
// SeasonalPackStore.appearance() is synchronous by
// contract (stored pack in SharedPreferences + an
// on-disk File.exists/length check only — no network,
// no download, no waiting; verified in
// SeasonalPackStore/SeasonalAssetCache), so resolving
// it here costs no startup time. When an entry is in
// force: claim the bars for the entry (WataniTheme's
// SideEffect then never writes its maroon — see
// SeasonalStatusBarOverride) and paint both bars the
// pack cream with dark icons, right now, before
// setContent. BrandIntroScreen remains the restore
// point: it restores the previous bar state as it
// leaves, after which the theme reclaims ownership.
// No entry in force: this block writes NOTHING and the
// startup path is byte-for-byte the old one. (The
// RootBlock path above returns before this point and
// is untouched.)
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// seasonal entry catch is the MainActivity class family cover, lost when
// this body left the class; a failure leaves the window bars at their
// defaults and entry continues — best-effort decoration only.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
internal fun applySeasonalWindowEntry(activity: ComponentActivity) {
    try {
        val seasonalNow = sy.medpro.watani.data.SeasonalPackStore.appearance(activity)
        if (seasonalNow is sy.medpro.watani.data.SeasonalAppearance.Active) {
            applySeasonalBars(activity)
        }
    } catch (_: Exception) { }
}

private fun applySeasonalBars(activity: ComponentActivity) {
    sy.medpro.watani.ui.theme.SeasonalStatusBarOverride.setClaimed(true)
    val creamArgb = sy.medpro.watani.ui.theme.SeasonalCream.toArgb()
    @Suppress("DEPRECATION")
    activity.window.statusBarColor = creamArgb
    @Suppress("DEPRECATION")
    activity.window.navigationBarColor = creamArgb
    val barController = androidx.core.view.WindowCompat
        .getInsetsController(activity.window, activity.window.decorView)
    barController.isAppearanceLightStatusBars = true
    barController.isAppearanceLightNavigationBars = true
    // 1.2.71 item C: the WINDOW background too. Before
    // the first frame the window shows the launch
    // theme's background (maroon + logo tile); with an
    // entry in force that maroon phase is exactly the
    // «red interface» the doctor photographed flashing
    // before the cream entry. Repainting the window
    // background cream here — before setContent — makes
    // the entry own every frame the app itself draws.
    // No entry in force: nothing is written and the
    // launch background stays as shipped.
    activity.window.setBackgroundDrawable(
        android.graphics.drawable.ColorDrawable(creamArgb)
    )
}
