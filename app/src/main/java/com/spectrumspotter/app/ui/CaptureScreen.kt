package com.spectrumspotter.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spectrumspotter.app.AppPage
import com.spectrumspotter.app.BuildConfig
import com.spectrumspotter.app.CaptureUiState
import com.spectrumspotter.app.capture.DownloadsStore
import com.spectrumspotter.app.capture.SavedDownload
import com.spectrumspotter.app.protocol.CellularBand
import com.spectrumspotter.app.protocol.CellularOperator
import com.spectrumspotter.app.protocol.CellularSurvey
import com.spectrumspotter.app.protocol.SurveyMetric

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaptureScreen(
    state: CaptureUiState,
    onConnectUsb: () -> Unit,
    onConnectDemo: () -> Unit,
    onDisconnect: () -> Unit,
    onApplySpan: () -> Unit,
    onToggleHold: () -> Unit,
    onToggleRecording: () -> Unit,
    onExportCsv: () -> Unit,
    onExportXml: () -> Unit,
    onOpenSavedFile: (SavedDownload) -> Unit,
    onStartMhzChange: (String) -> Unit,
    onStopMhzChange: (String) -> Unit,
    onChannelNameChange: (String, String) -> Unit,
    onChannelEarfcnChange: (String, String) -> Unit,
    onChannelOperatorChange: (String, CellularOperator) -> Unit,
    onChannelSpanChange: (String, String) -> Unit,
    onChannelIncludedChange: (String, Boolean) -> Unit,
    onAddBand: (CellularBand) -> Unit,
    onAddEarfcns: (CellularBand, String) -> Unit,
    onRemoveChannel: (String) -> Unit,
    onStartChannelScan: () -> Unit,
    onStopChannelScan: () -> Unit,
    onScanSecondsChange: (String) -> Unit,
    onSurveyMetricChange: (SurveyMetric) -> Unit,
    onChartByOperatorChange: (Boolean) -> Unit,
    onShowPage: (AppPage) -> Unit,
    onStopDonor: () -> Unit,
) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("SpectrumSpotter", style = MaterialTheme.typography.headlineSmall)
                Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
            }
            PageSwitch(page = AppPage.SURVEY, onShowPage = onShowPage)
            Text(CellularSurvey.CONFIG_NAME, style = MaterialTheme.typography.titleMedium)
            Text(
                "USB OTG control and sweep capture for handheld RF Explorer analyzers.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            )

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.status, style = MaterialTheme.typography.bodyLarge)
                    state.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    MetaLine(
                        "Device",
                        state.identity?.let { "${it.mainModelName}  ${it.firmware}" } ?: (state.deviceLabel ?: "None"),
                    )
                    MetaLine(
                        "Span",
                        state.config?.let { "%.3f – %.3f MHz".format(it.startMhz, it.stopMhz) } ?: "—",
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onConnectUsb, enabled = !state.connected && !state.connecting) {
                            Text("Connect USB")
                        }
                        OutlinedButton(onClick = onConnectDemo, enabled = !state.connected && !state.connecting) {
                            Text("Demo mode")
                        }
                        OutlinedButton(onClick = onDisconnect, enabled = state.connected || state.connecting) {
                            Text("Disconnect")
                        }
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Measurement results", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Range -110 to -30 dBm. Estimated RSRP is the occupied-carrier RSSI minus the LTE bandwidth adjustment. Nothing is saved unless Record is on.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = state.scanSecondsText,
                        onValueChange = onScanSecondsChange,
                        label = { Text("Scan time per channel, seconds") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Text(
                        "Baseline 1.0 s per channel, from the PC timing of channels 1 and 2. Increase this when a channel change needs more settle time.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (state.donorCapturing != null) {
                        Text("Donor antenna test is running.")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.donorCapturing != null) {
                            OutlinedButton(onClick = onStopDonor) { Text("Stop donor test") }
                        }
                        Button(
                            onClick = onStartChannelScan,
                            enabled = state.connected && state.config != null && state.sweep != null && !state.scanning && state.donorCapturing == null,
                        ) { Text("Start channel scan") }
                        OutlinedButton(
                            onClick = onStopChannelScan,
                            enabled = state.scanning,
                        ) { Text("Stop channel scan") }
                    }
                    if (state.scanning) {
                        Text(
                            "Channel scan running, pass ${state.scanPass}.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SurveyMetric.entries.forEach { metric ->
                            if (state.surveyMetric == metric) {
                                Button(onClick = { onSurveyMetricChange(metric) }) { Text(metric.label) }
                            } else {
                                OutlinedButton(onClick = { onSurveyMetricChange(metric) }) { Text(metric.label) }
                            }
                        }
                    }
                }
            }

            CellularSurveyCharts(state, onChartByOperatorChange)
            CellularSurveyBands(
                state = state,
                onNameChange = onChannelNameChange,
                onEarfcnChange = onChannelEarfcnChange,
                onOperatorChange = onChannelOperatorChange,
                onSpanChange = onChannelSpanChange,
                onIncludedChange = onChannelIncludedChange,
                onAddBand = onAddBand,
                onAddEarfcns = onAddEarfcns,
                onRemoveChannel = onRemoveChannel,
            )

            SpectrumPlot(state.sweep, state.maxHold, state.config)

            val peak = state.sweep?.let { sweep ->
                val index = sweep.peakIndex()
                "%.3f MHz  %.1f dBm".format(sweep.frequencyMhz(index), sweep.amplitudesDbm[index])
            } ?: "Waiting for sweep data"
            Text("Peak  $peak", fontFamily = FontFamily.Monospace)
            Text(
                if (state.recording) "Recording  ${state.recordedSweeps} sweeps" else "Max hold shown in amber",
                style = MaterialTheme.typography.bodySmall,
            )

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Analyzer span", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.startMhzText,
                            onValueChange = onStartMhzChange,
                            label = { Text("Start MHz") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = state.stopMhzText,
                            onValueChange = onStopMhzChange,
                            label = { Text("Stop MHz") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onApplySpan, enabled = state.connected) { Text("Apply span") }
                        OutlinedButton(onClick = onToggleHold, enabled = state.connected) {
                            Text(if (state.holding) "Resume" else "Hold")
                        }
                        OutlinedButton(onClick = onToggleRecording, enabled = state.connected) {
                            Text(if (state.recording) "Stop record" else "Record")
                        }
                        Button(onClick = onExportCsv, enabled = state.recordedSweeps > 0) {
                            Text("Export CSV")
                        }
                        Button(onClick = onExportXml, enabled = state.recordedSweeps > 0) {
                            Text("Export XML")
                        }
                    }
                    Text(
                        "CSV and XML files are saved in ${DownloadsStore.USER_FACING_PATH}.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (state.savedFiles.isEmpty()) {
                        Text(
                            "No saved files in ${DownloadsStore.USER_FACING_PATH} yet.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        Text("Saved files", style = MaterialTheme.typography.titleSmall)
                        state.savedFiles.forEach { file ->
                            OutlinedButton(
                                onClick = { onOpenSavedFile(file) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(file.path, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                    state.openedFileName?.let { name ->
                        Text("Opened $name", style = MaterialTheme.typography.titleSmall)
                        state.openedFilePreview?.let { preview ->
                            Text(preview, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "Keep the RF Explorer power switch ON. Use a data-capable OTG cable to the analyzer mini-USB port. Charge-only cables will not enumerate the CP2102 serial bridge.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
            Spacer(Modifier.width(1.dp))
        }
    }
}

@Composable
private fun MetaLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        Text(value, fontFamily = FontFamily.Monospace)
    }
}
