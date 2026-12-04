package sy.medpro.watani.ui.drawer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import sy.medpro.watani.data.GuideEnvelope
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository

// Wave 5 cluster 5 batch 5.2 detekt cure: ContactGuideState
// moved out of ContactScreen.kt into the file of its own
// name. Verbatim move; behaviour unchanged.

// The screen's guide-pack state and its two guide operations
// (reloadGuide / loadGuide bodies, verbatim) grouped in one
// holder so the screen body itself stays small.
internal class ContactGuideState(
    private val context: Context,
    private val scope: kotlinx.coroutines.CoroutineScope
) {
    var guideEnvelope by mutableStateOf<GuideEnvelope?>(null)
    var guideLoadFailed by mutableStateOf(false)

    fun reloadGuide() {
        scope.launch {
            val env = loadGuideEnvelopeFromDisk(context)
            guideEnvelope = env
            guideLoadFailed = env == null
        }
    }

    fun loadGuide() {
        scope.launch {
            if (WataniRepository(context).getGuideEnvelope() == null) {
                // F6: hand the first download to the process-level
                // manager — the observers reload the card from disk
                // the moment it lands (or settle the failure flag),
                // and leaving this screen no longer kills the transfer.
                PackDownloadManager.startDownload(context, "guide.json")
            } else {
                reloadGuide()
            }
        }
    }
}
