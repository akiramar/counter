package me.tsukanov.counter.activities

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.snackbar.Snackbar
import me.tsukanov.counter.CounterApplication
import me.tsukanov.counter.R
import me.tsukanov.counter.view.Themes

/** Lets the user drag counters and groups into the order in which all lists show them. */
class OrderActivity : MenuActivity() {
    /** Groups can share a name, so they are told apart by their ID. Counters have none. */
    private data class Item(
        val name: String,
        val groupId: Long?,
    )

    private val storage get() = CounterApplication.component!!.localStorage()!!
    private val items = mutableListOf<Item>()
    private val adapter = Adapter()
    private val touchHelper = ItemTouchHelper(DragCallback())

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.initCurrentTheme(PreferenceManager.getDefaultSharedPreferences(this))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_order)

        val toolbar = findViewById<MaterialToolbar>(R.id.orderToolbar)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        val list = findViewById<RecyclerView>(R.id.orderList)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        touchHelper.attachToRecyclerView(list)

        val toggle = findViewById<MaterialButtonToggleGroup>(R.id.orderToggle)
        val showsGroups = savedInstanceState?.getBoolean(EXTRA_GROUPS) ?: intent.getBooleanExtra(EXTRA_GROUPS, false)
        toggle.check(if (showsGroups) R.id.orderGroups else R.id.orderCounters)
        toggle.addOnButtonCheckedListener { _, _, isChecked -> if (isChecked) showItems() }

        findViewById<View>(R.id.orderByName).setOnClickListener { orderByName() }
    }

    override fun onResume() {
        super.onResume()
        showItems()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(EXTRA_GROUPS, showsGroups())
    }

    override fun showsGroups(): Boolean =
        findViewById<MaterialButtonToggleGroup>(R.id.orderToggle).checkedButtonId == R.id.orderGroups

    @SuppressLint("NotifyDataSetChanged") // The whole list is another one
    private fun showItems() {
        items.clear()
        if (showsGroups()) {
            storage.readGroups().mapTo(items) { Item(it.name, it.id) }
        } else {
            storage.readAll(false).mapTo(items) { Item(it!!.name, null) }
        }
        adapter.notifyDataSetChanged()
        findViewById<View>(R.id.orderEmpty).visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        findViewById<View>(R.id.orderByName).isEnabled = items.size > 1
    }

    private fun save(ordered: List<Item>, groups: Boolean) {
        if (groups) {
            storage.writeGroupOrder(ordered.map { it.groupId!! })
        } else {
            storage.writeOrder(ordered.map { it.name })
        }
    }

    private fun orderByName() {
        val previous = items.toList()
        val groups = showsGroups()
        save(emptyList(), groups)
        showItems()
        if (items != previous) {
            Snackbar.make(findViewById(R.id.orderList), R.string.order_by_name_done, UNDO_MILLIS)
                .setAnchorView(R.id.orderByName)
                .setAction(R.string.order_undo) {
                    save(previous, groups)
                    showItems()
                }.show()
        }
    }

    private fun move(from: Int, to: Int) {
        items.add(to, items.removeAt(from))
        adapter.notifyItemMoved(from, to)
    }

    private class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.orderName)
        val handle: View = view.findViewById(R.id.orderHandle)
    }

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        override fun getItemCount(): Int = items.size

        @SuppressLint("ClickableViewAccessibility") // Screen readers get the actions below instead of dragging
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val holder = Holder(LayoutInflater.from(parent.context).inflate(R.layout.order_row, parent, false))
            holder.handle.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    touchHelper.startDrag(holder)
                }
                false
            }
            addMoveAction(holder, R.string.order_move_up, -1)
            addMoveAction(holder, R.string.order_move_down, 1)
            return holder
        }

        private fun addMoveAction(
            holder: Holder,
            @StringRes label: Int,
            step: Int,
        ) {
            ViewCompat.addAccessibilityAction(holder.itemView, getString(label)) { _, _ ->
                val from = holder.bindingAdapterPosition
                val isPossible = from in items.indices && from + step in items.indices
                if (isPossible) {
                    move(from, from + step)
                    save(items, showsGroups())
                }
                isPossible
            }
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.name.text = items[position].name
        }
    }

    private inner class DragCallback : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
        private var hasMoved = false

        override fun onMove(
            list: RecyclerView,
            dragged: RecyclerView.ViewHolder,
            over: RecyclerView.ViewHolder,
        ): Boolean {
            move(dragged.bindingAdapterPosition, over.bindingAdapterPosition)
            hasMoved = true
            return true
        }

        override fun onSwiped(holder: RecyclerView.ViewHolder, direction: Int) = Unit

        override fun onSelectedChanged(holder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(holder, actionState)
            if (holder != null) {
                holder.itemView.isActivated = true
            } else if (hasMoved) {
                // Let go: saved right away, before another list can be shown
                hasMoved = false
                save(items, showsGroups())
            }
        }

        override fun clearView(list: RecyclerView, holder: RecyclerView.ViewHolder) {
            super.clearView(list, holder)
            holder.itemView.isActivated = false
        }
    }

    companion object {
        private const val UNDO_MILLIS = 8000

        /** Whether to start with groups instead of counters. */
        const val EXTRA_GROUPS: String = "me.tsukanov.counter.groups"
    }
}
