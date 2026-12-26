package me.tsukanov.counter.activities

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.drawerlayout.widget.DrawerLayout
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.infrastructure.Actions
import me.tsukanov.counter.infrastructure.BroadcastHelper
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import me.tsukanov.counter.view.CounterFragment
import me.tsukanov.counter.view.CounterImport
import me.tsukanov.counter.view.CountersListFragment
import me.tsukanov.counter.view.SeveralCountersFragment
import me.tsukanov.counter.view.Themes.Companion.initCurrentTheme
import me.tsukanov.counter.view.dialogs.SelectCountersDialog

class MainActivity : MenuActivity() {
    private var toolbar: MaterialToolbar? = null
    private var navigationLayout: DrawerLayout? = null
    private var sharedPrefs: SharedPreferences? = null
    private var menuFrame: FrameLayout? = null
    private var selectedCounterName: String? = null
    private var selectedCounterFragment: CounterFragment? = null
    private val counterChangeReceiver = CounterChangeReceiver()

    /** Whether to show the selected counters together, if there are enough of them. */
    private var showsSeveral = true
    private val backToSeveral =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                if (isNavigationOpen) closeNavigation() else showSeveral()
            }
        }

    public override fun onCreate(savedInstanceState: Bundle?) {
        sharedPrefs = PreferenceManager.getDefaultSharedPreferences(this)
        registerIntentReceivers()

        super.onCreate(savedInstanceState)

        setContentView(R.layout.layout_main)

        toolbar = findViewById(R.id.mainToolbar)
        toolbar?.setNavigationOnClickListener { v: View? -> openDrawer() }
        setSupportActionBar(toolbar)

        navigationLayout = findViewById(R.id.mainNavigationLayout)
        menuFrame = findViewById(R.id.mainMenuFrame)

        if (savedInstanceState == null) {
            importSharedFile(intent)
        }
        selectCounterFromIntent(intent)
        savedInstanceState?.let { showsSeveral = it.getBoolean(STATE_SHOWS_SEVERAL) }

        onBackPressedDispatcher.addCallback(this, backToSeveral)
        supportFragmentManager.setFragmentResultListener(SelectCountersDialog.RESULT_SHOW, this) { _, _ ->
            val selected = CounterApplication.component!!.localStorage()!!.readShown()
            if (selected.size > 1) {
                showSeveral()
            } else {
                switchCounter(selected.firstOrNull() ?: findActiveCounter()!!.name)
            }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(counterChangeReceiver)
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SHOWS_SEVERAL, showsSeveral)
    }

    /** Imports counters from a CSV file opened with or shared to the app. */
    private fun importSharedFile(intent: Intent) {
        val uri =
            when (intent.action) {
                Intent.ACTION_VIEW -> intent.data
                Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                else -> null
            } ?: return
        CounterImport(this) {
            initCountersList()
            switchCounter(findActiveCounter()!!.name)
        }.start(uri)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        selectCounterFromIntent(intent)
    }

    /** Opens the counter named in the intent, such as the one a home screen widget shows. */
    private fun selectCounterFromIntent(intent: Intent) {
        val counterName = intent.getStringExtra(BroadcastHelper.EXTRA_COUNTER_NAME) ?: return
        // onResume opens the active counter
        showsSeveral = false
        sharedPrefs!!.edit { putString(SharedPrefKeys.ACTIVE_COUNTER.key, counterName) }
    }

    private fun registerIntentReceivers() {
        val counterSelectionFilter =
            IntentFilter(Actions.SELECT_COUNTER.actionName)
        counterSelectionFilter.addCategory(Intent.CATEGORY_DEFAULT)
        ContextCompat.registerReceiver(
            this,
            counterChangeReceiver,
            counterSelectionFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onResume() {
        super.onResume()

        initCurrentTheme(sharedPrefs!!)

        initCountersList()
        if (showsSeveral && hasSeveral()) {
            showSeveral()
        } else {
            switchCounter(findActiveCounter()!!.name)
        }

        if (sharedPrefs!!.getBoolean(SharedPrefKeys.KEEP_SCREEN_ON.key, false)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun initCountersList() {
        val transaction = this.supportFragmentManager.beginTransaction()
        transaction.replace(R.id.mainMenuFrame, CountersListFragment())
        transaction.commit()
    }

    private fun switchCounter(counterName: String) {
        this.selectedCounterName = counterName
        showsSeveral = false
        backToSeveral.isEnabled = hasSeveral()

        val bundle = Bundle()
        bundle.putString(CounterFragment.COUNTER_NAME_ATTRIBUTE, counterName)

        selectedCounterFragment = CounterFragment()
        selectedCounterFragment!!.arguments = bundle
        supportFragmentManager
            .beginTransaction()
            .replace(R.id.mainContentFrame, selectedCounterFragment!!)
            .commitAllowingStateLoss()

        toolbar!!.title = titleOf(counterName)

        if (isNavigationOpen) {
            closeNavigation()
        }
    }

    /** Shows the selected counters together. There have to be at least two. */
    private fun showSeveral() {
        showsSeveral = true
        selectedCounterFragment = null
        // Remembered as the active one when the app is closed
        selectedCounterName = findActiveCounter()!!.name
        supportFragmentManager
            .beginTransaction()
            .replace(R.id.mainContentFrame, SeveralCountersFragment())
            .commitAllowingStateLoss()

        toolbar!!.setTitle(R.string.selected_counters)
        backToSeveral.isEnabled = false

        if (isNavigationOpen) {
            closeNavigation()
        }
    }

    private fun hasSeveral(): Boolean = CounterApplication.component!!.localStorage()!!.readShown().size > 1

    private fun titleOf(counterName: String): String = try {
        CounterApplication.component!!.localStorage()!!.readDetails(counterName).title(counterName)
    } catch (e: MissingCounterException) {
        Log.w(TAG, "The counter was deleted in the meantime", e)
        counterName
    }

    /**
     * Finds which counter is selected based on priority.
     *
     *
     *  1. From value stored during the previous session
     *  1. First of the stored counters *(default one will be generated if none are present)*
     *
     */
    private fun findActiveCounter(): IntegerCounter? {
        val storage = CounterApplication.component!!.localStorage()

        val savedActiveCounter =
            sharedPrefs!!.getString(SharedPrefKeys.ACTIVE_COUNTER.key, null)

        // Checking whether it still exists...
        if (savedActiveCounter != null) {
            try {
                return storage!!.read(savedActiveCounter)
            } catch (e: MissingCounterException) {
                // No need to do anything.
            }
        }

        return storage!!.readAll(true)[0]
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        // Since there's no way to keep track of these events from the fragment side, we have to pass
        // them to it for processing.
        return super.onKeyDown(keyCode, event) ||
            selectedCounterFragment?.onKeyDown(keyCode, event) == true
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        super.onCreateOptionsMenu(menu)
        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            menu.findItem(R.id.menu_overview).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        return true
    }

    @SuppressLint("ApplySharedPref")
    override fun onPause() {
        super.onPause()

        val prefsEditor = sharedPrefs!!.edit()
        prefsEditor.putString(SharedPrefKeys.ACTIVE_COUNTER.key, selectedCounterName)
        prefsEditor.commit()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        android.R.id.home -> {
            if (isNavigationOpen) {
                closeNavigation()
            } else {
                openDrawer()
            }
            true
        }

        else -> super.onOptionsItemSelected(item)
    }

    private val isNavigationOpen: Boolean
        get() = navigationLayout!!.isDrawerOpen(menuFrame!!)

    private fun closeNavigation() {
        navigationLayout!!.closeDrawer(menuFrame!!)
    }

    private fun openDrawer() {
        navigationLayout!!.openDrawer(menuFrame!!)
    }

    private inner class CounterChangeReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val counterName = intent.getStringExtra(BroadcastHelper.EXTRA_COUNTER_NAME) ?: return
            Log.d(
                TAG,
                String.format(
                    "Received counter change broadcast. Switching to counter \"%s\"",
                    counterName,
                ),
            )
            switchCounter(counterName)
        }
    }

    companion object {
        private val TAG: String = MainActivity::class.java.simpleName
        private const val STATE_SHOWS_SEVERAL = "showsSeveral"
    }
}
