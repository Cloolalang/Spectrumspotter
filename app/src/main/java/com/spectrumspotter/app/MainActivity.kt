package com.spectrumspotter.app

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectrumspotter.app.debug.DebugLog
import com.spectrumspotter.app.ui.CaptureScreen
import com.spectrumspotter.app.ui.DonorTestScreen
import com.spectrumspotter.app.ui.ScanSettingsScreen
import com.spectrumspotter.app.ui.theme.SpectrumSpotterTheme
import com.spectrumspotter.app.usb.UsbSerialTransport

class MainActivity : ComponentActivity() {
    private val viewModel: CaptureViewModel by viewModels()
    private var pendingExport: (() -> Unit)? = null

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            pendingExport?.invoke()
        } else {
            viewModel.onStoragePermissionDenied()
        }
        pendingExport = null
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (granted) viewModel.connectUsb() else viewModel.onUsbPermissionDenied()
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> viewModel.refreshUsbSupport()
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    viewModel.disconnect()
                    viewModel.refreshUsbSupport()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DebugLog.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        registerUsbReceiver()
        viewModel.refreshUsbSupport()
        handleAttachIntent(intent)

        setContent {
            SpectrumSpotterTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()

                LaunchedEffect(state.connected) {
                    if (state.connected) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                LaunchedEffect(Unit) {
                    viewModel.refreshSavedFiles()
                }

                when (state.page) {
                    AppPage.DONOR -> DonorTestScreen(
                        state = state,
                        onShowPage = viewModel::showPage,
                        onConnectUsb = { requestUsbPermissionThenConnect() },
                        onConnectDemo = viewModel::connectDemo,
                        onDisconnect = viewModel::disconnect,
                        onSelectChannel = viewModel::updateDonorChannel,
                        onLabelChange = viewModel::updateDonorLabel,
                        onDwellChange = viewModel::updateDonorDwell,
                        onSweepsChange = viewModel::updateDonorSweeps,
                        onKeepBRunningChange = viewModel::updateDonorKeepBRunning,
                        onShowFlatnessMaskChange = viewModel::updateDonorShowFlatnessMask,
                        onCapture = viewModel::captureDonor,
                        onStopCapture = viewModel::stopDonorCapture,
                        onStopChannelScan = viewModel::stopChannelScan,
                        onKeepB = viewModel::keepDonorB,
                        onClear = viewModel::clearDonorCaptures,
                    )
                    AppPage.SETTINGS -> ScanSettingsScreen(
                        state = state,
                        onShowPage = viewModel::showPage,
                        onConnectUsb = { requestUsbPermissionThenConnect() },
                        onConnectDemo = viewModel::connectDemo,
                        onDisconnect = viewModel::disconnect,
                        onChannelNameChange = viewModel::updateChannelName,
                        onChannelEarfcnChange = viewModel::updateChannelEarfcn,
                        onChannelOperatorChange = viewModel::updateChannelOperator,
                        onChannelSpanChange = viewModel::updateChannelSpan,
                        onChannelIncludedChange = viewModel::updateChannelIncluded,
                        onAddBand = viewModel::addBand,
                        onAddEarfcns = viewModel::addEarfcns,
                        onRemoveChannel = viewModel::removeChannel,
                        onScanSecondsChange = viewModel::updateScanSeconds,
                    )
                    AppPage.SURVEY -> CaptureScreen(
                        state = state,
                        onConnectUsb = { requestUsbPermissionThenConnect() },
                        onConnectDemo = viewModel::connectDemo,
                        onDisconnect = viewModel::disconnect,
                        onApplySpan = viewModel::applySpan,
                        onToggleHold = viewModel::toggleHold,
                        onMinHoldVisibleChange = viewModel::updateMinHoldVisible,
                        onMaxHoldVisibleChange = viewModel::updateMaxHoldVisible,
                        onClearMinHold = viewModel::clearMinHold,
                        onClearMaxHold = viewModel::clearMaxHold,
                        onToggleRecording = viewModel::toggleRecording,
                        onExportCsv = { withStoragePermission { viewModel.exportCsv() } },
                        onExportXml = { withStoragePermission { viewModel.exportXml() } },
                        onOpenSavedFile = viewModel::openSavedFile,
                        onStartMhzChange = viewModel::updateStartMhz,
                        onStopMhzChange = viewModel::updateStopMhz,
                        onStartChannelScan = viewModel::startChannelScan,
                        onStopChannelScan = viewModel::stopChannelScan,
                        onSurveyMetricChange = viewModel::updateSurveyMetric,
                        onChartByOperatorChange = viewModel::updateChartByOperator,
                        onChartReferenceLineChange = viewModel::updateChartReferenceLine,
                        onChartReferenceDbmChange = viewModel::updateChartReferenceDbm,
                        onShowPage = viewModel::showPage,
                        onStopDonor = viewModel::stopDonorCapture,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAttachIntent(intent)
    }

    override fun onDestroy() {
        unregisterReceiver(usbReceiver)
        super.onDestroy()
    }

    private fun handleAttachIntent(intent: Intent?) {
        if (intent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            viewModel.refreshUsbSupport()
        }
    }

    private fun requestUsbPermissionThenConnect() {
        val usbManager = getSystemService(USB_SERVICE) as UsbManager
        val device = UsbSerialTransport.findDevice(usbManager)
        if (device == null) {
            viewModel.connectUsb()
            return
        }
        if (usbManager.hasPermission(device)) {
            viewModel.connectUsb()
            return
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        val permissionIntent = PendingIntent.getBroadcast(this, 0, Intent(ACTION_USB_PERMISSION), flags)
        usbManager.requestPermission(device, permissionIntent)
    }

    private fun registerUsbReceiver() {
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(usbReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(usbReceiver, filter)
        }
    }

    private fun withStoragePermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 29 ||
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        ) {
            action()
            return
        }
        pendingExport = action
        storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    companion object {
        private const val ACTION_USB_PERMISSION = "com.spectrumspotter.app.USB_PERMISSION"
    }
}
