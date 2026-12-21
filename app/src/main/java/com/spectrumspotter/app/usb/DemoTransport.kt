package com.spectrumspotter.app.usb

import com.spectrumspotter.app.protocol.RfeCommands
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class DemoTransport : RfeTransport {
    override val label: String = "Demo analyzer"

    private val running = AtomicBoolean(false)
    private var worker: Thread? = null
    private var sink: ((ByteArray) -> Unit)? = null
    private var startMhz = 240.0
    private var stopMhz = 960.0
    private var points = 112
    private var holding = false
    private var topDbm = RfeCommands.MEASUREMENT_TOP_DBM
    private var bottomDbm = RfeCommands.MEASUREMENT_BOTTOM_DBM
    private var tick = 0

    override fun open(onBytes: (ByteArray) -> Unit, onClosed: (String?) -> Unit) {
        sink = onBytes
        running.set(true)
        worker = Thread({
            emitIdentity()
            emitConfig()
            emitSerial()
            try {
                while (running.get()) {
                    if (!holding) {
                        emitSweep()
                    }
                    Thread.sleep(180)
                }
                onClosed(null)
            } catch (_: InterruptedException) {
                onClosed(null)
            }
        }, "rfe-demo").also { it.start() }
    }

    override fun write(data: ByteArray) {
        if (data.size < 3) return
        val payload = data.copyOfRange(2, data.size).toString(Charsets.US_ASCII)
        when {
            payload == "C0" -> {
                holding = false
                emitConfig()
            }
            payload == "CH" -> holding = true
            payload == "Cn" -> emitSerial()
            payload.startsWith("C2-F:") -> applySpan(payload)
        }
    }

    override fun close() {
        running.set(false)
        worker?.interrupt()
        worker = null
        sink = null
    }

    private fun applySpan(payload: String) {
        val fields = payload.removePrefix("C2-F:").split(',')
        if (fields.size < 2) return
        startMhz = fields[0].toInt() / 1000.0
        stopMhz = fields[1].toInt() / 1000.0
        if (fields.size >= 4) {
            topDbm = fields[2].toInt()
            bottomDbm = fields[3].toInt()
        }
        holding = false
        emitConfig()
    }

    private fun emitIdentity() {
        emitLine("#C2-M:003,255,01.32")
    }

    private fun emitSerial() {
        emitLine("#SnDEMO0000000001")
    }

    private fun emitConfig() {
        val span = (stopMhz - startMhz).coerceAtLeast(0.1)
        val stepHz = ((span * 1_000_000.0) / (points - 1)).toInt()
        val line = "#C2-F:%07d,%07d,%s,%s,%04d,0,000,%07d,%07d,%07d,00300,+000,000".format(
            (startMhz * 1000).toInt(),
            stepHz,
            formatDbm(topDbm),
            formatDbm(bottomDbm),
            points,
            240000,
            960000,
            720000,
        )
        emitLine(line)
    }

    private fun emitSweep() {
        tick += 1
        val samples = ByteArray(points)
        val span = (stopMhz - startMhz).coerceAtLeast(0.1)
        for (i in 0 until points) {
            val freq = startMhz + span * i / (points - 1)
            var dbm = -102.0 + Random.nextDouble(-1.8, 1.8)
            if (span <= 40.0) {
                dbm += 7.0 * sin((freq - startMhz) / span * Math.PI * 3.0)
            }
            dbm = maxOf(dbm, peak(freq, 433.92, 18.0, 0.35))
            dbm = maxOf(dbm, peak(freq, 868.3, 22.0, 0.28))
            dbm = maxOf(dbm, peak(freq, 915.0, 14.0 + 4.0 * sin(tick / 8.0), 0.40))
            val encoded = ((-dbm) * 2.0).toInt().coerceIn(0, 255)
            samples[i] = encoded.toByte()
        }
        val frame = ByteArray(3 + points + 2)
        frame[0] = '$'.code.toByte()
        frame[1] = 'S'.code.toByte()
        frame[2] = points.toByte()
        samples.copyInto(frame, 3)
        frame[frame.lastIndex - 1] = '\r'.code.toByte()
        frame[frame.lastIndex] = '\n'.code.toByte()
        sink?.invoke(frame)
    }

    private fun peak(freq: Double, center: Double, height: Double, width: Double): Double {
        val distance = (freq - center) / width
        return -100.0 + height * exp(-distance * distance)
    }

    private fun formatDbm(value: Int): String =
        if (value < 0) "-%03d".format(-value) else "%04d".format(value)

    private fun emitLine(line: String) {
        sink?.invoke((line + "\r\n").toByteArray(Charsets.US_ASCII))
    }

    companion object {
        fun looksLikeCommand(data: ByteArray): Boolean =
            data.size >= 3 && data[0] == '#'.code.toByte() && RfeCommands.requestConfig().isNotEmpty()
    }
}
