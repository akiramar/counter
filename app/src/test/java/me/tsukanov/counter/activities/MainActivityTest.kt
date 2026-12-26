package me.tsukanov.counter.activities

import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityTest {
    private fun receivers(): List<String> {
        shadowOf(Looper.getMainLooper()).idle()
        return shadowOf(RuntimeEnvironment.getApplication()).registeredReceivers
            .map { it.broadcastReceiver.javaClass.name }
            .filter { it.startsWith("me.tsukanov.counter.activities") || it.startsWith("me.tsukanov.counter.view") }
            .sorted()
    }

    @Test
    fun receiversDoNotPileUp() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        val first = receivers()
        assertEquals(first.toString(), 2, first.size)

        repeat(3) { activity.pause().stop().restart().start().resume() }
        assertEquals(first, receivers())

        activity.recreate()
        assertEquals(first, receivers())

        activity.pause().stop().destroy()
        assertEquals(emptyList<String>(), receivers())
    }
}
