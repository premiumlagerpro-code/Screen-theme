# Mazda MFD (Mazda 6 GG 2007 -> R34-style red linear gauges)

Kotlin + Jetpack Compose app. Reads the car through a Bluetooth ELM327 OBD-II adapter
(standard mode 01 PIDs over the car's CAN bus) and draws 7 white-framed rows with red bars,
laid out like the Nissan R34 GT-R multi-function display.

## Build
1. Open this folder in Android Studio (Koala or newer). Let Gradle sync (it creates the wrapper).
2. Run on a phone (Android 7.0+). The phone is forced to landscape.

## Use
- App starts in DEMO mode (animated values) so you can see the look without the car.
- Classic Bluetooth ELM327: pair it in Android Bluetooth settings (PIN 1234 or 0000), then tap CONNECT and pick it (listed as BT).
- Bluetooth LE adapters (Vgate vLinker / iCar Pro BT4.0): do NOT pair in Android settings. Ignition on, tap CONNECT, tap "Scan for BLE adapter", pick it (listed as BLE). DISCONNECT stops; CUSTOMIZE opens "Customize Gauges" where each gauge has a checkbox (ticked = shown on the main screen; the choice is remembered); DEMO restarts the demo; the last button toggles C/F.

## Rows and the PIDs behind them
| Row | PID | Note |
|---|---|---|
| VOLTAGE | 01 42 | Control module (battery) voltage, bar spans 9 to 16 V |
| SPEED | 01 0D | 0 to 240 km/h |
| RPM | 01 0C | 0 to 7000 |
| OIL-TEMP | 01 5C | Optional PID, many Mazda ECUs don't answer: row shows --- |
| W-TEMP | 01 05 | Coolant |
| ACCELERATION | 01 11 | Accelerator opening, 0 to 100 % |
| INT-TEMP | 01 0F | Intake air |

Edit `Gauges.all` in `Obd.kt` to add or change rows (any standard PID works).

Not compiled in my environment (no Android SDK here), so expect to fix small things on first sync.

## Build the APK on GitHub (no Android Studio)
1. Create a new GitHub repository and upload everything in this folder (keep the `.github` folder).
2. Open the Actions tab, pick "Build APK", then Run workflow (it also runs on every push).
3. When it finishes, open the run and download the `MazdaMFD-debug-apk` artifact. Unzip it to get `app-debug.apk`.
4. Put your `supermolot.ttf` in `app/src/main/assets/fonts/` before uploading if you want the font.

## BLE notes
BleTransport (Transport.kt) auto-detects the serial characteristics (FFF0: FFF1/FFF2, 18F0: 2AF0/2AF1, FFE0: FFE1). On Android 11 and older, location permission and the phone's Location switch must be on for scanning.

## Customize Gauges rules
- Rows on the main screen keep the size they have with 7 gauges; if you untick some, the rest stack at the top and the space below stays black.
- At least 1 gauge must stay ticked (popup: "You need to have at least one gauge ticked on").
- No more than `MAX_GAUGES` (7, in `Obd.kt`) can be ticked (popup explains). With the current 7 gauges this limit can't be reached; it matters once you add more rows to `Gauges.all`.

## Car theme home screen (1280x720 head unit)
The app also installs a home screen launcher, "Mazda MFD Home" (`launcher/`): black background, white text,
red clock and red dock icons, laid out like the original head unit theme.
- After installing, press Home on the head unit, pick "Mazda MFD Home", then "Always".
- Left panel: a live Google Maps widget from the installed Maps app. Tap the panel once, pick
  "Traffic nearby" if asked, and allow "create widgets". Tapping the map opens full Google Maps.
  Long-press the top left corner of the panel to swap the widget. Android doesn't let other apps embed
  the full interactive Maps screen, so this widget is the supported way.
- Top right panel: the gauge. CUSTOMIZE opens full screen; Back returns to the home screen.
- Bottom right panel: now playing (song, artist, cover, play/pause state) from whichever music app is
  playing. One time setup: tap the panel and switch on Notification access for "Mazda MFD Home music panel".
  The buttons control that app directly.
- Dock, the five red icons left to right: Google Maps, the head unit's Bluetooth app, the all apps menu,
  the head unit's theme app, the radio app. The launcher finds the Bluetooth, theme and radio apps by their
  usual package names or app names (`DockApps.kt`). If it can't find one, the first tap asks you to pick
  the app. Long-press any red icon to pick a different app for it. The white cube opens Android settings.
- Artwork is `res/drawable-nodpi/theme_bg.png` and `theme_icons.png`, rendered from the HTML mockup.
- The full screen gauge app ("Mazda MFD") still exists. Don't run both at once with the adapter connected,
  since each holds its own Bluetooth connection.
