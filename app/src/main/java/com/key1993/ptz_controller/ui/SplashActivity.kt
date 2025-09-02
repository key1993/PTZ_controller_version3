// app/src/main/java/com/key1993/ptz_controller/ui/SplashActivity.kt
package com.key1993.ptz_controller.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.key1993.ptz_controller.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        lifecycleScope.launch {
            delay(1500) // show your logo briefly
            val next = if (AppSettings.load(this@SplashActivity) == null)
                ConfigActivity::class.java else MainGridActivity::class.java
            startActivity(Intent(this@SplashActivity, next))
            finish()
        }
    }
}
