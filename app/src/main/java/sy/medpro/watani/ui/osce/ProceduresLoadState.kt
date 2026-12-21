package sy.medpro.watani.ui.osce

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.ProcedureDto
import sy.medpro.watani.data.WataniRepository

/**
 * The procedures pack load state, held in one remembered object
 * (the DosingLoadState pattern): the disk reload + first-download
 * entry point live here so the wing body stays a flat dispatch.
 */
// Catch convention: T20 documented keep — same visible-error reload pattern as T9
// (carried from ProceduresWingScreen: its @Suppress scoped this catch while the
// reload lived inside that composable).
@Suppress("TooGenericExceptionCaught")
internal class ProceduresLoadState(private val context: Context) {
    var procedures by mutableStateOf<List<ProcedureDto>>(emptyList())
    var isLoading by mutableStateOf(true)
    var errorMessage by mutableStateOf<String?>(null)

    // Disk-only reload (F6): reads the installed pack, silently
    // refreshes it if stale, falls back to the bundled procedures,
    // and settles the screen state. NEVER starts a download — a
    // reload that did would loop on the manager's completion
    // signal.
    suspend fun reload() {
        // Skeleton only when nothing is shown yet (GermanCases pattern):
        // a reload over shown procedures must not blank them.
        if (procedures.isEmpty()) isLoading = true
        errorMessage = null
        try {
            val repo = WataniRepository(context)
            var list = repo.getOsceProcedures()
            // 1.2.6: silently refresh a stale local pack (see
            // WataniRepository.refreshSectionIfStale).
            if (!list.isNullOrEmpty() && repo.refreshSectionIfStale("osce_procedures.json")) {
                list = repo.getOsceProcedures() ?: list
            }
            if (list.isNullOrEmpty()) {
                list = repo.getBundledOsceProcedures()
            }
            if (!list.isNullOrEmpty()) {
                procedures = list
            } else if (procedures.isEmpty()) {
                errorMessage = "تعذر تحميل الإجراءات. يرجى التحقق من اتصال الإنترنت وإعادة المحاولة."
            }
        } catch (e: Exception) {
            if (procedures.isEmpty()) errorMessage = "خطأ في الاتصال: ${e.localizedMessage ?: "تأكد من اتصالك بالإنترنت"}"
        } finally {
            isLoading = false
        }
    }

    // Entry point (cache audit fix F6, 1.2.45): with no pack on
    // disk, the first download is handed to the process-level
    // PackDownloadManager and the screen stays in its loading
    // state — leaving the screen no longer kills the transfer,
    // and the observers below reload from disk when it lands.
    suspend fun load() {
        val repo = WataniRepository(context)
        if (repo.getOsceProcedures().isNullOrEmpty()) {
            if (procedures.isEmpty()) isLoading = true
            errorMessage = null
            PackDownloadManager.startDownload(context, "osce_procedures.json")
        } else {
            reload()
        }
    }
}
