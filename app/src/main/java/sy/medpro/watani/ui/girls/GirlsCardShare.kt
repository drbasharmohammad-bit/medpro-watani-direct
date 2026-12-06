package sy.medpro.watani.ui.girls

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import sy.medpro.watani.data.ShareLinks

/**
 * Image-only share of a Girls motivational card (1.2.75) — mirrors
 * the approved tip share exactly: the card leaves the app ONLY as a
 * rendered image; the ONLY accompanying text is the channel URL
 * ([ShareLinks.FALLBACK_URL]). On any rendering/IO failure nothing is
 * shared at all and the user is told — no silent dead tap and no text
 * fallback.
 */
fun shareGirlsCardAsImage(context: Context, phrase: GirlsPhrase) {
    try {
        val bitmap = GirlsCardRenderer.render(context, phrase)
        val file = GirlsCardRenderer.saveToCache(context, bitmap)
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, ShareLinks.FALLBACK_URL)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, "مشاركة البطاقة").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        )
    } catch (_: Exception) {
        // Catch convention §1.1: the share is a user-awaited action,
        // so the failure is NOT swallowed — the user sees the toast.
        // (The render itself is a fail-closed read: nothing leaves
        // the phone and no state is marked on failure.)
        try {
            Toast.makeText(context, "تعذّرت مشاركة البطاقة — أعد المحاولة.", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
        }
    }
}
