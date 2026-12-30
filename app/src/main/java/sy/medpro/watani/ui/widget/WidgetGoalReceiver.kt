package sy.medpro.watani.ui.widget

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import sy.medpro.watani.data.DayGoalsMath
import sy.medpro.watani.data.DayGoalsStore

/**
 * تأشير هدف اليوم من ويدجت «رفيق ميد برو» نفسه (1.2.114):
 * نقرة سطر الهدف تقلب حالته في المخزن الحقيقي نفسه الذي تقرأه
 * الرئيسية والويدجت، ثم تُحدَّث كل الويدجتات فوراً. مستقبِل
 * غير مصدَّر — لا يصله إلا PendingIntent الويدجت.
 */
class WidgetGoalReceiver : BroadcastReceiver() {

    @Suppress("ReturnCount") // 1.2.114 guard exits
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_TOGGLE_GOAL) return
        val goalId = intent.getIntExtra(EXTRA_GOAL_ID, Int.MIN_VALUE)
        if (goalId == Int.MIN_VALUE) return
        val appContext = context.applicationContext
        val items = DayGoalsStore.todayItems(appContext)
        val toggled = DayGoalsMath.toggleItem(items, goalId)
        if (toggled == items) return
        DayGoalsStore.saveItems(appContext, toggled)
        Widgets.updateAll(appContext)
    }

    companion object {
        const val ACTION_TOGGLE_GOAL = "sy.medpro.watani.action.WIDGET_TOGGLE_GOAL"
        const val EXTRA_GOAL_ID = "goal_id"
        private const val REQ_GOAL_BASE = 7300
        private const val REQ_GOAL_KIND_STEP = 10

        fun togglePendingIntent(
            context: Context,
            goalId: Int,
            kind: Int,
            index: Int
        ): PendingIntent {
            val intent = Intent(context, WidgetGoalReceiver::class.java).apply {
                action = ACTION_TOGGLE_GOAL
                putExtra(EXTRA_GOAL_ID, goalId)
                // data فريدة حتى لا يدمج النظام نيات الأهداف المختلفة.
                data = android.net.Uri.parse("medpro://widget-goal/$kind/$index/$goalId")
            }
            return PendingIntent.getBroadcast(
                context,
                REQ_GOAL_BASE + kind * REQ_GOAL_KIND_STEP + index,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
