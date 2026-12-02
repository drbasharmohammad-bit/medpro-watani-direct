package sy.medpro.watani.announce

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.AnnouncementStore
import sy.medpro.watani.ui.announce.AnnouncementCenterScreen
import sy.medpro.watani.ui.theme.WataniTheme
import java.io.File
import java.io.FileOutputStream

/**
 * Announcement centre visual proof (build 1.2.70, package A2):
 * seeds two announcements through the production store's own
 * persistence shape (prefs name/keys mirror AnnouncementStore),
 * asserts the production cache path reads them back, composes
 * the REAL [AnnouncementCenterScreen] with its loader failed
 * (offline — the centre must render from cache), and
 * screenshots it on the emulator for the supervisor's eye
 * check. Screenshots are pulled by
 * scripts/run-announcements-emulator-test.sh.
 */
@RunWith(AndroidJUnit4::class)
class AnnouncementCenterProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        composeRule.waitForIdle()
        // Sweep a system ANR dialog off the display first (same
        // backstop as the seasonal/dark/girl proofs).
        runCatching {
            val automation = instrumentation.uiAutomation
            for (window in automation.windows) {
                val root = window.root ?: continue
                val anrNodes = root.findAccessibilityNodeInfosByText("isn't responding")
                if (anrNodes.isNullOrEmpty()) continue
                val waitNode = root.findAccessibilityNodeInfosByText("Wait")
                    ?.firstOrNull()
                waitNode?.performAction(
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK
                )
                Thread.sleep(900)
            }
        }
        Thread.sleep(600)
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        val target = File(dir, name)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        android.util.Log.i(
            "ProofShoot",
            "wrote ${target.absolutePath} exists=${target.exists()} len=${target.length()}"
        )
    }

    @Test
    fun centre_withTwoSeededAnnouncements() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val now = System.currentTimeMillis()
        val rows = JSONArray()
            .put(
                JSONObject()
                    .put("id", 2)
                    .put("title", "مواعيد التسجيل على الامتحان الوطني")
                    .put(
                        "body",
                        "يبدأ التسجيل على دورة الامتحان الوطني القادمة الأسبوع المقبل — " +
                            "راجعوا مركز الإعلانات هنا لأي تحديث على المواعيد."
                    )
                    .put("created_at", now - 3_600_000L)
                    .put("expires_at", JSONObject.NULL)
            )
            .put(
                JSONObject()
                    .put("id", 1)
                    .put("title", "أهلًا بكم في مركز الإعلانات")
                    .put(
                        "body",
                        "من هنا تصلكم إعلانات إدارة Med Pro أولًا بأول: مواعيد، " +
                            "تنبيهات، وكل جديد يخص دراستكم."
                    )
                    .put("created_at", now - 86_400_000L)
                    .put("expires_at", JSONObject.NULL)
            )
        // Seed through the production persistence shape — prefs
        // name/key mirror AnnouncementStore's own constants —
        // with the older announcement already read, so the shot
        // shows one unread (gold dot, bold) and one read row.
        context.getSharedPreferences("announcements", Context.MODE_PRIVATE)
            .edit()
            .putString("list_json", rows.toString())
            .putStringSet("read_ids", setOf("1"))
            .putLong("last_read_id", 1L)
            .commit()
        val cached = AnnouncementStore.cached(context)
        assertEquals(listOf(2L, 1L), cached.map { it.id })

        composeRule.runOnUiThread { composeRule.activity.enableEdgeToEdge() }
        composeRule.setContent {
            WataniTheme {
                // Offline: the loader fails and the centre must
                // render the seeded cache exactly as a student
                // with no connection would see it.
                AnnouncementCenterScreen(onBack = {}, loader = { null })
            }
        }
        composeRule.waitForIdle()
        Thread.sleep(800)
        shoot("announcements_center.png")
    }
}
