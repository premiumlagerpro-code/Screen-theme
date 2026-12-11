package com.example.mazdamfd

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Stand-alone full screen gauge app (same as before). The car theme launcher is in launcher/. */
class MainActivity : ComponentActivity() {
    private val vm: MfdViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            var showCustomize by remember { mutableStateOf(false) }

            BackHandler(enabled = showCustomize) { showCustomize = false }

            if (showCustomize) {
                CustomizeScreen(
                    hidden = state.hidden,
                    onToggle = { label, visible -> vm.setGaugeVisible(label, visible) },
                    onBack = { showCustomize = false },
                )
            } else {
                GaugeApp(vm, onCustomize = { showCustomize = true })
            }
        }
    }
}
