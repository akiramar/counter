package me.tsukanov.counter.activities

import android.annotation.SuppressLint
import android.content.Intent
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.menu.MenuBuilder
import me.tsukanov.counter.R

/** A screen whose menu leads to the overview, the order of lists, the settings and the information about the app. */
abstract class MenuActivity : AppCompatActivity() {
    @SuppressLint("RestrictedApi") // There is no public way to show icons in the overflow menu
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        (menu as? MenuBuilder)?.setOptionalIconsVisible(true)
        for ((id, screen) in SCREENS) {
            menu.findItem(id).isVisible = screen != javaClass
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val screen = SCREENS[item.itemId] ?: return super.onOptionsItemSelected(item)
        // Returns to a screen that is already open, so that they don't pile up behind the back button
        startActivity(
            Intent(this, screen)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(OrderActivity.EXTRA_GROUPS, showsGroups()),
        )
        return true
    }

    /** Whether this screen lists groups, so that their order is the one to change from it. */
    protected open fun showsGroups(): Boolean = false

    private companion object {
        val SCREENS =
            mapOf(
                R.id.menu_overview to OverviewActivity::class.java,
                R.id.menu_order to OrderActivity::class.java,
                R.id.menu_settings to SettingsActivity::class.java,
                R.id.menu_about to AboutActivity::class.java,
            )
    }
}
