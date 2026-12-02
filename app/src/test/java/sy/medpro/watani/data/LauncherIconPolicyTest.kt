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

    // ---------------------------------------------------------------
    // Heroes (1.2.71): aliasFor — a known iconVariant named by the
    // in-force entry wins; anything else falls back to the
    // seasonal-frame/default decision above.
    // ---------------------------------------------------------------

    private fun heroEntry(iconSeasonal: Boolean, iconVariant: String?) = SeasonalEntry(
        animationUrl = "https://example.test/seasonal/day.json",
        imageUrl = "",
        greetingText = "يوم الوفاء",
        startMs = start,
        endMs = start + dayMs - 1,
        iconSeasonal = iconSeasonal,
        iconVariant = iconVariant
    )

    private fun heroPack(iconSeasonal: Boolean, iconVariant: String?) =
        SeasonalPack(enabled = true, entries = listOf(heroEntry(iconSeasonal, iconVariant)))

    @Test
    fun knownVariant_winsOverFrameAndDefault() {
        assertEquals(
            HeroIcons.aliasFor("winter"),
            LauncherIconPolicy.aliasFor(heroPack(false, "winter"), start + 1_000L)
        )
        // …and over the seasonal frame when both are set.
        assertEquals(
            HeroIcons.aliasFor("winter"),
            LauncherIconPolicy.aliasFor(heroPack(true, "winter"), start + 1_000L)
        )
        // Name matching is case/whitespace tolerant.
        assertEquals(
            HeroIcons.aliasFor("girl"),
            LauncherIconPolicy.aliasFor(heroPack(false, " Girl "), start + 1_000L)
        )
    }

    @Test
    fun unknownVariant_fallsBackToFrameOrDefault() {
        assertEquals(
            LauncherIconSwitcher.ALIAS_SEASONAL,
            LauncherIconPolicy.aliasFor(heroPack(true, "nope"), start + 1_000L)
        )
        assertEquals(
            LauncherIconSwitcher.ALIAS_DEFAULT,
            LauncherIconPolicy.aliasFor(heroPack(false, "nope"), start + 1_000L)
        )
        assertEquals(
            LauncherIconSwitcher.ALIAS_DEFAULT,
            LauncherIconPolicy.aliasFor(heroPack(false, "  "), start + 1_000L)
        )
    }

    @Test
    fun variantOutsideWindow_default() {
        assertEquals(
            LauncherIconSwitcher.ALIAS_DEFAULT,
            LauncherIconPolicy.aliasFor(heroPack(false, "winter"), start + dayMs)
        )
        assertEquals(
            LauncherIconSwitcher.ALIAS_DEFAULT,
            LauncherIconPolicy.aliasFor(null, start + 1_000L)
        )
    }

    @Test
    fun everyShelfVariantResolvesToItsOwnAlias() {
        assertEquals(12, HeroIcons.VARIANTS.size)
        for ((variant, aliasSuffix) in HeroIcons.VARIANTS) {
            assertEquals(
                "sy.medpro.watani.$aliasSuffix",
                LauncherIconPolicy.aliasFor(heroPack(false, variant), start + 1_000L)
            )
        }
        // The switcher owns default + seasonal + the whole shelf.
        assertEquals(14, LauncherIconSwitcher.allAliases().size)
        assertEquals(
            LauncherIconSwitcher.allAliases().size,
            LauncherIconSwitcher.allAliases().toSet().size
        )
    }

    @Test
    fun variantParsesAndRoundTrips() {
        val parsed = SeasonalEntry.fromJson(
            JSONObject()
                .put("animationUrl", "https://example.test/a.json")
                .put("imageUrl", "")
                .put("greetingText", "x")
                .put("startAt", start)
                .put("endAt", start + dayMs - 1)
                .put("iconVariant", "winter")
        )
        assertEquals("winter", parsed!!.iconVariant)
        val roundTripped = SeasonalEntry.fromJson(parsed.toJson())
        assertEquals("winter", roundTripped!!.iconVariant)
        // Absent reads as not requested.
        val absent = SeasonalEntry.fromJson(
            JSONObject()
                .put("animationUrl", "https://example.test/a.json")
                .put("imageUrl", "")
                .put("greetingText", "x")
                .put("startAt", start)
                .put("endAt", start + dayMs - 1)
        )
        assertEquals(null, absent!!.iconVariant)
    }
}
