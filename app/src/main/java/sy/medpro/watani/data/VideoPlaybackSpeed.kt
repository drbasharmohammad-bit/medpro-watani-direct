package sy.medpro.watani.data

import android.content.Context

/**
 * سرعة تشغيل الفيديو (1.2.82، إصلاح 6): لم يكن للمشغّل أي ضبط
 * سرعة — كل محاضرة تُشاهد بسرعة واحدة فقط. السرعة اختيار واحد
 * لكل التطبيق (تُحفظ جهازيًا وتُطبَّق على كل فيديو يُفتح)،
 * والتبديل يدور بين السرعات الست بالترتيب.
 */

/** سرعات التشغيل المتاحة (منطق صافٍ — يُختبر وحدويًا). */
object VideoPlaybackSpeedMath {

    /** كل سرعة مسماة (قاعدة MagicNumber في detekt). */
    private const val SPEED_HALF: Float = 0.5f
    private const val SPEED_THREE_QUARTERS: Float = 0.75f
    private const val SPEED_FIVE_QUARTERS: Float = 1.25f
    private const val SPEED_ONE_AND_HALF: Float = 1.5f
    private const val SPEED_DOUBLE: Float = 2f

    /** السرعات بالترتيب: من نصف السرعة إلى ضعفها. */
    val SPEEDS: List<Float> = listOf(
        SPEED_HALF, SPEED_THREE_QUARTERS, DEFAULT_SPEED,
        SPEED_FIVE_QUARTERS, SPEED_ONE_AND_HALF, SPEED_DOUBLE
    )

    /** السرعة العادية. */
    const val DEFAULT_SPEED: Float = 1f

    /** أقرب سرعة متاحة لقيمة مخزّنة (قيمة غريبة من نسخة أقدم
     * تُقرَّب ولا تُرمى) — والافتراضي عند غياب أي قيمة. */
    fun validate(speed: Float): Float =
        SPEEDS.minByOrNull { kotlin.math.abs(it - speed) } ?: DEFAULT_SPEED

    /** السرعة التالية بالدوران: بعد 2× تعود إلى 0.5×. */
    fun next(current: Float): Float {
        val valid = validate(current)
        val idx = SPEEDS.indexOf(valid)
        return SPEEDS[(idx + 1) % SPEEDS.size]
    }

    /** نص زر السرعة كما يظهر في المشغّل (مثال: «1.25×»). */
    fun label(speed: Float): String {
        val valid = validate(speed)
        val text = if (valid == valid.toInt().toFloat()) valid.toInt().toString()
        else valid.toString()
        return "${text}×"
    }
}

/** مخزن السرعة الجهازي (SharedPreferences واحدة لكل الجهاز). */
object VideoPlaybackSpeedStore {

    private const val PREFS_NAME = "watani_video_playback"
    private const val KEY_SPEED = "playback_speed"

    fun speed(context: Context): Float {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_SPEED, VideoPlaybackSpeedMath.DEFAULT_SPEED)
        return VideoPlaybackSpeedMath.validate(raw)
    }

    fun setSpeed(context: Context, speed: Float) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putFloat(KEY_SPEED, VideoPlaybackSpeedMath.validate(speed))
            .apply()
    }
}
