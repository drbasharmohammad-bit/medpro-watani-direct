package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.simulator.isDawratCacheFile

/**
 * Build 1.2.89 — dawrat questions are activation-only in full:
 * the path classification, the opening gate under free payment
 * mode and the free-national window, the subject-list badge by
 * activation state, and the two side doors (mistakes bank,
 * exam simulator cache) that must not leak dawrat questions.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DawratLock1289Test {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        PaymentModeStore.clear(context)
        FreeNationalStore.clear(context)
    }

    private val dawratPaths = listOf(
        "dawrat/القلبية.json",
        "dawrat_jami3at/damascus/قلبية.json",
        "dawrat_jami3at/damascus_years/القلبية.json",
        "dawrat_jami3at/aleppo/باطنة قلبية.json",
        "dawrat_jami3at/hama/الجراحة العامة.json",
        "dawrat_sessions/شباط 2019.json",
        "dawrat_sessions.json",
        "v1/dawrat_jami3at/idlib/التوليد.json",
        "/dawrat_sessions/تشرين 2021.json"
    )

    @Test
    fun dawratPathsAreClassifiedLocked() {
        for (path in dawratPaths) {
            assertTrue("dawrat locked: $path", WorkerContentGate.isDawratLockedPath(path))
        }
        for (path in listOf(
            "questions/القلبية.json",
            "questions_en/التوليد.json",
            "explanations/الكلية والشوارد.json",
            "uworld/2025.json",
            "dawratx/القلبية.json",
            "questions/dawrat.json"
        )) {
            assertFalse("not dawrat: $path", WorkerContentGate.isDawratLockedPath(path))
        }
    }

    @Test
    fun freePaymentModeAndWindowNeverOpenDawrat() {
        PaymentModeStore.updateFromConfig(
            context, JSONObject().put("paymentMode", "free")
        )
        FreeNationalStore.updateFromConfig(
            context,
            JSONObject().put(
                "freeNationalUntil",
                System.currentTimeMillis() + 3_600_000L
            )
        )
        for (path in dawratPaths) {
            assertFalse(
                "not free for signed-in: $path",
                WorkerContentGate.isFreeForSignedIn(context, path)
            )
            assertTrue(
                "requires activation: $path",
                WorkerActivationApi.requiresActivation(context, path)
            )
        }
        // The national bank still opens in free mode, and the
        // three free subjects stay free in every mode.
        assertFalse(
            WorkerActivationApi.requiresActivation(context, "questions/الجراحة العامة.json")
        )
        PaymentModeStore.updateFromConfig(
            context, JSONObject().put("paymentMode", "paid")
        )
        FreeNationalStore.clear(context)
        for (path in listOf(
            "questions/القلبية.json",
            "questions/التوليد.json",
            "questions/الكلية والشوارد.json"
        )) {
            assertFalse(
                "free subject stays free: $path",
                WorkerActivationApi.requiresActivation(context, path)
            )
        }
    }

    @Test
    fun badgeShowsFreeAndLockedOnlyBeforeActivation() {
        // Non-activated: the three free national subjects are
        // «مجاني», everything else in the banks «للمفعّلين» —
        // dawrat subjects included, free names notwithstanding.
        for (path in listOf(
            "questions/القلبية.json",
            "questions/التوليد.json",
            "questions/الكلية والشوارد.json",
            "questions_en/القلبية.json"
        )) {
            assertEquals(
                path, SubjectAccessBadge.FREE,
                accessBadgeForSubject(path, activated = false)
            )
        }
        for (path in listOf(
            "questions/الجراحة العامة.json",
            "dawrat_jami3at/damascus/قلبية.json",
            "dawrat_jami3at/hama/القلبية.json",
            "dawrat/القلبية.json",
            "uworld/2025.json"
        )) {
            assertEquals(
                path, SubjectAccessBadge.ACTIVATED_ONLY,
                accessBadgeForSubject(path, activated = false)
            )
        }
        assertEquals(
            SubjectAccessBadge.NONE,
            accessBadgeForSubject("cases.json", activated = false)
        )
        // Activated: no free/paid detail anywhere.
        for (path in listOf(
            "questions/القلبية.json",
            "questions/الجراحة العامة.json",
            "dawrat_jami3at/damascus/قلبية.json",
            "uworld/2025.json",
            "cases.json"
        )) {
            assertEquals(
                path, SubjectAccessBadge.NONE,
                accessBadgeForSubject(path, activated = true)
            )
        }
    }

    @Test
    fun mistakesAndSimulatorSideDoorsClassifyDawrat() {
        fun entry(bank: String, file: String) = MistakeEntry(
            key = "k", bank = bank, file = file, questionId = "1",
            subject = "القلبية", stem = "سؤال", options = listOf("أ", "ب"),
            correctIndex = 0, explanation = "", whyCorrect = null,
            whyWrong = null, summary = null, ltr = false,
            firstWrongAt = 0L, lastWrongAt = 0L, wrongCount = 1,
            intervalDays = 1, longIntervalStreak = 0,
            mastered = false, dueAt = 0L
        )
        assertTrue(entry("dawrat_jami3at", "dawrat_jami3at/damascus/قلبية.json").isDawratSourced())
        assertTrue(entry("dawrat_sessions", "dawrat_sessions/شباط 2019.json").isDawratSourced())
        assertFalse(entry("questions", "questions/القلبية.json").isDawratSourced())
        assertFalse(entry("uworld", "uworld/2025.json").isDawratSourced())

        assertTrue(isDawratCacheFile("dawrat_jami3at_damascus_قلبية.json.json"))
        assertTrue(isDawratCacheFile("dawrat_القلبية.json.json"))
        assertTrue(isDawratCacheFile("dawrat_sessions_شباط 2019.json.json"))
        assertFalse(isDawratCacheFile("questions_القلبية.json.json"))
        assertFalse(isDawratCacheFile("uworld_2025.json.json"))
    }
}
