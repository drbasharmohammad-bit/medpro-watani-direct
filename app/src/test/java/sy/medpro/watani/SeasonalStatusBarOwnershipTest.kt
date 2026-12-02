package sy.medpro.watani

import androidx.compose.ui.graphics.toArgb
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import sy.medpro.watani.data.SeasonalAppearance
import sy.medpro.watani.data.SeasonalAppearancePolicy
import sy.medpro.watani.data.SeasonalEntry
import sy.medpro.watani.data.SeasonalPack
import sy.medpro.watani.ui.theme.SeasonalCream
import sy.medpro.watani.ui.theme.SeasonalStatusBarOverride
import sy.medpro.watani.ui.theme.StatusBarOwnership
import java.io.File
import java.nio.file.Files

/**
 * Unit — the 1.2.70 S-BAR status-bar ownership decision.
 *
 * The doctor's real-device bug: WataniTheme's SideEffect
 * re-applied the maroon status bar after EVERY recomposition,
 * stomping BrandIntroScreen's one-shot cream DisposableEffect
 * during a seasonal entry. The fix gives the bars a single
 * conditional owner (SeasonalStatusBarOverride +
 * StatusBarOwnership, consulted by the theme's SideEffect on
 * every recomposition). This test drives the decision through
 * the REAL production seams the entry path uses —
 * [SeasonalAppearancePolicy.resolve] (the exact decision
 * SeasonalPackStore.appearance returns) → the claim write the
 * entry path performs (`setClaimed(appearance is Active)`,
 * MainActivity pre-frame and BrandIntroScreen) → the theme's
 * ownership check — proving the doctor's two cases:
 *
 *  1. An entry IN FORCE: the theme must NOT apply its maroon
 *     (the entry's cream, #F7F6F2, owns the bar).
 *  2. NO entry in force (no pack / outside the window / the
 *     animation never landed): the theme applies its maroon
 *     exactly as it always has.
 *
 * The holder is process-wide, so every test releases the
 * claim before and after itself.
 */
class SeasonalStatusBarOwnershipTest {

    private val dayMs = 86_400_000L
    // 8 Dec 2026 00:00 Damascus (UTC+3) — the Liberation main day.
    private val mainDayStart = 1_796_677_200_000L
    private val noon = mainDayStart + dayMs / 2

    @Before
    fun releaseClaimBefore() {
        SeasonalStatusBarOverride.setClaimed(false)
    }

    @After
    fun releaseClaimAfter() {
        SeasonalStatusBarOverride.setClaimed(false)
    }

    private fun mainDayPack(): SeasonalPack = SeasonalPack(
        enabled = true,
        entries = listOf(
            SeasonalEntry(
                animationUrl = "https://example.test/seasonal/entry-main.json",
                imageUrl = "",
                greetingText = "اليوم الوطني السوري",
                startMs = mainDayStart,
                endMs = mainDayStart + dayMs - 1
            )
        )
    )

    private fun cachedAnimationFile(): File {
        val dir = Files.createTempDirectory("sbar-anim").toFile()
        return File(dir, "anim.json").apply {
            writeText("{\"v\":\"5.7.4\",\"fr\":30,\"ip\":0,\"op\":135,\"layers\":[]}")
        }
    }

    /** The exact claim write both production entry points
     *  perform (MainActivity onCreate pre-frame and
     *  BrandIntroScreen during composition). */
    private fun claimFrom(appearance: SeasonalAppearance) {
        SeasonalStatusBarOverride.setClaimed(appearance is SeasonalAppearance.Active)
    }

    @Test
    fun activeEntry_themeMustNotApplyMaroon() {
        val appearance = SeasonalAppearancePolicy.resolve(
            mainDayPack(), noon, cachedAnimationFile()
        )
        assertTrue(appearance is SeasonalAppearance.Active)

        claimFrom(appearance)

        assertTrue(SeasonalStatusBarOverride.isClaimed())
        assertFalse(StatusBarOwnership.themeAppliesMaroonNow())
        assertFalse(StatusBarOwnership.themeAppliesMaroon(claimedBySeasonalEntry = true))
    }

    @Test
    fun activeEntry_creamIsTheSeasonalToken() {
        // The colour the entry path paints while it owns the
        // bar: the pack cream #F7F6F2, exactly (the value
        // MainActivity writes pre-frame and BrandIntroScreen
        // writes in its DisposableEffect).
        assertEquals(0xFFF7F6F2.toInt(), SeasonalCream.toArgb())
    }

    @Test
    fun noEntry_themeAppliesMaroonAsUsual() {
        // No pack at all.
        val noPack = SeasonalAppearancePolicy.resolve(null, noon, null)
        assertTrue(noPack is SeasonalAppearance.Default)
        claimFrom(noPack)
        assertFalse(SeasonalStatusBarOverride.isClaimed())
        assertTrue(StatusBarOwnership.themeAppliesMaroonNow())

        // Pack exists, but «now» is outside the entry's window.
        val outside = SeasonalAppearancePolicy.resolve(
            mainDayPack(), mainDayStart + dayMs + 3_600_000L, cachedAnimationFile()
        )
        assertTrue(outside is SeasonalAppearance.Default)
        claimFrom(outside)
        assertTrue(StatusBarOwnership.themeAppliesMaroonNow())

        // Inside the window, but the animation never landed.
        val notCached = SeasonalAppearancePolicy.resolve(
            mainDayPack(), noon, File("definitely-missing-anim.json")
        )
        assertTrue(notCached is SeasonalAppearance.Default)
        claimFrom(notCached)
        assertTrue(StatusBarOwnership.themeAppliesMaroonNow())
        assertTrue(StatusBarOwnership.themeAppliesMaroon(claimedBySeasonalEntry = false))
    }

    @Test
    fun releasedClaim_themeReclaimsTheBar() {
        // The intro leaves: BrandIntroScreen releases the
        // claim in onDispose, and the theme owns the bar again
        // from the next recomposition on.
        claimFrom(
            SeasonalAppearancePolicy.resolve(mainDayPack(), noon, cachedAnimationFile())
        )
        assertFalse(StatusBarOwnership.themeAppliesMaroonNow())

        SeasonalStatusBarOverride.setClaimed(false)

        assertTrue(StatusBarOwnership.themeAppliesMaroonNow())
    }
}
