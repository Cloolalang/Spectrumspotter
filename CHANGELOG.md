# Changelog

All notable changes to SpectrumSpotter are recorded here.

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
