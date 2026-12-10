package sy.medpro.watani.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import sy.medpro.watani.security.NetworkFactory

/**
 * 1.2.83 — the content manifest comes from the gateway now
 * (APP_CHANGE_SPEC §2), never from the public `manifest.json`.
 *
 * `GET {WORKER_BASE}/v1/manifest` with `Authorization: Bearer
 * <token>` — a content token (15 min, §5), an activation token,
 * or a Firebase ID token in free mode (the gateway narrows the
 * ID-token branch to free mode only for the manifest — it is the
 * map of everything). On 401 (signed out) the caller shows the
 * sign-in screen; the app NEVER falls back to the public
 * manifest. The on-disk cache fallback stays (a cached manifest
 * is the student's own copy, not a public fetch).
 */
object GatewayManifestFetch {

    const val GATEWAY_MANIFEST_PATH = "v1/manifest"

    /** Suspending variant (content token first, then activation, then ID token). */
    suspend fun fetchManifestText(context: Context): String? =
        withContext(Dispatchers.IO) {
            val token = resolveToken(context) ?: return@withContext null
            executeManifestCall(token)
        }

    /** Blocking variant for background callers (activation token, then ID token). */
    fun fetchManifestTextBlocking(context: Context): String? {
        val token = WorkerActivationApi.validTokenOrRefresh(context)
            ?: idTokenIfFreeMode(context)
            ?: return null
        return executeManifestCall(token)
    }

    private suspend fun resolveToken(context: Context): String? {
        ToolsContentToken.validToken(context)?.let { return it }
        WorkerActivationApi.validTokenOrRefresh(context)?.let { return it }
        return idTokenIfFreeModeSuspend(context)
    }

    private fun idTokenIfFreeMode(context: Context): String? {
        if (!PaymentModeStore.isFree(context)) return null
        return WorkerContentGate.firebaseIdTokenBlocking()
    }

    private suspend fun idTokenIfFreeModeSuspend(context: Context): String? {
        if (!PaymentModeStore.isFree(context)) return null
        val user = FirebaseAuth.getInstance().currentUser ?: return null
        return WorkerGatewayTransport.googleIdToken(user)
    }

    private fun executeManifestCall(token: String): String? {
        return try {
            val request = Request.Builder()
                .url("${WorkerActivationApi.WORKER_BASE}/$GATEWAY_MANIFEST_PATH")
                .header("Authorization", "Bearer $token")
                .build()
            val client = NetworkFactory.client(NetworkFactory.Profile.INTERACTIVE)
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }
}
