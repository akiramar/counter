package me.tsukanov.counter.view

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.util.Log
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.tsukanov.counter.BuildConfig
import me.tsukanov.counter.R

class AboutFragment : PreferenceFragmentCompat() {
    private val appVersion: String
        get() {
            val context = requireContext()
            return context.packageManager.getPackageInfo(context.packageName, 0).versionName
                ?: getString(R.string.unknown_version)
        }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.about, rootKey)

        openOnClick("tipOriginalAuthor", "https://counter.roman.zone/tip?utm_source=app")
        openOnClick("tipForkAuthor", "https://ko-fi.com/akiramar")
        findPreference<Preference>("version")!!.summary = "$appVersion · ${BuildConfig.RELEASE_DATE}"
        findPreference<Preference>("details")!!.setOnPreferenceClickListener {
            showDetails()
            true
        }
    }

    private fun openOnClick(key: String, url: String) {
        findPreference<Preference>(key)!!.setOnPreferenceClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: ActivityNotFoundException) {
                Log.e(TAG, "No app to open $url with", e)
            }
            true
        }
    }

    private fun showDetails() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("${getString(R.string.launcher_name)} $appVersion")
            .setMessage(resources.getText(R.string.about_text))
            .setPositiveButton(android.R.string.ok, null)
            .setNeutralButton(R.string.about_license) { _, _ -> showLicense() }
            .show()
            .findViewById<TextView>(android.R.id.message)
            ?.movementMethod = LinkMovementMethod.getInstance()
    }

    private fun showLicense() {
        val license = resources.openRawResource(R.raw.license).bufferedReader().use { it.readText() }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.about_license)
            .setMessage(license)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private companion object {
        val TAG: String = AboutFragment::class.java.simpleName
    }
}
