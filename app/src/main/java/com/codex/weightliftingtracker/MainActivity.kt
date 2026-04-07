package com.codex.weightliftingtracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.codex.weightliftingtracker.ui.navigation.TrackerApp
import com.codex.weightliftingtracker.ui.theme.WeightliftingTrackerTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as TrackerApplication

        setContent {
            WeightliftingTrackerTheme {
                var seeded by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    lifecycleScope.launch {
                        app.container.seedStarterProgram()
                        seeded = true
                    }
                }

                Surface(modifier = Modifier) {
                    if (seeded) {
                        TrackerApp(app.container)
                    }
                }
            }
        }
    }
}
