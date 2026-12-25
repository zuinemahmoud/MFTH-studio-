package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pulseforge.ai.AiAndProvidersViewModel
import com.example.pulseforge.files.SamplesViewModel
import com.example.pulseforge.mastering.MasteringViewModel
import com.example.pulseforge.sequencer.SequencerViewModel
import com.example.pulseforge.ui.PulseForgeScreen
import com.example.ui.theme.PulseForgeTheme

class MainActivity : ComponentActivity() {
    private val viewModel: SequencerViewModel by viewModels()
    private val aiViewModel: AiAndProvidersViewModel by viewModels()
    private val samplesViewModel: SamplesViewModel by viewModels()
    private val masteringViewModel: MasteringViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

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

            PulseForgeTheme {
                PulseForgeScreen(
                    viewModel = viewModel,
                    aiViewModel = aiViewModel,
                    samplesViewModel = samplesViewModel,
                    masteringViewModel = masteringViewModel
                )
            }
        }
    }
}
