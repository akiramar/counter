package me.tsukanov.counter.activities

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import me.tsukanov.counter.R
import me.tsukanov.counter.view.AboutFragment
import me.tsukanov.counter.view.Themes

/** Shows who made the app, its version and its license. */
class AboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.initCurrentTheme(PreferenceManager.getDefaultSharedPreferences(this))
        super.onCreate(savedInstanceState)
        // The same frame with a toolbar as the settings have
        setContentView(R.layout.layout_settings)

        val toolbar = findViewById<MaterialToolbar>(R.id.settingsToolbar)
        toolbar.setTitle(R.string.menu_about)
        toolbar.setNavigationOnClickListener { finish() }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().replace(R.id.settingsFrame, AboutFragment()).commit()
        }
    }
}
