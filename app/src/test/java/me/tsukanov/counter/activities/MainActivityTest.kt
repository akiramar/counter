package me.tsukanov.counter.activities

import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.widget.LinearLayout
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.infrastructure.BroadcastHelper
import me.tsukanov.counter.view.CountersListFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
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

    private val storage get() = CounterApplication.component!!.localStorage()!!

    private fun addGroup(name: String, vararg counters: String): Long {
        counters.forEach { storage.write(IntegerCounter(it)) }
        return storage.writeGroup(CounterGroup(null, name, counters.toList(), showSum = false, showRatio = false))
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun title(activity: ActivityController<MainActivity>): String {
        idle()
        return activity.get().findViewById<MaterialToolbar>(R.id.mainToolbar).title.toString()
    }

    private fun open(activity: ActivityController<MainActivity>, groupId: Long) {
        activity.get().supportFragmentManager.setFragmentResult(
            CountersListFragment.RESULT_SHOW_GROUP,
            Bundle().apply { putLong(CountersListFragment.RESULT_GROUP_ID, groupId) },
        )
        idle()
    }

    private fun open(activity: ActivityController<MainActivity>, counter: String) {
        BroadcastHelper(activity.get()).sendSelectCounterBroadcast(counter)
        idle()
    }

    private fun back(activity: ActivityController<MainActivity>) {
        activity.get().onBackPressedDispatcher.onBackPressed()
        idle()
    }

    @Test
    fun aGroupShowsItsCountersAndIsRemembered() {
        storage.write(IntegerCounter("Other"))
        val id = addGroup("Drinks", "Coffee", "Water")
        val first = Robolectric.buildActivity(MainActivity::class.java).setup()

        open(first, id)
        assertEquals("Drinks", title(first))
        assertEquals(2, first.get().findViewById<LinearLayout>(R.id.severalRows).childCount)
        first.pause().stop().destroy()

        val second = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertEquals("Drinks", title(second))

        // The last one opened is remembered, also when it is a counter
        open(second, "Water")
        assertEquals("Water", title(second))
        second.pause().stop().destroy()
        assertEquals("Water", title(Robolectric.buildActivity(MainActivity::class.java).setup()))
    }

    @Test
    fun backReturnsFromACounterToItsGroup() {
        val id = addGroup("Drinks", "Coffee", "Water")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        open(activity, id)
        open(activity, "Water")
        activity.recreate()
        assertEquals("Water", title(activity))

        back(activity)
        assertEquals("Drinks", title(activity))
        assertFalse(activity.get().isFinishing)

        back(activity)
        assertTrue(activity.get().isFinishing)
    }

    @Test
    fun withoutItsGroupTheActiveCounterIsShown() {
        val id = addGroup("Drinks", "Coffee")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        open(activity, "Coffee")
        open(activity, id)
        activity.pause()
        storage.deleteGroup(id)
        activity.resume()
        assertEquals("Coffee", title(activity))

        back(activity)
        assertTrue(activity.get().isFinishing)
    }

    @Test
    fun aWidgetOpensItsCounterOnlyOnce() {
        val id = addGroup("Drinks", "Coffee", "Water")
        PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.getApplication())
            .edit().putString(SharedPrefKeys.ACTIVE_GROUP.key, id.toString()).commit()
        val intent = Intent().putExtra(BroadcastHelper.EXTRA_COUNTER_NAME, "Water")
        val activity = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
        assertEquals("Water", title(activity))

        open(activity, "Coffee")
        activity.recreate()
        assertEquals("Coffee", title(activity))
    }
}
