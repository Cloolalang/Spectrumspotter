package com.spectrumspotter.app

import android.app.Application
import android.content.Context
import android.hardware.usb.UsbManager
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.spectrumspotter.app.capture.CsvExporter
import com.spectrumspotter.app.protocol.AnalyzerConfig
import com.spectrumspotter.app.protocol.DeviceIdentity
import com.spectrumspotter.app.protocol.RfeCommands
import com.spectrumspotter.app.protocol.RfeMessage
import com.spectrumspotter.app.protocol.RfeParser
import com.spectrumspotter.app.protocol.SweepTrace
import com.spectrumspotter.app.protocol.amplitudeByteToDbm
import com.spectrumspotter.app.usb.DemoTransport
import com.spectrumspotter.app.usb.RfeTransport
import com.spectrumspotter.app.usb.UsbSerialTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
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
)

class CaptureViewModel(application: Application) : AndroidViewModel(application) {
    private val usbManager = application.getSystemService(Context.USB_SERVICE) as UsbManager
    private val parser = RfeParser()
    private val writeMutex = Mutex()
    private val recorded = mutableListOf<SweepTrace>()

    private val _state = MutableStateFlow(
        CaptureUiState(
            usbHostSupported = application.packageManager.hasSystemFeature("android.hardware.usb.host"),
        ),
    )
    val state: StateFlow<CaptureUiState> = _state

    private var transport: RfeTransport? = null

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
            _state.update { it.copy(error = "No CP2102 / RF Explorer USB device is attached.") }
            return
        }
        if (!usbManager.hasPermission(device)) {
            _state.update { it.copy(error = "USB permission is required before the analyzer can be opened.") }
            return
        }
        openTransport(UsbSerialTransport(usbManager, device), demo = false)
    }

    fun connectDemo() {
        openTransport(DemoTransport(), demo = true)
    }

    fun disconnect() {
        transport?.close()
        transport = null
        parser.reset()
        recorded.clear()
        _state.update {
            it.copy(
                connected = false,
                connecting = false,
                demoMode = false,
                holding = false,
                recording = false,
                recordedSweeps = 0,
                sweep = null,
                maxHold = null,
                status = "Disconnected.",
            )
        }
        refreshUsbSupport()
    }

    fun applySpan() {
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

    fun exportCsv(uri: Uri) {
        viewModelScope.launch {
            val sweeps = when {
                recorded.isNotEmpty() -> recorded.toList()
                _state.value.sweep != null -> listOf(_state.value.sweep!!)
                else -> emptyList()
            }
            if (sweeps.isEmpty()) {
                _state.update { it.copy(error = "No sweep data is available to export yet.") }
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

    private fun openTransport(next: RfeTransport, demo: Boolean) {
        disconnect()
        parser.reset()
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
                                transport = null
                                _state.update {
                                    it.copy(
                                        connected = false,
                                        connecting = false,
                                        status = reason ?: "Connection closed.",
                                        error = reason,
                                    )
                                }
                            }
                        }
                    },
                )
                send(RfeCommands.requestSerial())
                send(RfeCommands.requestConfig())
                _state.update {
                    it.copy(
                        connected = true,
                        connecting = false,
                        deviceLabel = next.label,
                        status = if (demo) {
                            "Demo mode is running. Traces are simulated."
                        } else {
                            "Connected to ${next.label}."
                        },
                    )
                }
            } catch (error: Exception) {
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
        messages.forEach { message ->
            when (message) {
                is RfeMessage.Config -> _state.update {
                    it.copy(
                        config = message.config,
                        startMhzText = trimMhz(message.config.startMhz),
                        stopMhzText = trimMhz(message.config.stopMhz),
                    )
                }
                is RfeMessage.Identity -> _state.update { it.copy(identity = message.identity) }
                is RfeMessage.SerialNumber -> _state.update { it.copy(serialNumber = message.serial) }
                is RfeMessage.Sweep -> applySweep(message.samples)
                is RfeMessage.Text -> Unit
            }
        }
    }

    private fun applySweep(samples: ByteArray) {
        val config = _state.value.config ?: return
        val amplitudes = FloatArray(samples.size) { index -> amplitudeByteToDbm(samples[index]) }
        val sweep = SweepTrace(config.startMhz, config.stepMhz, amplitudes)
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
    }

    private fun send(command: ByteArray) {
        val current = transport ?: return
        viewModelScope.launch(Dispatchers.IO) {
            writeMutex.withLock {
                try {
                    current.write(command)
                } catch (error: Exception) {
                    _state.update { it.copy(error = error.message ?: "USB write failed") }
                }
            }
        }
    }

    private fun trimMhz(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else "%.3f".format(value)

    override fun onCleared() {
        transport?.close()
        super.onCleared()
    }
}
