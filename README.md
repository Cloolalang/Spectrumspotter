# SpectrumSpotter

Android Studio project for connecting a phone to a handheld RF Explorer spectrum analyzer over USB OTG. The first slice can:

- Detect the analyzer’s Silicon Labs CP2102 USB serial bridge
- Request USB permission and open the port at 500000 baud
- Read model, firmware, serial number, and current span
- Plot live sweeps and a max-hold trace
- Change start/stop frequency, hold or resume dumps
- Record sweeps and export CSV
- Run a demo analyzer when no hardware is attached

This project targets RF Explorer Standard and PLUS handhelds with a mini-USB port. RF Explorer PRO uses a different USB layout and is not supported yet.

## Hardware

- Android phone with USB host / OTG support
- Data-capable USB-C OTG adapter or cable
- Mini-USB cable to the RF Explorer
- RF Explorer power switch ON, so the analyzer can run from its own battery if the phone cannot supply full USB current

Charge-only cables will not work.

## Open in Android Studio

1. Open Android Studio.
2. Choose **File > Open** and select this repository folder.
3. Let Gradle sync finish. The project uses Android Gradle Plugin 9.5, compile SDK 37.1, and JDK 17 or newer.
4. Connect a phone with USB debugging enabled, or start an emulator for UI and demo-mode checks.
5. Run the `app` configuration.

USB OTG and the real analyzer can only be tested on a physical phone. The emulator cannot stand in for that hardware path.

## Use

1. Plug the RF Explorer into the phone through the OTG cable.
2. Accept the USB permission prompt.
3. Tap **Connect USB**.
4. Watch the live trace, change the span, then **Export CSV**.

If you only want to inspect the screens, tap **Demo mode**. Demo traces are simulated and labelled as such.

## Protocol

The app speaks the published RF Explorer UART API:

- Commands are framed as `#`, a length byte, then the payload
- Config arrives as `#C2-F:` lines
- Sweeps arrive as `$S` / `$s` / `$z` binary frames
- Each sample byte converts to dBm as `-(unsigned byte) / 2`

USB serial I/O uses [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android).

## Build from the command line

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
