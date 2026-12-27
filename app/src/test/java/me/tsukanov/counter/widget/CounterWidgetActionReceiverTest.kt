package me.tsukanov.counter.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.domain.IntegerCounter
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CounterWidgetActionReceiverTest {
    @Test
    fun buttonsCountByTheStepOfTheCounter() {
        val app = RuntimeEnvironment.getApplication()
        val storage = CounterApplication.component!!.localStorage()!!
        storage.write(IntegerCounter("Boxes"))
        storage.writeDetails("Boxes", "", 20, null, null)
        WidgetCounters(app).set(7, "Boxes")

        fun press(action: String) = CounterWidgetActionReceiver().onReceive(
            app,
            Intent(action).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7),
        )
        repeat(3) { press(CounterWidgetActionReceiver.ACTION_INCREMENT) }
        press(CounterWidgetActionReceiver.ACTION_DECREMENT)

        assertEquals(40, storage.read("Boxes")!!.value)
    }
}
