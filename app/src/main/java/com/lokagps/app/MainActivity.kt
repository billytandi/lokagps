package com.lokagps.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.lokagps.app.ui.LokaGpsRoot
import com.lokagps.app.ui.theme.LokaGpsTheme
import com.lokagps.app.ui.viewmodel.LokaGpsViewModel
import org.maplibre.android.MapLibre

class MainActivity : ComponentActivity() {

    private val viewModel: LokaGpsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // MapLibre must be initialised with the application context before any MapView is created.
        runCatching { MapLibre.getInstance(applicationContext) }
        setContent {
            LokaGpsTheme {
                LokaGpsRoot(viewModel)
            }
        }
    }
}
