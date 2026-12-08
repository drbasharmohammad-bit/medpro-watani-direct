package sy.medpro.watani.ui.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import sy.medpro.watani.MainActivity
import sy.medpro.watani.R
import sy.medpro.watani.data.CountdownMath
import sy.medpro.watani.data.DayGoalItem
import sy.medpro.watani.data.WidgetCountdownStyle
import sy.medpro.watani.data.WidgetQuickAction
import sy.medpro.watani.data.WidgetShapeMath

/**
 * The RemoteViews bindings of the widget family (moved verbatim
 * out of [Widgets] — batch 5.8): background photo/overlay, the
 * countdown chip, question progress, goal lines, quick-action
 * buttons and the open-app tap. Pure view binding: every value
 * comes from the [WidgetData] snapshot [Widgets.loadData] built.
 */
internal object WidgetBindings {

    // 1.2.78 — compact-widget thresholds (named, was MagicNumber):
    // the chip needs ~134dp, the days row ~121dp at 54sp (see bindChronometer).
    private const val COMPACT_MAX_WIDTH_DP = 165
    private const val COMPACT_MAX_HEIGHT_DP = 170
    private const val COMPACT_DAYS_COUNT = 100
    private const val COMPACT_DAYS_TEXT_SP = 40f
    private const val COMPACT_CHRONO_TEXT_SP = 18f

    // ------------------------- bindings -------------------------

    /** Photo plus the generated blend overlay. Plain mode hides
     * both and the root's burgundy gradient drawable shows instead.
     *
     * 1.2.27 (doctor's device report — photo corner outside the
     * corner arc): BOTH layers are now sent as bitmaps
     * pre-clipped in code to the widget's own round-rect path
     * (radius [WidgetShapeMath.CORNER_RADIUS_DP] at the instance's
     * real size), so no pixel can land outside the arc on any
     * launcher. Before, the photo relied on clipToOutline in the
     * host process (not applied to the ImageView content on the
     * doctor's launcher) and the overlay had no clipping at all.
     * Any bitmap failure hides the photo (the maroon gradient
     * root is the designed fallback) rather than breaking the
     * widget — never the raw unclipped resource, whose square
     * corners would poke outside the corner arc on launchers
     * that ignore clipToOutline (1.2.78, B2). */
    internal fun bindBackground(
        views: RemoteViews,
        context: Context,
        data: WidgetData,
        sizeDp: Pair<Int, Int>
    ) {
        val index = data.landmarkIndex
        if (index == null) {
            views.setViewVisibility(R.id.widget_photo, View.GONE)
            views.setViewVisibility(R.id.widget_overlay, View.GONE)
            return
        }
        val density = context.resources.displayMetrics.density
        val (widthPx, heightPx) = WidgetShapeMath.bitmapSizePx(sizeDp.first, sizeDp.second, density)
        val radiusPx = WidgetShapeMath.radiusPx(sizeDp.first, sizeDp.second, density)
        val photo = WidgetPhotos.rounded(
            context, LandmarkLibrary.all[index].drawableRes, widthPx, heightPx, radiusPx
        )
        if (photo != null) {
            views.setImageViewBitmap(R.id.widget_photo, photo)
            views.setViewVisibility(R.id.widget_photo, View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.widget_photo, View.GONE)
        }
        views.setImageViewBitmap(
            R.id.widget_overlay,
            WidgetOverlay.bitmap(data.settings.dimPercent, widthPx, heightPx, radiusPx)
        )
        views.setViewVisibility(R.id.widget_overlay, View.VISIBLE)
    }

    /**
     * The live countdown chip. Styles (student's choice):
     * - DAYS_AND_TIME: within-day remainder on a count-down
     *   Chronometer (bare HH:MM:SS — no unit labels, by the
     *   doctor's device ruling 16 Nov 14:43).
     * - FULL_DIGITAL: one Chronometer over the TOTAL remaining
     *   time; the days row hides (its value is inside the total).
     * - DAYS_ONLY: no chip at all.
     * Past the exam moment the chip hides and the arrival line
     * shows instead (a count-down Chronometer past its base
     * would render negative garbage).
     */
    internal fun bindChronometer(
        views: RemoteViews,
        data: WidgetData,
        sizeDp: Pair<Int, Int>? = null
    ) {
        if (data.remainingMillis <= 0L) {
            views.setViewVisibility(R.id.widget_days_row, View.GONE)
            views.setViewVisibility(R.id.widget_chip, View.GONE)
            views.setViewVisibility(R.id.widget_expired, View.VISIBLE)
            return
        }
        // 1.2.78 (B1b): safety net for a shrunken countdown widget —
        // the days number (54sp) and the HH:MM:SS chip (23sp) are
        // fixed sizes, so on a narrow/short placement they clip at
        // the edges. Shrink both before binding when the instance
        // reports a compact size. Thresholds from the layout math
        // (widget_countdown.xml, 14dp padding each side): the chip
        // needs 8 monospace chars at 23sp (~110dp) + 24dp chip
        // padding = ~134dp, so a width under 165dp clips it; the
        // days row needs ~121dp at 54sp for two digits, so three
        // digits (days >= 100) always take the small size.
        val compact = sizeDp != null &&
            (sizeDp.first < COMPACT_MAX_WIDTH_DP || sizeDp.second < COMPACT_MAX_HEIGHT_DP || data.days >= COMPACT_DAYS_COUNT)
        if (compact) {
            views.setTextViewTextSize(R.id.widget_days, TypedValue.COMPLEX_UNIT_SP, COMPACT_DAYS_TEXT_SP)
            views.setTextViewTextSize(R.id.widget_chrono, TypedValue.COMPLEX_UNIT_SP, COMPACT_CHRONO_TEXT_SP)
        }
        views.setViewVisibility(R.id.widget_expired, View.GONE)
        views.setTextViewText(R.id.widget_days, data.days.toString())
        when (data.settings.countdownStyle) {
            WidgetCountdownStyle.DAYS_ONLY -> {
                views.setViewVisibility(R.id.widget_days_row, View.VISIBLE)
                views.setViewVisibility(R.id.widget_chip, View.GONE)
            }
            WidgetCountdownStyle.FULL_DIGITAL -> {
                views.setViewVisibility(R.id.widget_days_row, View.GONE)
                views.setViewVisibility(R.id.widget_chip, View.VISIBLE)
                seedChrono(views, SystemClock.elapsedRealtime() + data.remainingMillis)
            }
            WidgetCountdownStyle.DAYS_AND_TIME -> {
                views.setViewVisibility(R.id.widget_days_row, View.VISIBLE)
                views.setViewVisibility(R.id.widget_chip, View.VISIBLE)
                seedChrono(
                    views,
                    CountdownMath.chronometerBase(
                        SystemClock.elapsedRealtime(), data.withinDayMillis
                    )
                )
            }
        }
    }

    private fun seedChrono(views: RemoteViews, base: Long) {
        views.setChronometer(R.id.widget_chrono, base, "%s", true)
        views.setChronometerCountDown(R.id.widget_chrono, true)
        views.setViewVisibility(R.id.widget_chrono, View.VISIBLE)
    }

    /** Today's question progress against the student's OWN target.
     * No target set → an invitation to set one, never an imposed
     * auto number (doctor's standing ruling). */
    internal fun bindQuestionProgress(views: RemoteViews, data: WidgetData) {
        views.setViewVisibility(
            R.id.widget_questions_block,
            if (data.settings.showQuestions) View.VISIBLE else View.GONE
        )
        if (!data.settings.showQuestions) return
        val target = data.questionTarget
        if (target == null) {
            views.setTextViewText(R.id.widget_goal_text, data.doneToday.toString())
            views.setTextViewText(R.id.widget_goal_caption, "اضبط هدفك اليومي من التطبيق")
            views.setProgressBar(R.id.widget_goal_progress, Widgets.PROGRESS_MAX, 0, false)
        } else {
            views.setTextViewText(
                R.id.widget_goal_text, "${data.doneToday} من $target"
            )
            views.setTextViewText(R.id.widget_goal_caption, "هدف اليوم: $target سؤالًا")
            views.setProgressBar(
                R.id.widget_goal_progress, Widgets.PROGRESS_MAX,
                CountdownMath.progressPercent(data.doneToday, target), false
            )
        }
    }

    /** Free-text goals on the large widget's dark panel: done
     * items get a gold check, pending ones a hollow circle;
     * unused lines hide. An empty day shows one invitation line. */
    internal fun bindGoalLines(views: RemoteViews, items: List<DayGoalItem>, lineIds: List<Int>) {
        if (items.isEmpty()) {
            views.setTextViewText(R.id.widget_goal_line_1, "لا أهداف مكتوبة لليوم — أضفها من التطبيق")
            views.setViewVisibility(R.id.widget_goal_line_1, View.VISIBLE)
            lineIds.drop(1).forEach { views.setViewVisibility(it, View.GONE) }
            return
        }
        lineIds.forEachIndexed { index, viewId ->
            val item = items.getOrNull(index)
            if (item == null) {
                views.setViewVisibility(viewId, View.GONE)
            } else {
                views.setTextViewText(viewId, (if (item.done) "✓ " else "○ ") + item.text)
                views.setTextColor(viewId, if (item.done) 0xFFE9C767.toInt() else 0xFFFAF4E6.toInt())
                views.setViewVisibility(viewId, View.VISIBLE)
            }
        }
    }

    /**
     * Quick-action buttons: each visible slot binds the student's
     * chosen action (in his order) with its OWN PendingIntent —
     * a unique intent action string and request code per
     * (action × widget kind), so intents can never merge and a
     * tap always lands on that button's intended screen.
     */
    internal fun bindButtons(
        context: Context,
        views: RemoteViews,
        data: WidgetData,
        kind: Int,
        slots: List<Triple<Int, Int, Int>>
    ) {
        val actions = if (data.settings.showButtons) data.settings.quickActions else emptyList()
        views.setViewVisibility(
            R.id.widget_buttons_row,
            if (actions.isEmpty()) View.GONE else View.VISIBLE
        )
        if (actions.isEmpty()) return
        slots.forEachIndexed { index, (boxId, iconId, textId) ->
            val action = actions.getOrNull(index)
            if (action == null) {
                views.setViewVisibility(boxId, View.GONE)
            } else {
                views.setViewVisibility(boxId, View.VISIBLE)
                views.setImageViewResource(iconId, iconFor(action, kind))
                views.setTextViewText(textId, labelFor(action))
                views.setOnClickPendingIntent(boxId, routePendingIntent(context, action, kind))
            }
        }
    }

    private fun iconFor(action: WidgetQuickAction, kind: Int): Int = when (action) {
        WidgetQuickAction.FOCUS -> if (kind == Widgets.KIND_LARGE) R.drawable.ic_w_play else R.drawable.ic_w_clock
        WidgetQuickAction.MISTAKES -> R.drawable.ic_w_alert
        WidgetQuickAction.QUESTIONS -> R.drawable.ic_w_question
        WidgetQuickAction.LIBRARY -> R.drawable.ic_w_book
    }

    /**
     * Short labels on every size — the long large-widget forms
     * («بنك أخطائي», «أسئلة اليوم», «ابدأ تركيز») clipped on the
     * doctor's real device (MIUI squeezed the buttons until the
     * text cut off, 16 Nov 14:43). Short forms + singleLine in
     * the layouts guarantee no button text can ever clip; the
     * routing destination is unchanged.
     */
    private fun labelFor(action: WidgetQuickAction): String = when (action) {
        WidgetQuickAction.FOCUS -> "تركيز"
        WidgetQuickAction.MISTAKES -> "أخطائي"
        WidgetQuickAction.QUESTIONS -> "أسئلة"
        WidgetQuickAction.LIBRARY -> "المكتبة"
    }

    /** One independent PendingIntent per (action × kind): the
     * unique action string is what keeps Android from merging
     * intents that differ only by extras. */
    private fun routePendingIntent(
        context: Context,
        action: WidgetQuickAction,
        kind: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            this.action = "sy.medpro.watani.widget.OPEN_${action.name}_K$kind"
            putExtra(WidgetRouter.EXTRA_ROUTE, action.route)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        WidgetRouter.stampRoute(intent, context)
        val requestCode = Widgets.REQUEST_CODE_BASE + kind * Widgets.REQUEST_CODE_KIND_STEP + action.ordinal
        return PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun bindOpenApp(context: Context, views: RemoteViews, rootId: Int) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(rootId, pending)
    }

}
