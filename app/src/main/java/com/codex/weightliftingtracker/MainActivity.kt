package com.codex.weightliftingtracker

import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import kotlinx.coroutines.CancellationException
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.CircularProgressIndicator
import com.codex.weightliftingtracker.ui.navigation.TrackerApp
import com.codex.weightliftingtracker.ui.theme.WeightliftingTrackerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as TrackerApplication

        setContent {
            WeightliftingTrackerTheme {
                var seeded by remember { mutableStateOf(false) }

                var failed by remember { mutableStateOf(false) }
                LaunchedEffect(failed) {
                    if (!failed) {
                        try {
                            app.container.seedStarterProgram()
                            seeded = true
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            android.util.Log.e("Tracker", "Could not open local tracker data", failure)
                            failed = true
                        }
                    }
                }

                Surface(modifier = Modifier.fillMaxSize()) {
                    if (seeded) {
                        TrackerApp(app.container)
                    } else if (failed) {
                        AlertDialog(
                            onDismissRequest = {},
                            title = { Text("Cannot open local workouts") },
                            text = { Text("Check available storage and retry. Avoid clearing app data or uninstalling, which removes local workouts.") },
                            confirmButton = { TextButton(onClick = { failed = false }) { Text("Retry") } },
                            dismissButton = { TextButton(onClick = { finish() }) { Text("Close") } },
                        )
                    } else Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            }
        }
    }
}
