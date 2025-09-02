package com.key1993.ptz_controller

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.*

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, PlaybackSettingsFragment())
            .commit()
    }
}

class PlaybackSettingsFragment : PreferenceFragmentCompat() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.prefs_playback, rootKey)

        val noLatency = findPreference<SwitchPreferenceCompat>("pref_no_latency")!!
        val latencyMs = findPreference<EditTextPreference>("pref_latency_ms")!!

        fun updateEnabled() { latencyMs.isEnabled = !noLatency.isChecked }
        noLatency.setOnPreferenceChangeListener { _, v -> latencyMs.isEnabled = !(v as Boolean); true }
        updateEnabled()
    }
}
