package sy.medpro.watani.ui.host

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import sy.medpro.watani.Z_INDEX_LAYER_TOP
import sy.medpro.watani.data.ReleaseNotes

/** «شو الجديد» overlay host (1.2.70, A1): renders the full-screen
 * release-notes layer when unseen notes exist for this build. */
@Composable
internal fun WhatsNewHost(
    notes: ReleaseNotes?,
    context: Context,
    onDismiss: () -> Unit
) {
    // «شو الجديد» (1.2.70، A1): طبقة كاملة فوق
    // كل المحتوى حين توجد ملاحظات غير مرئية
    // لهذا البناء؛ الإغلاق يوسمها مرئية.
    notes?.let { notes ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(Z_INDEX_LAYER_TOP)
                .background(MaterialTheme.colorScheme.background)
        ) {
            sy.medpro.watani.ui.whatsnew.WhatsNewScreen(
                notes = notes,
                onDismiss = onDismiss
            )
        }
    }
}
