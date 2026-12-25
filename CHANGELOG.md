# Changelog

All notable changes to SpectrumSpotter are recorded here.

## Unreleased

## 1.10 - 2026-12-25

The live sweep shows a rolling mean level for the current span.

### Added

- Under the live sweep, Rolling mean shows the linear-power mean of every bin in the latest live sweep, converted back to dBm. It updates on each new sweep and stays blank when there is no sweep

## 1.9 - 2026-12-25

Each live hold can be cleared on its own, and each hold shows its average level.

### Added

- Min hold and Max hold each have a Clear control under the live sweep. Clearing one hold starts that hold again from the next sweep and leaves the other hold as it was
- The live sweep shows a min-hold average and a max-hold average in dBm. Each figure is the linear-power mean of every bin in that hold, converted back to dBm. If a hold is off, or it has been cleared and the next sweep has not arrived, that average stays blank

### Changed

- The live spectrum plot scale now goes down to -115 dBm, so min-hold traces below the previous -110 dBm floor stay visible. The top of that plot stays at the analyzer amplitude top. Donor and Cellular Survey charts keep their own scales

## 1.8 - 2026-12-25

Live sweep min hold and max hold can be turned on or off.

### Added

- The live spectrum plot has Min hold and Max hold controls. Max hold stays on by default, matching the amber trace that was always shown. Min hold is off until it is turned on, and is drawn in blue
- Min hold and max hold restart when the start frequency, frequency step, or bin count changes, so traces from different spans are not mixed. Both holds clear on disconnect and when channel scan retunes

## 1.7 - 2026-12-23

Donor test keeps the A and B shape chart and the comparison figures, without the B minus A chart.

### Changed

- Donor antenna test no longer shows the lower B minus A chart. The upper A and B shape chart stays, and the comparison card still shows A, B, and B − A figures

## 1.6 - 2026-12-23

Cellular Survey charts can show a draggable magenta max-level line.

### Added

- Cellular Survey charts have a toggle for a magenta horizontal reference line. When it is on, drag the line from the top of a chart to the bottom to set a max level while adjusting an antenna

## 1.5 - 2026-12-23

Donor sweep count, continuous B, flatness mask, scan channel settings page, and estimated RSRP below the occupied average power.

### Added

- Donor antenna test has a sweeps-per-capture control
- Donor antenna test can keep capture B running. After the last sweep of a pass, the next B sweep starts
- Donor chart can show a flatness mask: reference lines for the top and sides of an ideal channel shape
- Scan channel settings have their own page, including channel names, EARFCNs, operators, spans, include ticks, and scan time per channel

### Changed

- Starting a new A or one-shot B capture clears that capture's stored values and writes the new values at the end of the sweep. Continuous B keeps the previous B values on screen until each new pass finishes
- Estimated RSRP is the occupied-carrier average power, taken as RSSI, minus the LTE bandwidth adjustment. For a 10 MHz carrier that puts RSRP 27.8 dB below the average power

## 1.4 - 2026-12-23

Donor flatness shows OK or Poor under the A and B figures.

### Changed

- Donor antenna test shows OK or Poor directly under the flatness figure in columns A and B. Ripple below 6 dB is OK. Ripple of 6 dB or more is Poor

## 1.3 - 2026-12-23

Estimated RSRP, saved CSV and XML files in Downloads/SpectrumSpotter, and OK or impaired donor flatness.

### Added

- Cellular Survey can show estimated RSRP on the rolling charts and the channel figures. It is the occupied-carrier RSSI minus the LTE bandwidth adjustment
- Chart legends show the latest peak, average power, or estimated RSRP beside each channel name
- L900 channels are placed immediately after L800 in a saved Cellular Survey
- Recorded sweeps can be saved as XML as well as CSV
- Saved CSV and XML files go to Downloads/SpectrumSpotter. The Cellular Survey page names that folder, lists the files in it, and opens a file from there
- Donor antenna flatness is OK when ripple is below 6 dB, and impaired at 6 dB or more

### Changed

- Export CSV writes straight to Downloads/SpectrumSpotter instead of asking for a save location

## 1.2 - 2026-12-21

Donor antenna test, and the UK downlink channel set used for Cellular Survey.

### Added

- Cellular Survey defaults for the UK downlink carriers on L800, L900, L1800, L2100, L2300, and L2600, including Vodafone L900 EARFCN 3501 and VMO2 L900 EARFCN 3725
- Version number shown at the top of the screen
- Donor antenna test page. Capture A and B on one channel, then compare carrier flatness and level while aiming a repeater donor antenna. Channel scan and the donor capture cannot run together

### Fixed

- Band and operator chart colours stay with each carrier as scan samples arrive
- Operator charts give each band its own colour

## 1.1 - 2026-12-21

Cellular Survey release. Channels are entered as downlink EARFCNs, grouped by band, and plotted on rolling band or operator charts.

### Added

- Frequency control panel for 10 channels, each with a center frequency and span
- Channel scan with start and stop controls. The scan tunes each channel, records the peak frequency and level, then repeats
- Include tick box on each channel in Measurement results, with the peak amplitude for that channel
- Channel 1 default center 806.00 MHz and span 10 MHz
- Channel 2 default center 816.00 MHz and span 10 MHz
- Channel measurements use marker Peak and an amplitude range of -110 to -30 dBm
- Rolling chart of marker peak amplitude, with now at the right edge
- Analyzer commands are spaced out, and channel scan waits for a config and a sweep
- Channel scan baseline of 1.0 second per channel, adjustable when a retune needs more settle time
- Rolling chart option for average power across all sweep points, alongside peak amplitude
- Average power uses the occupied LTE bandwidth, 90% of the channel span
- Cellular Survey config with band channel tables, downlink EARFCN entry, channel names, operators, and band or operator rolling charts
- On-phone debug logging is suppressed after the USB connection checks
- Measurement data is saved only after Record is started

## 1.0 - 2026-12-21

First release. SpectrumSpotter connects an Android phone to a handheld RF Explorer over USB OTG, controls the analyzer, and captures sweep measurements.

### Added

- USB detection of the RF Explorer Silicon Labs CP2102 serial bridge
- USB permission prompt and serial connection at 500000 baud
- Reading of model, firmware, serial number, and current span
- Live spectrum plot and max-hold trace
- Start and stop frequency control
- Hold and resume of sweep dumps
- Sweep recording and CSV export
- Demo mode for checking the screens without the analyzer attached

### Verified

- Built and installed on Rantcell 5, a Samsung SM-S911B
- Tested with an RF Explorer over a USB OTG cable
