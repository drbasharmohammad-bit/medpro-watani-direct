package sy.medpro.watani.integration

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.LauncherIconSwitcher

/**
 * Layer 3 — the seasonal-icon manifest contract (build 1.2.70,
 * package A3), read back from the BUILT manifest through
 * PackageManager (the same merged manifest the APK ships):
 *
 *  - The DEFAULT alias exists and is enabled — a fresh install
 *    launches with the official icon.
 *  - The SEASONAL alias exists and is DISABLED in the manifest
 *    itself — it can only ever appear after the runtime switch
 *    ([LauncherIconSwitcher]) enables it inside an opted-in
 *    seasonal window.
 *  - Both aliases target MainActivity (one real activity, two
 *    launcher faces — no second activity exists).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LauncherIconManifestIntegrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aliases_declaredWithSeasonalDisabledByDefault() {
        val pm = context.packageManager
        val pkg = context.packageName

        val defaultInfo = pm.getActivityInfo(
            ComponentName(pkg, LauncherIconSwitcher.ALIAS_DEFAULT), 0
        )
        assertTrue("default alias must be enabled in the manifest", defaultInfo.enabled)
        assertEquals("sy.medpro.watani.MainActivity", defaultInfo.targetActivity)

        // The seasonal alias is DISABLED in the manifest, so it
        // can only be read back with the disabled-components flag
        // — without it PackageManager throws NameNotFoundException
        // for exactly the state this test exists to prove.
        val seasonalInfo = pm.getActivityInfo(
            ComponentName(pkg, LauncherIconSwitcher.ALIAS_SEASONAL),
            PackageManager.GET_DISABLED_COMPONENTS
        )
        assertFalse(
            "seasonal alias must be DISABLED in the manifest itself",
            seasonalInfo.enabled
        )
        assertEquals("sy.medpro.watani.MainActivity", seasonalInfo.targetActivity)

        // The default alias carries the official icon resource —
        // the exact @mipmap/ic_launcher the app has always used.
        val appIcon = pm.getApplicationInfo(pkg, 0).icon
        assertEquals(appIcon, defaultInfo.icon)
    }
}
