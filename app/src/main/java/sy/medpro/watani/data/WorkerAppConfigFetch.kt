package sy.medpro.watani.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/**
 * D-16 (wave 5) split of [WorkerActivationApi]: the app-config fetchers
 * (GET /v1/config and its public sub-endpoints) as extensions on
 * [WorkerAppConfig] — the state half lives in WorkerAppConfig.kt.
 * Bodies moved verbatim from WorkerActivationApi; WorkerActivationApi
 * keeps one-line delegates, so every existing caller is unchanged.
 */
/** GET /v1/config (public): returns the parsed body or null on any
 * failure — callers keep their last known values offline. */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
// carried from the host object’s T25 cover when this function left
// WorkerActivationApi; any failure yields the null fallback and callers
// keep their last known values offline (fail-closed read, no state
// written, a later fetch retries the whole read).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
suspend fun WorkerAppConfig.fetchAppConfig(): JSONObject? = withContext(Dispatchers.IO) {
    try {
        val request = Request.Builder()
            .url("${WorkerActivationApi.WORKER_BASE}/v1/config")
            .get()
            .build()
        WorkerActivationApi.client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val text = resp.body?.string() ?: return@withContext null
            try {
                JSONObject(text)
            } catch (_: Exception) {
                null
            }
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * Public exam date (migration phase 3): GET /v1/config/exam-date
 * needs no token (the Firestore doc it replaces was read with no
 * activation context either). Fire-and-forget via enqueue, exactly
 * like the old Firestore listener: the callback receives the
 * "yyyy-MM-dd" string, or null on any failure/absence — offline or
 * a missing date is silently ignored by the caller.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
// carried from the host object’s T25 cover when this function left
// WorkerActivationApi; any failure yields the null fallback and callers
// keep their last known values offline (fail-closed read, no state
// written, a later fetch retries the whole read).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
fun WorkerAppConfig.fetchExamDateAsync(onResult: (String?) -> Unit) {
    try {
        val request = Request.Builder()
            .url("${WorkerActivationApi.WORKER_BASE}/v1/config/exam-date")
            .get()
            .build()
        WorkerActivationApi.client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                onResult(null)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                val date = try {
                    response.use { resp ->
                        if (!resp.isSuccessful) null
                        else {
                            val bodyText = resp.body?.string() ?: ""
                            val raw = JSONObject(bodyText).optString("examDate", "")
                            raw.takeIf { it.isNotBlank() }
                        }
                    }
                } catch (_: Exception) {
                    null
                }
                onResult(date)
            }
        })
    } catch (_: Exception) {
        onResult(null)
    }
}

/**
 * Public contact links (home-package contract): GET
 * /v1/config/contact-links needs no token, exactly like the exam
 * date. Fire-and-forget via enqueue: the callback receives a map
 * with the four contract keys (supportBot / wataniChannel /
 * medproChannel / instagram — full URLs or empty strings), or null
 * on any failure / non-ok response, so callers keep their last
 * good cached values offline.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
// carried from the host object’s T25 cover when this function left
// WorkerActivationApi; any failure yields the null fallback and callers
// keep their last known values offline (fail-closed read, no state
// written, a later fetch retries the whole read).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
fun WorkerAppConfig.fetchContactLinksAsync(onResult: (Map<String, String>?) -> Unit) {
    try {
        val request = Request.Builder()
            .url("${WorkerActivationApi.WORKER_BASE}/v1/config/contact-links")
            .get()
            .build()
        WorkerActivationApi.client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                onResult(null)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                val links = try {
                    response.use { resp ->
                        if (!resp.isSuccessful) null
                        else {
                            val bodyText = resp.body?.string() ?: ""
                            val json = JSONObject(bodyText)
                            if (!json.optBoolean("ok", false)) null
                            else mapOf(
                                "supportBot" to json.optString("supportBot", ""),
                                "wataniChannel" to json.optString("wataniChannel", ""),
                                "medproChannel" to json.optString("medproChannel", ""),
                                "instagram" to json.optString("instagram", "")
                            )
                        }
                    }
                } catch (_: Exception) {
                    null
                }
                onResult(links)
            }
        })
    } catch (_: Exception) {
        onResult(null)
    }
}

/**
 * min_version floor (build 1.2.3, protection phase 2): GET
 * /v1/config is the gateway's public config channel — the same one
 * the exam date and contact links already ride on. Its payload
 * carries `minVersion` (the DO's app_config.min_version). The
 * callback receives the floor, or null on ANY failure/absence —
 * offline, a missing field, or a malformed body all mean "no
 * floor", and the caller must treat null as no restriction at all.
 * Nothing here changes any server value: the app only READS the
 * floor; raising it stays an admin-side act for a later phase.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
// carried from the host object’s T25 cover when this function left
// WorkerActivationApi; any failure yields the null fallback and callers
// keep their last known values offline (fail-closed read, no state
// written, a later fetch retries the whole read).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
fun WorkerAppConfig.fetchMinVersionAsync(onResult: (Int?) -> Unit) {
    try {
        val request = Request.Builder()
            .url("${WorkerActivationApi.WORKER_BASE}/v1/config")
            .get()
            .build()
        WorkerActivationApi.client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                onResult(null)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                val floor = try {
                    response.use { resp ->
                        if (!resp.isSuccessful) null
                        else {
                            val json = JSONObject(resp.body?.string() ?: "")
                            val raw = if (json.has("minVersion")) {
                                json.optInt("minVersion", 0)
                            } else {
                                json.optInt("min_version", 0)
                            }
                            raw.takeIf { it > 0 }
                        }
                    }
                } catch (_: Exception) {
                    null
                }
                onResult(floor)
            }
        })
    } catch (_: Exception) {
        onResult(null)
    }
}
