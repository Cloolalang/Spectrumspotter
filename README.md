# SpectrumSpotter

Version 1.10, shown as v1.10 at the top of the app. See [CHANGELOG.md](CHANGELOG.md).

This project was developed and tested with an RF Explorer Ver 01.34 and a Samsung S23 smartphone.

Android Studio project for connecting a phone to a handheld RF Explorer spectrum analyzer over USB OTG. The first slice can:

- Detect the analyzer’s Silicon Labs CP2102 USB serial bridge
- Request USB permission and open the port at 500000 baud
- Read model, firmware, serial number, and current span
- Plot live sweeps, with Min hold and Max hold controls for the lowest and highest level seen in each bin. The live plot scale goes down to -115 dBm
- Change start/stop frequency, hold or resume dumps
- Set center frequency and span for 10 channels. Channel 1 starts at 806.00 MHz and channel 2 at 816.00 MHz, both with a 10 MHz span
- Tick each channel to include or exclude it from channel scan
- Run channel scan, which measures each included channel in turn and repeats until stopped
- Show the peak amplitude measured for each channel. Measurements use marker Peak and a range of -110 to -30 dBm
- Plot each scan peak on a rolling chart, with the newest measurement at the right edge
- Keep a debug log on the phone, shown at the bottom of the screen and saved as `spectrumspotter-debug.log`
- Record sweeps and export CSV or XML to `Downloads/SpectrumSpotter`
- Run a demo analyzer when no hardware is attached

This project targets RF Explorer Standard and PLUS handhelds with a mini-USB port. RF Explorer PRO uses a different USB layout and is not supported yet.

## Hardware

Developed and tested on an RF Explorer Ver 01.34 and a Samsung S23 smartphone.

- Android phone with USB host / OTG support
- Data-capable USB-C OTG adapter or cable
- Mini-USB cable to the RF Explorer
- RF Explorer power switch ON, so the analyzer can run from its own battery if the phone cannot supply full USB current

Charge-only cables will not work.

## Open in Android Studio

1. Open Android Studio.
2. Choose **File > Open** and select this repository folder.
3. Let Gradle sync finish. The project uses Android Gradle Plugin 9.4, compile SDK 37.1, and JDK 17 or newer.
4. Connect a phone with USB debugging enabled, or start an emulator for UI and demo-mode checks.
5. Run the `app` configuration.

USB OTG and the real analyzer can only be tested on a physical phone. The emulator cannot stand in for that hardware path.

## Use

1. Plug the RF Explorer into the phone through the OTG cable.
2. Accept the USB permission prompt.
3. Tap **Connect USB** and wait until the status says the analyzer is connected. Channel scan stays unavailable until a config and a sweep have arrived.
4. Watch the live trace, turn **Min hold** or **Max hold** on or off under the plot, change the span, then **Export CSV** or **Export XML**. Both files are saved in `Downloads/SpectrumSpotter`. The same page lists those files and can open one. Max hold starts on and is drawn in amber. Min hold starts off and is drawn in blue. **Clear min hold** and **Clear max hold** each restart only that hold from the next sweep. Each visible hold shows its average in dBm, taken as the linear-power mean of every bin in that hold. The average stays blank while that hold is off, or after a clear until the next sweep arrives. **Rolling mean** shows the same linear-power mean for every bin in the latest live sweep, and stays blank when there is no sweep. Both holds restart when the start frequency, step, or bin count changes, and they clear on disconnect and when channel scan retunes.
5. The active config is **Cellular Survey**. The starting channels are the UK downlink carriers for L800, L900, L2100, L1800, L2600, and L2300. **Scan settings** is a separate page for the channel names, downlink EARFCNs, operators, spans, include ticks, and scan time per channel. **Donor test** is a separate page for aiming a repeater donor antenna on one of those channels. Set the number of sweeps, capture A, move the antenna, then capture B. Keep B running repeats B after each pass and leaves the previous B values on screen until the new pass finishes. The flatness mask draws the top and sides of an ideal channel shape. Starting a new A or one-shot B capture clears that capture's stored values and writes the new values at the end of the sweep. The page shows the two shapes, the flatness of each, the level of each, and the change from A to B. Ripple below 6 dB is OK. Ripple of 6 dB or more is Poor. Columns A and B show that label directly under each flatness figure. Channel scan and a donor capture cannot run at the same time. Each band holds downlink channels entered as a DL EARFCN, or a DL ARFCN for G900 and G1800. The app converts that channel number to MHz. Give each channel a name and an operator: VF, VMO2, EE, or H3G. Tick the channels to scan, up to 10 in each band, then tap **Start channel scan**. The scan measures peak amplitude, average power, and estimated RSRP. Estimated RSRP is the occupied-carrier average power, taken as RSSI, minus the LTE bandwidth adjustment. The rolling charts can be shown by band or by operator. Chart legends use the channel names. A toggle shows a magenta max-level line on the charts. When it is on, drag the line from the top of a chart to the bottom to set the max level while adjusting an antenna. Average power uses the occupied LTE bandwidth, 90% of the channel span. The baseline scan time is 1.0 second per channel. Change **Scan time per channel** on Scan settings when a jump between distant bands needs longer to settle. Tap **Stop channel scan** to end the scan. Measurement data is saved only after **Record** is started.

If you only want to inspect the screens, tap **Demo mode**. Demo traces are simulated and labelled as such.

## Protocol

The app speaks the published RF Explorer UART API:

- Commands are framed as `#`, a length byte, then the payload
- Config arrives as `#C2-F:` lines
- Sweeps arrive as `$S` / `$s` / `$z` binary frames
- Each sample byte converts to dBm as `-(unsigned byte) / 2`

USB serial I/O uses [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android).

## RF Explorer controls and measurements

SpectrumSpotter already connects over USB, reads the analyzer identity, sets the start and stop frequency, holds or resumes sweeps, plots the live trace with optional min-hold and max-hold traces, and exports recorded sweeps to CSV or XML in Downloads/SpectrumSpotter. The lists below are the extra controls and measurements the handheld RF Explorer serial API can support on Standard and PLUS analyzers.

### Controls already in the app

- Connect and disconnect the USB serial link
- Read the current configuration
- Set start frequency, stop frequency, and the display amplitude limits used for that span
- Hold the sweep dump, then resume it
- Turn the live min-hold and max-hold traces on or off
- Clear min hold or max hold, and read each hold's average in dBm
- Read the rolling mean of the latest live sweep across the whole span, in dBm
- Record sweeps and export CSV or XML to Downloads/SpectrumSpotter

### Analyzer controls we could add

- Amplitude top and bottom, so the plot scale can be changed from the phone
- Center frequency and span, as an easier way to set the same start and stop values
- Sweep point count, up to 4096 points, or up to 65536 on firmware that supports the large sweep
- Onboard calculator: normal, max, average, overwrite, and max hold
- DSP mode: auto, filter, or fast
- Amplitude offset in dB, for an external attenuator, amplifier, or cable loss
- Main module or expansion module, when an expansion board is fitted
- Wi-Fi analyzer mode for 2.4 GHz or 5 GHz, on models that include it
- Input stage on WSUB1G+ and IoT models: bypass, 30 dB attenuator, or 25 dB LNA
- LCD on or off
- LCD screen dump, so the phone can show the analyzer display
- Reboot or shutdown
- Tracking mode, when a separate RF Explorer signal generator is also connected

A signal generator is a different instrument. If you have one, the phone could also set a CW frequency and power level, run a frequency sweep or amplitude sweep, step a tracking measurement, and switch RF power on or off. RF power should only be enabled with a load on the generator port.

### Measurements the analyzer can send

- A full sweep: one amplitude for each frequency point, in 0.5 dB steps
- Start frequency, frequency step, and number of points, which give the frequency of every sample
- Peak frequency and peak level of the current sweep
- Display amplitude top and bottom
- Resolution bandwidth
- Amplitude offset
- Active calculator mode and DSP mode
- Minimum frequency, maximum frequency, and maximum span for the active module
- Whether the main board or the expansion module is active
- Current mode, such as spectrum analyzer, Wi-Fi analyzer, or tracking
- Main model, expansion model, and firmware version
- Serial number

### Measurements the phone can calculate from those sweeps

- Max hold, min hold, and average across successive sweeps
- Markers, including the difference in frequency and level between two markers
- Noise floor across the current span
- Channel power and occupied bandwidth over a chosen frequency range
- A waterfall of sweeps over time
- Sweep time and a timestamp for each recorded sweep
- CSV rows of sweep index, time, frequency in MHz, and amplitude in dBm

The analyzer reports amplitude in dBm at the RF input. Cable loss, antenna gain, and any external attenuator or amplifier have to be applied with the amplitude offset, or corrected later in the phone.

## Build from the command line

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
