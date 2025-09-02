package com.key1993.ptz_controller.ui

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.key1993.ptz_controller.R
import com.key1993.ptz_controller.SettingsActivity

class MainGridActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var toolbar: MaterialToolbar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main_grid)

        toolbar = findViewById(R.id.toolbar)
        recyclerView = findViewById(R.id.recyclerView)

        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_settings -> {
                    startActivity(Intent(this, SettingsActivity::class.java))
                    true
                }
                R.id.action_config -> {
                    startActivity(Intent(this, ConfigActivity::class.java))
                    true
                }
                else -> false
            }
        }

        setupGrid()
    }

    private fun setupGrid() {
        val config = AppSettings.load(this) ?: run {
            // No config, go back to config
            startActivity(Intent(this, ConfigActivity::class.java))
            finish()
            return
        }

        // Set grid layout based on feed count
        val spanCount = when (config.feedCount) {
            1 -> 1
            2 -> 2
            4 -> 2
            else -> 2
        }

        recyclerView.layoutManager = GridLayoutManager(this, spanCount)
        recyclerView.adapter = CameraGridAdapter(config.feeds)
    }
}
