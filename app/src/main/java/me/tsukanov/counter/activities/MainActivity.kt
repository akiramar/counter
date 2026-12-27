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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.drawerlayout.widget.DrawerLayout
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.snackbar.Snackbar
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.SharedPrefKeys
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.domain.IntegerCounter
import me.tsukanov.counter.infrastructure.Actions
import me.tsukanov.counter.infrastructure.AutoBackupJob
import me.tsukanov.counter.infrastructure.BroadcastHelper
import me.tsukanov.counter.repository.exceptions.MissingCounterException
import me.tsukanov.counter.view.CounterFragment
import me.tsukanov.counter.view.CounterImport
import me.tsukanov.counter.view.CountersListFragment
import me.tsukanov.counter.view.SeveralCountersFragment
import me.tsukanov.counter.view.Themes.Companion.initCurrentTheme

class MainActivity : MenuActivity() {
    private var toolbar: MaterialToolbar? = null
    private var navigationLayout: DrawerLayout? = null
    private var sharedPrefs: SharedPreferences? = null
    private var menuFrame: FrameLayout? = null
    private var selectedCounterName: String? = null
    private var selectedCounterFragment: CounterFragment? = null
    private val counterChangeReceiver = CounterChangeReceiver()

    /** The group from which the shown counter was opened. */
    private var previousGroupId: Long? = null
    private val backToGroup =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                val group = findGroup(previousGroupId)
                when {
                    isNavigationOpen -> closeNavigation()
                    group != null -> showGroup(group)
                    else -> isEnabled = false
                }
            }
        }
    private val newGroup =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val id = result.data?.getLongExtra(GroupActivity.EXTRA_GROUP_ID, -1)
            if (result.resultCode == RESULT_OK && id != null) {
                // onResume opens it
                writeActiveGroup(id)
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
            selectCounterFromIntent(intent)
            AutoBackupJob.run(this) { isInOrder -> if (!isInOrder) warnAboutBackup() }
        } else {
            previousGroupId = savedInstanceState.getLong(STATE_PREVIOUS_GROUP, -1).takeIf { it >= 0 }
        }

        onBackPressedDispatcher.addCallback(this, backToGroup)
        supportFragmentManager.setFragmentResultListener(CountersListFragment.RESULT_SHOW_GROUP, this) { _, result ->
            findGroup(result.getLong(CountersListFragment.RESULT_GROUP_ID))?.let(::showGroup)
        }
        supportFragmentManager.setFragmentResultListener(CountersListFragment.RESULT_NEW_GROUP, this) { _, _ ->
            newGroup.launch(Intent(this, GroupActivity::class.java))
        }
    }

    override fun onDestroy() {
        unregisterReceiver(counterChangeReceiver)
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        previousGroupId?.let { outState.putLong(STATE_PREVIOUS_GROUP, it) }
    }

    private fun warnAboutBackup() {
        if (isFinishing || isDestroyed) {
            return
        }
        Snackbar.make(navigationLayout!!, R.string.auto_backup_warning, Snackbar.LENGTH_LONG)
            .setAction(R.string.menu_settings) { startActivity(Intent(this, SettingsActivity::class.java)) }
            .show()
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
        previousGroupId = null
        writeActiveGroup(null)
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
        val group = findGroup(readActiveGroup())
        if (group != null) showGroup(group) else switchCounter(findActiveCounter()!!.name)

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
        readActiveGroup()?.let { previousGroupId = it }
        writeActiveGroup(null)
        backToGroup.isEnabled = findGroup(previousGroupId) != null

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

    /** Shows all counters of the group together. */
    private fun showGroup(group: CounterGroup) {
        writeActiveGroup(group.id)
        previousGroupId = null
        selectedCounterFragment = null
        // Remembered as the active one when the app is closed
        selectedCounterName = findActiveCounter()!!.name
        supportFragmentManager
            .beginTransaction()
            .replace(R.id.mainContentFrame, SeveralCountersFragment.forGroup(group.id!!))
            .commitAllowingStateLoss()

        toolbar!!.title = group.name
        backToGroup.isEnabled = false

        if (isNavigationOpen) {
            closeNavigation()
        }
    }

    /** Finds a group that still exists and has counters. */
    private fun findGroup(id: Long?): CounterGroup? = id?.let {
        CounterApplication.component!!.localStorage()!!.readGroups().find {
            it.id == id && it.counterNames.isNotEmpty()
        }
    }

    private fun readActiveGroup(): Long? =
        sharedPrefs!!.getString(SharedPrefKeys.ACTIVE_GROUP.key, null)?.toLongOrNull()

    private fun writeActiveGroup(id: Long?) =
        sharedPrefs!!.edit { putString(SharedPrefKeys.ACTIVE_GROUP.key, id?.toString()) }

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
        private const val STATE_PREVIOUS_GROUP = "previousGroup"
    }
}
