package sy.medpro.watani.ui.quiz

import android.content.Context
import android.os.Vibrator
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * 1.2.100: the wrong-answer vibration actually reaches the
 * device vibrator (the old Compose haptic could be swallowed by
 * system touch-haptic settings — the owner's «مو شغالة»).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnswerFeedbackTest {

    @Test
    fun wrongAnswerVibrationReachesVibrator() {
        val context: Context = ApplicationProvider.getApplicationContext()
        vibrateWrongAnswer(context)
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        val shadow = Shadows.shadowOf(vibrator)
        assertTrue("vibrator was never triggered", shadow.isVibrating)
    }
}
