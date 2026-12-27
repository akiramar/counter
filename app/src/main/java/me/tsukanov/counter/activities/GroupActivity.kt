package me.tsukanov.counter.activities

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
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
import me.tsukanov.counter.view.GroupNumbers
import me.tsukanov.counter.view.Themes
import java.math.BigDecimal

/** Lets the user decide which counters belong together, and whether and how to add them up and compare them. */
class GroupActivity : MenuActivity() {
    private val storage get() = CounterApplication.component!!.localStorage()!!
    private val groupId: Long? get() = intent.getLongExtra(EXTRA_GROUP_ID, -1).takeIf { it >= 0 }
    private val rows = mutableListOf<Row>()
    private val sumSwitch get() = findViewById<MaterialSwitch>(R.id.group_sum)

    private class Row(
        val name: String,
        val checkBox: MaterialCheckBox,
        val sign: View,
        val factor: EditText,
    )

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
        val factors = savedInstanceState?.getStringArrayList(STATE_FACTORS)
        for (name in storage.readAll(true).map { it!!.name }) {
            val view = layoutInflater.inflate(R.layout.group_counter_row, list, false)
            val row =
                Row(
                    name,
                    view.findViewById(R.id.groupCounter),
                    view.findViewById(R.id.groupFactorSign),
                    view.findViewById(R.id.groupFactor),
                )
            row.checkBox.text = name
            row.checkBox.isChecked = name in checked
            row.checkBox.setOnCheckedChangeListener { _, _ -> showSumFields() }
            row.factor.contentDescription = getString(R.string.group_factor, name)
            row.factor.setText(
                factors?.getOrNull(rows.size) ?: GroupNumbers.toEdit(group?.factorOf(name) ?: BigDecimal.ONE),
            )
            rows.add(row)
            list.addView(view)
        }
        // The other fields restore themselves
        if (savedInstanceState == null && group != null) {
            findViewById<EditText>(R.id.group_name).setText(group.name)
            findViewById<EditText>(R.id.group_note).setText(group.note)
            sumSwitch.isChecked = group.showSum
            findViewById<EditText>(R.id.group_sum_name).setText(group.sumName)
            if (group.sumStart.signum() != 0) {
                findViewById<EditText>(R.id.group_sum_start).setText(GroupNumbers.toEdit(group.sumStart))
            }
            findViewById<MaterialSwitch>(R.id.group_ratio).isChecked = group.showRatio
        }
        sumSwitch.setOnCheckedChangeListener { _, _ -> showSumFields() }
    }

    /** Shows what is about the sum only if there is one, and factors only for counters in the group. */
    private fun showSumFields() {
        val hasSum = sumSwitch.isChecked
        findViewById<View>(R.id.group_sum_fields).visibility = if (hasSum) View.VISIBLE else View.GONE
        findViewById<View>(R.id.group_factor_hint).visibility = if (hasSum) View.VISIBLE else View.GONE
        for (row in rows) {
            val visibility = if (hasSum && row.checkBox.isChecked) View.VISIBLE else View.INVISIBLE
            row.sign.visibility = visibility
            row.factor.visibility = visibility
        }
    }

    override fun onResume() {
        super.onResume()
        // The switch may have been restored in the meantime
        showSumFields()
        // The settings, which can be opened from here, can remove or replace everything
        val isGroupGone = groupId != null && storage.readGroups().none { it.id == groupId }
        if (isGroupGone || storage.readAll(false).map { it!!.name } != rows.map { it.name }) {
            finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(STATE_CHECKED, ArrayList(checkedNames()))
        outState.putStringArrayList(STATE_FACTORS, ArrayList(rows.map { it.factor.text.toString() }))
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

    private fun checkedNames(): List<String> = rows.filter { it.checkBox.isChecked }.map { it.name }

    private fun save() {
        val names = checkedNames()
        if (names.isEmpty()) {
            Toast.makeText(this, R.string.group_no_counters, Toast.LENGTH_LONG).show()
            return
        }
        val checkedRows = rows.filter { it.checkBox.isChecked }
        val factors = checkedRows.associate { it.name to readNumber(it.factor, BigDecimal.ONE) }
        val start = readNumber(findViewById(R.id.group_sum_start), BigDecimal.ZERO)
        if (start == null || factors.values.any { it == null }) {
            return
        }
        val name = findViewById<EditText>(R.id.group_name).text.toString().trim()
        val id = storage.writeGroup(
            CounterGroup(
                groupId,
                name.ifEmpty { names.joinToString() },
                names,
                sumSwitch.isChecked,
                findViewById<MaterialSwitch>(R.id.group_ratio).isChecked,
                findViewById<EditText>(R.id.group_note).text.toString(),
                factors = factors.mapValues { it.value!! },
                sumName = findViewById<EditText>(R.id.group_sum_name).text.toString(),
                sumStart = start,
            ),
        )
        setResult(RESULT_OK, Intent().putExtra(EXTRA_GROUP_ID, id))
        finish()
    }

    /** Reads a number from [field], or [default] if it is empty. Points to the field and returns null if it's wrong. */
    private fun readNumber(field: EditText, default: BigDecimal): BigDecimal? {
        val text = field.text.toString()
        val number = if (text.isBlank()) default else CounterGroup.parseNumber(text)
        if (number == null && !sumSwitch.isChecked) {
            // It can't be seen, and isn't used
            return default
        }
        if (number == null) {
            field.error = getString(R.string.group_number_wrong)
            field.requestFocus()
        }
        return number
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
        private const val STATE_FACTORS = "factors"
    }
}
