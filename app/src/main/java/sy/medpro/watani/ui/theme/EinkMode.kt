@file:Suppress("MagicNumber") // definition site: the colour values below ARE the mode

package sy.medpro.watani.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

/**
 * «الحبر الإلكتروني» (1.2.83، بأمر المالك): وضع رابع لحماية العين
 * على طريقة التابلتات الحديثة وقارئات الحبر الملونة (Kaleido):
 * ليست أبيض وأسود جامدًا، بل ألوان باستيل باهتة ناعمة تبقى
 * مميزة بهدوء — الأخضر يبقى أخضر باهتًا والذهبي باهتًا — فوق
 * خلفية ورقية دافئة (أوف-وايت لا بياض ساطع) ونص داكن ناعم لا
 * أسود قاسٍ، مع تقليل الضوء الأزرق بإزاحة دافئة خفيفة (من
 * حرارة الشاشة المعتادة ~6500K نحو نطاق الراحة 4100–4500K)
 * وحركات هادئة مخففة.
 *
 * التنفيذ طبقتان فوق الثيم الحالي لا بديل عنه:
 * 1) مخطط ألوان ورقي ([EinkColorScheme] في Theme.kt) يحل محل
 *    مخطط الثيم ما دام الوضع مفعّلًا — فيصل حتى للنوافذ
 *    المنفصلة (الحوار) التي لا يبلغها الفلتر.
 * 2) فلتر ألوان واحد على جذر التطبيق ([EinkFilterHost]) يخفّض
 *    تشبع كل ما يُرسم — صور وشارات وأزرار وشريط سفلي ودرج —
 *    ويدفئه، فلا تبقى ألوان صارخة من أي مصدر.
 *
 * الثيم السابق لا يُمسّ أبدًا: «theme_mode» يبقى كما هو، والوضع
 * مفتاح مستقل «eink_mode_enabled»؛ إطفاؤه يرجع بالطالب إلى
 * ثيمه المحفوظ (فاتح/ليلي/بناتي) كما كان تمامًا.
 */

/** مفتاح الحفظ في watani_settings (نفس ملف الثيم وراحة العينين). */
internal const val EINK_PREF_KEY = "eink_mode_enabled"
private const val EINK_PREFS_NAME = "watani_settings"

/** عنوان الصف في الدرج — مفتاحه بجانب «راحة العينين» و«الوضع الليلي». */
internal const val EINK_TITLE = "الحبر الإلكتروني"

/** مدة التلاشي الهادئ للانتقالات في هذا الوضع (بلا انزلاق). */
internal const val EINK_FADE_MS = 120

// قيم الفلتر: تشبع منخفض جدًا (يبقى 40% فقط — باستيل Kaleido)،
// دفء خفيف (الأخضر ×0.97 والأزرق ×0.89 — تقليل ضوء أزرق دون
// اصفرار)، وتباين مضغوط بلطف (×0.98 مع رفع بسيط للأسود) حتى
// لا يبقى بياض ساطع ولا سواد قاسٍ.
internal const val EINK_SATURATION = 0.40f
internal const val EINK_WARM_GREEN = 0.97f
internal const val EINK_WARM_BLUE = 0.89f
internal const val EINK_CONTRAST_SCALE = 0.98f
internal const val EINK_CONTRAST_OFFSET = 2.55f // 1% من 255

// ألوان الورق والحبر (قبل الفلتر؛ الفلتر يدفئها قليلًا فوق ذلك):
// خلفية أوف-وايت دافئة، سطح أفتح بدرجة، حبر داكن ناعم بتباين
// ورقي مريح (~11:1، قريب من تباين الحبر الملون ~10:1)، وألوان
// مميزة هادئة (عنابي باهت، ذهبي باهت، أخضر مريمي باهت).
val EinkPaperBackground = Color(0xFFF6F2EA)
val EinkPaperSurface = Color(0xFFFCFAF5)
val EinkPaperSurfaceVariant = Color(0xFFECE5D8)
val EinkInk = Color(0xFF35312C)
val EinkInkSoft = Color(0xFF6F695F)
val EinkPrimary = Color(0xFF7C4B4B)
val EinkPrimaryContainer = Color(0xFFE8DCD2)
val EinkOnPrimaryContainer = Color(0xFF4A3833)
val EinkSecondary = Color(0xFF8A7A52)
val EinkTertiary = Color(0xFF6E7F6A)
val EinkOutline = Color(0xFFC9BFAE)
val EinkError = Color(0xFFA85A52)

/** مصفوفة ألوان الوضع (4×5): تشبع ثم دفء ثم تباين ناعم. نقية ومختبَرة. */
internal fun einkColorMatrixValues(): FloatArray {
    val s = EINK_SATURATION
    val inv = 1f - s
    val lr = 0.2126f
    val lg = 0.7152f
    val lb = 0.0722f
    val warm = floatArrayOf(1f, EINK_WARM_GREEN, EINK_WARM_BLUE)
    val luma = floatArrayOf(lr, lg, lb)
    val values = FloatArray(20)
    for (row in 0..2) {
        for (col in 0..2) {
            val sat = luma[col] * inv + if (col == row) s else 0f
            values[row * 5 + col] = warm[row] * sat * EINK_CONTRAST_SCALE
        }
        values[row * 5 + 4] = warm[row] * EINK_CONTRAST_OFFSET
    }
    values[18] = 1f
    return values
}

/** تطبيق مصفوفة الوضع على لون RGB (0–255) — للاختبارات والتحقق. */
internal fun applyEinkToRgb(red: Float, green: Float, blue: Float): FloatArray {
    val m = einkColorMatrixValues()
    val input = floatArrayOf(red, green, blue)
    return FloatArray(3) { row ->
        val sum = m[row * 5] * input[0] + m[row * 5 + 1] * input[1] +
            m[row * 5 + 2] * input[2] + m[row * 5 + 4]
        sum.coerceIn(0f, 255f)
    }
}

/** المظهر الفعّال بعد تركيب الوضع فوق الثيم المحفوظ. */
internal data class EinkAppearance(
    val einkEnabled: Boolean,
    val themeMode: ThemeMode,
    val effectiveDark: Boolean,
    val effectiveGirl: Boolean
)

/** تركيب الوضع فوق الثيم: مفعّلًا يلغي الليلي والبناتي بصريًا
 *  دون مسّ حفظهما؛ مطفأً يعود كل شيء كما كان. */
internal fun resolveEinkAppearance(einkEnabled: Boolean, themeMode: ThemeMode): EinkAppearance =
    EinkAppearance(
        einkEnabled = einkEnabled,
        themeMode = themeMode,
        effectiveDark = !einkEnabled && themeMode == ThemeMode.DARK,
        effectiveGirl = !einkEnabled && themeMode == ThemeMode.GIRL
    )

/** تبديل الوضع: ينقلب المفتاح وحده والثيم السابق يبقى محفوظًا. */
internal fun toggleEink(einkEnabled: Boolean, themeMode: ThemeMode): Pair<Boolean, ThemeMode> =
    Pair(!einkEnabled, themeMode)

/** مصدر الحقيقة الوحيد لمفتاح الوضع (نفس نمط EyeProtectionPrefs). */
internal object EinkPrefs {
    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(EINK_PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(EINK_PREF_KEY, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(EINK_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(EINK_PREF_KEY, enabled)
            .apply()
    }
}

/** قيمة المفتاح الحية: تُقرأ عند الفتح وتُعاد قراءتها عند كل كتابة،
 *  فيصل التبديل من الدرج إلى التطبيق كله فورًا ويبقى بعد إعادة التشغيل. */
@Composable
internal fun rememberEinkEnabled(): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(EinkPrefs.isEnabled(context)) }
    DisposableEffect(context) {
        val prefs = context.getSharedPreferences(EINK_PREFS_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == EINK_PREF_KEY) {
                enabled = EinkPrefs.isEnabled(context)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }
    return enabled
}

/** هل وضع الحبر الإلكتروني مفعّل الآن؟ (يوفّره [WataniTheme]). */
val LocalWataniEink = staticCompositionLocalOf { false }

@Composable
fun wataniEinkTheme(): Boolean = LocalWataniEink.current

/**
 * فلتر الوضع على جذر التطبيق: طبقة رسم واحدة بمصفوفة الألوان
 * تغطي المحتوى والدرج والشريطين والصور والشارات معًا — لا
 * شاشة شاشة. مطفأً لا طبقة أصلًا (صفر كلفة على الثيمات الأخرى).
 */
@Composable
internal fun EinkFilterHost(enabled: Boolean, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val filter = remember {
        ColorFilter.colorMatrix(ColorMatrix(einkColorMatrixValues()))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                colorFilter = filter
                compositingStrategy = CompositingStrategy.Offscreen
            }
    ) {
        content()
    }
}
