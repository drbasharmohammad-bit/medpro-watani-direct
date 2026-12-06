package sy.medpro.watani.data

import android.content.Context
import android.util.Log
import com.squareup.moshi.Types

/**
 * 1.2.70 C4: THE one reader for bundled content that used to be
 * Kotlin source — medical content (ER case waves, calculator
 * specs) now lives as JSON in assets, in the SAME DTO shapes the
 * code always used, and this object is the single conversion
 * point: asset name → Moshi (the shared NetworkFactory instance)
 * → typed list, memoized per process. A content typo fix from
 * here on is a data publish, not an APK rebuild.
 *
 * Failure contract: a missing/corrupt asset yields an empty list
 * (the sections render their decided empty states) — bundled
 * content must never crash a screen.
 */
object BundledJsonContent {

    private val moshi = sy.medpro.watani.security.NetworkFactory.moshi

    private val cache = mutableMapOf<String, List<*>>()

    // 1.2.74: the catch stays broad on purpose - Moshi parsing +
    // asset IO throw several exception types (JsonDataException,
    // IOException, ...); narrowing it would let a new failure mode
    // crash the screen instead of logging. The failure is logged,
    // never swallowed.
    @Suppress("UNCHECKED_CAST", "TooGenericExceptionCaught")
    fun <T> loadList(context: Context, assetName: String, elementClass: Class<T>): List<T> {
        synchronized(cache) {
            (cache[assetName] as? List<T>)?.let { return it }
        }
        val parsed: List<T> = try {
            val text = context.applicationContext.assets.open(assetName)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            val type = Types.newParameterizedType(List::class.java, elementClass)
            moshi.adapter<List<T>>(type).fromJson(text).orEmpty()
        } catch (e: Exception) {
            // 1.2.74: never swallow silently again — a failed bundled
            // asset used to empty whole screens (calculators /
            // algorithms / DOC) with no trace. Log.w survives the
            // release log strip (only d/v are removed).
            Log.w("BundledJsonContent", "Failed to load bundled asset $assetName", e)
            emptyList()
        }
        synchronized(cache) { cache[assetName] = parsed }
        return parsed
    }
}
