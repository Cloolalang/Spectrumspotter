package com.spectrumspotter.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spectrumspotter.app.CaptureUiState
import com.spectrumspotter.app.protocol.CellularBand
import com.spectrumspotter.app.protocol.CellularOperator
import com.spectrumspotter.app.protocol.CellularSurvey
import com.spectrumspotter.app.protocol.SurveyChannel
import com.spectrumspotter.app.protocol.SurveyMetric

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CellularSurveyCharts(
    state: CaptureUiState,
    onChartByOperatorChange: (Boolean) -> Unit,
    onChartReferenceLineChange: (Boolean) -> Unit,
    onChartReferenceDbmChange: (Float) -> Unit,
) {
    val labels = state.channels.associate { it.id to it.name.ifBlank { it.band.label } }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.chartByOperator) {
                    OutlinedButton(onClick = { onChartByOperatorChange(false) }) { Text("Band charts") }
                    Button(onClick = { onChartByOperatorChange(true) }) { Text("Operator charts") }
                } else {
                    Button(onClick = { onChartByOperatorChange(false) }) { Text("Band charts") }
                    OutlinedButton(onClick = { onChartByOperatorChange(true) }) { Text("Operator charts") }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Magenta max-level line")
                Switch(
                    checked = state.chartReferenceLine,
                    onCheckedChange = onChartReferenceLineChange,
                )
            }
            Text(
                if (state.chartReferenceLine) {
                    "Drag the magenta line from the top of a chart to the bottom to set the max level. Current max %.1f dBm.".format(state.chartReferenceDbm)
                } else {
                    "Turn the magenta line on to set a max level while adjusting an antenna."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            if (state.chartByOperator) {
                CellularOperator.entries.forEach { operator ->
                    val operatorChannels = state.channels.filter { it.operator == operator }
                    val ids = operatorChannels.map { it.id }
                    val history = state.peakHistory.filter { it.channelId in ids }
                    if (ids.isNotEmpty()) {
                        PeakChart(
                            history = history,
                            metric = state.surveyMetric,
                            title = "${operator.label}  ${state.surveyMetric.label}",
                            labels = labels,
                            seriesOrder = ids,
                            colorIndexes = operatorChannels.associate { it.id to it.band.ordinal },
                            showReferenceLine = state.chartReferenceLine,
                            referenceDbm = state.chartReferenceDbm,
                            onReferenceDbmChange = onChartReferenceDbmChange,
                        )
                    }
                }
            } else {
                state.channels.map { it.band }.distinct().forEach { band ->
                    val ids = state.channels.filter { it.band == band }.map { it.id }
                    PeakChart(
                        history = state.peakHistory.filter { it.channelId in ids },
                        metric = state.surveyMetric,
                        title = "${band.label}  ${state.surveyMetric.label}",
                        labels = labels,
                        seriesOrder = ids,
                        showReferenceLine = state.chartReferenceLine,
                        referenceDbm = state.chartReferenceDbm,
                        onReferenceDbmChange = onChartReferenceDbmChange,
                    )
                }
            }
        }
    }
}

@Composable
fun CellularSurveyResults(state: CaptureUiState) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Channel results", style = MaterialTheme.typography.titleMedium)
            Text(
                "Change names, EARFCNs, operators, spans, and which channels are scanned on the Scan settings page.",
                style = MaterialTheme.typography.bodySmall,
            )
            val included = state.channels.filter { it.included }
            if (included.isEmpty()) {
                Text("Tick at least one channel on Scan settings before starting a scan.")
            } else {
                included.forEach { channel ->
                    val active = state.scanning && state.scanChannelId == channel.id
                    val shown = when (state.surveyMetric) {
                        SurveyMetric.PEAK -> channel.peakDbm
                        SurveyMetric.AVERAGE -> channel.averageDbm
                        SurveyMetric.ESTIMATED_RSRP -> channel.estimatedRsrpDbm
                    }
                    val result = when {
                        channel.measurementError != null -> channel.measurementError
                        shown != null -> "%.1f dBm".format(shown)
                        state.surveyMetric == SurveyMetric.ESTIMATED_RSRP -> "RSRP —"
                        else -> "—"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(if (active) "${channel.name}  scanning" else channel.name.ifBlank { channel.band.label })
                        Text(result, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CellularSurveyBands(
    state: CaptureUiState,
    onNameChange: (String, String) -> Unit,
    onEarfcnChange: (String, String) -> Unit,
    onOperatorChange: (String, CellularOperator) -> Unit,
    onSpanChange: (String, String) -> Unit,
    onIncludedChange: (String, Boolean) -> Unit,
    onAddBand: (CellularBand) -> Unit,
    onAddEarfcns: (CellularBand, String) -> Unit,
    onRemoveChannel: (String) -> Unit,
) {
    val drafts = remember { mutableStateMapOf<String, String>() }
    val present = state.channels.map { it.band }.distinct()
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Cellular Survey bands", style = MaterialTheme.typography.titleMedium)
            Text(
                "Enter a downlink EARFCN. GSM bands use a downlink ARFCN. The app converts that channel number to MHz. Up to ${CellularSurvey.MAX_SCANNED_PER_BAND} channels in a band can be scanned.",
                style = MaterialTheme.typography.bodySmall,
            )
            present.forEach { band ->
                BandTable(
                    band = band,
                    channels = state.channels.filter { it.band == band },
                    scanning = state.scanning,
                    scanChannelId = state.scanChannelId,
                    metric = state.surveyMetric,
                    draft = drafts[band.label].orEmpty(),
                    onDraftChange = { drafts[band.label] = it },
                    onNameChange = onNameChange,
                    onEarfcnChange = onEarfcnChange,
                    onOperatorChange = onOperatorChange,
                    onSpanChange = onSpanChange,
                    onIncludedChange = onIncludedChange,
                    onAddEarfcns = onAddEarfcns,
                    onRemoveChannel = onRemoveChannel,
                )
            }
            val missing = CellularBand.entries.filter { band -> present.none { it == band } }
            if (missing.isNotEmpty()) {
                Text("Add band", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    missing.forEach { band ->
                        OutlinedButton(onClick = { onAddBand(band) }, enabled = !state.scanning) {
                            Text(band.label)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BandTable(
    band: CellularBand,
    channels: List<SurveyChannel>,
    scanning: Boolean,
    scanChannelId: String?,
    metric: SurveyMetric,
    draft: String,
    onDraftChange: (String) -> Unit,
    onNameChange: (String, String) -> Unit,
    onEarfcnChange: (String, String) -> Unit,
    onOperatorChange: (String, CellularOperator) -> Unit,
    onSpanChange: (String, String) -> Unit,
    onIncludedChange: (String, Boolean) -> Unit,
    onAddEarfcns: (CellularBand, String) -> Unit,
    onRemoveChannel: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(band.label, style = MaterialTheme.typography.titleSmall)
        channels.forEach { channel ->
            val active = scanning && scanChannelId == channel.id
            val shown = when (metric) {
                SurveyMetric.PEAK -> channel.peakDbm
                SurveyMetric.AVERAGE -> channel.averageDbm
                SurveyMetric.ESTIMATED_RSRP -> channel.estimatedRsrpDbm
            }
            val result = when {
                !channel.included -> "Excluded"
                channel.measurementError != null -> channel.measurementError
                shown != null -> "%.1f dBm".format(shown)
                metric == SurveyMetric.ESTIMATED_RSRP -> "RSRP —"
                else -> "—"
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = channel.included,
                            onCheckedChange = { onIncludedChange(channel.id, it) },
                            enabled = !scanning,
                        )
                        Text(if (active) "${channel.name}  scanning" else channel.name.ifBlank { band.label })
                    }
                    Text(result, fontFamily = FontFamily.Monospace)
                }
                OutlinedTextField(
                    value = channel.name,
                    onValueChange = { onNameChange(channel.id, it) },
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !scanning,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = channel.earfcnText,
                        onValueChange = { onEarfcnChange(channel.id, it) },
                        label = { Text(band.channelNumberLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        enabled = !scanning,
                    )
                    OutlinedTextField(
                        value = channel.spanMhzText,
                        onValueChange = { onSpanChange(channel.id, it) },
                        label = { Text("Span MHz") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        enabled = !scanning,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    OperatorMenu(channel.operator, enabled = !scanning) { onOperatorChange(channel.id, it) }
                    Text(
                        channel.downlinkMhz()?.let { "%.3f MHz".format(it) } ?: "Invalid channel",
                        fontFamily = FontFamily.Monospace,
                    )
                    OutlinedButton(onClick = { onRemoveChannel(channel.id) }, enabled = !scanning) {
                        Text("Remove")
                    }
                }
            }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChange,
            label = { Text("Add ${band.channelNumberLabel}") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !scanning,
        )
        Button(
            onClick = {
                onAddEarfcns(band, draft)
                onDraftChange("")
            },
            enabled = !scanning,
        ) { Text("Add channels") }
    }
}

@Composable
private fun OperatorMenu(
    selected: CellularOperator,
    enabled: Boolean,
    onSelected: (CellularOperator) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, enabled = enabled) {
            Text(selected.label)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            CellularOperator.entries.forEach { operator ->
                DropdownMenuItem(
                    text = { Text(operator.label) },
                    onClick = {
                        onSelected(operator)
                        open = false
                    },
                )
            }
        }
    }
}
