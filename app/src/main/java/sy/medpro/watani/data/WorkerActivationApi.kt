package sy.medpro.watani.data

import android.content.Context
import androidx.annotation.WorkerThread
import android.content.SharedPreferences
import android.provider.Settings
import android.util.Log
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import sy.medpro.watani.BuildConfig

/**
 * Typed signal that the gateway rejected this device's activation
 * (HTTP 401/403). Repository callers return it unwrapped (never folded
 * into a generic "download failed" message) so the UI can clear the
 * activation, wipe restricted downloads and show the activation prompt.
 */
class ActivationRevokedException(message: String) : Exception(message)

/** Outcome of one token-refresh attempt (see [WorkerActivationApi.tryRefresh]). */
enum class RefreshOutcome {
    /** A fresh token was stored. */
    REFRESHED,

    /** The server answered 401/403: the token is dead or access was
     * revoked (expired code, reset device, banned). Activation is lost. */
    REVOKED,

    /** No answer (no network, no user, no token): keep the old state,
     * never wipe on this outcome. */
    UNAVAILABLE
}

/**
 * Team 1 — Worker activation client (entry-activation branch).
 *
 * REPLACES Firestore code validation for activation
 * (the old Firestore validator was removed).
 * User/progress sync was migrated to the gateway in phase 3
 * ([WataniGatewaySync.ensureAndSyncUser] over /v1/user/me, using this
 * object's getFromWorker / putToWorker / postToWorker transport);
 * the Firestore sync object (WataniFirestoreSync) was deleted from
 * the tree in the shutdown round — the gateway is the only path.
 *
 * Single switch point for restricted content: every fetch of a restricted
 * path MUST go through [contentRequest] / [contentRequestForUrl] below.
 * Free paths keep fetching directly from Pages unchanged.
 *
 * No secret is hardcoded here: the only credential is the activation token
 * returned by POST /v1/activate, stored per account (Nov 2026: the
 * activation is saved WITH the Google account, so signing out and back
 * in with the same account keeps it, while a different account finds
 * no token and must activate itself). Per-account files are
 * `watani_activation_<uid>` (is_activated + activated_code +
 * activation_token + activation_expires_at); the legacy global file
 * `watani_activation` is only a one-time migration source (see
 * adoptLegacyTokenIfOwned). Device-level keys (device uuid, last FCM
 * token) stay in the global file. The code itself is stored; no code
 * secret exists beyond the code.
 */
// Catch convention: T25 documented keep — activation failures are logged and return a visible failure pair; prefs
// migration logs Log.w and keeps the plain store (SEC-S7). Fail-closed throughout.
@Suppress("TooGenericExceptionCaught")
object WorkerActivationApi {

    // 1.2.70 C8: derived from the single host source.
    const val WORKER_BASE = AppEndpoints.WORKER_BASE

    /** Legacy global prefs file (pre-per-account storage; kept as the
     * migration source and for device-level keys). Per-account files
     * are `watani_activation_<uid>` (see activationPrefs). */
    const val PREFS_NAME = "watani_activation"

    private const val KEY_ACTIVATED = "is_activated"
    private const val KEY_CODE = "activated_code"
    private const val KEY_TOKEN = "activation_token"
    private const val KEY_EXPIRES_AT = "activation_expires_at"
    private const val KEY_DEVICE_UUID = "device_uuid_fallback"

    /** Last FCM token uploaded to /v1/devices/register (dedup key). */
    private const val KEY_LAST_FCM_TOKEN = "last_fcm_token"

    /** App version at the last successful /v1/devices/register upload
     * (companion dedup key): an app update alone — same FCM token —
     * must re-upload once, so subscribers whose devices were registered
     * before 1.2.62 deliver their device info after updating. */
    private const val KEY_LAST_FCM_UPLOAD_APP_VERSION = "last_fcm_upload_app_version"

    // Phase-2 hardening (Nov 2026): gentle lease + min-version state,
    // stored in the same (now encrypted) prefs files. The lease stamp
    // is per-account; the known min-version is device-level (global file).
    internal const val KEY_LAST_VERIFIED_AT = "last_server_verified_at"
    internal const val KEY_KNOWN_MIN_VERSION = "known_min_version"
    internal const val KEY_KNOWN_APK_URL = "known_apk_url"
    internal const val KEY_KNOWN_ACTIVATION_PRICE = "known_activation_price"
    internal const val KEY_KNOWN_ACTIVATION_MONTHS = "known_activation_months"

    /** 1.2.70 (B1, doctor's DECISIONS item 1): the 30-day activation
     * lease is REMOVED. An activated install stays activated offline
     * with NO time limit; revocation is only ever learned when the
     * student comes back online and the existing refresh path checks
     * it — that check is untouched. This seam is kept (always false)
     * so the removal itself stays unit-provable: no stamp age, not
     * even a year offline, ever expires access. */
    @Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
    fun isLeaseExpired(lastVerifiedAtMs: Long, nowMs: Long): Boolean = false

    internal val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    // D12/C7: the factory INTERACTIVE profile — the same
    // 30 s connect / 60 s read / 45 s call-cap discipline this
    // client always had, now from the one construction site.
    internal val client = sy.medpro.watani.security.NetworkFactory.client(
        sy.medpro.watani.security.NetworkFactory.Profile.INTERACTIVE
    )

    // ------------------------------------------------------------------
    // Device id.
    // ------------------------------------------------------------------

    /**
     * Stable per-device id. ANDROID_ID when available; otherwise a random
     * UUID generated once and stored in prefs (M7). NEVER Build.MODEL:
     * a model string is shared by every phone of that model, so two
     * different users' devices would collide on the same "device" and
     * break the 2-device limit in both directions.
     *
     * Migration note: devices previously bound under a Build.MODEL
     * fallback present a new UUID after this change and count as a new
     * device until the admin resets the old binding. The app is
     * unreleased, so no real user is affected.
     */
    fun deviceId(context: Context): String {
        val androidId = try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        } catch (_: Exception) {
            null
        }
        if (!androidId.isNullOrBlank()) return androidId
        val prefs = activationPrefs(context, null)
        var uuid = prefs.getString(KEY_DEVICE_UUID, null)
        if (uuid.isNullOrBlank()) {
            uuid = UUID.randomUUID().toString()
            prefs.edit().putString(KEY_DEVICE_UUID, uuid).apply()
        }
        return uuid
    }

    // ------------------------------------------------------------------
    // Activation state (prefs only — safe to call from the UI thread).
    // ------------------------------------------------------------------

    /** Per-account activation storage (Nov 2026, sign-out bug fix):
     * the activation token lives in the signed-in account's own prefs
     * file, so it survives sign-out/sign-in with the same account and
     * is never inherited by a different account on this device. A null
     * uid (signed out) resolves to the legacy global file, whose
     * activation keys are only ever read for one-time migration.
     *
     * Phase-2 hardening (Nov 2026): the store is now
     * EncryptedSharedPreferences (AES256-GCM values / AES256-SIV keys,
     * MasterKey in the Android Keystore). First access per file runs a
     * one-time migration: snapshot the legacy PLAIN values, create the
     * encrypted store over the same file, clear the plain values, then
     * re-write the snapshot encrypted. If encrypted storage cannot be
     * created on this device (Keystore failure), the plain store is
     * kept untouched as a fallback — activation must never break over
     * a storage-encryption failure. Instances are cached per file name
     * so migration runs once per process. */
    private val encryptedPrefsCache = mutableMapOf<String, SharedPreferences>()

    internal fun activationPrefs(context: Context, uid: String?): SharedPreferences {
        val name = if (uid.isNullOrBlank()) PREFS_NAME else PREFS_NAME + "_" + uid
        // The whole check-and-migrate runs under one lock: two threads
        // migrating the same file concurrently would snapshot each
        // other's half-encrypted state and corrupt the store.
        synchronized(encryptedPrefsCache) {
            encryptedPrefsCache[name]?.let { return it }
            val prefs = migrateToEncryptedPrefs(context, name)
            encryptedPrefsCache[name] = prefs
            return prefs
        }
    }

    /** N20: writes the in-memory plain snapshot through the encrypting
     * handle, value type by value type — extracted from
     * [migrateToEncryptedPrefs], which keeps the fallback decisions
     * and the SEC-S7 logging. */
    private fun copySnapshot(snapshot: Map<String, Any?>, encrypted: SharedPreferences) {
        val editor = encrypted.edit()
        for ((key, value) in snapshot) {
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is String -> editor.putString(key, value)
                is Long -> editor.putLong(key, value)
                is Int -> editor.putInt(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        editor.apply()
    }

    private fun migrateToEncryptedPrefs(context: Context, name: String): SharedPreferences {
        val plain = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val snapshot: Map<String, Any?> = try {
            plain.all?.toMap() ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
        val encrypted = try {
            val masterKey = androidx.security.crypto.MasterKey.Builder(context)
                .setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM)
                .build()
            androidx.security.crypto.EncryptedSharedPreferences.create(
                context,
                name,
                masterKey,
                androidx.security.crypto.EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                androidx.security.crypto.EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            Log.w("WorkerActivationApi", "encrypted prefs unavailable for $name; keeping plain store", e)
            // Audit marker (21 Nov 2026, SEC-S7/SEC-A6): the silent
            // plaintext fallback used to leave NO trace, so a device
            // stuck on the plain activation store was undiagnosable.
            // A marker key (not one of the activation keys, so the
            // migration detection below is unaffected) now records
            // that this store fell back; support/diagnostics can see
            // it, and a later successful migration carries it into
            // the encrypted store as history.
            try {
                plain.edit().putBoolean("__enc_unavailable", true).apply()
            } catch (_: Exception) {
            }
            return plain
        }
        // Migration runs ONLY when the file still holds PLAIN entries
        // under our known key names. On later cold starts the file
        // already holds EncryptedSharedPreferences entries (encrypted
        // key names never equal a literal key name), the snapshot then
        // contains only ciphertext, and re-writing it through the
        // encrypting handle would double-encrypt and destroy the
        // store — so an already-encrypted file is returned untouched.
        val knownPlainKeys = setOf(
            KEY_ACTIVATED, KEY_CODE, KEY_TOKEN, KEY_EXPIRES_AT,
            KEY_DEVICE_UUID, KEY_LAST_FCM_TOKEN,
            KEY_LAST_VERIFIED_AT, KEY_KNOWN_MIN_VERSION
        )
        if (snapshot.keys.any { it in knownPlainKeys }) {
            try {
                // Clear the plain values from the shared underlying file
                // FIRST (synchronous commit), then re-write them through
                // the encrypting handle. The snapshot lives only in
                // memory between the two steps.
                plain.edit().clear().commit()
                copySnapshot(snapshot, encrypted)
            } catch (e: Exception) {
                Log.w("WorkerActivationApi", "plain->encrypted prefs migration failed for $name", e)
            }
        }
        return encrypted
    }

    internal fun currentUid(): String? =
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid

    /** Uid carried by a server token's payload (decoded, never trusted
     * for access — the server re-verifies the signature on every call).
     * Used only to decide whether a legacy global token belongs to the
     * currently signed-in account during one-time migration. */
    private fun tokenPayloadUid(token: String): String? {
        return try {
            val payload = token.substringBefore(".")
            val decoded = android.util.Base64.decode(payload, android.util.Base64.URL_SAFE)
            org.json.JSONObject(String(decoded, Charsets.UTF_8)).optString("uid").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    /** One-time migration (Nov 2026): tokens stored before per-account
     * storage live in the legacy global file. Adopt one into the
     * current account's file ONLY when the token's own payload uid
     * matches the signed-in uid; a foreign token is left untouched for
     * its own account's later adoption. Runs only when the account's
     * file has no token yet, so it never overwrites a live activation. */
    private fun adoptLegacyTokenIfOwned(context: Context, uid: String) {
        val owned = activationPrefs(context, uid)
        val legacy = activationPrefs(context, null)
        val token = legacy.getString(KEY_TOKEN, null)
        if (owned.getString(KEY_TOKEN, null).isNullOrBlank() && !token.isNullOrBlank() &&
            tokenPayloadUid(token) == uid
        ) {
            owned.edit()
                .putBoolean(KEY_ACTIVATED, legacy.getBoolean(KEY_ACTIVATED, false))
                .putString(KEY_CODE, legacy.getString(KEY_CODE, null))
                .putString(KEY_TOKEN, token)
                .putLong(KEY_EXPIRES_AT, legacy.getLong(KEY_EXPIRES_AT, 0L))
                .apply()
            legacy.edit()
                .remove(KEY_ACTIVATED).remove(KEY_CODE).remove(KEY_TOKEN).remove(KEY_EXPIRES_AT)
                .apply()
        }
    }

    fun isActivated(context: Context): Boolean =
        currentUid()?.let { uid ->
            adoptLegacyTokenIfOwned(context, uid)
            val prefs = activationPrefs(context, uid)
            val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
            // expiresAt == 0 means the server gave no expiry: treat as valid.
            prefs.getBoolean(KEY_ACTIVATED, false) &&
                !prefs.getString(KEY_TOKEN, null).isNullOrBlank() &&
                (expiresAt == 0L || expiresAt > System.currentTimeMillis())
        } ?: false

    /** True when the account was activated before but the token has expired. */
    fun hasExpiredToken(context: Context): Boolean =
        currentUid()?.let { uid ->
            adoptLegacyTokenIfOwned(context, uid)
            val prefs = activationPrefs(context, uid)
            val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
            prefs.getBoolean(KEY_ACTIVATED, false) &&
                !prefs.getString(KEY_TOKEN, null).isNullOrBlank() &&
                expiresAt != 0L && expiresAt <= System.currentTimeMillis()
        } ?: false

    fun activatedCode(context: Context): String? {
        val uid = currentUid() ?: return null
        adoptLegacyTokenIfOwned(context, uid)
        val prefs = activationPrefs(context, uid)
        return prefs.getString(KEY_CODE, null)
    }

    fun clearLocalActivation(context: Context) {
        activationPrefs(context, currentUid()).edit()
            .putBoolean(KEY_ACTIVATED, false)
            .remove(KEY_CODE)
            .remove(KEY_TOKEN)
            .remove(KEY_EXPIRES_AT)
            .apply()
    }

    // ------------------------------------------------------------------
    // Activation loss (M2/M3/M4): one path for every way activation ends.
    // ------------------------------------------------------------------

    /**
     * Clears the local activation AND wipes restricted downloads (M4:
     * decided by the doctor — ended/cancelled activation must not keep
     * working offline). Silent: no UI event. Used by the deliberate
     * deactivation button and by gateway revocation. Sign-out
     * deliberately does NOT call it anymore (Nov 2026): activation is
     * stored per account, so a different account signing in finds no
     * token and must activate itself.
     */
    fun clearActivationAndWipe(context: Context) {
        clearLocalActivation(context)
        try {
            RestrictedInventory.wipeRestrictedDownloads(context)
        } catch (_: Exception) {
        }
    }

    private val _activationLostEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Collected by MainActivity: a gateway 401/403 (or a revoked refresh)
     * means "show the activation prompt now". */
    val activationLostEvents: SharedFlow<Unit> = _activationLostEvents.asSharedFlow()

    /**
     * Gateway 401/403 path (M3): clear + wipe (M4) + emit the prompt
     * event. Repository fetch paths call this the moment the gateway
     * answers 401/403 — never a generic HTTP message, never a cached
     * fallback for restricted content.
     */
    fun notifyActivationLost(context: Context) {
        clearActivationAndWipe(context)
        _activationLostEvents.tryEmit(Unit)
    }

    /**
     * Arabic user text for a server activation error (M14). The raw
     * server string is logged only (never shown); the user sees Arabic.
     * Unknown strings fall back to a generic Arabic message, never to
     * the raw string.
     */
    /** Device-slot rejections (1.2.62 phone+tablet policy) — kept out of
     *  [arabicActivationError] so its branch count stays within budget. */
    private fun earlyActivationError(serverError: String): String? = when (serverError) {
        "phone_slot_taken" -> "هذا الحساب مسجّل عليه موبايل من قبل — كل حساب يحق له موبايل واحد وتابلت واحد. فعّل من موبايلك المسجّل أو تواصل مع الإدارة."
        "tablet_slot_taken" -> "هذا الحساب مسجّل عليه تابلت من قبل — كل حساب يحق له موبايل واحد وتابلت واحد. فعّل من تابلتك المسجّل أو تواصل مع الإدارة."
        "expired", "code_expired", "access_expired" -> "انتهت مدة كود التفعيل — جدّد الكود من لوحة الإدارة أو أدخل كودًا جديدًا."
        else -> null
    }

    fun arabicActivationError(serverError: String, httpCode: Int = 0): String {
        Log.d("WorkerActivationApi", "activation error raw: $serverError (http=$httpCode)")
        earlyActivationError(serverError.trim().lowercase())?.let { return it }
        return when (serverError.trim().lowercase()) {
            "invalid code", "invalid_code" -> "كود التفعيل غير صحيح أو غير موجود."
            "code bound to another account" -> "هذا الكود مستخدم بالفعل ومسجل بحساب آخر."
            "device limit reached", "device_limit" -> "تم تجاوز الحد الأقصى للأجهزة المسموحة (جهازان كحد أقصى للحساب الواحد)."
            "access_revoked", "invalid_token" -> "انتهى التفعيل على هذا الجهاز — أعد إدخال كود التفعيل."
            "rate_limited" -> "محاولات كثيرة جدًا — انتظر ساعة ثم أعد المحاولة."
            "bad_request" -> "طلب تفعيل غير صالح — أعد المحاولة."
            "server_misconfigured" -> "خطأ في إعدادات الخادم — أبلغ الإدارة."
            "auth" -> "تعذر التحقق من الحساب — سجّل الدخول ثم أعد المحاولة."
            "uid_only_disabled" -> "تعذر التحقق من الحساب — سجّل الدخول من جديد ثم أعد المحاولة."
            else -> if (httpCode == HTTP_UNAUTHORIZED || httpCode == HTTP_FORBIDDEN) {
                "انتهى التفعيل على هذا الجهاز — أعد إدخال كود التفعيل."
            } else {
                "تعذر التفعيل — تحقق من الكود والاتصال ثم أعد المحاولة."
            }
        }
    }

    internal fun storeActivation(context: Context, uid: String?, code: String, token: String, expiresAt: Long) {
        activationPrefs(context, uid).edit()
            .putBoolean(KEY_ACTIVATED, true)
            .putString(KEY_CODE, code)
            .putString(KEY_TOKEN, token)
            .putLong(KEY_EXPIRES_AT, expiresAt)
            // Gentle lease: every successful server-side activation
            // round-trip (activate / restore / refresh all land here)
            // is a successful verification and restarts the 30-day window.
            .putLong(KEY_LAST_VERIFIED_AT, System.currentTimeMillis())
            .apply()
    }

    // ------------------------------------------------------------------
    // POST /v1/activate and /v1/activate/refresh (contract).
    // ------------------------------------------------------------------

    /**
     * Activates [code] for [user] on this device.
     * Returns Pair(success, message) where message is ARABIC user text
     * (M14); the raw server `error` string is only logged, never shown.
     */
    suspend fun activate(context: Context, user: FirebaseUser, code: String): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val trimmed = code.trim()
            if (trimmed.isBlank()) return@withContext Pair(false, "يرجى إدخال كود تفعيل صالح.")
            activatePair(context, user, trimmed)
        }

    /**
     * Activation restore (Nov 2026, doctor's decision): ONE silent
     * attempt, made only at a successful Google sign-in moment when the
     * account has NO local activation. The gateway decides with the
     * same verifyAccess conditions as activation (uid taken from the
     * Firebase ID token only, 2-device limit, expiry/ban) and answers
     * {ok, token, expiresAt, code} on success.
     *
     * On success the returned activation is stored through the existing
     * [storeActivation] and the code prompt is simply never shown. On
     * ANY rejection or failure nothing changes: the manual code-entry
     * path stays exactly as it was. Daily entry never depends on this:
     * it runs only inside the sign-in LaunchedEffect, never on cold
     * start with an existing session, and never blocks the UI.
     *
     * Returns true only when an activation was restored and stored.
     */
    suspend fun tryRestoreActivation(context: Context, user: FirebaseUser): Boolean =
        withContext(Dispatchers.IO) {
            try {
                if (isActivated(context)) return@withContext false
                val idToken = try {
                    user.getIdToken(false).await().token
                } catch (_: Exception) {
                    null
                } ?: return@withContext false
                val bodyJson = JSONObject().apply {
                put("device", DeviceInfo.toJson(context))
                    put("idToken", idToken)
                    put("deviceId", deviceId(context))
                }.toString()
                val request = Request.Builder()
                    .url("$WORKER_BASE/v1/activate/restore")
                    .header("Authorization", "Bearer $idToken")
                    .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                client.newCall(request).execute().use { resp ->
                    val text = resp.body?.string() ?: "{}"
                    // Pure decision (RestoreResponse — unit-tested):
                    // success only on HTTP success + ok:true + token +
                    // code; every other answer is a rejection and the
                    // manual code-entry path stays exactly as it was.
                    val restored = RestoreResponse.parse(resp.isSuccessful, text)
                        ?: return@withContext false
                    storeActivation(context, user.uid, restored.code, restored.token, restored.expiresAtMillis)
                    try { uploadFcmToken(context) } catch (_: Exception) { }
                    true
                }
            } catch (_: Exception) {
                false
            }
        }

    /**
     * Uploads the current FCM token to POST /v1/devices/register so the
     * admin panel can push to this device. The body also carries the
     * [DeviceInfo] object so the gateway can complete the device
     * record of subscribers registered before 1.2.62 (activation and
     * restore already send it; this is the only other device call).
     * Best-effort and idempotent: never throws, uploads only when
     * [shouldUploadDeviceRegister] says the token or the app version
     * changed since the last successful upload, and silently skips
     * when nobody is signed in (the next sign-in/activation upload
     * covers it). Called at activation, at sign-in, and from
     * onNewToken.
     */
    suspend fun uploadFcmToken(context: Context) {
        try {
            withContext(Dispatchers.IO) {
                val token = try {
                    com.google.firebase.messaging.FirebaseMessaging.getInstance().token.await()
                } catch (_: Exception) {
                    return@withContext
                }
                val prefs = activationPrefs(context, null)
                val currentAppVersion = BuildConfig.VERSION_NAME
                if (!shouldUploadDeviceRegister(
                        lastUploadedToken = prefs.getString(KEY_LAST_FCM_TOKEN, null),
                        lastUploadedAppVersion = prefs.getString(KEY_LAST_FCM_UPLOAD_APP_VERSION, null),
                        currentToken = token,
                        currentAppVersion = currentAppVersion
                    )
                ) return@withContext
                val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser ?: return@withContext
                val idToken = try {
                    user.getIdToken(false).await().token
                } catch (_: Exception) {
                    null
                } ?: return@withContext
                val bodyJson = JSONObject().apply {
                    put("idToken", idToken)
                    put("deviceId", deviceId(context))
                    put("fcmToken", token)
                    put("device", DeviceInfo.toJson(context))
                }.toString()
                val request = Request.Builder()
                    .url("$WORKER_BASE/v1/devices/register")
                    .header("Authorization", "Bearer $idToken")
                    .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                client.newCall(request).execute().use { resp ->
                    val text = resp.body?.string() ?: "{}"
                    if (resp.isSuccessful && JSONObject(text).optBoolean("ok", false)) {
                        prefs.edit()
                            .putString(KEY_LAST_FCM_TOKEN, token)
                            .putString(KEY_LAST_FCM_UPLOAD_APP_VERSION, currentAppVersion)
                            .apply()
                    }
                }
            }
        } catch (_: Exception) {
            // Best-effort: a later sign-in/activation upload retries.
        }
    }

    /**
     * Tries a token refresh when the stored token expired. Distinguishes
     * REVOKED (server 401/403: activation is lost — caller must clear
     * and wipe) from UNAVAILABLE (no network/user/token: keep the old
     * state, never wipe on this outcome). Callers on the UI thread must
     * call this from a coroutine (it performs network I/O).
     */
    suspend fun tryRefresh(context: Context): RefreshOutcome = withContext(Dispatchers.IO) {
        val (token, revoked) = refreshInternal(context)
        when {
            token != null -> RefreshOutcome.REFRESHED
            revoked -> RefreshOutcome.REVOKED
            else -> RefreshOutcome.UNAVAILABLE
        }
    }

    // (No blocking-refresh wrapper: validTokenOrRefresh below calls
    // refreshInternal directly so it can see the revocation flag.)

    /**
     * Offline-activation fix (Nov 2026, doctor's order): the revocation
     * check runs ONLY when the device is online. An activated account
     * must keep working offline — so this function performs NO network
     * call at all without connectivity, and a failed/unreachable check
     * never cancels the activation nor hides any section (UNAVAILABLE
     * semantics, same as tryRefresh).
     *
     * When online it probes the Worker with the existing refresh path
     * (POST /v1/activate/refresh, which re-authorizes via verifyAccess:
     * device bound, not banned, code bound, code not expired). Only a
     * PROVEN server rejection (401/403) revokes: the local activation
     * is cleared, restricted downloads are wiped (M4, doctor's decision)
     * and the activation prompt event fires. A successful probe renews
     * the token (the refresh path's normal effect) — the code's own
     * duration, the 2-device limit and the gateway are untouched.
     *
     * Throttled to one attempt per 10 minutes (process lifetime) and
     * guarded against concurrent runs, so a flapping network or a
     * repeated entry cannot spam the Worker with refresh calls.
     */
    private val lastRevocationCheckMs = java.util.concurrent.atomic.AtomicLong(0L)
    private val revocationCheckInFlight = AtomicBoolean(false)

    suspend fun checkRevocationIfOnline(context: Context): RefreshOutcome {
        var result: RefreshOutcome? = null
        val now = System.currentTimeMillis()
        if (revocationCheckDue(context, now, lastRevocationCheckMs, revocationCheckInFlight)) {
            result = try {
                lastRevocationCheckMs.set(now)
                when (val outcome = tryRefresh(context)) {
                    RefreshOutcome.REVOKED -> {
                        // Proven by the server (401/403): clear + wipe + prompt.
                        notifyActivationLost(context)
                        outcome
                    }
                    else -> outcome
                }
            } finally {
                revocationCheckInFlight.set(false)
            }
        }
        return result ?: RefreshOutcome.UNAVAILABLE
    }

    /**
     * Returns (fresh token or null, serverRejected401_403). The
     * STRICT ok check lives in [RefreshResponse.classify]: a
     * response WITHOUT `ok: true` is never read as success.
     * D-01 app side (Wave 1, protocol v2 step 1): the request also
     * carries a FRESH Firebase ID token whenever one can be minted
     * (the [firebaseIdTokenBlocking] bridge, as in activate/restore);
     * the drive + single identity retry live in [RefreshResponse],
     * and `identity_required` (HTTP 428) is NEVER a revocation here.
     */
    private fun refreshInternal(context: Context): Pair<String?, Boolean> {
        var result: Pair<String?, Boolean>? = null
        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
        if (uid != null) {
            adoptLegacyTokenIfOwned(context, uid)
            val prefs = activationPrefs(context, uid)
            val oldToken = prefs.getString(KEY_TOKEN, null)
            if (oldToken != null) {
                val verdict = try {
                    RefreshResponse.driveRefresh(
                        fetchIdToken = { WorkerContentGate.firebaseIdTokenBlocking() },
                        attempt = { executeRefreshOnce(context, uid, oldToken, it) },
                        store = { s -> storeActivation(context, uid, prefs.getString(KEY_CODE, null) ?: "", s.token, s.expiresAtMillis) }
                    )
                } catch (_: Exception) {
                    null
                }
                result = when (verdict) {
                    is RefreshVerdict.Success -> Pair(verdict.token, false)
                    RefreshVerdict.Revoked -> Pair(null, true)
                    else -> Pair(null, false)
                }
            }
        }
        return result ?: Pair(null, false)
    }

    /** One refresh round trip, classified by [RefreshResponse]. */
    private fun executeRefreshOnce(context: Context, uid: String, oldToken: String, idToken: String?): RefreshVerdict {
        val bodyJson = JSONObject().apply {
            put("uid", uid)
            put("deviceId", deviceId(context))
            put("token", oldToken)
            if (!idToken.isNullOrBlank()) put("idToken", idToken)
        }.toString()
        val request = Request.Builder()
            .url("$WORKER_BASE/v1/activate/refresh")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return client.newCall(request).execute().use { resp ->
            RefreshResponse.classify(resp.code, resp.isSuccessful, resp.body?.string() ?: "{}")
        }
    }

    /**
     * A usable token for the fetch layer: the stored one when still valid,
     * otherwise one blocking refresh attempt. Null = no usable token
     * (caller must surface the activation prompt, not fetch restricted
     * content directly).
     *
     * Overseer fix (fetch-layer revocation): when the refresh attempt
     * proves revocation (server 401/403), this notifies activation loss
     * immediately (wipe + prompt event) instead of returning a silent
     * null that would leave downloaded content usable offline.
     */
    fun validTokenOrRefresh(context: Context): String? =
        currentUid()?.let { uid ->
            adoptLegacyTokenIfOwned(context, uid)
            val prefs = activationPrefs(context, uid)
            val token = prefs.getString(KEY_TOKEN, null)
            val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
            if (token.isNullOrBlank()) {
                null
            } else if (expiresAt == 0L || expiresAt > System.currentTimeMillis() + TOKEN_EXPIRY_SKEW_MS) {
                token
            } else {
                val (fresh, revoked) = refreshInternal(context)
                if (revoked) notifyActivationLost(context)
                fresh
            }
        }


    /**
     * نتيجة نداء Worker برمز Google ID (للمسارات غير المقيدة بالتفعيل:
     * الصدارة والملف الشخصي وتثبيت النقاط).
     * code: كما رد الخادم (200/401/403/...)؛ -1 عند غياب الرمز (جلسة منتهية)؛
     * -2 عند فشل الشبكة قبل الرد. المستدعي يميّز الحالات ولا يطويها بخطأ عام.
     */
    data class WorkerIdResult(val code: Int, val body: String?)

    // D-16 (wave 5): the content-gate, Worker-transport and app-config
    // families live in the sibling objects WorkerContentGate,
    // WorkerGatewayTransport and WorkerAppConfig (+ WorkerAppConfigFetch);
    // these one-line delegates keep the public surface unchanged.
    fun noteServerVerified(context: Context) = WorkerAppConfig.noteServerVerified(context)
    fun knownMinVersion(context: Context): Int = WorkerAppConfig.knownMinVersion(context)
    fun saveKnownMinVersion(context: Context, minVersion: Int) = WorkerAppConfig.saveKnownMinVersion(context, minVersion)
    fun knownApkUrl(context: Context): String = WorkerAppConfig.knownApkUrl(context)
    fun knownApkUrls(context: Context): List<String> = WorkerAppConfig.knownApkUrls(context)
    fun saveKnownApkUrl(context: Context, apkUrl: String) = WorkerAppConfig.saveKnownApkUrl(context, apkUrl)
    fun knownActivationPrice(context: Context): ActivationPrice = WorkerAppConfig.knownActivationPrice(context)
    fun saveKnownActivationPrice(context: Context, value: ActivationPrice) = WorkerAppConfig.saveKnownActivationPrice(context, value)
    suspend fun fetchAppConfig(): JSONObject? = WorkerAppConfig.fetchAppConfig()
    fun fetchExamDateAsync(onResult: (String?) -> Unit) = WorkerAppConfig.fetchExamDateAsync(onResult)
    fun fetchContactLinksAsync(onResult: (Map<String, String>?) -> Unit) = WorkerAppConfig.fetchContactLinksAsync(onResult)
    fun isRestrictedPath(path: String): Boolean = WorkerContentGate.isRestrictedPath(path)
    fun requiresActivation(path: String): Boolean = WorkerContentGate.requiresActivation(path)
    fun buildGatewayUrl(rel: String): String = WorkerContentGate.buildGatewayUrl(rel)
    fun validateDecodedPath(decoded: String): Boolean = WorkerContentGate.validateDecodedPath(decoded)

    @WorkerThread
    fun contentRequest(context: Context, rawRelativePath: String): Request? =
        WorkerContentGate.contentRequest(context, rawRelativePath)

    @WorkerThread
    fun contentRequestForUrl(context: Context, absoluteUrl: String): Request? =
        WorkerContentGate.contentRequestForUrl(context, absoluteUrl)
    suspend fun getFromWorker(user: FirebaseUser, path: String): WorkerIdResult = WorkerGatewayTransport.getFromWorker(user, path)
    suspend fun putToWorker(user: FirebaseUser, path: String, json: JSONObject): WorkerIdResult = WorkerGatewayTransport.putToWorker(user, path, json)
    suspend fun deleteFromWorker(user: FirebaseUser, path: String): WorkerIdResult = WorkerGatewayTransport.deleteFromWorker(user, path)
    suspend fun postToWorker(user: FirebaseUser, path: String, json: JSONObject): WorkerIdResult = WorkerGatewayTransport.postToWorker(user, path, json)

    // --- Solve-rate endpoints (DESIGN.md §3.2 A2 / §3.3 B1) ---
    // POST /v1/answers — activated users only (server enforces). Batch ≤ 200.
    // Returns the list of question ids the client never needs to send again
    // (`resolvedIds`: stored in this call, already stored earlier, or blocked
    // by the owner exclusion list), or null when the call failed / was rejected
    // (caller keeps the entries queued; see WataniGatewaySync). Ids — not just
    // a count — because a retried chunk can mix already-stored and new entries,
    // and the client must drop exactly the resolved ones.
    suspend fun postAnswers(user: FirebaseUser, answers: List<JSONObject>): List<String>? {
        if (answers.isEmpty()) return emptyList()
        val body = JSONObject().apply {
            put("answers", org.json.JSONArray(answers))
        }
        val res = postToWorker(user, "/v1/answers", body)
        if (res.code != 200 || res.body.isNullOrBlank()) return null
        return try {
            val arr = JSONObject(res.body).optJSONArray("resolvedIds") ?: return null
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        } catch (_: Exception) { null }
    }

    // GET /v1/questions/stats?ids=... — activated users only. At most 100 ids
    // per call; the server returns aggregates only, and only for questions with
    // ≥ 10 attempts (below that it returns { attempts } with no percentages).
    // Unknown ids are simply absent from the map.
    suspend fun getQuestionStats(
        user: FirebaseUser,
        ids: List<String>,
    ): Map<String, UworldStatsDto> {
        if (ids.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, UworldStatsDto>()
        for (chunk in ids.chunked(100)) {
            val res = getFromWorker(user, "/v1/questions/stats?ids=" + chunk.joinToString(","))
            if (res.code != 200 || res.body.isNullOrBlank()) continue
            try {
                val stats = JSONObject(res.body).optJSONObject("stats") ?: continue
                val keys = stats.keys()
                while (keys.hasNext()) {
                    val id = keys.next()
                    val o = stats.optJSONObject(id) ?: continue
                    val attempts = o.optInt("attempts", 0)
                    val pct = if (o.has("percentCorrect")) o.optDouble("percentCorrect") else null
                    val choices = o.optJSONArray("choicePercents")?.let { arr ->
                        (0 until arr.length()).map { arr.optInt(it) }
                    }
                    val difficulty = o.optString("difficulty", null)
                    val source = o.optString("source", null)
                    out[id] = UworldStatsDto(
                        peopleTaken = attempts,
                        correctTaken = null, // server never exposes raw correct counts
                        percentCorrect = pct,
                        choicePercents = choices,
                        difficulty = difficulty,
                        source = source,
                    )
                }
            } catch (_: Exception) { /* malformed chunk: skip, keep the rest */ }
        }
        return out
    }

    // --- Reader backup endpoints (1.2.75, P1-1) ---
    // PUT /v1/reader/backup + GET /v1/reader/backup — signed-in
    // users only (no activation gate, like /v1/user/me). One
    // versioned document per uid, whole-document LWW by
    // updatedAt; the client uploads only when its local JSON
    // differs from the last uploaded one, and restores
    // ADDITIVELY (a remote book restores only when this device
    // has nothing for that book). Body shape mirrors the
    // logbook: { data: <BackupDoc object>, updatedAt: <ms> }.
    // PUT returns true only on 200 + ok:true.
    suspend fun putReaderBackup(user: FirebaseUser, json: String): Boolean {
        return try {
            val doc = JSONObject(json)
            val body = JSONObject().apply {
                put("data", doc)
                put("updatedAt", System.currentTimeMillis())
            }
            val res = putToWorker(user, "/v1/reader/backup", body)
            if (res.code != 200 || res.body.isNullOrBlank()) return false
            JSONObject(res.body).optBoolean("ok", false)
        } catch (_: Exception) { false }
    }

    // GET /v1/reader/backup — returns the stored BackupDoc as a
    // JSON string, or null when nothing is stored / the call
    // failed (the caller treats null as "nothing to restore").
    suspend fun getReaderBackup(user: FirebaseUser): String? {
        val res = getFromWorker(user, "/v1/reader/backup")
        if (res.code != 200 || res.body.isNullOrBlank()) return null
        return try {
            JSONObject(res.body).optJSONObject("data")?.toString()
        } catch (_: Exception) { null }
    }

}
