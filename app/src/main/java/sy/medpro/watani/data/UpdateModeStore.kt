package sy.medpro.watani.data

import android.content.Context
import org.json.JSONObject

/**
 * مفتاح الإجبار/الاختياري من السيرفر (أمر المالك 2026-12-28):
 * تحديث التطبيق وتحديث البيانات كلٌّ بمفتاحه من GET /v1/config
 * (`appUpdateMode` / `dataUpdateMode`: "optional" | "forced").
 * الافتراضي اختياري دائماً: غياب الحقل أو فشل الجلب أو انقطاع
 * السيرفر يعني الطالب يكمل على نسخته المنزلة ولا يوقف أبداً.
 * الإجبار لا يحدث إلا بقيمة "forced" صريحة من السيرفر.
 */
object UpdateModeStore {
    private const val PREFS_NAME = "update_modes"
    private const val KEY_APP_FORCED = "app_forced"
    private const val KEY_DATA_FORCED = "data_forced"

    @Volatile private var appForcedCache: Boolean = false
    @Volatile private var dataForcedCache: Boolean = false

    fun isAppForced(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_APP_FORCED, false)

    fun isDataForced(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DATA_FORCED, false)

    /** حكم سريع بلا سياق لأسطح العرض؛ الافتراضي اختياري. */
    fun isDataForcedNow(): Boolean = dataForcedCache

    fun updateFromConfig(context: Context, config: JSONObject?) {
        if (config == null) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val edit = prefs.edit()
        if (config.has("appUpdateMode")) {
            val forced = config.optString("appUpdateMode") == "forced"
            edit.putBoolean(KEY_APP_FORCED, forced)
            appForcedCache = forced
        }
        if (config.has("dataUpdateMode")) {
            val forced = config.optString("dataUpdateMode") == "forced"
            edit.putBoolean(KEY_DATA_FORCED, forced)
            dataForcedCache = forced
        }
        edit.apply()
    }
}
