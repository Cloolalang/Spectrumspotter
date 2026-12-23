package com.spectrumspotter.app.capture

import com.spectrumspotter.app.protocol.SweepTrace
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object XmlExporter {
    fun fileName(now: Date = Date()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.UK).format(now)
        return "spectrumspotter-$stamp.xml"
    }

    fun toXml(sweeps: List<SweepTrace>): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.UK)
        val builder = StringBuilder()
        builder.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        builder.append("<SpectrumSpotter sweepCount=\"${sweeps.size}\">\n")
        sweeps.forEachIndexed { sweepIndex, sweep ->
            builder.append("  <Sweep index=\"$sweepIndex\"")
            sweep.channelNumber?.let { builder.append(" channel=\"$it\"") }
            builder.append(" capturedAt=\"${escape(iso.format(Date(sweep.capturedAtMillis)))}\"")
            builder.append(" startMhz=\"${formatMhz(sweep.startMhz)}\"")
            builder.append(" stepMhz=\"${formatMhz(sweep.stepMhz)}\"")
            builder.append(" points=\"${sweep.amplitudesDbm.size}\">\n")
            sweep.amplitudesDbm.forEachIndexed { point, amplitude ->
                builder.append("    <Sample frequencyMhz=\"${formatMhz(sweep.frequencyMhz(point))}\"")
                builder.append(" amplitudeDbm=\"${"%.1f".format(Locale.UK, amplitude)}\"/>\n")
            }
            builder.append("  </Sweep>\n")
        }
        builder.append("</SpectrumSpotter>\n")
        return builder.toString()
    }

    private fun formatMhz(value: Double): String = "%.6f".format(Locale.UK, value)

    private fun escape(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
    }
}
