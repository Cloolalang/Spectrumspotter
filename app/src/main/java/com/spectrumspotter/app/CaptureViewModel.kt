package com.spectrumspotter.app

import android.app.Application
import android.content.Context
import android.hardware.usb.UsbManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.spectrumspotter.app.capture.CsvExporter
import com.spectrumspotter.app.capture.DownloadsStore
import com.spectrumspotter.app.capture.SavedDownload
import com.spectrumspotter.app.capture.XmlExporter
import com.spectrumspotter.app.debug.DebugLog
import com.spectrumspotter.app.protocol.AnalyzerConfig
import com.spectrumspotter.app.protocol.CellularBand
import com.spectrumspotter.app.protocol.CellularOperator
import com.spectrumspotter.app.protocol.CellularSurvey
import com.spectrumspotter.app.protocol.ChannelPlan
import com.spectrumspotter.app.protocol.ChannelTune
import com.spectrumspotter.app.protocol.DeviceIdentity
import com.spectrumspotter.app.protocol.LteRsrp
import com.spectrumspotter.app.protocol.SurveyMetric
import com.spectrumspotter.app.protocol.DonorCapture
import com.spectrumspotter.app.protocol.DonorFlatness
import com.spectrumspotter.app.protocol.DonorSlot
import com.spectrumspotter.app.protocol.RfeCommands
import com.spectrumspotter.app.protocol.RfeMessage
import com.spectrumspotter.app.protocol.RfeParser
import com.spectrumspotter.app.protocol.PeakHistory
import com.spectrumspotter.app.protocol.PeakSample
import com.spectrumspotter.app.protocol.SurveyChannel
import com.spectrumspotter.app.protocol.ScanTiming
import com.spectrumspotter.app.protocol.HeldTraces
import com.spectrumspotter.app.protocol.SweepTrace
import com.spectrumspotter.app.protocol.TraceHold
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
    val scanChannelId: String? = null,
    val scanPass: Int = 0,
    val status: String = "Connect an RF Explorer over USB OTG, or start demo mode.",
    val error: String? = null,
    val deviceLabel: String? = null,
    val identity: DeviceIdentity? = null,
    val serialNumber: String? = null,
    val config: AnalyzerConfig? = null,
    val sweep: SweepTrace? = null,
    val minHold: FloatArray? = null,
    val maxHold: FloatArray? = null,
    val minHoldVisible: Boolean = false,
    val maxHoldVisible: Boolean = true,
    val recordedSweeps: Int = 0,
    val startMhzText: String = "240",
    val stopMhzText: String = "960",
    val channels: List<SurveyChannel> = CellularSurvey.defaultChannels(),
    val peakHistory: List<PeakSample> = emptyList(),
    val scanSecondsText: String = ScanTiming.BASELINE_TEXT,
    val surveyMetric: SurveyMetric = SurveyMetric.PEAK,
    val chartByOperator: Boolean = false,
    val chartReferenceLine: Boolean = false,
    val chartReferenceDbm: Float = -70f,
    val page: AppPage = AppPage.SURVEY,
    val donorChannelId: String? = null,
    val donorLabelText: String = "",
    val donorDwellText: String = DonorFlatness.DEFAULT_DWELL_TEXT,
    val donorSweepsText: String = DonorFlatness.DEFAULT_SWEEP_TEXT,
    val donorKeepBRunning: Boolean = false,
    val donorShowFlatnessMask: Boolean = false,
    val donorCapturing: DonorSlot? = null,
    val donorLive: DonorCapture? = null,
    val donorA: DonorCapture? = null,
    val donorB: DonorCapture? = null,
    val savedFiles: List<SavedDownload> = emptyList(),
    val openedFileName: String? = null,
    val openedFilePreview: String? = null,
)

enum class AppPage { SURVEY, SETTINGS, DONOR }

class CaptureViewModel(application: Application) : AndroidViewModel(application) {
    private val usbManager = application.getSystemService(Context.USB_SERVICE) as UsbManager
    private val prefs = application.getSharedPreferences("channel_panel", Context.MODE_PRIVATE)
    private val parser = RfeParser()
    private val writeMutex = Mutex()
    private val recorded = mutableListOf<SweepTrace>()

    private val _state = MutableStateFlow(
        CaptureUiState(
            usbHostSupported = application.packageManager.hasSystemFeature("android.hardware.usb.host"),
            channels = loadSurveyChannels(),
            scanSecondsText = loadScanSeconds(),
            surveyMetric = loadSurveyMetric(),
            chartByOperator = prefs.getBoolean("chart_by_operator", false),
            chartReferenceLine = prefs.getBoolean("chart_reference_line", false),
            chartReferenceDbm = prefs.getFloat("chart_reference_dbm", -70f),
            donorDwellText = loadDonorDwell(),
            donorSweepsText = loadDonorSweeps(),
            donorKeepBRunning = prefs.getBoolean("donor_keep_b", false),
            donorShowFlatnessMask = prefs.getBoolean("donor_flatness_mask", false),
            savedFiles = DownloadsStore.list(application),
        ),
    )
    val state: StateFlow<CaptureUiState> = _state

    private var transport: RfeTransport? = null
    private var scanJob: Job? = null
    private var donorJob: Job? = null
    private var handshakeJob: Job? = null
    private var measurementRangeRequested = false
    private var pendingSweep: ByteArray? = null
    private var heldTraces: HeldTraces? = null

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
        stopDonorCapture(updateStatus = false)
        handshakeJob?.cancel()
        handshakeJob = null
        transport?.close()
        transport = null
        parser.reset()
        recorded.clear()
        measurementRangeRequested = false
        pendingSweep = null
        clearHeldTraces()
        _state.update {
            it.copy(
                connected = false,
                connecting = false,
                demoMode = false,
                holding = false,
                recording = false,
                peakHistory = emptyList(),
                scanning = false,
                scanChannelId = null,
                scanPass = 0,
                donorCapturing = null,
                donorLive = null,
                recordedSweeps = 0,
                sweep = null,
                minHold = null,
                maxHold = null,
                status = "Disconnected.",
            )
        }
        refreshUsbSupport()
    }

    fun applySpan() {
        if (_state.value.scanning || _state.value.donorCapturing != null) {
            _state.update { it.copy(error = "Stop the running test before applying a manual span.") }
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
        if (_state.value.scanning || _state.value.donorCapturing != null) {
            _state.update { it.copy(error = "Stop the running test before holding the sweep dump.") }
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

    fun updateMinHoldVisible(visible: Boolean) {
        _state.update { it.copy(minHoldVisible = visible) }
    }

    fun updateMaxHoldVisible(visible: Boolean) {
        _state.update { it.copy(maxHoldVisible = visible) }
    }

    fun clearMinHold() {
        heldTraces = TraceHold.clearMinHold(heldTraces)
        _state.update { it.copy(minHold = heldTraces?.minHold) }
    }

    fun clearMaxHold() {
        heldTraces = TraceHold.clearMaxHold(heldTraces)
        _state.update { it.copy(maxHold = heldTraces?.maxHold) }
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

    fun updateChannelName(id: String, value: String) {
        if (_state.value.scanning) return
        updateChannel(id) { it.copy(name = value, measurementError = null) }
    }

    fun updateChannelEarfcn(id: String, value: String) {
        if (_state.value.scanning) return
        updateChannel(id) { it.copy(earfcnText = value, measurementError = null) }
    }

    fun updateChannelOperator(id: String, operator: CellularOperator) {
        if (_state.value.scanning) return
        updateChannel(id) { it.copy(operator = operator, measurementError = null) }
    }

    fun updateChannelSpan(id: String, value: String) {
        if (_state.value.scanning) return
        updateChannel(id) { it.copy(spanMhzText = value, measurementError = null) }
    }

    fun updateChannelIncluded(id: String, included: Boolean) {
        if (_state.value.scanning) return
        val channel = _state.value.channels.firstOrNull { it.id == id } ?: return
        if (included && !channel.included &&
            CellularSurvey.includedCount(_state.value.channels, channel.band) >= CellularSurvey.MAX_SCANNED_PER_BAND
        ) {
            _state.update { it.copy(error = "${channel.band.label} can scan at most ${CellularSurvey.MAX_SCANNED_PER_BAND} channels.") }
            return
        }
        updateChannel(id) { it.copy(included = included, measurementError = null) }
    }

    fun addBand(band: CellularBand) {
        if (_state.value.scanning) return
        if (_state.value.channels.any { it.band == band }) return
        addChannels(band, listOf(""))
    }

    fun addEarfcns(band: CellularBand, text: String) {
        if (_state.value.scanning) return
        val numbers = text.split(',', ' ', '\n', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (numbers.isEmpty()) {
            _state.update { it.copy(error = "Enter one or more downlink channel numbers for ${band.label}.") }
            return
        }
        addChannels(band, numbers)
    }

    fun removeChannel(id: String) {
        if (_state.value.scanning) return
        val remaining = _state.value.channels.filterNot { it.id == id }
        _state.update { it.copy(channels = remaining) }
        saveSurveyChannels(remaining)
    }

    fun updateChartByOperator(byOperator: Boolean) {
        prefs.edit().putBoolean("chart_by_operator", byOperator).apply()
        _state.update { it.copy(chartByOperator = byOperator) }
    }

    fun updateChartReferenceLine(enabled: Boolean) {
        prefs.edit().putBoolean("chart_reference_line", enabled).apply()
        _state.update { it.copy(chartReferenceLine = enabled) }
    }

    fun updateChartReferenceDbm(dbm: Float) {
        val clamped = dbm.coerceIn(-140f, -30f)
        prefs.edit().putFloat("chart_reference_dbm", clamped).apply()
        _state.update { it.copy(chartReferenceDbm = clamped) }
    }

    fun updateSurveyMetric(metric: SurveyMetric) {
        prefs.edit().putString("survey_metric", metric.name).apply()
        _state.update { it.copy(surveyMetric = metric) }
    }

    fun updateScanSeconds(value: String) {
        _state.update { it.copy(scanSecondsText = value) }
        if (ScanTiming.parseSeconds(value) != null) {
            prefs.edit().putString("scan_seconds", value.trim()).apply()
        }
    }

    fun showPage(page: AppPage) {
        _state.update { it.copy(page = page) }
    }

    fun updateDonorChannel(id: String) {
        if (_state.value.donorCapturing != null) return
        _state.update { it.copy(donorChannelId = id, error = null) }
    }

    fun updateDonorLabel(value: String) {
        _state.update { it.copy(donorLabelText = value) }
    }

    fun updateDonorDwell(value: String) {
        _state.update { it.copy(donorDwellText = value) }
        if (DonorFlatness.parseDwell(value) != null) {
            prefs.edit().putString("donor_dwell", value.trim()).apply()
        }
    }

    fun updateDonorSweeps(value: String) {
        _state.update { it.copy(donorSweepsText = value) }
        if (DonorFlatness.parseSweepCount(value) != null) {
            prefs.edit().putString("donor_sweeps", value.trim()).apply()
        }
    }

    fun updateDonorKeepBRunning(enabled: Boolean) {
        prefs.edit().putBoolean("donor_keep_b", enabled).apply()
        _state.update { it.copy(donorKeepBRunning = enabled) }
    }

    fun updateDonorShowFlatnessMask(enabled: Boolean) {
        prefs.edit().putBoolean("donor_flatness_mask", enabled).apply()
        _state.update { it.copy(donorShowFlatnessMask = enabled) }
    }

    fun captureDonor(slot: DonorSlot) {
        if (_state.value.donorCapturing != null) return
        if (!_state.value.connected) {
            _state.update { it.copy(error = "Connect the analyzer before the donor antenna test.") }
            return
        }
        if (_state.value.scanning) {
            _state.update { it.copy(error = "Stop channel scan before the donor antenna test.") }
            return
        }
        if (_state.value.config == null || _state.value.sweep == null) {
            _state.update { it.copy(error = "Wait until the analyzer returns a config and a sweep.") }
            return
        }
        val dwell = DonorFlatness.parseDwell(_state.value.donorDwellText)
        if (dwell == null) {
            _state.update {
                it.copy(error = "Enter a donor dwell from ${DonorFlatness.MIN_DWELL_SECONDS.toInt()} to ${DonorFlatness.MAX_DWELL_SECONDS.toInt()} seconds.")
            }
            return
        }
        val sweepCount = DonorFlatness.parseSweepCount(_state.value.donorSweepsText)
        if (sweepCount == null) {
            _state.update {
                it.copy(error = "Enter a donor sweep count from ${DonorFlatness.MIN_SWEEPS} to ${DonorFlatness.MAX_SWEEPS}.")
            }
            return
        }
        val channel = selectedDonorChannel()
        if (channel == null) {
            _state.update { it.copy(error = "Add a Cellular Survey channel before the donor antenna test.") }
            return
        }
        val blocked = CellularSurvey.validationError(channel.copy(included = true), _state.value.config)
        if (blocked != null) {
            _state.update { it.copy(error = blocked) }
            return
        }
        val tune = channel.tune() ?: return
        val label = _state.value.donorLabelText
        val continuousB = slot == DonorSlot.B && _state.value.donorKeepBRunning
        _state.update {
            it.copy(
                donorCapturing = slot,
                donorChannelId = channel.id,
                donorLive = null,
                donorA = if (slot == DonorSlot.A) null else it.donorA,
                donorB = if (slot == DonorSlot.B && !continuousB) null else it.donorB,
                error = null,
                status = "Tuning ${channel.name} for donor capture ${slot.name}.",
            )
        }
        donorJob = viewModelScope.launch {
            try {
                do {
                    val stored = collectDonorSweeps(slot, channel, tune, dwell, sweepCount, label)
                    if (!stored) break
                    if (!(slot == DonorSlot.B && _state.value.donorKeepBRunning)) break
                } while (isActive && _state.value.donorCapturing == slot)
            } finally {
                if (_state.value.donorCapturing == slot) {
                    _state.update { it.copy(donorCapturing = null, donorLive = null) }
                }
            }
        }
    }

    fun stopDonorCapture() {
        stopDonorCapture(updateStatus = true)
    }

    fun keepDonorB() {
        val captured = _state.value.donorB
        if (captured == null || _state.value.donorCapturing != null) return
        _state.update {
            it.copy(
                donorA = captured,
                donorB = null,
                donorChannelId = captured.channelId,
                donorLabelText = captured.label,
                status = "Capture B is now the reference A.",
                error = null,
            )
        }
    }

    fun clearDonorCaptures() {
        if (_state.value.donorCapturing != null) return
        _state.update {
            it.copy(
                donorA = null,
                donorB = null,
                donorLive = null,
                status = "Donor captures cleared.",
                error = null,
            )
        }
    }

    fun startChannelScan() {
        if (_state.value.donorCapturing != null) {
            _state.update { it.copy(error = "Stop the donor antenna test before starting channel scan.") }
            return
        }
        if (!_state.value.connected) {
            _state.update { it.copy(error = "Connect the analyzer before starting channel scan.") }
            return
        }
        if (_state.value.config == null || _state.value.sweep == null) {
            _state.update { it.copy(error = "Wait until the analyzer returns a config and a sweep.") }
            return
        }
        if (_state.value.scanning) return
        val included = CellularSurvey.includedChannels(_state.value.channels)
        if (included.isEmpty()) {
            _state.update { it.copy(error = "Tick at least one channel to include in the scan.") }
            return
        }
        val overLimit = CellularBand.entries.firstOrNull {
            CellularSurvey.includedCount(_state.value.channels, it) > CellularSurvey.MAX_SCANNED_PER_BAND
        }
        if (overLimit != null) {
            _state.update { it.copy(error = "${overLimit.label} can scan at most ${CellularSurvey.MAX_SCANNED_PER_BAND} channels.") }
            return
        }
        val config = _state.value.config
        val invalid = included.firstNotNullOfOrNull { CellularSurvey.validationError(it, config) }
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
                scanChannelId = included.first().id,
                scanPass = 1,
                error = null,
                status = "Channel scan started.",
            )
        }
        scanJob = viewModelScope.launch {
            var pass = 1
            while (isActive && _state.value.scanning) {
                for (channel in CellularSurvey.includedChannels(_state.value.channels)) {
                    if (!isActive || !_state.value.scanning) break
                    _state.update {
                        it.copy(
                            scanChannelId = channel.id,
                            scanPass = pass,
                            status = "Channel scan: ${channel.name}, pass $pass.",
                        )
                    }
                    measureChannel(channel.id)
                }
                pass += 1
            }
        }
    }

    fun stopChannelScan() {
        stopChannelScan(updateStatus = true)
    }

    fun exportCsv() {
        exportRecording(
            fileName = CsvExporter.fileName(),
            mimeType = "text/csv",
            body = { sweeps -> CsvExporter.toCsv(sweeps) },
            kind = "CSV",
        )
    }

    fun exportXml() {
        exportRecording(
            fileName = XmlExporter.fileName(),
            mimeType = "text/xml",
            body = { sweeps -> XmlExporter.toXml(sweeps) },
            kind = "XML",
        )
    }

    fun refreshSavedFiles() {
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) {
                DownloadsStore.list(getApplication())
            }
            _state.update { it.copy(savedFiles = files) }
        }
    }

    fun openSavedFile(file: SavedDownload) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    DownloadsStore.readText(getApplication(), file)
                }
                val preview = text.lineSequence().take(12).joinToString("\n")
                _state.update {
                    it.copy(
                        openedFileName = file.name,
                        openedFilePreview = preview,
                        status = "Opened ${file.path}.",
                        error = null,
                    )
                }
            } catch (error: Exception) {
                _state.update { it.copy(error = error.message ?: "Could not open ${file.path}") }
            }
        }
    }

    private fun exportRecording(
        fileName: String,
        mimeType: String,
        body: (List<SweepTrace>) -> String,
        kind: String,
    ) {
        viewModelScope.launch {
            val sweeps = recorded.toList()
            if (sweeps.isEmpty()) {
                _state.update { it.copy(error = "Start Record before saving measurement data.") }
                return@launch
            }
            try {
                val saved = withContext(Dispatchers.IO) {
                    DownloadsStore.save(
                        getApplication(),
                        fileName,
                        mimeType,
                        body(sweeps).toByteArray(Charsets.UTF_8),
                    )
                }
                val files = withContext(Dispatchers.IO) {
                    DownloadsStore.list(getApplication())
                }
                _state.update {
                    it.copy(
                        status = "Saved ${sweeps.size} sweep(s) as $kind to ${saved.path}.",
                        error = null,
                        savedFiles = files,
                    )
                }
            } catch (error: Exception) {
                _state.update { it.copy(error = error.message ?: "$kind export failed") }
            }
        }
    }

    fun onUsbPermissionDenied() {
        _state.update { it.copy(error = "USB permission was denied.") }
    }

    fun onStoragePermissionDenied() {
        _state.update { it.copy(error = "Storage permission was denied. Files are saved in ${DownloadsStore.USER_FACING_PATH}.") }
    }

    private fun stopChannelScan(updateStatus: Boolean) {
        scanJob?.cancel()
        scanJob = null
        if (_state.value.scanning) {
            _state.update {
                it.copy(
                    scanning = false,
                    scanChannelId = null,
                    status = if (updateStatus) "Channel scan stopped." else it.status,
                )
            }
        }
    }

    private suspend fun measureChannel(id: String) {
        val startedAt = System.currentTimeMillis()
        try {
            val channel = _state.value.channels.first { it.id == id }
            val tune = channel.tune()
            if (tune == null) {
                updateChannel(id) { it.copy(measurementError = "${channel.name} has an invalid downlink channel or span.") }
                return
            }
            clearHeldTraces()
            _state.update { it.copy(minHold = null, maxHold = null) }
            val tuned = applyTune(tune)
            if (!tuned) {
                updateChannel(id) { it.copy(measurementError = "${channel.name} did not return a sweep.") }
                return
            }
            val sweep = _state.value.sweep
            if (sweep == null) {
                updateChannel(id) { it.copy(measurementError = "${channel.name} did not return a sweep.") }
                return
            }
            val peakIndex = sweep.peakIndex()
            val peakDbm = sweep.amplitudesDbm[peakIndex]
            val averageDbm = sweep.averagePowerDbm()
            val estimatedRsrpDbm = LteRsrp.estimatedDbm(averageDbm, tune.spanMhz)
            updateChannel(id) {
                it.copy(
                    peakMhz = sweep.frequencyMhz(peakIndex),
                    peakDbm = peakDbm,
                    averageDbm = averageDbm,
                    estimatedRsrpDbm = estimatedRsrpDbm,
                    measurementError = null,
                )
            }
            _state.update { state ->
                state.copy(
                    peakHistory = PeakHistory.append(
                        state.peakHistory,
                        PeakSample(id, peakDbm, System.currentTimeMillis(), averageDbm, estimatedRsrpDbm),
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

    private fun updateChannel(id: String, transform: (SurveyChannel) -> SurveyChannel) {
        _state.update { state ->
            val channels = state.channels.map { channel ->
                if (channel.id == id) transform(channel) else channel
            }
            state.copy(channels = channels)
        }
        saveSurveyChannels(_state.value.channels)
    }

    private fun addChannels(band: CellularBand, earfcns: List<String>) {
        val existing = _state.value.channels
        var included = CellularSurvey.includedCount(existing, band)
        val added = earfcns.mapIndexed { index, earfcn ->
            val canInclude = included < CellularSurvey.MAX_SCANNED_PER_BAND
            if (canInclude) included += 1
            SurveyChannel(
                id = "${band.label}-${System.currentTimeMillis()}-$index",
                band = band,
                name = if (earfcn.isBlank()) band.label else "${band.label} $earfcn",
                earfcnText = earfcn,
                operator = CellularOperator.VF,
                spanMhzText = if (band.kind == com.spectrumspotter.app.protocol.RadioKind.GSM) "1" else "10",
                included = canInclude,
            )
        }
        val channels = existing + added
        _state.update { it.copy(channels = channels, error = null) }
        saveSurveyChannels(channels)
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
                                stopDonorCapture(updateStatus = false)
                                transport = null
                                _state.update {
                                    it.copy(
                                        connected = false,
                                        connecting = false,
                                        scanning = false,
                                        scanChannelId = null,
                                        donorCapturing = null,
                                        donorLive = null,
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
            channelNumber = if (_state.value.scanning) {
                _state.value.channels.indexOfFirst { it.id == _state.value.scanChannelId }.takeIf { it >= 0 }?.plus(1)
            } else {
                null
            },
        )
        val held = TraceHold.update(heldTraces, sweep)
        heldTraces = held
        if (_state.value.recording) {
            recorded += sweep
            if (recorded.size > 250) recorded.removeAt(0)
        }
        _state.update {
            it.copy(
                sweep = sweep,
                minHold = held.minHold,
                maxHold = held.maxHold,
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
        if (measurementRangeRequested || _state.value.scanning || _state.value.donorCapturing != null) return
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

    private suspend fun collectDonorSweeps(
        slot: DonorSlot,
        channel: SurveyChannel,
        tune: ChannelTune,
        dwellSeconds: Double,
        sweepCount: Int,
        label: String,
    ): Boolean {
        val tuned = applyTune(tune)
        if (!tuned || _state.value.donorCapturing != slot) {
            _state.update {
                it.copy(
                    donorCapturing = null,
                    donorLive = null,
                    error = "${channel.name} did not return a sweep.",
                )
            }
            return false
        }
        val startedAt = System.currentTimeMillis()
        val deadline = startedAt + (dwellSeconds * 1000.0).toLong()
        val samples = mutableListOf<FloatArray>()
        var lastAt = 0L
        while (
            samples.size < sweepCount &&
            System.currentTimeMillis() < deadline &&
            _state.value.donorCapturing == slot
        ) {
            val sweep = _state.value.sweep
            if (sweep != null && sweep.capturedAtMillis > lastAt && DonorFlatness.sweepMatches(sweep, tune)) {
                lastAt = sweep.capturedAtMillis
                samples += sweep.amplitudesDbm.copyOf()
                val live = DonorFlatness.fromSweeps(
                    sweeps = samples,
                    startMhz = sweep.startMhz,
                    stepMhz = sweep.stepMhz,
                    channelId = channel.id,
                    channelName = channel.name,
                    label = label,
                )
                _state.update {
                    it.copy(
                        donorLive = live,
                        status = if (live == null) {
                            "Capturing ${slot.name} on ${channel.name}, ${samples.size} of $sweepCount sweeps."
                        } else {
                            "Capturing ${slot.name} on ${channel.name}, ${samples.size} of $sweepCount sweeps, flatness ${DonorFlatness.flatnessText(live.flatnessDb)}."
                        },
                    )
                }
            }
            delay(40)
        }
        if (_state.value.donorCapturing != slot) return false
        val finished = _state.value.sweep
        val capture = if (finished == null) {
            null
        } else {
            DonorFlatness.fromSweeps(
                sweeps = samples,
                startMhz = finished.startMhz,
                stepMhz = finished.stepMhz,
                channelId = channel.id,
                channelName = channel.name,
                label = label,
            )
        }
        if (capture == null) {
            _state.update {
                it.copy(
                    donorCapturing = null,
                    donorLive = null,
                    error = "${channel.name} did not return a sweep.",
                )
            }
            return false
        }
        _state.update {
            it.copy(
                donorLive = null,
                donorA = if (slot == DonorSlot.A) capture else it.donorA,
                donorB = if (slot == DonorSlot.B) capture else it.donorB,
                status = "Capture ${slot.name} stored for ${channel.name}: flatness ${DonorFlatness.flatnessText(capture.flatnessDb)}, level %.1f dBm, ${capture.sweepCount} sweeps.".format(
                    capture.levelDbm,
                ),
                error = null,
            )
        }
        return true
    }

    private fun selectedDonorChannel(): SurveyChannel? {
        val channels = _state.value.channels
        return channels.firstOrNull { it.id == _state.value.donorChannelId } ?: channels.firstOrNull()
    }

    private fun clearHeldTraces() {
        heldTraces = null
    }

    private fun stopDonorCapture(updateStatus: Boolean) {
        donorJob?.cancel()
        donorJob = null
        if (_state.value.donorCapturing != null || _state.value.donorLive != null) {
            _state.update {
                it.copy(
                    donorCapturing = null,
                    donorLive = null,
                    status = if (updateStatus) "Donor capture stopped." else it.status,
                )
            }
        }
    }

    private fun loadDonorDwell(): String {
        val saved = prefs.getString("donor_dwell", DonorFlatness.DEFAULT_DWELL_TEXT) ?: DonorFlatness.DEFAULT_DWELL_TEXT
        return if (DonorFlatness.parseDwell(saved) != null) saved else DonorFlatness.DEFAULT_DWELL_TEXT
    }

    private fun loadDonorSweeps(): String {
        val saved = prefs.getString("donor_sweeps", DonorFlatness.DEFAULT_SWEEP_TEXT) ?: DonorFlatness.DEFAULT_SWEEP_TEXT
        return if (DonorFlatness.parseSweepCount(saved) != null) saved else DonorFlatness.DEFAULT_SWEEP_TEXT
    }

    private fun loadSurveyMetric(): SurveyMetric {
        val saved = prefs.getString("survey_metric", null)
        if (saved != null) {
            return SurveyMetric.entries.firstOrNull { it.name == saved } ?: SurveyMetric.PEAK
        }
        return if (prefs.getBoolean("chart_average_power", false)) SurveyMetric.AVERAGE else SurveyMetric.PEAK
    }

    private fun loadScanSeconds(): String {
        val saved = prefs.getString("scan_seconds", ScanTiming.BASELINE_TEXT) ?: ScanTiming.BASELINE_TEXT
        return if (ScanTiming.parseSeconds(saved) != null) saved else ScanTiming.BASELINE_TEXT
    }

    private fun loadSurveyChannels(): List<SurveyChannel> {
        val saved = CellularSurvey.decode(prefs.getString("cellular_survey", null))
        val revision = prefs.getInt("cellular_survey_defaults", 0)
        if (saved == null) {
            prefs.edit().putInt("cellular_survey_defaults", CellularSurvey.DEFAULTS_REVISION).apply()
            return CellularSurvey.defaultChannels()
        }
        if (revision >= CellularSurvey.DEFAULTS_REVISION) return saved
        val merged = CellularSurvey.withL900AfterL800(CellularSurvey.withMissingDefaults(saved))
        saveSurveyChannels(merged)
        prefs.edit().putInt("cellular_survey_defaults", CellularSurvey.DEFAULTS_REVISION).apply()
        return merged
    }

    private fun saveSurveyChannels(channels: List<SurveyChannel>) {
        prefs.edit().putString("cellular_survey", CellularSurvey.encode(channels)).apply()
    }

    private fun trimMhz(value: Double): String = ChannelPlan.trimMhz(value)

    override fun onCleared() {
        scanJob?.cancel()
        donorJob?.cancel()
        handshakeJob?.cancel()
        transport?.close()
        super.onCleared()
    }

    companion object {
        private const val COMMAND_GAP_MS = 200L
    }
}
