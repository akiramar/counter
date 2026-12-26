package me.tsukanov.counter.infrastructure

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BroadcastHelperTest {
    @Test
    fun broadcastsStayInTheApp() {
        val app = RuntimeEnvironment.getApplication()
        val helper = BroadcastHelper(app)

        helper.sendBroadcast(Actions.COUNTER_SET_CHANGE)
        helper.sendSelectCounterBroadcast("P")

        assertEquals(listOf(app.packageName, app.packageName), shadowOf(app).broadcastIntents.map { it.`package` })
    }
}
