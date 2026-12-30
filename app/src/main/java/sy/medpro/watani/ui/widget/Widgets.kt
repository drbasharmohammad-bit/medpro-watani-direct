package sy.medpro.watani.ui.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import sy.medpro.watani.R
import sy.medpro.watani.data.CountdownMath
import sy.medpro.watani.data.DailyGoalEngine
import sy.medpro.watani.data.DayGoalItem
import sy.medpro.watani.data.DayGoalsStore
import sy.medpro.watani.data.ExamDateText
import sy.medpro.watani.data.FocusTimerEngine
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.WidgetBackgroundMath
import sy.medpro.watani.data.WidgetSettings
import sy.medpro.watani.data.WidgetSettingsMath
import sy.medpro.watani.data.WidgetShapeMath
import sy.medpro.watani.data.WidgetSettingsStore
import sy.medpro.watani.ui.anki.FsrsStore
import java.time.LocalDate

/**
 * عائلة ويدجتات الشاشة الرئيسية v3 (بناء 1.2.25 — تصميم اعتمده
 * الدكتور من نماذج بصرية 16 نوفمبر 13:42 بعد رفضه 1.2.24 على
 * جهازه).
 *
 * فوق صورة معلم سوري (تدوير يومي حتمي أو اختيار الطالب) مدموجة
 * بطبقة الدمج المعتمدة: صبغة عنابية 13% + تدرّج داكن تتحدد
 * ألفاه من منزلق تعتيم الطالب (عند 70% يطابق النموذج حرفيًا).
 * الصورة مورد drawable يُضبط بمرجعه — لا تُرسَل Bitmap للصورة
 * أبدًا، فكلفة التحديث على الـBinder تبقى تافهة مهما كبرت
 * المكتبة (~30 معلمًا).
 *
 * الأحجام بمحتوى مختلف فعلًا: صغير = عدّاد فقط · متوسط =
 * عدّاد + تاريخ + تقدم أسئلة اليوم + زرّان سريعان · كبير =
 * كل ذلك + أهداف اليوم + تركيز اليوم/الأسبوع + 4 أزرار.
 * الكرونومتر رقم زمني وحده (HH:MM:SS) بلا وسوم وحدات —
 * الدكتور أمر بحذف كلمات «ساعة/دقيقة/ثانية» نهائيًا بعد
 * تجربة جهازه (16 نوفمبر 14:43، كلمته الأخيرة تنسخ اعتماد
 * الوسم 13:38) — ويعدّ ذاتيًا داخل عملية المشغّل.
 *
 * ⛔ الأزرار السريعة (شرط الدكتور الصريح): كل زر يفتح شاشته
 * المقصودة داخل التطبيق مباشرة عبر [WidgetRouter] — تركيز ←
 * شاشة التركيز، أخطائي ← شاشة «أخطائي»، أسئلة ← بنك الأسئلة،
 * المكتبة ← المكتبة. لكل زر قصديّة مستقلة (فعل + requestCode
 * فريدان لكل زر ولكل حجم) فلا تندمج النوايا أبدًا. جسم
 * الويدجت وحده يفتح الرئيسية.
 *
 * انحرافان قسريان عن النموذج (حدود RemoteViews): خط النصوص
 * خط النظام (لا خطوط مخصصة في RemoteViews)، وذهبي الأرقام
 * مسطّح #E9C767 (لا تدرّج لون على نصّيّات RemoteViews).
 *
 * «رفيق ميد برو»: المتوسط والكبير صارا سطح الرفيق (ورقي فاتح /
 * ليلي داكن حسب وضع الهاتف عند الخلفية السادة، والصورة
 * المختارة تبقى بخيارها) مع حلقة هدف اليوم وإحصاءات حقيقية
 * وزرّي «سؤال سريع» و«تركيز 25 دقيقة» — الربط كله في
 * [RafiqWidgetBindings]، والنصوص المهمة مرسومة بخط الثمانية.
 */

internal data class WidgetData(
    val remainingMillis: Long,
    val days: Long,
    val withinDayMillis: Long,
    /** Exam date in Levantine Arabic («الثلاثاء 22 كانون الأول 2026»). */
    val examDateText: String,
    /** Questions answered today (the vault's daily counter). */
    val doneToday: Int,
    /** The student's own daily question target; null = not set. */
    val questionTarget: Int?,
    /** The student's free-text goals for today. */
    val items: List<DayGoalItem>,
    /** FSRS review cards due now (real count); null when unreadable. */
    val fsrsDue: Int?,
    /** Mistakes-bank questions due for review now; null when unreadable. */
    val mistakesDue: Int?,
    val focusMinutes: Int,
    val focusSessions: Int,
    val focusWeekMinutes: Int,
    // 1.2.114: اسم الطبيب المسجل وتحيته، سلسلة الالتزام وأسبوع
    // النشاط الحقيقيان، وحالة التركيز الحية.
    val greetingText: String = "مرحباً بك زميلي الطبيب",
    val streakDays: Int = 0,
    val weekActivity: List<Int> = emptyList(),
    val focusRunning: Boolean = false,
    val focusBreakPhase: Boolean = false,
    val focusIdle: Boolean = true,
    val focusTimeLeftSec: Int = 0,
    val focusSubject: String? = null,
    val settings: WidgetSettings,
    /** Chosen landmark index for today, or null in plain mode.
     * The landmark's NAME is never written on the widget at any
     * size (doctor's order 16 Nov 18:32) — the photo stands alone. */
    val landmarkIndex: Int?
)

object Widgets {

    internal const val PROGRESS_MAX = 100
    internal const val REQUEST_CODE_BASE = 100
    internal const val REQUEST_CODE_KIND_STEP = 10

    private val PROVIDERS: List<Class<*>> = listOf(
        CountdownWidgetProvider::class.java,
        DayWidgetProvider::class.java,
        DayWidgetLargeProvider::class.java
    )

    /** Refreshes every placed widget of the family. Called on app
     * activity, at the midnight tick, after boot, after any in-app
     * goal edit, and after every widget-settings change — a widget
     * refresh must never crash a caller, so everything is guarded. */
    fun updateAll(context: Context) {
        try {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val data = loadData(appContext)
            PROVIDERS.forEach { providerClass ->
                val component = ComponentName(appContext, providerClass)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isEmpty()) return@forEach
                val kind = when (providerClass) {
                    CountdownWidgetProvider::class.java -> KIND_COUNTDOWN
                    DayWidgetProvider::class.java -> KIND_DAY
                    else -> KIND_LARGE
                }
                // Per-instance views (1.2.27): the background
                // bitmaps are clipped at the instance's real size,
                // so each placed widget gets its own build.
                ids.forEach { id ->
                    val views = buildViewsForKind(
                        appContext, data, kind, widgetSizeDp(manager, id, kind)
                    )
                    manager.updateAppWidget(id, views)
                }
            }
        } catch (_: Exception) {
            // Guarded: boot / midnight / edit callbacks must survive.
        }
    }

    /** Single-provider refresh used by each provider's onUpdate. */
    internal fun updateProvider(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        layoutKind: Int
    ) {
        try {
            val appContext = context.applicationContext
            val data = loadData(appContext)
            appWidgetIds.forEach { id ->
                val views = buildViewsForKind(
                    appContext, data, layoutKind, widgetSizeDp(appWidgetManager, id, layoutKind)
                )
                appWidgetManager.updateAppWidget(id, views)
            }
        } catch (_: Exception) {
            // A system-driven widget update must never crash the
            // host process; the next scheduled refresh retries.
        }
    }

    private fun buildViewsForKind(
        context: Context,
        data: WidgetData,
        kind: Int,
        sizeDp: Pair<Int, Int>
    ): RemoteViews = when (kind) {
        KIND_COUNTDOWN -> buildCountdownViews(context, data, sizeDp)
        KIND_DAY -> buildDayViews(context, data, sizeDp)
        else -> buildLargeViews(context, data, sizeDp)
    }

    /** The placed instance's real size in dp from its widget
     * options; the provider-info minimums when the host reports
     * nothing usable (1.2.27 — the background clip is built at
     * exactly this size). */
    private fun widgetSizeDp(
        manager: AppWidgetManager,
        appWidgetId: Int,
        kind: Int
    ): Pair<Int, Int> {
        val options: Bundle? = try {
            manager.getAppWidgetOptions(appWidgetId)
        } catch (_: Exception) {
            null
        }
        val fallback = WidgetShapeMath.fallbackSizeDp(kind)
        val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
        val maxW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) ?: 0
        val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        // 1.2.78 (B3): size bitmaps to the LARGEST size in the
        // reported range — MIN-only sizing built 110 dp bitmaps
        // that upscaled ~3x blurry on tablets/landscape.
        // Memory stays capped by MAX_BITMAP_SIDE_PX in bitmapSizePx.
        val width = maxOf(minW, maxW).takeIf { it > 0 } ?: fallback.first
        val height = maxOf(minH, maxH).takeIf { it > 0 } ?: fallback.second
        return width to height
    }

    internal const val KIND_COUNTDOWN = 0
    internal const val KIND_DAY = 1
    internal const val KIND_LARGE = 2

    internal fun loadData(context: Context): WidgetData {
        val target = DailyGoalEngine.examTargetOrDefault(context)
        val remaining = target - System.currentTimeMillis()
        val parts = CountdownMath.split(remaining)
        val snapshot = DailyGoalEngine.snapshot(context)
        FocusTimerEngine.init(context)
        val focus = FocusTimerEngine.state.value
        val settings = WidgetSettingsStore.settings(context)
        val landmarkIndex = WidgetBackgroundMath.pickIndex(
            settings, LocalDate.now().toEpochDay(), LandmarkLibrary.all.size
        )
        return WidgetData(
            remainingMillis = remaining,
            days = parts.days,
            withinDayMillis = parts.withinDayMillis,
            examDateText = ExamDateText.formatMillis(target),
            doneToday = snapshot.doneToday,
            questionTarget = snapshot.manualGoal,
            items = DayGoalsStore.todayItems(context),
            // Real due counts for the Rafiq stats, each guarded:
            // an unreadable source shows «—», never a fake zero.
            fsrsDue = try {
                FsrsStore.dueCountAll(context)
            } catch (_: Exception) {
                null
            },
            mistakesDue = try {
                MistakesBank.stats(context).dueToday
            } catch (_: Exception) {
                null
            },
            focusMinutes = focus.minutesToday,
            focusSessions = focus.sessionsToday,
            focusWeekMinutes = focus.minutesWeek,
            greetingText = doctorGreetingText(context),
            streakDays = RafiqWidgetMath.streakDays(snapshot.dailyActivity, LocalDate.now()),
            weekActivity = RafiqWidgetMath.weekActivity(snapshot.dailyActivity, LocalDate.now()),
            focusRunning = focus.isRunning,
            focusBreakPhase = focus.phase == sy.medpro.watani.data.FocusPhase.BREAK,
            focusIdle = focus.isIdle,
            focusTimeLeftSec = focus.timeLeftSec,
            focusSubject = focus.subject,
            settings = settings,
            landmarkIndex = landmarkIndex
        )
    }

    /** تحية الطبيب المسجل: الاسم المحفوظ أولاً ثم اسم Google،
     * بنفس مصدر الرئيسية وحلّها (ProfileNameStore). */
    internal fun doctorGreetingText(context: Context): String {
        val user = try {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        } catch (_: Exception) {
            null
        }
        val name = sy.medpro.watani.data.ProfileNameStore.resolveName(
            sy.medpro.watani.data.ProfileNameStore.savedName(context, user?.uid),
            user?.displayName
        )
        val prefixed = name?.let {
            sy.medpro.watani.data.ProfileNameStore.prefixedName(it)
        }
        return RafiqWidgetMath.greetingText(
            prefixed, java.time.LocalTime.now().hour
        )
    }

    // ------------------------- builders -------------------------

    internal fun buildCountdownViews(
        context: Context,
        data: WidgetData,
        sizeDp: Pair<Int, Int> = WidgetShapeMath.fallbackSizeDp(KIND_COUNTDOWN)
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_countdown)
        WidgetBindings.bindBackground(views, context, data, sizeDp)
        // The small countdown shares the Rafiq surface: paper/night
        // by phone mode on the plain background, photo as before.
        val palette = RafiqWidgetBindings.paletteFor(context, data)
        views.setInt(R.id.widget_root, "setBackgroundResource", palette.rootBgRes)
        views.setTextColor(R.id.widget_countdown_title, palette.accent)
        views.setTextViewText(R.id.widget_greeting, data.greetingText)
        views.setTextColor(R.id.widget_greeting, palette.muted)
        views.setTextColor(R.id.widget_days, palette.accent)
        views.setTextColor(R.id.widget_days_unit, palette.ink)
        views.setTextColor(R.id.widget_chrono, palette.chronoText)
        views.setInt(R.id.widget_chip, "setBackgroundResource", palette.chipBgRes)
        views.setTextColor(R.id.widget_expired, palette.ink)
        if (data.settings.showCountdown) {
            views.setViewVisibility(R.id.widget_days_row, View.VISIBLE)
            WidgetBindings.bindChronometer(views, data, sizeDp)
        } else {
            views.setViewVisibility(R.id.widget_days_row, View.GONE)
            views.setViewVisibility(R.id.widget_chip, View.GONE)
            views.setViewVisibility(R.id.widget_expired, View.GONE)
        }
        WidgetBindings.bindOpenApp(context, views, R.id.widget_root)
        return views
    }

    internal fun buildDayViews(
        context: Context,
        data: WidgetData,
        sizeDp: Pair<Int, Int> = WidgetShapeMath.fallbackSizeDp(KIND_DAY)
    ): RemoteViews = buildRafiqViews(context, data, sizeDp, KIND_DAY, R.layout.widget_day)

    internal fun buildLargeViews(
        context: Context,
        data: WidgetData,
        sizeDp: Pair<Int, Int> = WidgetShapeMath.fallbackSizeDp(KIND_LARGE)
    ): RemoteViews = buildRafiqViews(context, data, sizeDp, KIND_LARGE, R.layout.widget_day_large)

    /**
     * Rafiq medium/large: background (photo or plain surface),
     * the countdown block under its existing setting, then the
     * Rafiq content binding. The countdown binds first so the
     * Rafiq text binding owns the final days wording.
     */
    private fun buildRafiqViews(
        context: Context,
        data: WidgetData,
        sizeDp: Pair<Int, Int>,
        kind: Int,
        layoutRes: Int
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layoutRes)
        WidgetBindings.bindBackground(views, context, data, sizeDp)
        if (data.settings.showCountdown) {
            views.setViewVisibility(R.id.widget_countdown_block, View.VISIBLE)
            WidgetBindings.bindChronometer(views, data)
            views.setTextViewText(R.id.widget_date, data.examDateText)
        } else {
            views.setViewVisibility(R.id.widget_countdown_block, View.GONE)
            views.setViewVisibility(R.id.widget_expired, View.GONE)
        }
        RafiqWidgetBindings.bind(context, views, data, kind)
        WidgetBindings.bindOpenApp(context, views, R.id.widget_root)
        return views
    }

}

/** The one corner path every widget layer follows (1.2.27):
 * a round-rect of the widget's corner radius over the full bitmap. */
private fun widgetClipPath(widthPx: Int, heightPx: Int, radiusPx: Float): Path =
    Path().apply {
        addRoundRect(
            RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()),
            radiusPx, radiusPx, Path.Direction.CW
        )
    }

/**
 * صورة المعلم مقصوصة فعليًا على مسار الزاوية (1.2.27): تُفكّ من
 * المورد (مربّعات 1200×1200)، تُقصّ مركزيًا لنسبة مقاس الويدجت
 * الحقيقي، وتُرسم عبر مسار دائري نصف قطره نصف قطر الزاوية نفسه —
 * فلا يصل المشغّل أي بكسل خارج القوس. تُخزّن مؤقتًا لكل
 * (مورد، مقاس). عند أي فشل تُرجع null ويعود الربط لمسار المورد.
 */
internal object WidgetPhotos {

    private const val CROP_HEIGHT_INDEX = 3

    private data class Key(val resId: Int, val widthPx: Int, val heightPx: Int)

    private var cachedKey: Key? = null
    private var cached: Bitmap? = null

    @Synchronized
    fun rounded(
        context: Context,
        resId: Int,
        widthPx: Int,
        heightPx: Int,
        radiusPx: Float
    ): Bitmap? {
        val key = Key(resId, widthPx, heightPx)
        cached?.let { if (cachedKey == key) return it }
        val result = try {
            renderRounded(context, resId, widthPx, heightPx, radiusPx)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
        if (result != null) {
            cached = result
            cachedKey = key
        }
        return result
    }

    /** Decodes + center-crops + corner-clips one landmark photo;
     * null when the decode itself comes back empty. */
    private fun renderRounded(
        context: Context,
        resId: Int,
        widthPx: Int,
        heightPx: Int,
        radiusPx: Float
    ): Bitmap? {
        // Decode at display size (1.2.48, item 6): the background
        // is drawn at widget size, so the decode subsamples
        // toward it instead of the full source bitmap; the
        // center-crop below works on whatever was decoded.
        val source = sy.medpro.watani.ui.ImageDecode.decodeResourceDownsampled(
            context.resources, resId, widthPx, heightPx
        ) ?: return null
        val crop = WidgetShapeMath.centerCropRect(
            source.width, source.height, widthPx.toFloat() / heightPx.toFloat()
        )
        val out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.clipPath(widgetClipPath(widthPx, heightPx, radiusPx))
        val srcRect = android.graphics.Rect(
            crop[0].toInt(), crop[1].toInt(),
            (crop[0] + crop[2]).toInt(), (crop[1] + crop[CROP_HEIGHT_INDEX]).toInt()
        )
        val dstRect = RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat())
        canvas.drawBitmap(source, srcRect, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }
}

/**
 * طبقة دمج الصورة: Bitmap يُولّد برمجيًا بمقاس الويدجت الحقيقي —
 * صبغة عنابية ثابتة 13% ثم تدرّج داكن #22050B بألفا نقاطه من
 * [WidgetSettingsMath.overlayStops] لمنزلق الطالب، وكلّه مرسوم
 * عبر مسار قصّ الزاوية الدائري (1.2.27 — قبلها كانت الطبقة بلا
 * أي قصّ فتخرج زواياها المربّعة عن قوس الزاوية). يُخزّن مؤقتًا
 * لكل (تعتيم، مقاس).
 *
 * Premium (this build): فوق ذلك كله تدرّج عنابي سفلي موحّد —
 * من شفاف عند منتصف الارتفاع إلى عنابي داكن #42091A بألفا
 * ثابتة [BOTTOM_GRADIENT_ALPHA] عند القاع، بدرجة واحدة لا
 * يحرّكها منزلق الطالب ولا مقاس الويدجت (تُحسب من النسبة
 * النسبية للارتفاع)، فيثبت تباين النص الذهبي/العاجي فوق أي
 * صورة مهما تفاوتت إضاءتها وبكل الأحجام.
 */
internal object WidgetOverlay {

    private const val DARK_R = 0x22
    private const val DARK_G = 0x05
    private const val DARK_B = 0x0B
    private const val TINT_R = 0x5C
    private const val TINT_G = 0x12
    private const val TINT_B = 0x20

    // Unified bottom maroon gradient (Premium): deep maroon
    // #42091A, transparent above the vertical midpoint, reaching
    // one fixed alpha at the very bottom for every widget size.
    private const val DEEP_R = 0x42
    private const val DEEP_G = 0x09
    private const val DEEP_B = 0x1A
    private const val GRADIENT_START = 0.5f
    private const val COLOR_CHANNEL_MAX = 255
    private const val BOTTOM_GRADIENT_ALPHA = 0.88f

    private data class Key(val dim: Int, val widthPx: Int, val heightPx: Int)

    private var cachedKey: Key? = null
    private var cached: Bitmap? = null

    @Synchronized
    fun bitmap(dimPercent: Int, widthPx: Int, heightPx: Int, radiusPx: Float): Bitmap {
        val dim = WidgetSettingsMath.clampDim(dimPercent)
        val key = Key(dim, widthPx, heightPx)
        cached?.let { if (cachedKey == key) return it }
        val (top, mid, bottom) = WidgetSettingsMath.overlayStops(dim)
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.clipPath(widgetClipPath(widthPx, heightPx, radiusPx))
        canvas.drawColor(
            Color.argb(
                (WidgetSettingsMath.TINT_ALPHA * COLOR_CHANNEL_MAX).toInt(), TINT_R, TINT_G, TINT_B
            )
        )
        val paint = Paint()
        for (y in 0 until heightPx) {
            val t = y / (heightPx - 1).coerceAtLeast(1).toFloat()
            val alpha = if (t < GRADIENT_START) {
                top + (mid - top) * (t * 2f)
            } else {
                mid + (bottom - mid) * ((t - GRADIENT_START) * 2f)
            }
            paint.color = Color.argb((alpha * COLOR_CHANNEL_MAX).toInt(), DARK_R, DARK_G, DARK_B)
            canvas.drawRect(0f, y.toFloat(), widthPx.toFloat(), y + 1f, paint)
        }
        // Unified bottom maroon gradient (Premium): a second pass
        // over the lower half only — transparent at the midpoint,
        // one fixed deep-maroon alpha at the bottom edge, purely a
        // function of the relative height so every size and every
        // landmark photo gets the exact same grade.
        for (y in 0 until heightPx) {
            val t = y / (heightPx - 1).coerceAtLeast(1).toFloat()
            if (t <= GRADIENT_START) continue
            val local = (t - GRADIENT_START) / (1f - GRADIENT_START)
            val alpha = BOTTOM_GRADIENT_ALPHA * local
            paint.color = Color.argb((alpha * COLOR_CHANNEL_MAX).toInt(), DEEP_R, DEEP_G, DEEP_B)
            canvas.drawRect(0f, y.toFloat(), widthPx.toFloat(), y + 1f, paint)
        }
        cached = bmp
        cachedKey = key
        return bmp
    }
}
