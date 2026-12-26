package me.tsukanov.counter.activities

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.domain.CounterGroup
import me.tsukanov.counter.view.Themes

/** Lets the user decide which counters belong together, and whether to add them up and compare them. */
class GroupActivity : MenuActivity() {
    private val storage get() = CounterApplication.component!!.localStorage()!!
    private val groupId: Long? get() = intent.getLongExtra(EXTRA_GROUP_ID, -1).takeIf { it >= 0 }
    private val checkBoxes = mutableListOf<MaterialCheckBox>()

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.initCurrentTheme(PreferenceManager.getDefaultSharedPreferences(this))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_group)

        val toolbar = findViewById<MaterialToolbar>(R.id.groupToolbar)
        toolbar.setTitle(if (groupId == null) R.string.group_new else R.string.group_edit)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        val group = groupId?.let { id -> storage.readGroups().find { it.id == id } }
        val checked = savedInstanceState?.getStringArrayList(STATE_CHECKED) ?: group?.counterNames.orEmpty()
        val list = findViewById<LinearLayout>(R.id.groupCounters)
        for (counter in storage.readAll(true)) {
            val checkBox = MaterialCheckBox(this)
            checkBox.text = counter!!.name
            checkBox.isChecked = counter.name in checked
            checkBoxes.add(checkBox)
            list.addView(checkBox)
        }
        // The other fields restore themselves
        if (savedInstanceState == null && group != null) {
            findViewById<EditText>(R.id.group_name).setText(group.name)
            findViewById<EditText>(R.id.group_note).setText(group.note)
            findViewById<MaterialSwitch>(R.id.group_sum).isChecked = group.showSum
            findViewById<MaterialSwitch>(R.id.group_ratio).isChecked = group.showRatio
        }
    }

    override fun onResume() {
        super.onResume()
        // The settings, which can be opened from here, can remove or replace everything
        val isGroupGone = groupId != null && storage.readGroups().none { it.id == groupId }
        if (isGroupGone || storage.readAll(false).map { it!!.name } != checkBoxes.map { it.text.toString() }) {
            finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(STATE_CHECKED, ArrayList(checkedNames()))
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        super.onCreateOptionsMenu(menu)
        menuInflater.inflate(R.menu.group_menu, menu)
        menu.findItem(R.id.menu_delete_group).isVisible = groupId != null
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.menu_save_group -> {
            save()
            true
        }

        R.id.menu_delete_group -> {
            confirmDelete()
            true
        }

        else -> super.onOptionsItemSelected(item)
    }

    private fun checkedNames(): List<String> = checkBoxes.filter { it.isChecked }.map { it.text.toString() }

    private fun save() {
        val names = checkedNames()
        if (names.isEmpty()) {
            Toast.makeText(this, R.string.group_no_counters, Toast.LENGTH_LONG).show()
            return
        }
        val name = findViewById<EditText>(R.id.group_name).text.toString().trim()
        storage.writeGroup(
            CounterGroup(
                groupId,
                name.ifEmpty { names.joinToString() },
                names,
                findViewById<MaterialSwitch>(R.id.group_sum).isChecked,
                findViewById<MaterialSwitch>(R.id.group_ratio).isChecked,
                findViewById<EditText>(R.id.group_note).text.toString(),
            ),
        )
        finish()
    }

    private fun confirmDelete() {
        MaterialAlertDialogBuilder(this)
            .setMessage(R.string.group_delete_confirmation)
            .setPositiveButton(R.string.dialog_button_delete) { _, _ ->
                storage.deleteGroup(groupId!!)
                finish()
            }.setNegativeButton(R.string.dialog_button_cancel, null)
            .show()
    }

    companion object {
        const val EXTRA_GROUP_ID: String = "groupId"
        private const val STATE_CHECKED = "checked"
    }
}
