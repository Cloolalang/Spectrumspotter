package com.spectrumspotter.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spectrumspotter.app.AppPage
import com.spectrumspotter.app.BuildConfig
import com.spectrumspotter.app.CaptureUiState
import com.spectrumspotter.app.protocol.CellularBand
import com.spectrumspotter.app.protocol.CellularOperator
import com.spectrumspotter.app.protocol.CellularSurvey

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanSettingsScreen(
    state: CaptureUiState,
    onShowPage: (AppPage) -> Unit,
    onConnectUsb: () -> Unit,
    onConnectDemo: () -> Unit,
    onDisconnect: () -> Unit,
    onChannelNameChange: (String, String) -> Unit,
    onChannelEarfcnChange: (String, String) -> Unit,
    onChannelOperatorChange: (String, CellularOperator) -> Unit,
    onChannelSpanChange: (String, String) -> Unit,
    onChannelIncludedChange: (String, Boolean) -> Unit,
    onAddBand: (CellularBand) -> Unit,
    onAddEarfcns: (CellularBand, String) -> Unit,
    onRemoveChannel: (String) -> Unit,
    onScanSecondsChange: (String) -> Unit,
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
            PageSwitch(page = AppPage.SETTINGS, onShowPage = onShowPage)
            Text("Scan channel settings", style = MaterialTheme.typography.titleMedium)
            Text(
                "Set the Cellular Survey channels here. Start and stop the scan from the Cellular Survey page.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            )
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.status, style = MaterialTheme.typography.bodyLarge)
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onConnectUsb, enabled = !state.connected && !state.connecting) { Text("Connect USB") }
                        OutlinedButton(onClick = onConnectDemo, enabled = !state.connected && !state.connecting) { Text("Demo mode") }
                        OutlinedButton(onClick = onDisconnect, enabled = state.connected || state.connecting) { Text("Disconnect") }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Scan timing", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = state.scanSecondsText,
                        onValueChange = onScanSecondsChange,
                        label = { Text("Scan time per channel, seconds") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Text(
                        "Baseline 1.0 s per channel, from the PC timing of channels 1 and 2. Increase this when a channel change needs more settle time. Up to ${CellularSurvey.MAX_SCANNED_PER_BAND} channels in a band can be scanned.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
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
        }
    }
}
