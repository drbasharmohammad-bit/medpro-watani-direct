package sy.medpro.watani.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit — the seasonal launcher-icon decision (build 1.2.70,
 * package A3): which activity-alias must be enabled, from the
 * seasonal pack's state alone.
 *
 *  - In-force entry WITH the explicit `iconSeasonal` flag →
 *    SEASONAL.
 *  - In-force entry WITHOUT the flag → DEFAULT (absence of the
 *    flag means the icon never switches).
 *  - No in-force entry (outside every window / pack disabled /
 *    no pack at all) → DEFAULT, so the original icon returns
 *    the moment a window ends.
 *
 * Runs under Robolectric (the repository-suite pattern): the
 * round-trip test exercises the REAL org.json implementation,
 * which a plain JVM unit test only sees as unmocked stubs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LauncherIconPolicyTest {

    private val start = 1_796_076_000_000L // 5 Dec 2026 00:00 Damascus
    private val dayMs = 86_400_000L

    private fun entry(iconSeasonal: Boolean) = SeasonalEntry(
        animationUrl = "https://example.test/seasonal/day.json",
        imageUrl = "",
        greetingText = "يوم الوفاء",
        startMs = start,
        endMs = start + dayMs - 1,
        iconSeasonal = iconSeasonal
    )

    private fun pack(enabled: Boolean, iconSeasonal: Boolean) =
        SeasonalPack(enabled = enabled, entries = listOf(entry(iconSeasonal)))

    @Test
    fun inForceWithFlag_seasonal() {
        assertEquals(
            LauncherIconChoice.SEASONAL,
            LauncherIconPolicy.choiceFor(pack(true, true), start + 1_000L)
        )
        // Both window edges are inclusive, like the entry screen.
        assertEquals(
            LauncherIconChoice.SEASONAL,
            LauncherIconPolicy.choiceFor(pack(true, true), start + dayMs - 1)
        )
    }

    @Test
    fun inForceWithoutFlag_default() {
        assertEquals(
            LauncherIconChoice.DEFAULT,
            LauncherIconPolicy.choiceFor(pack(true, false), start + 1_000L)
        )
    }

    @Test
    fun noInForceEntry_default() {
        // Window ended — the original icon is restored.
        assertEquals(
            LauncherIconChoice.DEFAULT,
            LauncherIconPolicy.choiceFor(pack(true, true), start + dayMs)
        )
        // Window not yet open.
        assertEquals(
            LauncherIconChoice.DEFAULT,
            LauncherIconPolicy.choiceFor(pack(true, true), start - 1L)
        )
        // Pack switched off at the gateway.
        assertEquals(
            LauncherIconChoice.DEFAULT,
            LauncherIconPolicy.choiceFor(pack(false, true), start + 1_000L)
        )
        // No pack at all.
        assertEquals(
            LauncherIconChoice.DEFAULT,
            LauncherIconPolicy.choiceFor(null, start + 1_000L)
        )
    }

    @Test
    fun flagParsesOnlyFromExplicitTrue_andRoundTrips() {
        val withFlag = SeasonalEntry.fromJson(
            JSONObject()
                .put("animationUrl", "https://example.test/a.json")
                .put("imageUrl", "")
                .put("greetingText", "x")
                .put("startAt", start)
                .put("endAt", start + dayMs - 1)
                .put("iconSeasonal", true)
        )
        assertTrue(withFlag!!.iconSeasonal)

        val withoutFlag = SeasonalEntry.fromJson(
            JSONObject()
                .put("animationUrl", "https://example.test/a.json")
                .put("imageUrl", "")
                .put("greetingText", "x")
                .put("startAt", start)
                .put("endAt", start + dayMs - 1)
        )
        assertFalse(withoutFlag!!.iconSeasonal)

        // The flag survives the store's toJson round-trip.
        val roundTripped = SeasonalEntry.fromJson(withFlag.toJson())
        assertTrue(roundTripped!!.iconSeasonal)
    }
}
