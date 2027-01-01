package com.example.pulseforge.audio

import java.util.concurrent.atomic.AtomicInteger

/**
 * Lock-free Single-Producer Single-Consumer (SPSC) pre-allocated ring buffer
 * for UI -> Audio thread commands. Zero allocations during enqueue and dequeue.
 */
class AudioCommandQueue(
    capacityPowerOfTwo: Int = 256
) {
    init {
        require(capacityPowerOfTwo > 1 && (capacityPowerOfTwo and (capacityPowerOfTwo - 1)) == 0) {
            "Capacity must be a power of 2"
        }
    }

    val capacity: Int = capacityPowerOfTwo
    private val mask: Int = capacityPowerOfTwo - 1

    private val types = IntArray(capacity)
    private val arg0 = IntArray(capacity)
    private val arg1 = IntArray(capacity)
    private val fArg0 = FloatArray(capacity)
    private val fArg1 = FloatArray(capacity)

    private val writeIdx = AtomicInteger(0)
    private val readIdx = AtomicInteger(0)

    /**
     * Reusable target object populated by [pollInto] on the audio thread.
     */
    class CommandSlot {
        var type: Int = CMD_NONE
        var arg0: Int = 0
        var arg1: Int = 0
        var fArg0: Float = 0f
        var fArg1: Float = 0f
    }

    fun enqueue(
        type: Int,
        a0: Int = 0,
        a1: Int = 0,
        fa0: Float = 0f,
        fa1: Float = 0f
    ): Boolean {
        val w = writeIdx.get()
        val r = readIdx.get()
        if (w - r >= capacity) {
            return false // Queue full; never block UI thread
        }
        val slot = w and mask
        types[slot] = type
        arg0[slot] = a0
        arg1[slot] = a1
        fArg0[slot] = fa0
        fArg1[slot] = fa1
        writeIdx.lazySet(w + 1)
        return true
    }

    fun pollInto(out: CommandSlot): Boolean {
        val r = readIdx.get()
        val w = writeIdx.get()
        if (r == w) return false
        val slot = r and mask
        out.type = types[slot]
        out.arg0 = arg0[slot]
        out.arg1 = arg1[slot]
        out.fArg0 = fArg0[slot]
        out.fArg1 = fArg1[slot]
        readIdx.lazySet(r + 1)
        return true
    }

    fun size(): Int = (writeIdx.get() - readIdx.get()).coerceAtLeast(0)

    companion object {
        const val CMD_NONE = 0
        const val CMD_PLAY = 1
        const val CMD_PAUSE = 2
        const val CMD_STOP = 3
        const val CMD_SET_BPM = 4
        const val CMD_SET_SWING = 5
        const val CMD_SET_MASTER_VOL = 6
        const val CMD_SET_METRONOME = 7
        const val CMD_TRIGGER_DRUM = 8
        const val CMD_PANIC = 9
        const val CMD_SET_TEST_TONE = 10
        const val CMD_RESET_UNDERRUNS = 11
        const val CMD_SET_BUFFER_MODE = 12
        const val CMD_TRIGGER_NOTE = 13
        const val CMD_SEEK_ARRANGER = 14
        const val CMD_SET_ARRANGER_MODE = 15
    }
}
