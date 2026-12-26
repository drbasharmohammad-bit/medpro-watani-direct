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
internal object RafiqWidgetBindings {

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
        if (kind == Widgets.KIND_LARGE) bindLargeExtras(views, data, palette)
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
        views.setTextViewText(R.id.widget_stat_cards_num, cardsText)
        views.setTextViewText(R.id.widget_stat_mistakes_num, mistakesText)
        views.setTextViewText(R.id.widget_stat_questions_num, questionsText)
        val statSp = if (large) STAT_SP_LARGE else STAT_SP_MEDIUM
        val specs = listOf(
            TextSpec(
                R.id.widget_brand_text, R.id.widget_brand_img, "رفيق ميد برو",
                if (large) BRAND_SP_LARGE else BRAND_SP_MEDIUM, palette.ink, serif = false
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
                R.id.widget_btn_focus_text, R.id.widget_btn_focus_img, "تركيز 25 دقيقة",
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
        views.setViewVisibility(
            R.id.widget_goal_caption,
            if (show && !hasTarget) View.VISIBLE else View.GONE
        )
        if (show && !hasTarget) {
            views.setTextViewText(R.id.widget_goal_caption, "اضبط هدفك اليومي من التطبيق")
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
    }

    /** إضافات الكبير: أهداف اليوم النصية وسطر التركيز بمفتاحيهما. */
    private fun bindLargeExtras(views: RemoteViews, data: WidgetData, palette: RafiqPalette) {
        views.setViewVisibility(
            R.id.widget_goals_panel,
            if (data.settings.showGoals) View.VISIBLE else View.GONE
        )
        if (data.settings.showGoals) bindGoalLines(views, data, palette)
        views.setTextViewText(
            R.id.widget_focus_text,
            "تركيز اليوم: ${data.focusMinutes} دقيقة · ${sessionsText(data.focusSessions)}" +
                " — الأسبوع: ${data.focusWeekMinutes} دقيقة"
        )
        views.setViewVisibility(
            R.id.widget_focus_row,
            if (data.settings.showFocus) View.VISIBLE else View.GONE
        )
    }

    private fun bindGoalLines(views: RemoteViews, data: WidgetData, palette: RafiqPalette) {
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
            }
        }
    }

    private fun sessionsText(count: Int): String = when (count) {
        1 -> "جلسة واحدة"
        2 -> "جلستان"
        else -> "$count جلسة"
    }
}
