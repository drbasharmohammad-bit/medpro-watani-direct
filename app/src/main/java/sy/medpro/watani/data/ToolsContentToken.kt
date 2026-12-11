package sy.medpro.watani.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import sy.medpro.watani.security.NetworkFactory

/**
 * 1.2.83 — the 15-minute content token (APP_CHANGE_SPEC §5,
 * DESIGN §12.3).
 *
 * The app NEVER sends the 24-hour activation token for successive
 * content fetches after 1.2.83: it mints a short-lived content
 * token from the gateway (`POST /v1/content/token`) and uses it
 * on `/v1/content` / `/v1/manifest` / `/v1/seasonal`.
 *
 * - Minted from a valid activation token (no body) or from a
 *   Firebase ID token (body `{deviceId}` — the current device).
 * - A content token NEVER mints another content token (the
 *   gateway refuses — 401); this provider always mints from the
 *   activation token or the ID token.
 * - Stored in memory ONLY (never SharedPreferences — 15 min life).
 * - Renewed in the background before expiry (at ~12 min) and on
 *   the first 401 of a content request (the caller retries once).
 * - Minting is rate-limited server-side (20/hour per uid) — no
 *   mint loop: one mint per need, cached until near-expiry.
 * - On mint failure the caller falls back to the activation/ID
 *   token path ([WorkerContentGate.contentRequest]); a failed
 *   mint never blocks the student.
 */
object ToolsContentToken {

    /** Token TTL is 15 minutes server-side; renew at 12. */
    const val TOKEN_TTL_MS = 15L * 60L * 1000L
    const val RENEW_AFTER_MS = 12L * 60L * 1000L

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedMintedAtMs: Long = 0L

    /** Pure refresh decision — unit-tested without a network. */
    fun needsRefresh(nowMs: Long, mintedAtMs: Long, token: String?): Boolean {
        if (token.isNullOrBlank()) return true
        return nowMs - mintedAtMs >= RENEW_AFTER_MS
    }

    fun clearForTest() {
        cachedToken = null
        cachedMintedAtMs = 0L
    }

    /**
     * A usable content token, minting one when the cache is stale.
     * Returns null when minting is impossible (signed out, or the
     * gateway refuses) — the caller then falls back to
     * [WorkerContentGate.contentRequest].
     */
    suspend fun validToken(context: Context): String? {
        val now = System.currentTimeMillis()
        val cached = cachedToken
        if (!needsRefresh(now, cachedMintedAtMs, cached)) return cached
        val minted = mint(context)
        if (minted != null) {
            cachedToken = minted.first
            cachedMintedAtMs = minted.second
        }
        // Mint failed: keep a still-unexpired cached token if any.
        val usable = minted?.first
            ?: cached?.takeIf { now - cachedMintedAtMs < TOKEN_TTL_MS }
        return usable
    }

    /** Forget the cached token — call after a 401, before one retry. */
    fun invalidate() {
        cachedToken = null
        cachedMintedAtMs = 0L
    }

    private suspend fun mint(context: Context): Pair<String, Long>? =
        withContext(Dispatchers.IO) {
            val activationToken = WorkerActivationApi.validTokenOrRefresh(context)
            if (activationToken != null) {
                mintWithBearer(activationToken, null)?.let { return@withContext it }
            }
            val user = FirebaseAuth.getInstance().currentUser ?: return@withContext null
            val idToken = WorkerGatewayTransport.googleIdToken(user) ?: return@withContext null
            mintWithBearer(idToken, WorkerActivationApi.deviceId(context))
        }

    private fun mintWithBearer(bearer: String, deviceId: String?): Pair<String, Long>? {
        return try {
            val body = if (deviceId != null) {
                JSONObject().put("deviceId", deviceId).toString()
                    .toRequestBody("application/json".toMediaType())
            } else {
                ByteArray(0).toRequestBody(null)
            }
            val request = Request.Builder()
                .url("${WorkerActivationApi.WORKER_BASE}/v1/content/token")
                .header("Authorization", "Bearer $bearer")
                .post(body)
                .build()
            val client = NetworkFactory.client(NetworkFactory.Profile.INTERACTIVE)
            client.newCall(request).execute().use { response ->
                parseMintResponse(response)
            }
        } catch (_: Exception) {
            null
        }
    }

    /** The mint reply: `{ok, token}` or nothing usable. */
    private fun parseMintResponse(response: okhttp3.Response): Pair<String, Long>? {
        val text = if (response.isSuccessful) response.body?.string() else null
        val token = text?.let { JSONObject(it) }
            ?.takeIf { it.optBoolean("ok", false) }
            ?.optString("token", "")
            ?.takeIf { it.isNotBlank() }
        return token?.let { it to System.currentTimeMillis() }
    }
}
