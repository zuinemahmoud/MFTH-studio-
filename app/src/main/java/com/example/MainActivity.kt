package com.example

import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pulseforge.ai.AiAndProvidersViewModel
import com.example.pulseforge.files.SamplesViewModel
import com.example.pulseforge.mastering.MasteringViewModel
import com.example.pulseforge.sequencer.SequencerViewModel
import com.example.pulseforge.ui.PulseForgeScreen
import com.example.ui.theme.PulseForgeTheme
import com.example.ui.theme.StudioThemePreset
import com.example.ui.theme.setActiveStudioPalette

class MainActivity : ComponentActivity() {
    private val viewModel: SequencerViewModel by viewModels()
    private val aiViewModel: AiAndProvidersViewModel by viewModels()
    private val samplesViewModel: SamplesViewModel by viewModels()
    private val masteringViewModel: MasteringViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val themePrefs = getSharedPreferences("pulseforge_theme", Context.MODE_PRIVATE)
        val initialTheme = StudioThemePreset.fromId(themePrefs.getString("preset_id", null))
        setActiveStudioPalette(initialTheme)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
            var activeTheme by remember { mutableStateOf(initialTheme) }

            // Keep screen awake during live playback for uninterrupted studio sessions
            DisposableEffect(telemetry.isPlaying) {
                if (telemetry.isPlaying) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            PulseForgeTheme(themePreset = activeTheme) {
                PulseForgeScreen(
                    viewModel = viewModel,
                    aiViewModel = aiViewModel,
                    samplesViewModel = samplesViewModel,
                    masteringViewModel = masteringViewModel,
                    activeTheme = activeTheme,
                    onSelectTheme = { next ->
                        setActiveStudioPalette(next)
                        activeTheme = next
                        themePrefs.edit().putString("preset_id", next.id).apply()
                    }
                )
            }
        }
    }
}
