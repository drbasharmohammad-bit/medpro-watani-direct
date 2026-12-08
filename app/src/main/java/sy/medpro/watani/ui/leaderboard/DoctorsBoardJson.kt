package sy.medpro.watani.ui.leaderboard

import com.squareup.moshi.Types
import sy.medpro.watani.security.NetworkFactory

// 1.2.78 — قراءة JSON الدفاعية للّوحة، منقولة من DoctorsBoardLogic.kt
// (بوابة detekt: سقف 11 دالة للملف — بلغ الملف 14 دالة بعد إضافة
// هذه المساعدات). نفس الحزمة، فتبقى مكشوفة لمنطق اللوحة دون
// أي تغيير في السلوك. المحول عبر plainMoshi (محولات مدمجة
// فقط، بلا انعكاس) فيبقى التحليل صالحًا لاختبارات JVM.

/** محول Moshi لجسم اللوحة (خريطة عامة؛ الأعداد تعود Double). */
internal val boardJsonAdapter = NetworkFactory.plainMoshi.adapter<Map<String, Any>>(
    Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
)

/** قراءة دفاعية لقيمة JSON (كما optInt/optLong/optBoolean): أعداد أو نصوص رقمية. */
internal fun Any?.asInt(default: Int): Int = when (this) {
    is Number -> toInt()
    is String -> toIntOrNull() ?: default
    else -> default
}

internal fun Any?.asLong(default: Long): Long = when (this) {
    is Number -> toLong()
    is String -> toLongOrNull() ?: default
    else -> default
}

internal fun Any?.asBool(default: Boolean): Boolean = when (this) {
    is Boolean -> this
    is String -> equals("true", ignoreCase = true)
    else -> default
}

/** نقاط فريق من كائن متداخل {"points": N}؛ 0 عند غيابه أو تلفه. */
internal fun Map<String, Any>.nestedPoints(key: String): Int {
    val nested = this[key] as? Map<*, *> ?: return 0
    return nested["points"].asInt(0)
}
