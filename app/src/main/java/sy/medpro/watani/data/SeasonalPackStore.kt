package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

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
 * nothing but the look (the default renders instead).
 */
object SeasonalPackStore {

    private const val PREFS_NAME = "seasonal_pack"
    private const val KEY_PACK = "pack_json"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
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
        if (pack == null) cache(context).clear()
    }

    /** The look to render right now: stored pack + asset cache,
     * decided by the pure [SeasonalAppearancePolicy]. */
    fun appearance(
        context: Context,
        nowMs: Long = System.currentTimeMillis()
    ): SeasonalAppearance {
        val cache = cache(context)
        return SeasonalAppearancePolicy.resolve(
            pack = currentPack(context),
            nowMs = nowMs,
            animationFile = cache.animationFile(),
            imageFile = cache.imageFile()
        )
    }

    /**
     * Downloads the stored pack's assets once (background, from
     * [AppVersionGate.refreshFromServer]'s coroutine). Runs when
     * the pack is enabled and its window has not ended yet — so
     * a season starting tomorrow is already cached tonight.
     * Never throws: any failure simply keeps the default look.
     */
    suspend fun refreshAssets(context: Context) {
        try {
            val pack = currentPack(context) ?: return
            if (!pack.enabled || pack.endMs < System.currentTimeMillis()) return
            withContext(Dispatchers.IO) {
                cache(context).ensure(pack)
            }
        } catch (_: Exception) {
            // Appearance only — a failed prefetch is invisible.
        }
    }

    private fun cache(context: Context): SeasonalAssetCache =
        SeasonalAssetCache(File(context.filesDir, "seasonal")) { url ->
            fetchBytes(url)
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
