package sy.medpro.watani.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
            storeActivation(
                context, user.uid, trimmed, token, parseExpiresAt(json),
                RestoreResponse.parseCodeExpiresAt(json)
            )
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

/** D-16 (wave 5): expiry-parsing children of [WorkerActivationApi],
 * moved verbatim from the object as extensions in this sibling file
 * (the batch-5.1 pattern of this file). Call sites are unchanged. */
internal fun WorkerActivationApi.parseExpiresAt(json: JSONObject): Long {
    // expiresAt may be epoch millis, epoch seconds, or an ISO string.
    if (!parseExpiresAtHeader(json)) return 0L
    return parseExpiresAtBody(json)
}

/** N21: epoch branch — same rule as RestoreResponse.parseEpoch
 * (documented twin: the two files live in different call paths and
 * their ISO fallbacks differ — Instant here, SimpleDateFormat
 * there for minSdk reasons — so the pair stays duplicated by
 * decision, plan §4 N21). */
internal fun WorkerActivationApi.parseEpoch(v: Long): Long = when {
    v > EPOCH_MILLIS_THRESHOLD -> v
    v > EPOCH_SECONDS_THRESHOLD -> v * MILLIS_PER_SECOND_L
    else -> v
}

/** N21: string branch — numeric strings reuse the epoch rule, the
 * rest is parsed as an ISO-8601 instant. */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
// carried from the host object’s T25 cover when this function left the
// object; an unparseable string yields 0 (no expiry learned), the same
// fallback the member had (fail-closed read, no state written).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
internal fun WorkerActivationApi.parseIso(raw: String): Long {
    val s = raw.trim()
    return s.toLongOrNull()?.let { parseEpoch(it) } ?: try {
        java.time.Instant.parse(s).toEpochMilli()
    } catch (_: Exception) {
        0L
    }
}

/** D-16 (wave 5): connectivity probe of [WorkerActivationApi], moved
 * verbatim from the object as an extension in this sibling file; its
 * only caller is [revocationCheckDue] below. Call sites are unchanged. */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
// carried from the host object’s T25 cover when this function left the
// object; a connectivity-read failure yields false, so the revocation
// check is skipped and activation is kept (fail-closed read).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
fun WorkerActivationApi.isOnline(context: Context): Boolean = try {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    when {
        cm == null -> false
        else -> {
            val network = cm.activeNetwork
            val caps = if (network != null) cm.getNetworkCapabilities(network) else null
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }
    }
} catch (_: Exception) {
    false
}

/** D-16 (wave 5): pure upload decision of [WorkerActivationApi], moved
 * verbatim from the object as an extension in this sibling file. Call
 * sites (uploadFcmToken and the unit tests) are unchanged. */
/**
 * Pure upload decision for POST /v1/devices/register (unit-tested):
 * upload when the FCM token changed OR the app version changed
 * since the last successful upload; skip only when both are
 * unchanged. The version arm is what lets subscribers whose
 * devices were registered before 1.2.62 — and whose FCM token may
 * never rotate — deliver their device info exactly once after
 * updating, after which the dedup is back to its old behaviour.
 */
fun WorkerActivationApi.shouldUploadDeviceRegister(
    lastUploadedToken: String?,
    lastUploadedAppVersion: String?,
    currentToken: String,
    currentAppVersion: String
): Boolean = lastUploadedToken != currentToken || lastUploadedAppVersion != currentAppVersion
