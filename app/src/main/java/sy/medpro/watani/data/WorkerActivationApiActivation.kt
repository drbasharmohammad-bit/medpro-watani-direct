package sy.medpro.watani.data

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.tasks.await
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject

/** Batch 5.1 extraction children for [WorkerActivationApi.activate]:
 * the request drive and the response handling, moved verbatim as
 * internal extensions on the host object (frozen-file discipline:
 * WorkerActivationApi.kt may only shrink). */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// activate catch is the T25 host-object family cover, lost when this
// function left the object; the failure is logged (Log.d with the
// exception message) and returns a visible Arabic failure pair the
// caller renders — fail-closed, no activation state is written.
@Suppress("TooGenericExceptionCaught")
internal suspend fun WorkerActivationApi.activatePair(
    context: Context,
    user: FirebaseUser,
    trimmed: String
): Pair<Boolean, String> = try {
    // Phase-2 hardening: authenticated activation — the
    // Firebase ID token (same getIdToken pattern as the
    // neighbouring restore/register calls) proves the uid/
    // email; the gateway verifies it and, when present,
    // takes the identity from the token ONLY. The legacy
    // body fields stay for the transitional contract.
    val idToken = try {
        user.getIdToken(false).await().token
    } catch (_: Exception) {
        null
    }
    // Audit fix (21 Nov 2026, SEC-A1): FAIL CLOSED. The old
    // code swallowed a getIdToken failure and sent the
    // activation WITHOUT the token, which dropped the
    // request onto the gateway's legacy uid-only shape —
    // identity by self-declared uid. The neighbouring
    // restore/register calls already refuse to send
    // tokenless; activation now does the same. Without a
    // verified identity there is no activation attempt at
    // all (and this is what makes switching the gateway's
    // uid-only flag off safe for real students).
    if (idToken.isNullOrBlank()) {
        Pair(
            false,
            "تعذر التحقق من الحساب — تحقق من الاتصال ثم أعد المحاولة."
        )
    } else {
        val bodyJson = JSONObject().apply {
            put("code", trimmed)
            put("uid", user.uid)
            put("email", user.email ?: "")
            put("device", DeviceInfo.toJson(context))
            put("displayName", user.displayName ?: "")
            put("deviceId", deviceId(context))
            put("idToken", idToken)
        }.toString()
        val request = Request.Builder()
            .url("$WORKER_BASE/v1/activate")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(request).execute().use { resp ->
            activateJSONObject(context, user, trimmed, resp)
        }
    }
} catch (e: Exception) {
    Log.d("WorkerActivationApi", "activate network failure: ${e.localizedMessage}")
    Pair(false, "تعذر الاتصال بخادم التفعيل — تحقق من الشبكة وحاول مجددًا.")
}

/** The response half of [WorkerActivationApi.activate] (batch 5.1
 * extraction): parses the worker reply inside the caller's use{}
 * scope and stores the activation on success. */
internal suspend fun WorkerActivationApi.activateJSONObject(
    context: Context,
    user: FirebaseUser,
    trimmed: String,
    resp: Response
): Pair<Boolean, String> {
    val text = resp.body?.string() ?: "{}"
    val json = try {
        JSONObject(text)
    } catch (_: Exception) {
        JSONObject()
    }
    return if (!resp.isSuccessful || !json.optBoolean("ok", false)) {
        // Arabic user text (M14); raw server string only logged.
        val serverError = json.optString("error", "").takeIf { it.isNotBlank() } ?: ""
        Pair(false, arabicActivationError(serverError, resp.code))
    } else {
        val token = json.optString("token", "")
        if (token.isBlank()) {
            Pair(false, "استجابة التفعيل بلا رمز — أعد المحاولة.")
        } else {
            storeActivation(context, user.uid, trimmed, token, parseExpiresAt(json))
            // Best-effort FCM token upload: never fails activation.
            try { uploadFcmToken(context) } catch (_: Exception) { }
            Pair(true, "تم تفعيل الحساب والجهاز بنجاح!")
        }
    }
}

/** Batch 5.1 extraction child of [WorkerActivationApi.parseExpiresAt]:
 * whether an expiresAt field is present at all. */
internal fun WorkerActivationApi.parseExpiresAtHeader(json: JSONObject): Boolean =
    json.has("expiresAt") && !json.isNull("expiresAt")

/** Batch 5.1 extraction child of [WorkerActivationApi.parseExpiresAt]:
 * the epoch/ISO value conversion. */
internal fun WorkerActivationApi.parseExpiresAtBody(json: JSONObject): Long = try {
    when (val raw = json.opt("expiresAt")) {
        is Number -> parseEpoch(raw.toLong())
        is String -> parseIso(raw)
        else -> 0L
    }
} catch (_: Exception) {
    0L
}

/** Batch 5.1 detekt cure, named predicate for
 * [WorkerActivationApi.checkRevocationIfOnline]: a revocation
 * check is due only when the app is activated and online, the
 * interval has elapsed, and no other check is in flight (the
 * compareAndSet claims the slot). */
internal fun WorkerActivationApi.revocationCheckDue(
    context: Context,
    now: Long,
    lastRevocationCheckMs: java.util.concurrent.atomic.AtomicLong,
    revocationCheckInFlight: java.util.concurrent.atomic.AtomicBoolean
): Boolean =
    isActivated(context) && isOnline(context) &&
        now - lastRevocationCheckMs.get() >= REVOCATION_CHECK_INTERVAL_MS &&
        revocationCheckInFlight.compareAndSet(false, true)
