package sy.medpro.watani.data

import android.content.Context
import androidx.annotation.WorkerThread
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import android.util.Log
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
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
    private const val KEY_LAST_VERIFIED_AT = "last_server_verified_at"
    private const val KEY_KNOWN_MIN_VERSION = "known_min_version"
    private const val KEY_KNOWN_APK_URL = "known_apk_url"
    private const val KEY_KNOWN_ACTIVATION_PRICE = "known_activation_price"
    private const val KEY_KNOWN_ACTIVATION_MONTHS = "known_activation_months"

    /** 1.2.70 (B1, doctor's DECISIONS item 1): the 30-day activation
     * lease is REMOVED. An activated install stays activated offline
     * with NO time limit; revocation is only ever learned when the
     * student comes back online and the existing refresh path checks
     * it — that check is untouched. This seam is kept (always false)
     * so the removal itself stays unit-provable: no stamp age, not
     * even a year offline, ever expires access. */
    @Suppress("UNUSED_PARAMETER")
    fun isLeaseExpired(lastVerifiedAtMs: Long, nowMs: Long): Boolean = false

    /**
     * THE gateway set: restricted prefixes under v1/ (contract) + the
     * exact library.json file. ONE set, shared by every classification
     * in this file (downloads, streaming, wipe inventory) — phase-3
     * hardening (Nov 2026) added "library/" so HLS playlists, segments
     * and SRT side-cars are fetched through the gateway with the
     * activation token like every other restricted path, in downloads
     * (WataniRepository) and in streaming (GatewayHlsDataSource) alike.
     * The gateway (watani-api) carries the mirror-image prefix in its
     * own RESTRICTED_PREFIXES; the two lists are one contract and must
     * change together.
     */
    private val RESTRICTED_PREFIXES = listOf(
        "questions/",
        "questions_en/",
        "dawrat/",
        "dawrat_jami3at/",
        "uworld/",
        "explanations/",
        "books/",
        "library/",
        // Standalone per-dawra files (1.2.32): the same R2-mirrored
        // restricted class as questions/ — the gateway's
        // RESTRICTED_PREFIXES gained the same entry in the same round.
        "dawrat_sessions/",
        // UWorld enrichment figures (1.2.63): R2-mirrored and
        // gateway-served like the banks — the figure files alone
        // (~4.8k) would push the Pages deployment past its 20,000-file
        // ceiling, so only the media/ subtree is restricted; the
        // uwenrich/*.json indexes stay on the public manifest path.
        // The gateway's RESTRICTED_PREFIXES gained the same entry in
        // the same round.
        "uwenrich/media/"
    )

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    // D12/C7: the factory INTERACTIVE profile — the same
    // 30 s connect / 60 s read / 45 s call-cap discipline this
    // client always had, now from the one construction site.
    private val client = sy.medpro.watani.security.NetworkFactory.client(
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

    private fun activationPrefs(context: Context, uid: String?): SharedPreferences {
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

    private fun currentUid(): String? =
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
        if (!owned.getString(KEY_TOKEN, null).isNullOrBlank()) return
        val legacy = activationPrefs(context, null)
        val token = legacy.getString(KEY_TOKEN, null) ?: return
        if (token.isBlank()) return
        if (tokenPayloadUid(token) != uid) return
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

    fun isActivated(context: Context): Boolean {
        val uid = currentUid() ?: return false
        adoptLegacyTokenIfOwned(context, uid)
        val prefs = activationPrefs(context, uid)
        if (!prefs.getBoolean(KEY_ACTIVATED, false)) return false
        val token = prefs.getString(KEY_TOKEN, null)
        if (token.isNullOrBlank()) return false
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        // expiresAt == 0 means the server gave no expiry: treat as valid.
        return expiresAt == 0L || expiresAt > System.currentTimeMillis()
    }

    /** True when the account was activated before but the token has expired. */
    fun hasExpiredToken(context: Context): Boolean {
        val uid = currentUid() ?: return false
        adoptLegacyTokenIfOwned(context, uid)
        val prefs = activationPrefs(context, uid)
        if (!prefs.getBoolean(KEY_ACTIVATED, false)) return false
        if (prefs.getString(KEY_TOKEN, null).isNullOrBlank()) return false
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        return expiresAt != 0L && expiresAt <= System.currentTimeMillis()
    }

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

    private fun storeActivation(context: Context, uid: String?, code: String, token: String, expiresAt: Long) {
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
    // Gentle lease + min-version state (phase-2 hardening).
    // ------------------------------------------------------------------

    /** Records a successful server verification (a restricted fetch
     * that the gateway accepted). Called by the repository on download
     * success; activation paths stamp via [storeActivation]. */
    fun noteServerVerified(context: Context) {
        try {
            activationPrefs(context, currentUid()).edit()
                .putLong(KEY_LAST_VERIFIED_AT, System.currentTimeMillis())
                .apply()
        } catch (_: Exception) {
        }
    }

    /** Last minVersion learned from GET /v1/config; 0 = never learned
     * (an offline user who never learned a value is never blocked). */
    fun knownMinVersion(context: Context): Int =
        activationPrefs(context, null).getInt(KEY_KNOWN_MIN_VERSION, 0)

    fun saveKnownMinVersion(context: Context, minVersion: Int) {
        if (minVersion <= 0) return
        activationPrefs(context, null).edit()
            .putInt(KEY_KNOWN_MIN_VERSION, minVersion)
            .apply()
    }

    /** Last update-APK URL learned from GET /v1/config (`apkUrl`,
     * build 1.2.28), resolved through [AppUpdate]'s host allow-list:
     * anything untrustworthy — and the never-learned case — resolves
     * to the one fixed content-site URL. */
    fun knownApkUrl(context: Context): String =
        AppUpdate.resolveApkUrl(
            activationPrefs(context, null).getString(KEY_KNOWN_APK_URL, null)
        )

    /** Ordered update-APK candidates (build 1.2.32): the learned
     * config URL first when trustworthy, then the built-in mirror
     * addresses — the update screen tries them in order until one
     * completes, so a network that throttles one host can still
     * update through another. */
    fun knownApkUrls(context: Context): List<String> =
        AppUpdate.candidateUrls(
            activationPrefs(context, null).getString(KEY_KNOWN_APK_URL, null)
        )

    fun saveKnownApkUrl(context: Context, apkUrl: String) {
        if (!AppUpdate.isApkUrlAllowed(apkUrl)) return
        activationPrefs(context, null).edit()
            .putString(KEY_KNOWN_APK_URL, apkUrl.trim())
            .apply()
    }

    /** Last activation price learned from GET /v1/config
     * (`activationPrice`, build 1.2.61) — the admin panel's single
     * source of truth for the subscription card. The built-in
     * defaults (the card's long-standing 1500 / 18 display) when
     * nothing valid was ever learned, so an offline first run shows
     * exactly what the card always showed. */
    fun knownActivationPrice(context: Context): ActivationPrice {
        val prefs = activationPrefs(context, null)
        val price = prefs.getInt(KEY_KNOWN_ACTIVATION_PRICE, 0)
        val months = prefs.getInt(KEY_KNOWN_ACTIVATION_MONTHS, 0)
        return if (ActivationPrices.isValid(price, months)) {
            ActivationPrice(price, months)
        } else {
            ActivationPrices.DEFAULT
        }
    }

    fun saveKnownActivationPrice(context: Context, value: ActivationPrice) {
        if (!ActivationPrices.isValid(value.price, value.months)) return
        activationPrefs(context, null).edit()
            .putInt(KEY_KNOWN_ACTIVATION_PRICE, value.price)
            .putInt(KEY_KNOWN_ACTIVATION_MONTHS, value.months)
            .apply()
    }

    /** GET /v1/config (public): returns the parsed body or null on any
     * failure — callers keep their last known values offline. */
    suspend fun fetchAppConfig(): JSONObject? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$WORKER_BASE/v1/config")
                .get()
                .build()
            client.newCall(request).execute().use { resp ->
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
            try {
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
                    return@withContext Pair(
                        false,
                        "تعذر التحقق من الحساب — تحقق من الاتصال ثم أعد المحاولة."
                    )
                }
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
                    val text = resp.body?.string() ?: "{}"
                    val json = try {
                        JSONObject(text)
                    } catch (_: Exception) {
                        JSONObject()
                    }
                    if (!resp.isSuccessful || !json.optBoolean("ok", false)) {
                        // Arabic user text (M14); raw server string only logged.
                        val serverError = json.optString("error", "").takeIf { it.isNotBlank() } ?: ""
                        return@withContext Pair(false, arabicActivationError(serverError, resp.code))
                    }
                    val token = json.optString("token", "")
                    if (token.isBlank()) {
                        return@withContext Pair(false, "استجابة التفعيل بلا رمز — أعد المحاولة.")
                    }
                    storeActivation(context, user.uid, trimmed, token, parseExpiresAt(json))
                    // Best-effort FCM token upload: never fails activation.
                    try { uploadFcmToken(context) } catch (_: Exception) { }
                    Pair(true, "تم تفعيل الحساب والجهاز بنجاح!")
                }
            } catch (e: Exception) {
                Log.d("WorkerActivationApi", "activate network failure: ${e.localizedMessage}")
                Pair(false, "تعذر الاتصال بخادم التفعيل — تحقق من الشبكة وحاول مجددًا.")
            }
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
     * Pure upload decision for POST /v1/devices/register (unit-tested):
     * upload when the FCM token changed OR the app version changed
     * since the last successful upload; skip only when both are
     * unchanged. The version arm is what lets subscribers whose
     * devices were registered before 1.2.62 — and whose FCM token may
     * never rotate — deliver their device info exactly once after
     * updating, after which the dedup is back to its old behaviour.
     */
    fun shouldUploadDeviceRegister(
        lastUploadedToken: String?,
        lastUploadedAppVersion: String?,
        currentToken: String,
        currentAppVersion: String
    ): Boolean = lastUploadedToken != currentToken || lastUploadedAppVersion != currentAppVersion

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

    fun isOnline(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun checkRevocationIfOnline(context: Context): RefreshOutcome {
        if (!isActivated(context)) return RefreshOutcome.UNAVAILABLE
        if (!isOnline(context)) return RefreshOutcome.UNAVAILABLE
        val now = System.currentTimeMillis()
        if (now - lastRevocationCheckMs.get() < REVOCATION_CHECK_INTERVAL_MS) return RefreshOutcome.UNAVAILABLE
        if (!revocationCheckInFlight.compareAndSet(false, true)) return RefreshOutcome.UNAVAILABLE
        return try {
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
        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: return Pair(null, false)
        adoptLegacyTokenIfOwned(context, uid)
        val prefs = activationPrefs(context, uid)
        val oldToken = prefs.getString(KEY_TOKEN, null) ?: return Pair(null, false)
        return try {
            val verdict = RefreshResponse.driveRefresh(
                fetchIdToken = { firebaseIdTokenBlocking() },
                attempt = { executeRefreshOnce(context, uid, oldToken, it) },
                store = { s -> storeActivation(context, uid, prefs.getString(KEY_CODE, null) ?: "", s.token, s.expiresAtMillis) }
            )
            when (verdict) {
                is RefreshVerdict.Success -> Pair(verdict.token, false)
                RefreshVerdict.Revoked -> Pair(null, true)
                else -> Pair(null, false)
            }
        } catch (_: Exception) {
            Pair(null, false)
        }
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
    fun validTokenOrRefresh(context: Context): String? {
        val uid = currentUid() ?: return null
        adoptLegacyTokenIfOwned(context, uid)
        val prefs = activationPrefs(context, uid)
        val token = prefs.getString(KEY_TOKEN, null)
        if (token.isNullOrBlank()) return null
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        if (expiresAt == 0L || expiresAt > System.currentTimeMillis() + TOKEN_EXPIRY_SKEW_MS) return token
        val (fresh, revoked) = refreshInternal(context)
        if (revoked) notifyActivationLost(context)
        return fresh
    }

    private fun parseExpiresAt(json: JSONObject): Long {
        // expiresAt may be epoch millis, epoch seconds, or an ISO string.
        if (!json.has("expiresAt") || json.isNull("expiresAt")) return 0L
        return try {
            when (val raw = json.opt("expiresAt")) {
                is Number -> parseEpoch(raw.toLong())
                is String -> parseIso(raw)
                else -> 0L
            }
        } catch (_: Exception) {
            0L
        }
    }

    /** N21: epoch branch — same rule as RestoreResponse.parseEpoch
     * (documented twin: the two files live in different call paths and
     * their ISO fallbacks differ — Instant here, SimpleDateFormat
     * there for minSdk reasons — so the pair stays duplicated by
     * decision, plan §4 N21). */
    private fun parseEpoch(v: Long): Long = when {
        v > EPOCH_MILLIS_THRESHOLD -> v
        v > EPOCH_SECONDS_THRESHOLD -> v * MILLIS_PER_SECOND_L
        else -> v
    }

    /** N21: string branch — numeric strings reuse the epoch rule, the
     * rest is parsed as an ISO-8601 instant. */
    private fun parseIso(raw: String): Long {
        val s = raw.trim()
        return s.toLongOrNull()?.let { parseEpoch(it) } ?: try {
            java.time.Instant.parse(s).toEpochMilli()
        } catch (_: Exception) {
            0L
        }
    }

    // ------------------------------------------------------------------
    // THE switch point: restricted paths -> Worker gateway, free -> Pages.
    // ------------------------------------------------------------------

    /** Relative path under v1/ (leading "v1/" or "/" stripped). */
    fun normalizeRelativePath(path: String): String {
        var p = path.trim().trimStart('/')
        if (p.startsWith("v1/")) p = p.removePrefix("v1/")
        return p
    }

    fun isRestrictedPath(path: String): Boolean {
        val rel = normalizeRelativePath(path)
        if (rel == "library.json") return true
        // The dawrat_sessions index file (1.2.32): restricted exact
        // file on the gateway side too (RESTRICTED_EXACT there).
        if (rel == "dawrat_sessions.json") return true
        return RESTRICTED_PREFIXES.any { rel.startsWith(it) }
    }

    /**
     * True when opening/fetching [path] requires an ACTIVATION
     * (build 1.2.47, the doctor's free-subjects policy): restricted
     * paths are activation-gated EXCEPT the free-bank subjects
     * ([FreeBankSubjects] — القلبية / التوليد / الكلية والشوارد in
     * every bank plus their explanation shards), which any
     * SIGNED-IN student may open and download with no activation.
     * Every consumer that used to ask [isRestrictedPath] to decide
     * "must this student be activated?" asks this instead; the
     * places that classify content for STORAGE (encryption at rest)
     * keep [isRestrictedPath] — free files stay encrypted on the
     * device exactly like the rest of the bank.
     */
    fun requiresActivation(path: String): Boolean {
        val rel = normalizeRelativePath(path)
        return isRestrictedPath(rel) && !FreeBankSubjects.isFreeBankPath(rel)
    }

    private fun encodeRelativePath(rel: String): String =
        rel.split("/").joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }

    /**
     * Pure gateway URL builder (M1, unit-tested).
     *
     * The gateway REJECTS %2F before decoding (encoded-slash smuggling
     * guard), so the `path` query value MUST carry literal '/' separators
     * with only each SEGMENT percent-encoded. OkHttp's
     * `addQueryParameter("path", rel)` encodes '/' as %2F and is therefore
     * unusable here — every restricted path (all contain '/') would be
     * rejected 400. This builder concatenates the encoded segments
     * manually; see WorkerActivationApiUrlTest for the pinned behaviour.
     */
    fun buildGatewayUrl(rel: String): String {
        return "$WORKER_BASE/v1/content?path=${encodeRelativePath(rel)}"
    }

    /**
     * Pure double-encoding guard (M9): after one decode, no segment may
     * still carry '%'. A remaining '%' means the input was double-encoded
     * (%252F -> %2F) or smuggles an encoded byte — reject, never fetch.
     */
    fun validateDecodedPath(decoded: String): Boolean {
        return decoded.split("/").none { it.contains('%') }
    }

    /**
     * Builds the request for a content file given its RAW relative path
     * under v1/ (e.g. "questions/foo.json", "books/x.pdf", "library.json").
     * Restricted paths go to GET {WORKER_BASE}/v1/content?path=... with
     * `Authorization: Bearer <token>`; free paths go directly to Pages.
     * Returns null ONLY when the path is restricted and no usable token
     * exists (expired + refresh failed, or never activated) — callers
     * must then show the activation prompt instead of fetching.
     * Exception (1.2.47): the free-bank subjects ([FreeBankSubjects])
     * fall back to the signed-in student's Firebase ID token when no
     * activation token exists, and return null only when signed out.
     *
     * Call only from a background thread: a restricted fetch with an
     * expired token performs one blocking refresh here.
     *
     * 1.2.70 M5 — DECISION (after reading every caller): the chain
     * stays SYNCHRONOUS and is now fenced with @WorkerThread instead
     * of being converted to suspend. Reason: the call graph is not
     * coroutine-shaped at its edges — GatewayHlsDataSource.open()
     * is a Media3 DataSource callback on a loader thread (it cannot
     * suspend), and WataniRepository's HLS fetchers
     * (hlsFetchText/hlsFetchBytes) are plain blocking functions on
     * IO threads by design. A suspend conversion would still need
     * exactly one runBlocking bridge at the HLS edge, i.e. the same
     * blocking call with extra machinery around it. So:
     * [firebaseIdTokenBlocking] is THE one documented synchronous
     * bridge in the app (time-bounded like googleIdToken), and
     * @WorkerThread on this function, [contentRequestForUrl] and
     * the bridge makes any future main-thread caller a lint error
     * instead of a silent freeze. Verified callers, all background:
     * WataniRepository (inside withContext(Dispatchers.IO) download
     * paths + the blocking HLS fetchers), ExplanationRepository
     * (IO fetch paths), GatewayHlsDataSource (Media3 loader thread).
     */
    @WorkerThread
    fun contentRequest(context: Context, rawRelativePath: String): Request? {
        val rel = normalizeRelativePath(rawRelativePath)
        if (!isRestrictedPath(rel)) {
            return Request.Builder().url("${WataniApi.BASE_URL}${encodeRelativePath(rel)}").build()
        }
        val token = validTokenOrRefresh(context)
        if (token != null) {
            return Request.Builder()
                .url(buildGatewayUrl(rel))
                .header("Authorization", "Bearer $token")
                .build()
        }
        // Free-bank subjects (1.2.47): no activation token — a
        // signed-in student's Firebase ID token is the credential
        // instead. The gateway's /v1/content accepts it ONLY for
        // the FreeBankSubjects paths (its own mirror list); for
        // every other restricted path a missing activation token
        // still returns null here and the caller prompts. A
        // signed-OUT student gets null on free paths too: the free
        // subjects are for registered students, per the order.
        if (FreeBankSubjects.isFreeBankPath(rel)) {
            val idToken = firebaseIdTokenBlocking() ?: return null
            return Request.Builder()
                .url(buildGatewayUrl(rel))
                .header("Authorization", "Bearer $idToken")
                .build()
        }
        return null
    }

    /**
     * Blocking Firebase ID-token read for [contentRequest]'s
     * free-bank branch — 1.2.70 M5: THE single documented
     * synchronous bridge of the request-building path (see the
     * decision note on [contentRequest]); do not add another
     * runBlocking to this path. (contentRequest is a
     * background-thread API; its restricted branch already blocks
     * on a token refresh.)
     * Time-bounded exactly like the suspending [googleIdToken]
     * (hotfix 1.2.34): a stalled refresh returns null and the
     * caller degrades to the sign-in/activation prompt at once.
     */
    @WorkerThread
    private fun firebaseIdTokenBlocking(): String? {
        return try {
            val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                ?: return null
            kotlinx.coroutines.runBlocking { googleIdToken(user) }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Same switch point for absolute content URLs (e.g. LibraryItem.fileUrl
     * values such as https://<content-host>/v1/books/...).
     * Pages /v1/ URLs are mapped to their relative path and routed above;
     * any other host is fetched directly, unchanged.
     *
     * @throws IllegalArgumentException with an Arabic message when the
     * URL is malformed: encoded slashes/backslashes in any RAW segment
     * (detector b7 — decoding first would turn %2F into a real
     * separator and build a gateway URL for a DIFFERENT file), or when
     * the decoded path still carries '%' in any segment (M9
     * double-encoding guard). Callers must NOT turn this into an
     * activation prompt: it is a malformed URL, not a missing token.
     */
    @WorkerThread
    fun contentRequestForUrl(context: Context, absoluteUrl: String): Request? {
        if (!absoluteUrl.startsWith(WataniApi.BASE_URL)) {
            return Request.Builder().url(absoluteUrl).build()
        }
        val remainder = absoluteUrl.removePrefix(WataniApi.BASE_URL)
        // Detector fix (b7): reject encoded separators BEFORE decoding.
        if (remainder.split("/").any {
                it.contains("%2F", ignoreCase = true) || it.contains("%5C", ignoreCase = true)
            }) {
            throw IllegalArgumentException("رابط المحتوى غير صالح")
        }
        val decoded = try {
            URLDecoder.decode(remainder.replace("+", "%2B"), "UTF-8")
        } catch (_: Exception) {
            remainder
        }
        if (!validateDecodedPath(decoded)) {
            throw IllegalArgumentException("رابط المحتوى غير صالح")
        }
        return contentRequest(context, decoded)
    }

    /**
     * نتيجة نداء Worker برمز Google ID (للمسارات غير المقيدة بالتفعيل:
     * الصدارة والملف الشخصي وتثبيت النقاط).
     * code: كما رد الخادم (200/401/403/...)؛ -1 عند غياب الرمز (جلسة منتهية)؛
     * -2 عند فشل الشبكة قبل الرد. المستدعي يميّز الحالات ولا يطويها بخطأ عام.
     */
    data class WorkerIdResult(val code: Int, val body: String?)

    // Hotfix 1.2.34: the token fetch is time-bounded. An expired cached
    // token forces a network refresh inside getIdToken(); on throttled
    // routes that refresh can stall for minutes, and the unbounded
    // await() froze a caller forever (incident 2026-11-20).
    // A timeout returns null and the caller degrades immediately.
    private suspend fun googleIdToken(user: FirebaseUser): String? =
        withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            try {
                user.getIdToken(false).await().token
            } catch (_: Exception) {
                null
            }
        }

    suspend fun getFromWorker(user: FirebaseUser, path: String): WorkerIdResult = withContext(Dispatchers.IO) {
        val token = googleIdToken(user) ?: return@withContext WorkerIdResult(-1, null)
        try {
            val request = Request.Builder()
                .url("$WORKER_BASE$path")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                WorkerIdResult(response.code, response.body?.string())
            }
        } catch (_: Exception) {
            WorkerIdResult(WORKER_RESULT_NETWORK_ERROR, null)
        }
    }

    suspend fun putToWorker(user: FirebaseUser, path: String, json: JSONObject): WorkerIdResult = withContext(Dispatchers.IO) {
        val token = googleIdToken(user) ?: return@withContext WorkerIdResult(-1, null)
        try {
            val request = Request.Builder()
                .url("$WORKER_BASE$path")
                .header("Authorization", "Bearer $token")
                .put(json.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                WorkerIdResult(response.code, response.body?.string())
            }
        } catch (_: Exception) {
            WorkerIdResult(WORKER_RESULT_NETWORK_ERROR, null)
        }
    }

    suspend fun deleteFromWorker(user: FirebaseUser, path: String): WorkerIdResult = withContext(Dispatchers.IO) {
        val token = googleIdToken(user) ?: return@withContext WorkerIdResult(-1, null)
        try {
            val request = Request.Builder()
                .url("$WORKER_BASE$path")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            client.newCall(request).execute().use { response ->
                WorkerIdResult(response.code, response.body?.string())
            }
        } catch (_: Exception) {
            WorkerIdResult(WORKER_RESULT_NETWORK_ERROR, null)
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
    fun fetchExamDateAsync(onResult: (String?) -> Unit) {
        try {
            val request = Request.Builder()
                .url("$WORKER_BASE/v1/config/exam-date")
                .get()
                .build()
            client.newCall(request).enqueue(object : okhttp3.Callback {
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
    fun fetchContactLinksAsync(onResult: (Map<String, String>?) -> Unit) {
        try {
            val request = Request.Builder()
                .url("$WORKER_BASE/v1/config/contact-links")
                .get()
                .build()
            client.newCall(request).enqueue(object : okhttp3.Callback {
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
    fun fetchMinVersionAsync(onResult: (Int?) -> Unit) {
        try {
            val request = Request.Builder()
                .url("$WORKER_BASE/v1/config")
                .get()
                .build()
            client.newCall(request).enqueue(object : okhttp3.Callback {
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

    suspend fun postToWorker(user: FirebaseUser, path: String, json: JSONObject): WorkerIdResult = withContext(Dispatchers.IO) {
        val token = googleIdToken(user) ?: return@withContext WorkerIdResult(-1, null)
        try {
            val request = Request.Builder()
                .url("$WORKER_BASE$path")
                .header("Authorization", "Bearer $token")
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                WorkerIdResult(response.code, response.body?.string())
            }
        } catch (_: Exception) {
            WorkerIdResult(WORKER_RESULT_NETWORK_ERROR, null)
        }
    }
}
