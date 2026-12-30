package sy.medpro.watani.ui.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import sy.medpro.watani.R
import sy.medpro.watani.data.CountdownMath
import kotlin.math.ceil

/**
 * ويدجت «رفيق ميد برو» (المتوسط والكبير): عدّاد الوطني، حلقة
 * هدف اليوم بنسبة حقيقية، بطاقات مراجعة مستحقة (FSRS)، أخطاء
 * تنتظر، وزرّا «سؤال سريع» و«تركيز 25 دقيقة» يفتح كلٌّ منهما
 * شاشته عبر [WidgetRouter].
 *
 * السطح: عند الخلفية السادة ورقي فاتح أو ليلي داكن حسب وضع
 * الهاتف (uiMode) تلقائيًا؛ وعند اختيار صورة معلم تبقى الصورة
 * بطبقة دمجها ونصوص عاجية/ذهبية فوقها — خيارات الخلفية
 * الحالية محفوظة كما هي.
 *
 * الخط: RemoteViews لا يقبل خطًا مخصصًا، فالنصوص المهمة
 * (الاسم، العدّاد، أرقام الإحصاءات، الزرّان، نسبة الحلقة)
 * مرسومة Bitmap بخط الثمانية من موارد التطبيق. بجانب كل صورة
 * TextView احتياطي بخط النظام يظهر إن تعذّر الرسم، فلا يختفي
 * نص أبدًا. الشعار كما هو بلا أي تغيير.
 */

/** سطح الويدجت الفعلي بعد حسم الخلفية ووضع الهاتف. */
enum class RafiqSurface { PAPER, NIGHT, PHOTO }

/** منطق الرفيق الصافي (يُختبر وحدويًا). */
@Suppress("TooManyFunctions") // 1.2.114 widget math: greeting/streak/week/focus
object RafiqWidgetMath {
    private const val SECONDS_PER_MINUTE = 60

    private const val PLURAL_DAYS_MIN = 3L
    private const val PLURAL_DAYS_MAX = 10L

    /** السطح: صورة مختارة تتقدم، وإلا ورقي/ليلي حسب وضع الهاتف. */
    fun surfaceFor(hasPhoto: Boolean, nightMode: Boolean): RafiqSurface = when {
        hasPhoto -> RafiqSurface.PHOTO
        nightMode -> RafiqSurface.NIGHT
        else -> RafiqSurface.PAPER
    }

    /** رقم العدّاد كما يُعرض (يوم الامتحان نفسه كلمة لا صفر). */
    fun daysNumberText(days: Long): String = when {
        days <= 0L -> "اليوم"
        days == 1L -> "يوم واحد"
        days == 2L -> "يومان"
        else -> days.toString()
    }

    /** وحدة العدّاد بصياغة عربية سليمة لكل عدد. */
    fun daysUnitText(days: Long): String = when {
        days <= 2L -> ""
        days in PLURAL_DAYS_MIN..PLURAL_DAYS_MAX -> "أيام"
        else -> "يومًا"
    }

    /** نص العدّاد الكامل المرسوم بخط الثمانية. */
    fun daysLabel(days: Long): String {
        val unit = daysUnitText(days)
        return if (unit.isEmpty()) daysNumberText(days) else "${daysNumberText(days)} $unit"
    }

    /** رقم إحصاء: قيمة حقيقية، أو شرطة عند تعذّر قراءة المصدر. */
    fun statText(value: Int?): String = value?.toString() ?: "—"

    /** إحصاء سؤال اليوم: منجز/هدف، أو المنجز وحده بلا هدف مضبوط. */
    fun questionsStatText(doneToday: Int, target: Int?): String =
        if (target == null) doneToday.toString() else "$doneToday/$target"

    /** نسبة هدف اليوم الحقيقية 0..100 (صفر بلا هدف مضبوط). */
    fun goalPercent(doneToday: Int, target: Int?): Int =
        if (target == null) 0 else CountdownMath.progressPercent(doneToday, target)

    private const val WEEK_DAYS = 7
    private const val NOON_HOUR = 12

    /** تحية الوقت + اسم الطبيب كما بالرئيسية (د. الاسم). */
    fun greetingText(prefixedName: String?, hourOfDay: Int): String {
        val greeting = if (hourOfDay < NOON_HOUR) "صباح الخير" else "مساء الخير"
        return if (prefixedName.isNullOrBlank()) {
            "مرحباً بك زميلي الطبيب"
        } else {
            "$greeting، $prefixedName"
        }
    }

    /**
     * سلسلة الالتزام الحقيقية: أيام متتالية فيها نشاط، تنتهي
     * اليوم أو أمس (اليوم لم ينتهِ بعد فلا تنكسر السلسلة صباحاً).
     */
    fun streakDays(activity: Map<String, Int>, today: java.time.LocalDate): Int {
        var cursor = if ((activity[today.toString()] ?: 0) > 0) {
            today
        } else {
            today.minusDays(1)
        }
        var streak = 0
        while ((activity[cursor.toString()] ?: 0) > 0) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    /** نشاط آخر 7 أيام (الأقدم أولاً، اليوم آخراً) بأعداد حقيقية. */
    fun weekActivity(activity: Map<String, Int>, today: java.time.LocalDate): List<Int> =
        (WEEK_DAYS - 1 downTo 0).map { offset ->
            activity[today.minusDays(offset.toLong()).toString()] ?: 0
        }

    /** سطر السلسلة والأسبوع: نقاط الأيام النشطة ومجموع أسئلته. */
    fun streakWeekText(streak: Int, week: List<Int>): String {
        val dots = week.joinToString("") { if (it > 0) "●" else "○" }
        val streakText = when (streak) {
            0 -> "ابدأ سلسلتك اليوم"
            1 -> "سلسلة يوم واحد"
            2 -> "سلسلة يومين"
            else -> "سلسلة $streak أيام"
        }
        return "$streakText · أسبوعك $dots ${week.sum()} سؤالاً"
    }

    /** نص زر التركيز بحالته الحية (جارٍ/استراحة/متوقف/خامل). */
    fun focusButtonText(running: Boolean, breakPhase: Boolean, idle: Boolean, timeLeftSec: Int): String {
        val clock = "%02d:%02d".format(
            java.util.Locale.ROOT, timeLeftSec / SECONDS_PER_MINUTE, timeLeftSec % SECONDS_PER_MINUTE
        )
        return when {
            idle -> "تركيز 25 دقيقة"
            running && breakPhase -> "استراحة $clock"
            running -> "تركيز جارٍ $clock"
            breakPhase -> "استراحة متوقفة $clock"
            else -> "تركيز متوقف $clock"
        }
    }
}

/** لوحة ألوان سطح واحد — كل نصوص الويدجت تُلوَّن منها برمجيًا. */
internal data class RafiqPalette(
    val ink: Int,
    val muted: Int,
    val accent: Int,
    val divider: Int,
    val separator: Int,
    val ringTrack: Int,
    val ringArc: Int,
    val rootBgRes: Int,
    val fillBtnBgRes: Int,
    val fillBtnText: Int,
    val ghostBtnBgRes: Int,
    val ghostBtnText: Int,
    val chipBgRes: Int,
    val chronoText: Int,
    val panelBgRes: Int,
    val goalDone: Int,
    val goalPending: Int
)

internal object RafiqPalettes {

    val PAPER = RafiqPalette(
        ink = 0xFF2E201D.toInt(), muted = 0xFF8A7466.toInt(), accent = 0xFF4A1C28.toInt(),
        divider = 0xFFD8C4A2.toInt(), separator = 0xFFE3D5BC.toInt(),
        ringTrack = 0xFFE7DAC2.toInt(), ringArc = 0xFFA97E3F.toInt(),
        rootBgRes = R.drawable.widget_rafiq_paper,
        fillBtnBgRes = R.drawable.widget_rafiq_btn_fill_light, fillBtnText = 0xFFF7ECDC.toInt(),
        ghostBtnBgRes = R.drawable.widget_rafiq_btn_ghost_light, ghostBtnText = 0xFF5C4038.toInt(),
        chipBgRes = R.drawable.widget_rafiq_chip_light, chronoText = 0xFF4A1C28.toInt(),
        panelBgRes = R.drawable.widget_rafiq_panel_light,
        goalDone = 0xFFA97E3F.toInt(), goalPending = 0xFF2E201D.toInt()
    )

    val NIGHT = RafiqPalette(
        ink = 0xFFF4EAD9.toInt(), muted = 0xFFB39A86.toInt(), accent = 0xFFF8EFDD.toInt(),
        divider = 0xFF5A4636.toInt(), separator = 0xFF4A3540.toInt(),
        ringTrack = 0xFF4A3A34.toInt(), ringArc = 0xFFD8B878.toInt(),
        rootBgRes = R.drawable.widget_rafiq_night,
        fillBtnBgRes = R.drawable.widget_rafiq_btn_fill_dark, fillBtnText = 0xFF33202A.toInt(),
        ghostBtnBgRes = R.drawable.widget_rafiq_btn_ghost_dark, ghostBtnText = 0xFFECDCC2.toInt(),
        chipBgRes = R.drawable.widget_chip_bg, chronoText = 0xFFFAF4E6.toInt(),
        panelBgRes = R.drawable.widget_rafiq_panel_dark,
        goalDone = 0xFFE9C767.toInt(), goalPending = 0xFFF4EAD9.toInt()
    )

    val PHOTO = RafiqPalette(
        ink = 0xFFFAF4E6.toInt(), muted = 0xFFD8CDB8.toInt(), accent = 0xFFE9C767.toInt(),
        divider = 0x59D4AF37, separator = 0x59D4AF37,
        ringTrack = 0x59FAF4E6, ringArc = 0xFFE9C767.toInt(),
        rootBgRes = R.drawable.widget_bg,
        fillBtnBgRes = R.drawable.widget_rafiq_btn_fill_dark, fillBtnText = 0xFF33202A.toInt(),
        ghostBtnBgRes = R.drawable.widget_rafiq_btn_ghost_dark, ghostBtnText = 0xFFFAF4E6.toInt(),
        chipBgRes = R.drawable.widget_chip_bg, chronoText = 0xFFFAF4E6.toInt(),
        panelBgRes = R.drawable.widget_panel_bg,
        goalDone = 0xFFE9C767.toInt(), goalPending = 0xFFFAF4E6.toInt()
    )

    fun forSurface(surface: RafiqSurface): RafiqPalette = when (surface) {
        RafiqSurface.PAPER -> PAPER
        RafiqSurface.NIGHT -> NIGHT
        RafiqSurface.PHOTO -> PHOTO
    }
}

/**
 * رسم النصوص المهمة Bitmap بخط الثمانية — RemoteViews لا يقبل
 * خطًا مخصصًا، فالنص يُرسم هنا ويُرسل صورة. أي فشل يرجع null
 * فيبقى النص الاحتياطي بخط النظام ظاهرًا.
 */
internal object RafiqTextBitmap {

    private const val MAX_RENDER_SCALE = 3f
    private const val DENSITY_DPI_BASE = 160f
    private const val TEXT_PAD_PX = 4f
    private const val RING_STROKE_DP = 7f
    private const val RING_PERCENT_SP = 17f
    private const val RING_LABEL_SP = 9.5f
    private const val FULL_CIRCLE_DEG = 360f
    private const val PERCENT_MAX = 100f
    private const val RING_START_DEG = -90f

    private var sansBold: Typeface? = null
    private var serifBlack: Typeface? = null

    private fun typeface(context: Context, serif: Boolean): Typeface? {
        val cached = if (serif) serifBlack else sansBold
        if (cached != null) return cached
        val loaded = try {
            ResourcesCompat.getFont(
                context,
                if (serif) R.font.thmanyahserifdisplay_black else R.font.thmanyahsans_bold
            )
        } catch (_: Exception) {
            null
        }
        if (serif) serifBlack = loaded else sansBold = loaded
        return loaded
    }

    /** مقياس الرسم: كثافة الشاشة بسقف يحفظ حجم الـBinder. */
    private fun renderScale(context: Context): Float =
        context.resources.displayMetrics.density.coerceIn(1f, MAX_RENDER_SCALE)

    private fun paint(context: Context, sizeSp: Float, color: Int, serif: Boolean): Paint? {
        val face = typeface(context, serif) ?: return null
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face
            textSize = sizeSp * renderScale(context)
            this.color = color
        }
    }

    /** نص واحد مرسوم بخط الثمانية، أو null عند أي فشل. */
    fun render(context: Context, text: String, sizeSp: Float, color: Int, serif: Boolean): Bitmap? {
        val paint = paint(context, sizeSp, color, serif) ?: return null
        return try {
            val metrics = paint.fontMetrics
            val width = ceil(paint.measureText(text) + TEXT_PAD_PX * 2).toInt().coerceAtLeast(1)
            val height = ceil(metrics.descent - metrics.ascent + TEXT_PAD_PX * 2).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.density = (renderScale(context) * DENSITY_DPI_BASE).toInt()
            Canvas(bitmap).drawText(text, TEXT_PAD_PX, TEXT_PAD_PX - metrics.ascent, paint)
            bitmap
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    /**
     * حلقة هدف اليوم مرسومة كاملة: مسار خافت وقوس ذهبي بنسبة
     * الإنجاز الحقيقية، والنسبة و«هدف اليوم» بخط الثمانية
     * بوسطها. بلا هدف مضبوط: قوس صفري وشرطة بالوسط.
     */
    fun renderRing(
        context: Context,
        sizeDp: Int,
        percent: Int,
        hasTarget: Boolean,
        palette: RafiqPalette
    ): Bitmap? {
        return try {
            drawRing(context, sizeDp, percent, hasTarget, palette)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun drawRing(
        context: Context,
        sizeDp: Int,
        percent: Int,
        hasTarget: Boolean,
        palette: RafiqPalette
    ): Bitmap? {
        val percentPaint = paint(context, RING_PERCENT_SP, palette.accent, serif = false)
        val labelPaint = paint(context, RING_LABEL_SP, palette.muted, serif = false)
        if (percentPaint == null || labelPaint == null) return null
        val scale = renderScale(context)
        val sizePx = (sizeDp * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        bitmap.density = (scale * DENSITY_DPI_BASE).toInt()
        val canvas = Canvas(bitmap)
        val stroke = RING_STROKE_DP * scale
        val inset = stroke / 2f + TEXT_PAD_PX
        val oval = RectF(inset, inset, sizePx - inset, sizePx - inset)
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }
        arcPaint.color = palette.ringTrack
        canvas.drawArc(oval, RING_START_DEG, FULL_CIRCLE_DEG, false, arcPaint)
        arcPaint.color = palette.ringArc
        val sweep = FULL_CIRCLE_DEG * percent.coerceIn(0, PERCENT_MAX.toInt()) / PERCENT_MAX
        if (sweep > 0f) canvas.drawArc(oval, RING_START_DEG, sweep, false, arcPaint)
        val center = sizePx / 2f
        val percentText = if (hasTarget) "$percent٪" else "—"
        drawCentered(canvas, percentText, center, center - RING_LABEL_SP * scale / 2f, percentPaint)
        drawCentered(canvas, "هدف اليوم", center, center + RING_PERCENT_SP * scale / 2f, labelPaint)
        return bitmap
    }

    private fun drawCentered(canvas: Canvas, text: String, cx: Float, cy: Float, paint: Paint) {
        val metrics = paint.fontMetrics
        val baseline = cy - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(text, cx - paint.measureText(text) / 2f, baseline, paint)
    }
}

internal fun rafiqSessionsText(count: Int): String = when (count) {
    1 -> "جلسة واحدة"
    2 -> "جلستان"
    else -> "$count جلسة"
}
