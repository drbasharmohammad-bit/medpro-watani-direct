package sy.medpro.watani.ui.widget

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.widget.RemoteViews
import sy.medpro.watani.R
import sy.medpro.watani.data.WidgetQuickAction

/**
 * ربط ويدجت «رفيق ميد برو» (المتوسط والكبير) ببياناته الحقيقية:
 * السطح واللوحة حسب الخلفية ووضع الهاتف، نصوص الثمانية
 * المرسومة، حلقة هدف اليوم، الإحصاءات الثلاث، وزرّا «سؤال
 * سريع» (شاشة التحدي اليومي) و«تركيز 25 دقيقة» (شاشة مؤقت
 * التركيز، نمطه الكلاسيكي 25 دقيقة) عبر [WidgetRouter] بقصديّة
 * مستقلة لكل زر ولكل حجم.
 *
 * إعدادات الويدجت الحالية محترمة: إظهار العدّاد/الأسئلة/
 * الأهداف/التركيز/الأزرار ونمط العدّاد والخلفية كما ضبطها
 * الطالب. الزرّان صارا زرّي الرفيق الثابتين بالنموذج المعتمد
 * بدل اختيار الأزرار السريعة القديم — الاختيار المحفوظ يبقى
 * بالمخزن بلا حذف.
 */
internal @Suppress("TooManyFunctions") // 1.2.114 widget bindings per surface
object RafiqWidgetBindings {
    private const val MILLIS_PER_SECOND = 1000L

    private const val BRAND_SP_MEDIUM = 15f
    private const val BRAND_SP_LARGE = 16f
    private const val DAYS_SP_MEDIUM = 34f
    private const val DAYS_SP_LARGE = 40f
    private const val STAT_SP_MEDIUM = 20f
    private const val STAT_SP_LARGE = 22f
    private const val BUTTON_SP = 14f
    private const val RING_DP_MEDIUM = 72
    private const val RING_DP_LARGE = 84

    // رمزا طلب زرّي الرفيق داخل نطاق الحجم (الأزرار القديمة
    // كانت 0..3، فلا تصادم مع قصديّات باقية على الأجهزة).
    private const val REQ_OFFSET_QUICK = 8
    private const val REQ_OFFSET_FOCUS = 9
    private const val REQ_OFFSET_MISTAKES = 7
    private const val GREETING_SP = 12.5f

    /** نص مهم مرسوم بخط الثمانية مع احتياطيه النصي. */
    private data class TextSpec(
        val fallbackId: Int,
        val imageId: Int,
        val text: String,
        val sizeSp: Float,
        val color: Int,
        val serif: Boolean
    )

    fun bind(context: Context, views: RemoteViews, data: WidgetData, kind: Int) {
        val palette = paletteFor(context, data)
        applyPalette(views, palette, kind)
        bindTexts(context, views, data, kind, palette)
        bindRing(context, views, data, kind, palette)
        bindButtons(context, views, data, kind)
        bindMistakesBadge(context, views, data, kind)
        if (kind == Widgets.KIND_LARGE) bindLargeExtras(context, views, data, kind, palette)
    }

    /** لوحة السطح الحالي: صورة معلم، أو ورقي/ليلي حسب وضع الهاتف. */
    internal fun paletteFor(context: Context, data: WidgetData): RafiqPalette {
        val night = (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val surface = RafiqWidgetMath.surfaceFor(data.landmarkIndex != null, night)
        return RafiqPalettes.forSurface(surface)
    }

    private fun applyPalette(views: RemoteViews, palette: RafiqPalette, kind: Int) {
        views.setInt(R.id.widget_root, "setBackgroundResource", palette.rootBgRes)
        views.setTextColor(R.id.widget_brand_text, palette.ink)
        views.setTextColor(R.id.widget_day_label, palette.muted)
        views.setTextColor(R.id.widget_kicker, palette.muted)
        views.setTextColor(R.id.widget_days, palette.accent)
        views.setTextColor(R.id.widget_days_unit, palette.accent)
        views.setTextColor(R.id.widget_date, palette.muted)
        views.setTextColor(R.id.widget_expired, palette.accent)
        views.setTextColor(R.id.widget_chrono, palette.chronoText)
        views.setInt(R.id.widget_chip, "setBackgroundResource", palette.chipBgRes)
        views.setTextColor(R.id.widget_ring_pct, palette.accent)
        views.setTextColor(R.id.widget_goal_caption, palette.muted)
        views.setInt(R.id.widget_divider, "setBackgroundColor", palette.divider)
        views.setInt(R.id.widget_stat_sep_1, "setBackgroundColor", palette.separator)
        views.setInt(R.id.widget_stat_sep_2, "setBackgroundColor", palette.separator)
        applyStatColors(views, palette)
        views.setInt(R.id.widget_btn_quick, "setBackgroundResource", palette.fillBtnBgRes)
        views.setTextColor(R.id.widget_btn_quick_text, palette.fillBtnText)
        views.setInt(R.id.widget_btn_focus, "setBackgroundResource", palette.ghostBtnBgRes)
        views.setTextColor(R.id.widget_btn_focus_text, palette.ghostBtnText)
        if (kind == Widgets.KIND_LARGE) {
            views.setInt(R.id.widget_goals_panel, "setBackgroundResource", palette.panelBgRes)
            views.setTextColor(R.id.widget_goals_title, palette.accent)
            views.setTextColor(R.id.widget_focus_text, palette.ink)
        }
    }

    private fun applyStatColors(views: RemoteViews, palette: RafiqPalette) {
        views.setTextColor(R.id.widget_stat_cards_num, palette.ink)
        views.setTextColor(R.id.widget_stat_cards_label, palette.muted)
        views.setTextColor(R.id.widget_stat_mistakes_num, palette.ink)
        views.setTextColor(R.id.widget_stat_mistakes_label, palette.muted)
        views.setTextColor(R.id.widget_stat_questions_num, palette.ink)
        views.setTextColor(R.id.widget_stat_questions_label, palette.muted)
    }

    /**
     * النصوص المهمة مرسومة بخط الثمانية؛ الاحتياطي النصي يحمل
     * القيمة نفسها ويظهر وحده إن تعذّر الرسم.
     */
    private fun bindTexts(
        context: Context,
        views: RemoteViews,
        data: WidgetData,
        kind: Int,
        palette: RafiqPalette
    ) {
        val large = kind == Widgets.KIND_LARGE
        views.setTextViewText(R.id.widget_days, RafiqWidgetMath.daysNumberText(data.days))
        views.setTextViewText(R.id.widget_days_unit, RafiqWidgetMath.daysUnitText(data.days))
        val cardsText = RafiqWidgetMath.statText(data.fsrsDue)
        val mistakesText = RafiqWidgetMath.statText(data.mistakesDue)
        val questionsText = RafiqWidgetMath.questionsStatText(data.doneToday, data.questionTarget)
        views.setTextViewText(R.id.widget_day_label, data.greetingText)
        views.setTextViewText(R.id.widget_stat_cards_num, cardsText)
        views.setTextViewText(R.id.widget_stat_mistakes_num, mistakesText)
        views.setTextViewText(
            R.id.widget_stat_mistakes_label,
            if ((data.mistakesDue ?: 0) > 0) "مراجعة مستحقة" else "أخطاء تنتظر"
        )
        views.setTextViewText(R.id.widget_stat_questions_num, questionsText)
        val statSp = if (large) STAT_SP_LARGE else STAT_SP_MEDIUM
        val specs = listOf(
            TextSpec(
                R.id.widget_brand_text, R.id.widget_brand_img, "رفيق ميد برو",
                if (large) BRAND_SP_LARGE else BRAND_SP_MEDIUM, palette.ink, serif = false
            ),
            TextSpec(
                R.id.widget_day_label, R.id.widget_greeting_img, data.greetingText,
                GREETING_SP, palette.muted, serif = false
            ),
            TextSpec(
                R.id.widget_days_fallback, R.id.widget_days_img,
                RafiqWidgetMath.daysLabel(data.days),
                if (large) DAYS_SP_LARGE else DAYS_SP_MEDIUM, palette.accent, serif = true
            ),
            TextSpec(R.id.widget_stat_cards_num, R.id.widget_stat_cards_img, cardsText, statSp, palette.ink, false),
            TextSpec(
                R.id.widget_stat_mistakes_num, R.id.widget_stat_mistakes_img,
                mistakesText, statSp, palette.ink, false
            ),
            TextSpec(
                R.id.widget_stat_questions_num, R.id.widget_stat_questions_img,
                questionsText, statSp, palette.ink, false
            ),
            TextSpec(
                R.id.widget_btn_quick_text, R.id.widget_btn_quick_img, "سؤال سريع",
                BUTTON_SP, palette.fillBtnText, serif = false
            ),
            TextSpec(
                R.id.widget_btn_focus_text, R.id.widget_btn_focus_img,
                RafiqWidgetMath.focusButtonText(
                    data.focusRunning, data.focusBreakPhase,
                    data.focusIdle, data.focusTimeLeftSec
                ),
                BUTTON_SP, palette.ghostBtnText, serif = false
            )
        )
        specs.forEach { spec -> bindBitmapText(context, views, spec) }
    }

    private fun bindBitmapText(context: Context, views: RemoteViews, spec: TextSpec) {
        val bitmap = RafiqTextBitmap.render(context, spec.text, spec.sizeSp, spec.color, spec.serif)
        if (bitmap != null) {
            views.setImageViewBitmap(spec.imageId, bitmap)
            views.setViewVisibility(spec.imageId, View.VISIBLE)
            views.setViewVisibility(spec.fallbackId, View.GONE)
        } else {
            views.setViewVisibility(spec.imageId, View.GONE)
            views.setViewVisibility(spec.fallbackId, View.VISIBLE)
        }
    }

    /**
     * حلقة هدف اليوم وإحصاء الأسئلة ودعوة ضبط الهدف — كلها
     * بمفتاح «تقدم الأسئلة» الحالي. بلا هدف مضبوط لا نسبة
     * مخترعة: شرطة بالحلقة ودعوة صريحة لضبط الهدف.
     */
    private fun bindRing(
        context: Context,
        views: RemoteViews,
        data: WidgetData,
        kind: Int,
        palette: RafiqPalette
    ) {
        val show = data.settings.showQuestions
        views.setViewVisibility(R.id.widget_ring_block, if (show) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_stat_questions, if (show) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_stat_sep_2, if (show) View.VISIBLE else View.GONE)
        val hasTarget = data.questionTarget != null
        // 1.2.114: سطر السلسلة وأسبوع النشاط الحقيقيان دائماً،
        // ودعوة ضبط الهدف تلحقه عند غياب الهدف.
        views.setViewVisibility(
            R.id.widget_goal_caption,
            if (show) View.VISIBLE else View.GONE
        )
        if (show) {
            val streakLine = RafiqWidgetMath.streakWeekText(data.streakDays, data.weekActivity)
            views.setTextViewText(
                R.id.widget_goal_caption,
                if (hasTarget) streakLine else "$streakLine · اضبط هدفك اليومي"
            )
        }
        if (!show) return
        val percent = RafiqWidgetMath.goalPercent(data.doneToday, data.questionTarget)
        val ringDp = if (kind == Widgets.KIND_LARGE) RING_DP_LARGE else RING_DP_MEDIUM
        val ring = RafiqTextBitmap.renderRing(context, ringDp, percent, hasTarget, palette)
        if (ring != null) {
            views.setImageViewBitmap(R.id.widget_ring_img, ring)
            views.setViewVisibility(R.id.widget_ring_img, View.VISIBLE)
            views.setViewVisibility(R.id.widget_ring_pct, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_ring_img, View.GONE)
            views.setTextViewText(R.id.widget_ring_pct, if (hasTarget) "$percent٪" else "—")
            views.setViewVisibility(R.id.widget_ring_pct, View.VISIBLE)
        }
    }

    /** زرّا الرفيق بمفتاح «الأزرار السريعة» الحالي. */
    private fun bindButtons(context: Context, views: RemoteViews, data: WidgetData, kind: Int) {
        views.setViewVisibility(
            R.id.widget_buttons_row,
            if (data.settings.showButtons) View.VISIBLE else View.GONE
        )
        if (!data.settings.showButtons) return
        val base = Widgets.REQUEST_CODE_BASE + kind * Widgets.REQUEST_CODE_KIND_STEP
        views.setOnClickPendingIntent(
            R.id.widget_btn_quick,
            WidgetBindings.routePendingIntent(
                context, WidgetRouter.ROUTE_CHALLENGE,
                "sy.medpro.watani.widget.RAFIQ_QUICK_K$kind", base + REQ_OFFSET_QUICK
            )
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_focus,
            WidgetBindings.routePendingIntent(
                context, WidgetQuickAction.FOCUS.route,
                "sy.medpro.watani.widget.RAFIQ_FOCUS_K$kind", base + REQ_OFFSET_FOCUS
            )
        )
        // تركيز جارٍ: عدّاد حي داخل الزر يعرضه المشغّل نفسه.
        if (data.focusRunning && !data.focusIdle) {
            val label = if (data.focusBreakPhase) "استراحة %s" else "تركيز جارٍ %s"
            views.setChronometer(
                R.id.widget_btn_focus_chrono,
                android.os.SystemClock.elapsedRealtime() + data.focusTimeLeftSec * MILLIS_PER_SECOND,
                label, true
            )
            views.setChronometerCountDown(R.id.widget_btn_focus_chrono, true)
            views.setViewVisibility(R.id.widget_btn_focus_chrono, View.VISIBLE)
            views.setViewVisibility(R.id.widget_btn_focus_text, View.GONE)
            views.setViewVisibility(R.id.widget_btn_focus_img, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_btn_focus_chrono, View.GONE)
        }
    }

    /**
     * شارة المراجعة المستحقة من بنك الأخطاء: العدد الحقيقي
     * ونقرته تفتح جلسة مراجعة الأخطاء مباشرة (mistakes_review).
     */
    private fun bindMistakesBadge(
        context: Context,
        views: RemoteViews,
        @Suppress("UnusedParameter") data: WidgetData,
        kind: Int
    ) {
        val base = Widgets.REQUEST_CODE_BASE + kind * Widgets.REQUEST_CODE_KIND_STEP
        views.setOnClickPendingIntent(
            R.id.widget_stat_mistakes,
            WidgetBindings.routePendingIntent(
                context, WidgetRouter.ROUTE_MISTAKES_REVIEW,
                "sy.medpro.watani.widget.RAFIQ_MISTAKES_K$kind", base + REQ_OFFSET_MISTAKES
            )
        )
    }

    /** إضافات الكبير: أهداف اليوم النصية وسطر التركيز بمفتاحيهما. */
    private fun bindLargeExtras(
        context: Context,
        views: RemoteViews,
        data: WidgetData,
        kind: Int,
        palette: RafiqPalette
    ) {
        views.setViewVisibility(
            R.id.widget_goals_panel,
            if (data.settings.showGoals) View.VISIBLE else View.GONE
        )
        if (data.settings.showGoals) bindGoalLines(context, views, data, kind, palette)
        val liveLine = if (data.focusIdle) {
            "تركيز اليوم: ${data.focusMinutes} دقيقة · ${rafiqSessionsText(data.focusSessions)}" +
                " — الأسبوع: ${data.focusWeekMinutes} دقيقة"
        } else {
            val subject = data.focusSubject?.takeIf { it.isNotBlank() }
                ?.let { " · $it" } ?: ""
            RafiqWidgetMath.focusButtonText(
                data.focusRunning, data.focusBreakPhase,
                data.focusIdle, data.focusTimeLeftSec
            ) + subject +
                " — اليوم: ${data.focusMinutes} دقيقة · الأسبوع: ${data.focusWeekMinutes} دقيقة"
        }
        views.setTextViewText(
            R.id.widget_focus_text,
            liveLine + "\n" +
                RafiqWidgetMath.streakWeekText(data.streakDays, data.weekActivity)
        )
        // عدّاد حي أثناء الجريان يعرضه المشغّل نفسه بلا تحديثات.
        if (data.focusRunning && !data.focusIdle) {
            views.setChronometer(
                R.id.widget_focus_chrono,
                android.os.SystemClock.elapsedRealtime() + data.focusTimeLeftSec * MILLIS_PER_SECOND,
                "%s", true
            )
            views.setChronometerCountDown(R.id.widget_focus_chrono, true)
            views.setViewVisibility(R.id.widget_focus_chrono, View.VISIBLE)
            views.setTextColor(R.id.widget_focus_chrono, palette.accent)
        } else {
            views.setViewVisibility(R.id.widget_focus_chrono, View.GONE)
        }
        views.setViewVisibility(
            R.id.widget_focus_row,
            if (data.settings.showFocus) View.VISIBLE else View.GONE
        )
    }

    private fun bindGoalLines(
        context: Context,
        views: RemoteViews,
        data: WidgetData,
        kind: Int,
        palette: RafiqPalette
    ) {
        val lineIds = listOf(
            R.id.widget_goal_line_1, R.id.widget_goal_line_2, R.id.widget_goal_line_3
        )
        if (data.items.isEmpty()) {
            views.setTextViewText(lineIds[0], "لا أهداف مكتوبة لليوم — أضفها من التطبيق")
            views.setTextColor(lineIds[0], palette.goalPending)
            views.setViewVisibility(lineIds[0], View.VISIBLE)
            lineIds.drop(1).forEach { views.setViewVisibility(it, View.GONE) }
            return
        }
        lineIds.forEachIndexed { index, viewId ->
            val item = data.items.getOrNull(index)
            if (item == null) {
                views.setViewVisibility(viewId, View.GONE)
            } else {
                views.setTextViewText(viewId, (if (item.done) "✓ " else "○ ") + item.text)
                views.setTextColor(viewId, if (item.done) palette.goalDone else palette.goalPending)
                views.setViewVisibility(viewId, View.VISIBLE)
                // 1.2.114: تأشير الهدف من الويدجت نفسه بنقرته.
                views.setOnClickPendingIntent(
                    viewId,
                    WidgetGoalReceiver.togglePendingIntent(context, item.id, kind, index)
                )
            }
        }
    }
}
