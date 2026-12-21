package com.spectrumspotter.app

import android.app.Application
import android.content.Context
import android.hardware.usb.UsbManager
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.spectrumspotter.app.capture.CsvExporter
import com.spectrumspotter.app.debug.DebugLog
import com.spectrumspotter.app.protocol.AnalyzerConfig
import com.spectrumspotter.app.protocol.ChannelPlan
import com.spectrumspotter.app.protocol.ChannelTune
import com.spectrumspotter.app.protocol.DeviceIdentity
import com.spectrumspotter.app.protocol.RfeCommands
import com.spectrumspotter.app.protocol.RfeMessage
import com.spectrumspotter.app.protocol.RfeParser
import com.spectrumspotter.app.protocol.PeakHistory
import com.spectrumspotter.app.protocol.PeakSample
import com.spectrumspotter.app.protocol.ScanChannel
import com.spectrumspotter.app.protocol.ScanTiming
import com.spectrumspotter.app.protocol.SweepTrace
import com.spectrumspotter.app.protocol.amplitudeByteToDbm
import com.spectrumspotter.app.usb.DemoTransport
import com.spectrumspotter.app.usb.RfeTransport
import com.spectrumspotter.app.usb.UsbSerialTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CaptureUiState(
    val usbHostSupported: Boolean = true,
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val demoMode: Boolean = false,
    val holding: Boolean = false,
    val recording: Boolean = false,
    val scanning: Boolean = false,
    val scanChannel: Int? = null,
    val scanPass: Int = 0,
    val status: String = "Connect an RF Explorer over USB OTG, or start demo mode.",
    val error: String? = null,
    val deviceLabel: String? = null,
    val identity: DeviceIdentity? = null,
    val serialNumber: String? = null,
    val config: AnalyzerConfig? = null,
    val sweep: SweepTrace? = null,
    val maxHold: FloatArray? = null,
    val recordedSweeps: Int = 0,
    val startMhzText: String = "240",
    val stopMhzText: String = "960",
    val channels: List<ScanChannel> = ChannelPlan.defaultChannels(),
    val peakHistory: List<PeakSample> = emptyList(),
    val scanSecondsText: String = ScanTiming.BASELINE_TEXT,
    val chartAveragePower: Boolean = false,
)

class CaptureViewModel(application: Application) : AndroidViewModel(application) {
    private val usbManager = application.getSystemService(Context.USB_SERVICE) as UsbManager
    private val prefs = application.getSharedPreferences("channel_panel", Context.MODE_PRIVATE)
    private val parser = RfeParser()
    private val writeMutex = Mutex()
    private val recorded = mutableListOf<SweepTrace>()

    private val _state = MutableStateFlow(
        CaptureUiState(
            usbHostSupported = application.packageManager.hasSystemFeature("android.hardware.usb.host"),
            channels = loadChannels(),
            scanSecondsText = loadScanSeconds(),
            chartAveragePower = prefs.getBoolean("chart_average_power", false),
        ),
    )
    val state: StateFlow<CaptureUiState> = _state

    private var transport: RfeTransport? = null
    private var scanJob: Job? = null
    private var handshakeJob: Job? = null
    private var measurementRangeRequested = false
    private var pendingSweep: ByteArray? = null

    fun refreshUsbSupport() {
        val device = UsbSerialTransport.findDevice(usbManager)
        _state.update {
            it.copy(
                deviceLabel = device?.productName ?: device?.deviceName,
                status = when {
                    it.connected -> it.status
                    device != null -> "RF Explorer USB serial device detected. Tap Connect."
                    !it.usbHostSupported -> "This phone does not report USB host support."
                    else -> "No RF Explorer detected. Plug in a data OTG cable, or use demo mode."
                },
            )
        }
    }

    fun connectUsb() {
        val device = UsbSerialTransport.findDevice(usbManager)
        if (device == null) {
            DebugLog.log("Connect USB: no RF Explorer serial device found")
            _state.update { it.copy(error = "No CP2102 / RF Explorer USB device is attached.") }
            return
        }
        DebugLog.log(
            "Connect USB: found ${device.deviceName} vid=%04X pid=%04X permission=${usbManager.hasPermission(device)}".format(
                device.vendorId,
                device.productId,
            ),
        )
        if (!usbManager.hasPermission(device)) {
            DebugLog.log("Connect USB: permission missing")
            _state.update { it.copy(error = "USB permission is required before the analyzer can be opened.") }
            return
        }
        openTransport(UsbSerialTransport(usbManager, device), demo = false)
    }

    fun connectDemo() {
        openTransport(DemoTransport(), demo = true)
    }

    fun disconnect() {
        stopChannelScan(updateStatus = false)
        handshakeJob?.cancel()
        handshakeJob = null
        transport?.close()
        transport = null
        parser.reset()
        recorded.clear()
        measurementRangeRequested = false
        pendingSweep = null
        _state.update {
            it.copy(
                connected = false,
                connecting = false,
                demoMode = false,
                holding = false,
                recording = false,
                peakHistory = emptyList(),
                scanning = false,
                scanChannel = null,
                scanPass = 0,
                recordedSweeps = 0,
                sweep = null,
                maxHold = null,
                status = "Disconnected.",
            )
        }
        refreshUsbSupport()
    }

    fun applySpan() {
        if (_state.value.scanning) {
            _state.update { it.copy(error = "Stop channel scan before applying a manual span.") }
            return
        }
        val start = _state.value.startMhzText.toDoubleOrNull()
        val stop = _state.value.stopMhzText.toDoubleOrNull()
        if (start == null || stop == null || stop <= start) {
            _state.update { it.copy(error = "Enter a start frequency below the stop frequency, in MHz.") }
            return
        }
        send(RfeCommands.analyzerConfig(start, stop))
        send(RfeCommands.requestConfig())
        _state.update { it.copy(holding = false, status = "Requested span %.3f–%.3f MHz.".format(start, stop), error = null) }
    }

    fun toggleHold() {
        if (_state.value.scanning) {
            _state.update { it.copy(error = "Stop channel scan before holding the sweep dump.") }
            return
        }
        val holding = !_state.value.holding
        if (holding) {
            send(RfeCommands.hold())
        } else {
            send(RfeCommands.requestConfig())
        }
        _state.update {
            it.copy(
                holding = holding,
                status = if (holding) "Sweep dump held." else "Live sweeps resumed.",
            )
        }
    }

    fun toggleRecording() {
        val recording = !_state.value.recording
        if (recording) recorded.clear()
        _state.update {
            it.copy(
                recording = recording,
                recordedSweeps = recorded.size,
                status = if (recording) "Recording sweeps." else "Recording stopped. ${recorded.size} sweeps held for export.",
            )
        }
    }

    fun updateStartMhz(value: String) {
        _state.update { it.copy(startMhzText = value) }
    }

    fun updateStopMhz(value: String) {
        _state.update { it.copy(stopMhzText = value) }
    }

    fun updateChannelCenter(number: Int, value: String) {
        if (_state.value.scanning) return
        updateChannel(number) { it.copy(centerMhzText = value, measurementError = null) }
    }

    fun updateChannelSpan(number: Int, value: String) {
        if (_state.value.scanning) return
        updateChannel(number) { it.copy(spanMhzText = value, measurementError = null) }
    }

    fun updateChannelIncluded(number: Int, included: Boolean) {
        if (_state.value.scanning) return
        updateChannel(number) { it.copy(included = included, measurementError = null) }
    }

    fun updateChartAveragePower(averagePower: Boolean) {
        prefs.edit().putBoolean("chart_average_power", averagePower).apply()
        _state.update { it.copy(chartAveragePower = averagePower) }
    }

    fun updateScanSeconds(value: String) {
        _state.update { it.copy(scanSecondsText = value) }
        if (ScanTiming.parseSeconds(value) != null) {
            prefs.edit().putString("scan_seconds", value.trim()).apply()
        }
    }

    fun startChannelScan() {
        if (!_state.value.connected) {
            _state.update { it.copy(error = "Connect the analyzer before starting channel scan.") }
            return
        }
        if (_state.value.config == null || _state.value.sweep == null) {
            _state.update { it.copy(error = "Wait until the analyzer returns a config and a sweep.") }
            return
        }
        if (_state.value.scanning) return
        val included = ChannelPlan.includedChannels(_state.value.channels)
        if (included.isEmpty()) {
            _state.update { it.copy(error = "Tick at least one channel to include in the scan.") }
            return
        }
        val config = _state.value.config
        val invalid = included.firstNotNullOfOrNull { ChannelPlan.validationError(it, config) }
        if (invalid != null) {
            _state.update { it.copy(error = invalid) }
            return
        }
        if (ScanTiming.parseSeconds(_state.value.scanSecondsText) == null) {
            _state.update {
                it.copy(error = "Enter a scan time from ${ScanTiming.MIN_SECONDS} to ${ScanTiming.MAX_SECONDS.toInt()} seconds per channel.")
            }
            return
        }
        _state.update {
            it.copy(
                scanning = true,
                holding = false,
                scanChannel = 1,
                scanPass = 1,
                error = null,
                status = "Channel scan started.",
            )
        }
        scanJob = viewModelScope.launch {
            var pass = 1
            while (isActive && _state.value.scanning) {
                for (channel in ChannelPlan.includedChannels(_state.value.channels)) {
                    if (!isActive || !_state.value.scanning) break
                    _state.update {
                        it.copy(
                            scanChannel = channel.number,
                            scanPass = pass,
                            status = "Channel scan: channel ${channel.number}, pass $pass.",
                        )
                    }
                    measureChannel(channel.number)
                }
                pass += 1
            }
        }
    }

    fun stopChannelScan() {
        stopChannelScan(updateStatus = true)
    }

    fun exportCsv(uri: Uri) {
        viewModelScope.launch {
            val sweeps = recorded.toList()
            if (sweeps.isEmpty()) {
                _state.update { it.copy(error = "Start Record before saving measurement data.") }
                return@launch
            }
            try {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(CsvExporter.toCsv(sweeps).toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open the selected file")
                }
                _state.update { it.copy(status = "Saved ${sweeps.size} sweep(s) to CSV.", error = null) }
            } catch (error: Exception) {
                _state.update { it.copy(error = error.message ?: "CSV export failed") }
            }
        }
    }

    fun onUsbPermissionDenied() {
        _state.update { it.copy(error = "USB permission was denied.") }
    }

    private fun stopChannelScan(updateStatus: Boolean) {
        scanJob?.cancel()
        scanJob = null
        if (_state.value.scanning) {
            _state.update {
                it.copy(
                    scanning = false,
                    scanChannel = null,
                    status = if (updateStatus) "Channel scan stopped." else it.status,
                )
            }
        }
    }

    private suspend fun measureChannel(number: Int) {
        val startedAt = System.currentTimeMillis()
        try {
            val channel = _state.value.channels.first { it.number == number }
            val tune = ChannelPlan.parse(channel)
            if (tune == null) {
                updateChannel(number) { it.copy(measurementError = "Channel $number has an invalid center or span.") }
                return
            }
            _state.update { it.copy(maxHold = null) }
            val tuned = applyTune(tune)
            if (!tuned) {
                updateChannel(number) { it.copy(measurementError = "Channel $number did not return a sweep.") }
                return
            }
            val sweep = _state.value.sweep
            if (sweep == null) {
                updateChannel(number) { it.copy(measurementError = "Channel $number did not return a sweep.") }
                return
            }
            val peakIndex = sweep.peakIndex()
            val peakDbm = sweep.amplitudesDbm[peakIndex]
            val averageDbm = sweep.averagePowerDbm()
            updateChannel(number) {
                it.copy(
                    peakMhz = sweep.frequencyMhz(peakIndex),
                    peakDbm = peakDbm,
                    averageDbm = averageDbm,
                    measurementError = null,
                )
            }
            _state.update { state ->
                state.copy(
                    peakHistory = PeakHistory.append(
                        state.peakHistory,
                        PeakSample(number, peakDbm, System.currentTimeMillis(), averageDbm),
                    ),
                )
            }
        } finally {
            holdScanDwell(startedAt)
        }
    }

    private suspend fun holdScanDwell(startedAt: Long) {
        val seconds = ScanTiming.parseSeconds(_state.value.scanSecondsText) ?: ScanTiming.BASELINE_SECONDS
        val remaining = ScanTiming.remainingMs(startedAt, System.currentTimeMillis(), seconds)
        if (remaining > 0) delay(remaining)
    }

    private suspend fun applyTune(tune: ChannelTune): Boolean {
        var matched = false
        for (attempt in 1..3) {
            DebugLog.log("Tune attempt $attempt: %.3f-%.3f MHz".format(tune.startMhz, tune.stopMhz))
            sendNow(RfeCommands.analyzerConfig(tune.startMhz, tune.stopMhz))
            sendNow(RfeCommands.requestConfig())
            val configDeadline = System.currentTimeMillis() + 3_000
            while (System.currentTimeMillis() < configDeadline) {
                val config = _state.value.config
                if (config != null && ChannelPlan.matchesSpan(config, tune)) {
                    matched = true
                    break
                }
                delay(40)
            }
            if (matched) break
        }
        val config = _state.value.config
        if (!matched || config == null || !ChannelPlan.matchesSpan(config, tune)) return false
        val matchedAt = System.currentTimeMillis()
        val sweepDeadline = matchedAt + 8_000
        while (System.currentTimeMillis() < sweepDeadline) {
            val sweep = _state.value.sweep
            if (sweep != null &&
                sweep.capturedAtMillis >= matchedAt &&
                kotlin.math.abs(sweep.startMhz - config.startMhz) <= 0.05
            ) {
                return true
            }
            delay(40)
        }
        return false
    }

    private fun updateChannel(number: Int, transform: (ScanChannel) -> ScanChannel) {
        _state.update { state ->
            val channels = state.channels.map { channel ->
                if (channel.number == number) transform(channel) else channel
            }
            state.copy(channels = channels)
        }
        saveChannels(_state.value.channels)
    }

    private fun openTransport(next: RfeTransport, demo: Boolean) {
        disconnect()
        parser.reset()
        measurementRangeRequested = false
        transport = next
        _state.update {
            it.copy(
                connecting = true,
                demoMode = demo,
                error = null,
                status = "Opening ${next.label}…",
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                next.open(
                    onBytes = { bytes -> handleBytes(bytes) },
                    onClosed = { reason ->
                        viewModelScope.launch {
                            if (transport === next) {
                                stopChannelScan(updateStatus = false)
                                transport = null
                                _state.update {
                                    it.copy(
                                        connected = false,
                                        connecting = false,
                                        scanning = false,
                                        scanChannel = null,
                                        status = reason ?: "Connection closed.",
                                        error = reason,
                                    )
                                }
                            }
                        }
                    },
                )
                DebugLog.log("Transport open: ${next.label}, demo=$demo")
                _state.update {
                    it.copy(
                        connected = true,
                        connecting = false,
                        deviceLabel = next.label,
                        status = "Waiting for analyzer config and sweeps.",
                    )
                }
                startHandshake(demo)
            } catch (error: Exception) {
                DebugLog.log("Transport open failed: ${error.message}")
                next.close()
                transport = null
                _state.update {
                    it.copy(
                        connected = false,
                        connecting = false,
                        error = error.message ?: "Could not open the analyzer",
                        status = "Connection failed.",
                    )
                }
            }
        }
    }

    private fun handleBytes(bytes: ByteArray) {
        val messages = synchronized(parser) { parser.append(bytes) }
        if (messages.isEmpty()) {
            DebugLog.log("Parser held ${bytes.size} bytes with no complete message yet")
        }
        messages.forEach { message ->
            when (message) {
                is RfeMessage.Config -> {
                    DebugLog.log(
                        "Config %.3f-%.3f MHz top=%d bottom=%d points=%d".format(
                            message.config.startMhz,
                            message.config.stopMhz,
                            message.config.amplitudeTopDbm,
                            message.config.amplitudeBottomDbm,
                            message.config.sweepPoints,
                        ),
                    )
                    _state.update {
                        it.copy(
                            config = message.config,
                            startMhzText = trimMhz(message.config.startMhz),
                            stopMhzText = trimMhz(message.config.stopMhz),
                        )
                    }
                    applyMeasurementRange(message.config)
                    pendingSweep?.let { held ->
                        pendingSweep = null
                        applySweep(held)
                    }
                }
                is RfeMessage.Identity -> {
                    DebugLog.log("Identity ${message.identity.mainModelName} firmware ${message.identity.firmware}")
                    _state.update { it.copy(identity = message.identity) }
                }
                is RfeMessage.SerialNumber -> {
                    DebugLog.log("Serial ${message.serial}")
                    _state.update { it.copy(serialNumber = message.serial) }
                }
                is RfeMessage.Sweep -> applySweep(message.samples)
                is RfeMessage.Text -> DebugLog.log("Analyzer text: ${message.line}")
            }
        }
    }

    private fun applySweep(samples: ByteArray) {
        val config = _state.value.config
        if (config == null) {
            pendingSweep = samples
            DebugLog.log("Sweep held: ${samples.size} points arrived before analyzer config")
            return
        }
        val amplitudes = FloatArray(samples.size) { index -> amplitudeByteToDbm(samples[index]) }
        val sweep = SweepTrace(
            startMhz = config.startMhz,
            stepMhz = config.stepMhz,
            amplitudesDbm = amplitudes,
            channelNumber = if (_state.value.scanning) _state.value.scanChannel else null,
        )
        val previousMax = _state.value.maxHold
        val maxHold = if (previousMax == null || previousMax.size != amplitudes.size) {
            amplitudes.copyOf()
        } else {
            FloatArray(amplitudes.size) { index -> maxOf(previousMax[index], amplitudes[index]) }
        }
        if (_state.value.recording) {
            recorded += sweep
            if (recorded.size > 250) recorded.removeAt(0)
        }
        _state.update {
            it.copy(
                sweep = sweep,
                maxHold = maxHold,
                recordedSweeps = recorded.size,
            )
        }
        val peakIndex = sweep.peakIndex()
        DebugLog.log(
            "Sweep ${samples.size} points, peak %.3f MHz %.1f dBm".format(
                sweep.frequencyMhz(peakIndex),
                sweep.amplitudesDbm[peakIndex],
            ),
        )
    }

    private fun send(command: ByteArray) {
        viewModelScope.launch(Dispatchers.IO) {
            sendNow(command)
        }
    }

    private fun applyMeasurementRange(config: AnalyzerConfig) {
        if (measurementRangeRequested || _state.value.scanning) return
        if (config.amplitudeTopDbm == RfeCommands.MEASUREMENT_TOP_DBM &&
            config.amplitudeBottomDbm == RfeCommands.MEASUREMENT_BOTTOM_DBM
        ) {
            measurementRangeRequested = true
            return
        }
        measurementRangeRequested = true
        send(RfeCommands.analyzerConfig(config.startMhz, config.stopMhz))
        send(RfeCommands.requestConfig())
    }

    private fun startHandshake(demo: Boolean) {
        handshakeJob?.cancel()
        handshakeJob = viewModelScope.launch {
            delay(300)
            DebugLog.log("Handshake: request serial")
            sendNow(RfeCommands.requestSerial())
            waitUntil(4_000) { _state.value.serialNumber != null }
            delay(250)
            var attempt = 0
            while (isActive && transport != null && attempt < 6) {
                if (_state.value.config != null && _state.value.sweep != null) break
                attempt += 1
                DebugLog.log("Handshake: config request $attempt")
                sendNow(RfeCommands.requestConfig())
                if (waitUntil(3_000) { _state.value.config != null && _state.value.sweep != null }) break
                delay(250)
            }
            if (_state.value.config != null && _state.value.sweep != null) {
                DebugLog.log("Handshake: config and sweep received")
                _state.update {
                    it.copy(
                        error = null,
                        status = if (demo) {
                            "Demo mode is running. Traces are simulated."
                        } else {
                            "Connected to ${it.deviceLabel ?: "RF Explorer"}."
                        },
                    )
                }
            } else {
                DebugLog.log("Handshake: no config or sweep after retries")
                _state.update {
                    it.copy(error = "Analyzer connected, but no config or sweep arrived. Check that Hold is off, then reconnect.")
                }
            }
        }
    }

    private suspend fun waitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            delay(40)
        }
        return condition()
    }

    private suspend fun sendNow(command: ByteArray) {
        val current = transport ?: return
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                try {
                    current.write(command)
                    delay(COMMAND_GAP_MS)
                } catch (error: Exception) {
                    DebugLog.log("USB write failed: ${error.message}")
                    _state.update { it.copy(error = error.message ?: "USB write failed") }
                }
            }
        }
    }

    private fun loadScanSeconds(): String {
        val saved = prefs.getString("scan_seconds", ScanTiming.BASELINE_TEXT) ?: ScanTiming.BASELINE_TEXT
        return if (ScanTiming.parseSeconds(saved) != null) saved else ScanTiming.BASELINE_TEXT
    }

    private fun loadChannels(): List<ScanChannel> {
        val loaded = ChannelPlan.defaultChannels().map { channel ->
            channel.copy(
                centerMhzText = prefs.getString("center_${channel.number}", channel.centerMhzText) ?: channel.centerMhzText,
                spanMhzText = prefs.getString("span_${channel.number}", channel.spanMhzText) ?: channel.spanMhzText,
                included = prefs.getBoolean("included_${channel.number}", true),
            )
        }
        val migrated = loaded.map { channel ->
            when {
                channel.number == 1 && channel.centerMhzText == "260" && channel.spanMhzText == "20" ->
                    channel.copy(centerMhzText = "806.00", spanMhzText = "10")
                channel.number == 2 && channel.centerMhzText == "330" && channel.spanMhzText == "20" ->
                    channel.copy(centerMhzText = "816.00", spanMhzText = "10")
                else -> channel
            }
        }
        if (migrated != loaded) saveChannels(migrated)
        return migrated
    }

    private fun saveChannels(channels: List<ScanChannel>) {
        prefs.edit().apply {
            channels.forEach { channel ->
                putString("center_${channel.number}", channel.centerMhzText)
                putString("span_${channel.number}", channel.spanMhzText)
                putBoolean("included_${channel.number}", channel.included)
            }
        }.apply()
    }

    private fun trimMhz(value: Double): String = ChannelPlan.trimMhz(value)

    override fun onCleared() {
        scanJob?.cancel()
        handshakeJob?.cancel()
        transport?.close()
        super.onCleared()
    }

    companion object {
        private const val COMMAND_GAP_MS = 200L
    }
}
