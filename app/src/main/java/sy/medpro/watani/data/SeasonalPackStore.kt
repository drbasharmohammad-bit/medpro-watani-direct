package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File

/**
 * Persistence + production wiring for the seasonal pack
 * (1.2.68), following the repo's store pattern
 * ([SectionSwitchStore]): the last pack the gateway served is
 * kept in plain SharedPreferences, read synchronously wherever
 * the look is composed, and refreshed in the background by the
 * same GET /v1/config fetch that carries minVersion
 * ([AppVersionGate.refreshFromServer]).
 *
 * Entry contract: composing the intro or Home reads
 * [appearance] — stored pack + on-disk cache only, NO network,
 * NO waiting. Asset downloads happen exclusively inside
 * [refreshAssets], off the entry path; their failure changes
 * nothing but the look (the default renders instead). Each
 * dated entry caches into its OWN directory (named by the
 * entry's fingerprint key), so the four Liberation days never
 * overwrite one another and a day whose turn comes tomorrow is
 * already on disk tonight.
 */
object SeasonalPackStore {

    private const val PREFS_NAME = "seasonal_pack"
    private const val KEY_PACK = "pack_json"

    // D12/C7: the factory BACKGROUND profile — the same 15/20
    // shape, now WITH the SPKI pinning this client never had (the
    // plan's pinning unification for the seasonal client).
    private val httpClient: OkHttpClient by lazy {
        sy.medpro.watani.security.NetworkFactory.client(
            sy.medpro.watani.security.NetworkFactory.Profile.BACKGROUND
        )
    }

    /** The last pack the gateway served (null = none stored). */
    fun currentPack(context: Context): SeasonalPack? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PACK, null) ?: return null
        return try {
            SeasonalPack.fromJson(JSONObject(raw))
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Learns from one GET /v1/config body: when the body CARRIES
     * the `seasonalPack` field it replaces the stored pack (a
     * JSON null clears it — the owner switched the season off at
     * the gateway); when the field is absent entirely (older
     * gateway, failed fetch) the stored pack is left untouched.
     */
    fun updateFromConfig(context: Context, config: JSONObject?) {
        if (config == null || !config.has("seasonalPack")) return
        val pack = SeasonalPack.parse(config)
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (pack == null) {
            editor.remove(KEY_PACK)
        } else {
            editor.putString(KEY_PACK, pack.toJson().toString())
        }
        editor.apply()
        if (pack == null) clearAllCaches(context)
    }

    /** The look to render right now: the stored pack's active
     * entry + its own cache, decided by the pure
     * [SeasonalAppearancePolicy]. */
    fun appearance(
        context: Context,
        nowMs: Long = System.currentTimeMillis()
    ): SeasonalAppearance {
        val pack = currentPack(context)
        val entry = pack?.activeEntry(nowMs)
        val cache = entry?.let { cacheFor(context, it) }
        return SeasonalAppearancePolicy.resolve(
            pack = pack,
            nowMs = nowMs,
            animationFile = cache?.animationFile(),
            // 1.2.70 S2: the duration stored at cache time (a tiny
            // sidecar read — no Lottie parse on this path).
            storedAnimationDurationMs = cache?.storedAnimationDurationMs()
        )
    }

    /**
     * Downloads every upcoming entry's assets once (background,
     * from [AppVersionGate.refreshFromServer]'s coroutine): any
     * entry whose window has not ended yet — so a day starting
     * tomorrow is cached tonight. Never throws: a failed
     * prefetch is invisible (the default look renders instead).
     */
    suspend fun refreshAssets(context: Context) {
        try {
            val pack = currentPack(context) ?: return
            if (!pack.enabled) return
            val now = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                for (entry in pack.entries) {
                    if (entry.endMs >= now) {
                        cacheFor(context, entry).ensure(entry)
                    }
                }
            }
        } catch (_: Exception) {
            // Appearance only — a failed prefetch is invisible.
        }
    }

    private fun cacheFor(context: Context, entry: SeasonalEntry): SeasonalAssetCache =
        SeasonalAssetCache(
            File(File(context.filesDir, "seasonal"), entry.cacheKey())
        ) { url -> fetchBytes(url) }

    private fun clearAllCaches(context: Context) {
        try {
            File(context.filesDir, "seasonal").deleteRecursively()
        } catch (_: Exception) {
            // A cache that cannot be cleared is never read for a
            // pack that is gone — the store stops asking.
        }
    }

    /** One plain public-https GET (the owner pastes asset URLs
     * hosted on the content site; no gateway, no credentials —
     * these are decoration files, not content). */
    private fun fetchBytes(url: String): ByteArray? {
        return try {
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.bytes()
            }
        } catch (_: Exception) {
            null
        }
    }
}
