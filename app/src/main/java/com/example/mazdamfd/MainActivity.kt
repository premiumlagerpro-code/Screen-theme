package com.example.mazdamfd

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels

/** Stand-alone full screen gauge app (same as before). The car theme launcher is in launcher/. */
class MainActivity : ComponentActivity() {
    private val vm: MfdViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Schemes.load(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent { GaugeApp(vm) }
    }
}
