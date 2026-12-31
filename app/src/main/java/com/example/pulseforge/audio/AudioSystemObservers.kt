package com.example.pulseforge.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import com.example.pulseforge.core.ErrorJournal

/**
 * Manages AudioFocus, headset/Bluetooth route callbacks, and noisy-route safety pause for [PulseAudioEngine].
 */
internal class AudioSystemObservers(
    private val context: Context?,
    private val isPlayingProvider: () -> Boolean,
    private val onPauseRequested: () -> Unit,
    private val onRouteDirty: () -> Unit
) {
    private var focusRequest: AudioFocusRequest? = null
    private var deviceCallback: AudioDeviceCallback? = null
    private var noisyReceiver: BroadcastReceiver? = null

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (isPlayingProvider()) {
                    ErrorJournal.logInfo("AudioFocus", "Pause auto suite perte AudioFocus ($change)")
                    onPauseRequested()
                }
            }
        }
    }

    fun requestAudioFocus(): Boolean {
        val am = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
        return try {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(focusListener)
                .build()
                .also { focusRequest = it }
            am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } catch (t: Throwable) {
            ErrorJournal.logWarn("AudioFocus", "Exception AudioFocus (${t.message})")
            true
        }
    }

    fun abandonAudioFocus() {
        val am = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val req = focusRequest ?: return
        try {
            am.abandonAudioFocusRequest(req)
        } catch (_: Throwable) {
        }
    }

    fun register() {
        val ctx = context ?: return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null && deviceCallback == null) {
            val cb = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = onRouteDirty()
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = onRouteDirty()
            }
            try {
                am.registerAudioDeviceCallback(cb, null)
                deviceCallback = cb
            } catch (_: Throwable) {
            }
        }
        if (noisyReceiver == null) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && isPlayingProvider()) {
                        ErrorJournal.logInfo("AudioRoute", "Casque débranché — pause auto sécurisée")
                        onPauseRequested()
                    }
                }
            }
            try {
                val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ctx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    ctx.registerReceiver(receiver, filter)
                }
                noisyReceiver = receiver
            } catch (_: Throwable) {
            }
        }
    }

    fun unregister() {
        val ctx = context ?: return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        deviceCallback?.let { cb ->
            try {
                am?.unregisterAudioDeviceCallback(cb)
            } catch (_: Throwable) {
            }
            deviceCallback = null
        }
        noisyReceiver?.let { recv ->
            try {
                ctx.unregisterReceiver(recv)
            } catch (_: Throwable) {
            }
            noisyReceiver = null
        }
    }

    fun detectBluetoothOutput(track: AudioTrack? = null): Boolean {
        val routed = try { track?.routedDevice } catch (_: Throwable) { null }
        if (routed != null) return isBtAudioDevice(routed)
        val am = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return try {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { isBtAudioDevice(it) }
        } catch (_: Throwable) {
            false
        }
    }

    fun queryNativeAudioParams(): Pair<Int, Int> {
        val audioManager = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val sr = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
            ?.takeIf { it in 16000..192000 } ?: 48000
        val fpb = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()
            ?.takeIf { it in 32..4096 } ?: 192
        return sr to fpb
    }

    private fun isBtAudioDevice(dev: AudioDeviceInfo?): Boolean {
        if (dev == null) return false
        return when (dev.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            AudioDeviceInfo.TYPE_HEARING_AID -> true
            else -> false
        }
    }
}
