// app/src/main/java/com/key1993/ptz_controller/ui/ConfigActivity.kt
package com.key1993.ptz_controller.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.key1993.ptz_controller.R

class ConfigActivity : AppCompatActivity() {

    private lateinit var feedCountGroup: RadioGroup
    private lateinit var feedsContainer: LinearLayout
    private lateinit var saveButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_config)

        feedCountGroup = findViewById(R.id.feedCountGroup)
        feedsContainer = findViewById(R.id.feedsContainer)
        saveButton = findViewById(R.id.saveButton)

        feedCountGroup.setOnCheckedChangeListener { _, _ -> rebuildForms() }
        (feedCountGroup.getChildAt(0) as RadioButton).isChecked = true // default 1

        saveButton.setOnClickListener { saveAndGo() }
    }

    private fun currentCount(): Int =
        when (feedCountGroup.checkedRadioButtonId) {
            R.id.rb2 -> 2
            R.id.rb4 -> 4
            else -> 1
        }

    private fun rebuildForms() {
        val count = currentCount()
        feedsContainer.removeAllViews()
        repeat(count) { index ->
            val v = LayoutInflater.from(this)
                .inflate(R.layout.item_feed_config, feedsContainer, false) as MaterialCardView
            v.findViewById<TextView>(R.id.feedTitle).text = "Feed ${index + 1}"
            feedsContainer.addView(v)
        }
    }

    private fun saveAndGo() {
        val count = currentCount()
        val feeds = mutableListOf<FeedConfig>()

        for (i in 0 until feedsContainer.childCount) {
            val card = feedsContainer.getChildAt(i)
            val url = card.findViewById<TextInputEditText>(R.id.inputUrl).text?.toString()?.trim().orEmpty()
            if (url.isEmpty()) {
                Toast.makeText(this, "Enter URL for feed ${i + 1}", Toast.LENGTH_SHORT).show()
                return
            }
            val hasPtz = card.findViewById<MaterialSwitch>(R.id.switchPtz).isChecked
            val protocol = card.findViewById<AutoCompleteTextView>(R.id.inputProtocol).text?.toString()
            val host = card.findViewById<TextInputEditText>(R.id.inputHost).text?.toString()
            val port = card.findViewById<TextInputEditText>(R.id.inputPort).text?.toString()?.toIntOrNull()

            feeds += FeedConfig(
                url = url,
                hasPtz = hasPtz,
                ptzProtocol = if (hasPtz) when (protocol) {
                    "VISCA over TCP" -> "visca_tcp"
                    "VISCA over UDP" -> "visca_udp"
                    else -> "visca_tcp"
                } else null,
                ptzHost = if (hasPtz) host else null,
                ptzPort = if (hasPtz) port else null
            )
        }

        AppSettings.save(this, AppConfig(count, feeds))
        startActivity(Intent(this, MainGridActivity::class.java))
        finish()
    }
}
