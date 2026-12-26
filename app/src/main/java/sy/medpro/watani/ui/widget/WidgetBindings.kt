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
import sy.medpro.watani.data.WidgetCountdownStyle
import sy.medpro.watani.data.WidgetShapeMath

/**
 * The shared RemoteViews bindings of the widget family:
 * background photo/overlay, the countdown chip, the routed
 * button PendingIntent and the open-app tap. The Rafiq
 * medium/large content binds in [RafiqWidgetBindings]. Pure
 * view binding: every value comes from the [WidgetData]
 * snapshot [Widgets.loadData] built.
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

    /**
     * One independent PendingIntent per (route × widget kind): the
     * unique action string is what keeps Android from merging
     * intents that differ only by extras. Used by the Rafiq
     * buttons («سؤال سريع» / «تركيز 25 دقيقة»).
     */
    internal fun routePendingIntent(
        context: Context,
        route: String,
        actionName: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = actionName
            putExtra(WidgetRouter.EXTRA_ROUTE, route)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        WidgetRouter.stampRoute(intent, context)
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
