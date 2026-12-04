package sy.medpro.watani.data

import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * D-16 (wave 5) split of [WorkerActivationApi]: the generic Worker
 * transport family — the Firebase-ID-token calls (get/put/delete/post)
 * for the non-activation endpoints (profile, leaderboard, tips,
 * referral, logbook, telegram link). Bodies moved verbatim from
 * WorkerActivationApi; WorkerActivationApi keeps one-line delegates, so
 * every existing caller is unchanged. The result type stays nested in
 * WorkerActivationApi ([WorkerActivationApi.WorkerIdResult]).
 */
object WorkerGatewayTransport {

    // Hotfix 1.2.34: the token fetch is time-bounded. An expired cached
    // token forces a network refresh inside getIdToken(); on throttled
    // routes that refresh can stall for minutes, and the unbounded
    // await() froze a caller forever (incident 2026-11-20).
    // A timeout returns null and the caller degrades immediately.
    // Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
    // carried from the host object’s T25 cover when this function left
    // WorkerActivationApi; a token-read failure returns null and every caller degrades to its -1 result (fail-closed read, fallback of the same failure kind).
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    internal suspend fun googleIdToken(user: FirebaseUser): String? =
        withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            try {
                user.getIdToken(false).await().token
            } catch (_: Exception) {
                null
            }
        }

    // Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
    // carried from the host object’s T25 cover when this function left
    // WorkerActivationApi; a network failure returns the -2 result code the caller branches on (fail-closed, no state written).
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    suspend fun getFromWorker(user: FirebaseUser, path: String): WorkerActivationApi.WorkerIdResult = withContext(Dispatchers.IO) {
        val token = googleIdToken(user) ?: return@withContext WorkerActivationApi.WorkerIdResult(-1, null)
        try {
            val request = Request.Builder()
                .url("${WorkerActivationApi.WORKER_BASE}$path")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            WorkerActivationApi.client.newCall(request).execute().use { response ->
                WorkerActivationApi.WorkerIdResult(response.code, response.body?.string())
            }
        } catch (_: Exception) {
            WorkerActivationApi.WorkerIdResult(WORKER_RESULT_NETWORK_ERROR, null)
        }
    }

    // Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
    // carried from the host object’s T25 cover when this function left
    // WorkerActivationApi; a network failure returns the -2 result code the caller branches on (fail-closed, no state written locally).
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    suspend fun putToWorker(user: FirebaseUser, path: String, json: JSONObject): WorkerActivationApi.WorkerIdResult = withContext(Dispatchers.IO) {
        val token = googleIdToken(user) ?: return@withContext WorkerActivationApi.WorkerIdResult(-1, null)
        try {
            val request = Request.Builder()
                .url("${WorkerActivationApi.WORKER_BASE}$path")
                .header("Authorization", "Bearer $token")
                .put(json.toString().toRequestBody("application/json".toMediaType()))
                .build()
            WorkerActivationApi.client.newCall(request).execute().use { response ->
                WorkerActivationApi.WorkerIdResult(response.code, response.body?.string())
            }
        } catch (_: Exception) {
            WorkerActivationApi.WorkerIdResult(WORKER_RESULT_NETWORK_ERROR, null)
        }
    }

    // Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
    // carried from the host object’s T25 cover when this function left
    // WorkerActivationApi; a network failure returns the -2 result code the caller branches on (fail-closed, no state written).
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    suspend fun deleteFromWorker(user: FirebaseUser, path: String): WorkerActivationApi.WorkerIdResult = withContext(Dispatchers.IO) {
        val token = googleIdToken(user) ?: return@withContext WorkerActivationApi.WorkerIdResult(-1, null)
        try {
            val request = Request.Builder()
                .url("${WorkerActivationApi.WORKER_BASE}$path")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            WorkerActivationApi.client.newCall(request).execute().use { response ->
                WorkerActivationApi.WorkerIdResult(response.code, response.body?.string())
            }
        } catch (_: Exception) {
            WorkerActivationApi.WorkerIdResult(WORKER_RESULT_NETWORK_ERROR, null)
        }
    }

    // Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
    // carried from the host object’s T25 cover when this function left
    // WorkerActivationApi; a network failure returns the -2 result code the caller branches on (fail-closed, no state written).
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    suspend fun postToWorker(user: FirebaseUser, path: String, json: JSONObject): WorkerActivationApi.WorkerIdResult = withContext(Dispatchers.IO) {
        val token = googleIdToken(user) ?: return@withContext WorkerActivationApi.WorkerIdResult(-1, null)
        try {
            val request = Request.Builder()
                .url("${WorkerActivationApi.WORKER_BASE}$path")
                .header("Authorization", "Bearer $token")
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()
            WorkerActivationApi.client.newCall(request).execute().use { response ->
                WorkerActivationApi.WorkerIdResult(response.code, response.body?.string())
            }
        } catch (_: Exception) {
            WorkerActivationApi.WorkerIdResult(WORKER_RESULT_NETWORK_ERROR, null)
        }
    }

}
