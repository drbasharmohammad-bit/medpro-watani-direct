package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Pre-tap warming of the audio-case packs (English + German) and
 * the concepts pack: started when the drawer opens, on IO, so by
 * the time the student taps the entry the parsed list is already
 * in the process cache and the first frame shows content — no
 * skeleton, no main-thread parse. Idempotent per process; a warm
 * that finds nothing downloaded is a no-op (never a download).
 */
/** Runs [block] on IO (tool screens parse local bundles there,
 * never on the main thread). */
suspend fun <T> withIo(block: () -> T): T =
    kotlinx.coroutines.withContext(Dispatchers.IO) { block() }

object AudioCasesWarm {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var warmed = false

    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    fun warm(context: Context) {
        if (warmed) return
        warmed = true
        val appContext = context.applicationContext
        scope.launch {
            try {
                ToolsContentRepository(appContext)
                    .listLocalCases(NewToolKind.AUDIO_CASES)
            } catch (_: Exception) {
            }
            try {
                WataniRepository(appContext).getCasesDeEnvelope()
            } catch (_: Exception) {
            }
            try {
                WataniRepository(appContext).getConcepts()
            } catch (_: Exception) {
            }
        }
    }
}

/** True when two case lists carry the same ids in the same order:
 * a background refresh then keeps the shown list instance instead
 * of swapping it (the visible blink / scroll reset). */
fun sameToolCaseIds(a: List<ToolCaseDto>, b: List<ToolCaseDto>): Boolean =
    a.size == b.size && a.indices.all { a[it].id == b[it].id }

fun sameClinicalCaseIds(a: List<ClinicalCaseDto>, b: List<ClinicalCaseDto>): Boolean =
    a.size == b.size && a.indices.all { a[it].id == b[it].id }
