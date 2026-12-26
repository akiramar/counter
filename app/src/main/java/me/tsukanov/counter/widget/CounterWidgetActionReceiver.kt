package me.tsukanov.counter.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.repository.exceptions.MissingCounterException

/**
 * Handles the widget's + and − buttons. It isn't exported, so only the widget's own pending intents can
 * change counters.
 */
class CounterWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val counterName = WidgetCounters(context).get(appWidgetId) ?: return
        val storage = CounterApplication.component!!.localStorage()!!
        val direction =
            when (intent.action) {
                ACTION_INCREMENT -> 1
                ACTION_DECREMENT -> -1
                else -> return
            }
        try {
            // This notifies the app and redraws the widgets
            storage.click(counterName, direction * storage.readDetails(counterName).step)
        } catch (e: MissingCounterException) {
            CounterWidget.update(context, AppWidgetManager.getInstance(context), appWidgetId)
        }
    }

    companion object {
        const val ACTION_INCREMENT = "me.tsukanov.counter.widget.INCREMENT"
        const val ACTION_DECREMENT = "me.tsukanov.counter.widget.DECREMENT"
    }
}
