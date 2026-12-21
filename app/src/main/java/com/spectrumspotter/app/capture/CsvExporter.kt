package com.spectrumspotter.app.capture

import com.spectrumspotter.app.protocol.SweepTrace
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {
    fun fileName(now: Date = Date()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.UK).format(now)
        return "spectrumspotter-$stamp.csv"
    }

    fun toCsv(sweeps: List<SweepTrace>): String {
        val builder = StringBuilder()
        builder.append("sweep_index,channel,captured_at_iso,frequency_mhz,amplitude_dbm\n")
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.UK)
        sweeps.forEachIndexed { sweepIndex, sweep ->
            val stamp = iso.format(Date(sweep.capturedAtMillis))
            sweep.amplitudesDbm.forEachIndexed { point, amplitude ->
                builder.append(sweepIndex)
                builder.append(',')
                builder.append(sweep.channelNumber?.toString().orEmpty())
                builder.append(',')
                builder.append(stamp)
                builder.append(',')
                builder.append("%.6f".format(Locale.UK, sweep.frequencyMhz(point)))
                builder.append(',')
                builder.append("%.1f".format(Locale.UK, amplitude))
                builder.append('\n')
            }
        }
        return builder.toString()
    }
}
