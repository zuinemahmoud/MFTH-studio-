package com.example.pulseforge.audio

import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MidiDeviceSummary(
    val id: Int,
    val name: String,
    val manufacturer: String,
    val outputPortCount: Int
)

/**
 * Hardware MIDI controller integration using Android MidiManager (API 26+).
 * Decodes incoming Note On and CC messages directly into engine triggers and Live FX.
 */
class MidiControllerManager(
    context: Context,
    private val onNoteOn: (note: Int, velocity: Float) -> Unit,
    private val onControlChange: (cc: Int, valueNorm: Float) -> Unit,
    private val onLearnedCc: (target: MidiTarget, cc: Int) -> Unit = { _, _ -> }
) {
    private val midiSupported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI)
    private val midiManager = if (midiSupported) context.getSystemService(Context.MIDI_SERVICE) as? MidiManager else null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var openDevice: MidiDevice? = null
    private var openPort: MidiOutputPort? = null

    private val _devices = MutableStateFlow<List<MidiDeviceSummary>>(emptyList())
    val devices: StateFlow<List<MidiDeviceSummary>> = _devices.asStateFlow()

    private val _connectedName = MutableStateFlow<String?>(null)
    val connectedName: StateFlow<String?> = _connectedName.asStateFlow()

    private val _lastEventText = MutableStateFlow("Aucun événement MIDI reçu")
    val lastEventText: StateFlow<String> = _lastEventText.asStateFlow()

    private val _learningTarget = MutableStateFlow<MidiTarget?>(null)
    val learningTarget: StateFlow<MidiTarget?> = _learningTarget.asStateFlow()

    fun startLearn(target: MidiTarget) {
        _learningTarget.value = target
        _lastEventText.value = "MIDI Learn : bougez un potentiomètre pour « ${target.label} »…"
    }

    fun cancelLearn() {
        _learningTarget.value = null
    }

    private val receiver = object : MidiReceiver() {
        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            var i = offset
            val end = offset + count
            while (i + 2 < end) {
                val status = msg[i].toInt() and 0xF0
                val data1 = msg[i + 1].toInt() and 0x7F
                val data2 = msg[i + 2].toInt() and 0x7F
                when (status) {
                    0x90 -> {
                        if (data2 > 0) {
                            val vel = (data2 / 127f).coerceIn(0.05f, 1f)
                            _lastEventText.value = "Note On #$data1 (vél $data2)"
                            onNoteOn(data1, vel)
                        } else {
                            _lastEventText.value = "Note Off #$data1"
                        }
                    }
                    0x80 -> {
                        _lastEventText.value = "Note Off #$data1"
                    }
                    0xB0 -> {
                        val pendingLearn = _learningTarget.value
                        if (pendingLearn != null) {
                            _learningTarget.value = null
                            _lastEventText.value = "Assigné : CC #$data1 → ${pendingLearn.label}"
                            onLearnedCc(pendingLearn, data1)
                        } else {
                            val norm = (data2 / 127f).coerceIn(0f, 1f)
                            _lastEventText.value = "CC #$data1 = $data2"
                            onControlChange(data1, norm)
                        }
                    }
                }
                i += 3
            }
        }
    }

    val isSupported: Boolean get() = midiSupported && midiManager != null

    fun refreshDevices() {
        val mgr = midiManager ?: run {
            _devices.value = emptyList()
            return
        }
        val list = mgr.devices.map { info ->
            val props = info.properties
            MidiDeviceSummary(
                id = info.id,
                name = props.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "Périphérique MIDI #${info.id}",
                manufacturer = props.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER).orEmpty(),
                outputPortCount = info.outputPortCount
            )
        }
        _devices.value = list
    }

    fun connect(deviceId: Int) {
        val mgr = midiManager ?: return
        val info = mgr.devices.firstOrNull { it.id == deviceId } ?: return
        disconnect()
        mgr.openDevice(info, { device ->
            if (device != null && info.outputPortCount > 0) {
                openDevice = device
                val port = device.openOutputPort(0)
                port?.connect(receiver)
                openPort = port
                _connectedName.value = info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI #${info.id}"
            }
        }, mainHandler)
    }

    fun disconnect() {
        try { openPort?.disconnect(receiver) } catch (_: Throwable) {}
        try { openPort?.close() } catch (_: Throwable) {}
        try { openDevice?.close() } catch (_: Throwable) {}
        openPort = null
        openDevice = null
        _connectedName.value = null
    }
}
