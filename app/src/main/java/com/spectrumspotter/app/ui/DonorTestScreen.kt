package com.spectrumspotter.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spectrumspotter.app.AppPage
import com.spectrumspotter.app.BuildConfig
import com.spectrumspotter.app.CaptureUiState
import com.spectrumspotter.app.protocol.DonorCapture
import com.spectrumspotter.app.protocol.DonorFlatness
import com.spectrumspotter.app.protocol.DonorSlot

private val PlotBackground = Color(0xFF101814)
private val GridColor = Color(0xFF2A3A32)
private val CaptureAColor = Color(0xFF7CDB8A)
private val CaptureBColor = Color(0xFFF0C14A)
private val DeltaColor = Color(0xFF8ECAE6)
private val OccupiedShade = Color(0x18FFFFFF)
private val MaskColor = Color(0xCCE8F0EA)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DonorTestScreen(
    state: CaptureUiState,
    onShowPage: (AppPage) -> Unit,
    onConnectUsb: () -> Unit,
    onConnectDemo: () -> Unit,
    onDisconnect: () -> Unit,
    onSelectChannel: (String) -> Unit,
    onLabelChange: (String) -> Unit,
    onDwellChange: (String) -> Unit,
    onSweepsChange: (String) -> Unit,
    onKeepBRunningChange: (Boolean) -> Unit,
    onShowFlatnessMaskChange: (Boolean) -> Unit,
    onCapture: (DonorSlot) -> Unit,
    onStopCapture: () -> Unit,
    onStopChannelScan: () -> Unit,
    onKeepB: () -> Unit,
    onClear: () -> Unit,
) {
    val selected = state.channels.firstOrNull { it.id == state.donorChannelId } ?: state.channels.firstOrNull()
    val capturing = state.donorCapturing != null
    val shownA = state.donorA
    val shownB = state.donorB
    val ready = state.connected && state.config != null && state.sweep != null && !state.scanning && !capturing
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
            PageSwitch(page = AppPage.DONOR, onShowPage = onShowPage)
            Text("Donor antenna test", style = MaterialTheme.typography.titleMedium)
            Text(
                "Hold the donor antenna still and capture A. Move the bearing, tilt, or polarization, then capture B. A smaller flatness number is a flatter carrier on this cell. Ripple below 6 dB is OK. Ripple of 6 dB or more is Poor.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            )
            Text(
                "Recorded CSV and XML files are saved in Downloads/SpectrumSpotter from the Cellular Survey page.",
                style = MaterialTheme.typography.bodySmall,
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
                    Text("Channel", style = MaterialTheme.typography.titleMedium)
                    if (state.channels.isEmpty()) {
                        Text("Add channels on the Scan settings page first.")
                    } else {
                        state.channels.map { it.band }.distinct().forEach { band ->
                            Text(band.label, style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.channels.filter { it.band == band }.forEach { channel ->
                                    val choose = { if (!capturing) onSelectChannel(channel.id) }
                                    if (channel.id == selected?.id) {
                                        Button(onClick = choose, enabled = !capturing) { Text(channel.name) }
                                    } else {
                                        OutlinedButton(onClick = choose, enabled = !capturing) { Text(channel.name) }
                                    }
                                }
                            }
                        }
                    }
                    selected?.let { channel ->
                        val mhz = channel.downlinkMhz()
                        Text(
                            "${channel.band.channelNumberLabel} ${channel.earfcnText}   ${mhz?.let { "%.3f MHz".format(it) } ?: "—"}   span ${channel.spanMhzText} MHz",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    OutlinedTextField(
                        value = state.donorLabelText,
                        onValueChange = onLabelChange,
                        label = { Text("Position label") },
                        placeholder = { Text("bearing 40, tilt +2") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !capturing,
                    )
                    OutlinedTextField(
                        value = state.donorSweepsText,
                        onValueChange = onSweepsChange,
                        label = { Text("Sweeps per capture") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !capturing,
                    )
                    OutlinedTextField(
                        value = state.donorDwellText,
                        onValueChange = onDwellChange,
                        label = { Text("Dwell, seconds") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !capturing,
                    )
                    Text(
                        "Each capture stays on this channel and averages the chosen number of sweeps. Dwell is the longest a capture may run if those sweeps are slow to arrive. Flatness is the peak-to-notch range across the central 90% after smoothing.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    ToggleRow(
                        label = "Keep B running",
                        checked = state.donorKeepBRunning,
                        enabled = !capturing || state.donorCapturing == DonorSlot.B,
                        onCheckedChange = onKeepBRunningChange,
                    )
                    Text(
                        "When Keep B running is on, capture B starts the next sweep as soon as the last sweep of a pass is stored. The previous B values stay on screen until the new pass finishes.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    ToggleRow(
                        label = "Flatness mask",
                        checked = state.donorShowFlatnessMask,
                        enabled = true,
                        onCheckedChange = onShowFlatnessMaskChange,
                    )
                    Text(
                        "The mask draws the top and sides of an ideal channel shape on the chart.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (state.scanning) {
                        Text("Channel scan is running. Stop it before a donor capture.")
                        OutlinedButton(onClick = onStopChannelScan) { Text("Stop channel scan") }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onCapture(DonorSlot.A) }, enabled = ready) { Text("Capture A") }
                        Button(onClick = { onCapture(DonorSlot.B) }, enabled = ready) { Text("Capture B") }
                        OutlinedButton(onClick = onStopCapture, enabled = capturing) { Text("Stop capture") }
                        OutlinedButton(onClick = onKeepB, enabled = state.donorB != null && !capturing) { Text("Keep B as A") }
                        OutlinedButton(
                            onClick = onClear,
                            enabled = !capturing && (state.donorA != null || state.donorB != null),
                        ) { Text("Clear") }
                    }
                    state.donorLive?.let { live ->
                        Text(
                            "Running ${state.donorCapturing?.name ?: ""}: flatness ${DonorFlatness.flatnessText(live.flatnessDb)}, level %.1f dBm, ${live.sweepCount} sweeps.".format(
                                live.levelDbm,
                            ),
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
            DonorResultCard(state.donorA, state.donorB)
            DonorShapePlot(shownA, shownB, state.donorShowFlatnessMask)
            val axis = shownA ?: shownB
            if (axis != null) {
                Text(
                    "%.3f MHz to %.3f MHz. Shaded band is the occupied carrier.".format(axis.startMhz, axis.stopMhz),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            val delta = if (shownA != null && shownB != null) DonorFlatness.deltaDbm(shownA, shownB) else null
            if (delta != null && shownA != null) {
                Text("B minus A", style = MaterialTheme.typography.titleSmall)
                DonorDeltaPlot(shownA.startMhz, shownA.stepMhz, delta)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageSwitch(page: AppPage, onShowPage: (AppPage) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PageButton("Cellular Survey", page == AppPage.SURVEY) { onShowPage(AppPage.SURVEY) }
        PageButton("Scan settings", page == AppPage.SETTINGS) { onShowPage(AppPage.SETTINGS) }
        PageButton("Donor test", page == AppPage.DONOR) { onShowPage(AppPage.DONOR) }
    }
}

@Composable
private fun PageButton(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick) { Text(label) }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun DonorResultCard(captureA: DonorCapture?, captureB: DonorCapture?) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Comparison", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("", modifier = Modifier.weight(1.1f))
                Text("A", color = CaptureAColor, modifier = Modifier.weight(1f))
                Text("B", color = CaptureBColor, modifier = Modifier.weight(1f))
                Text("B − A", modifier = Modifier.weight(1f))
            }
            if (captureA == null && captureB == null) {
                Text("Capture A to set the reference shape for this antenna position.")
                return@Column
            }
            FlatnessLine(captureA?.flatnessDb, captureB?.flatnessDb)
            ResultLine("Level", captureA?.levelDbm, captureB?.levelDbm, "dBm")
            captureA?.let { Text("A  ${it.channelName}${note(it.label)}  ${it.sweepCount} sweeps", style = MaterialTheme.typography.bodySmall) }
            captureB?.let { Text("B  ${it.channelName}${note(it.label)}  ${it.sweepCount} sweeps", style = MaterialTheme.typography.bodySmall) }
            if (captureA != null && captureB != null) {
                Text(DonorFlatness.comparisonText(captureA, captureB), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun FlatnessLine(a: Float?, b: Float?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Flatness", modifier = Modifier.weight(1.1f))
        FlatnessCell(a, Modifier.weight(1f))
        FlatnessCell(b, Modifier.weight(1f))
        Text(deltaReading(a, b), fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun FlatnessCell(value: Float?, modifier: Modifier) {
    Column(modifier) {
        Text(reading(value, "dB"), fontFamily = FontFamily.Monospace)
        if (value != null) {
            Text(DonorFlatness.verdict(value), fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun ResultLine(label: String, a: Float?, b: Float?, unit: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, modifier = Modifier.weight(1.1f))
        Text(reading(a, unit), fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
        Text(reading(b, unit), fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
        Text(deltaReading(a, b), fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
    }
}

private fun reading(value: Float?, unit: String): String = value?.let { "%.1f %s".format(it, unit) } ?: "—"

private fun deltaReading(a: Float?, b: Float?): String = if (a == null || b == null) "—" else "%+.1f".format(b - a)

private fun note(label: String): String = if (label.isBlank()) "" else "  $label"

@Composable
private fun DonorShapePlot(captureA: DonorCapture?, captureB: DonorCapture?, showMask: Boolean) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
            .background(PlotBackground),
    ) {
        val top = -30f
        val bottom = -110f
        val span = top - bottom
        val occupiedStart = size.width * 0.05f
        val occupiedEnd = size.width * 0.95f
        drawRect(
            OccupiedShade,
            topLeft = Offset(occupiedStart, 0f),
            size = Size(size.width * 0.9f, size.height),
        )
        for (i in 0..4) {
            val y = size.height * i / 4f
            drawLine(GridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        fun yFor(dbm: Float): Float = size.height * (top - dbm.coerceIn(bottom, top)) / span
        if (showMask) {
            val maskSource = captureA ?: captureB
            if (maskSource != null) {
                val maskY = yFor(maskSource.levelDbm)
                drawLine(MaskColor, Offset(occupiedStart, maskY), Offset(occupiedEnd, maskY), strokeWidth = 2.5f)
                drawLine(MaskColor, Offset(occupiedStart, maskY), Offset(occupiedStart, size.height), strokeWidth = 2.5f)
                drawLine(MaskColor, Offset(occupiedEnd, maskY), Offset(occupiedEnd, size.height), strokeWidth = 2.5f)
            }
        }
        fun drawCapture(capture: DonorCapture, color: Color) {
            val values = capture.smoothedDbm
            if (values.size < 2) return
            val path = Path()
            values.forEachIndexed { index, dbm ->
                val x = size.width * index / (values.size - 1).toFloat()
                val y = yFor(dbm)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
        }
        captureA?.let { drawCapture(it, CaptureAColor) }
        captureB?.let { drawCapture(it, CaptureBColor) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("A", color = CaptureAColor)
        Text("B", color = CaptureBColor)
        if (showMask) {
            Text("Mask", color = MaskColor)
        }
        Text("-30 to -110 dBm", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DonorDeltaPlot(startMhz: Double, stepMhz: Double, delta: List<Float>) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .background(PlotBackground),
    ) {
        val peak = delta.maxOrNull() ?: 0f
        val trough = delta.minOrNull() ?: 0f
        val top = maxOf(peak, 0f) + 1f
        val bottom = minOf(trough, 0f) - 1f
        val span = (top - bottom).takeIf { it != 0f } ?: 2f
        val zeroY = size.height * (top - 0f) / span
        drawLine(GridColor, Offset(0f, zeroY), Offset(size.width, zeroY), strokeWidth = 1.5f)
        if (delta.size < 2) return@Canvas
        val path = Path()
        delta.forEachIndexed { index, db ->
            val x = size.width * index / (delta.size - 1).toFloat()
            val y = size.height * (top - db) / span
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, DeltaColor, style = Stroke(width = 3f, cap = StrokeCap.Round))
    }
    Text(
        "%.3f MHz,  %.3f MHz step. Zero is no change from A.".format(startMhz, stepMhz),
        style = MaterialTheme.typography.bodySmall,
    )
}
