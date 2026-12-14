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

## OBD DIAG (trouble codes)
The OBD DIAG button opens the diagnostic page in the same area as the gauges. SCAN CODES reads stored
(mode 03), pending (mode 07) and permanent (mode 0A) codes plus the check engine light state, and shows what
each code means. Tap a code to look it up online. CLEAR CODES (mode 04, asks first) clears the codes and turns
off the check engine light; do it with the engine off and ignition on, and only after the fault is fixed.
Common generic codes have a description in `Dtc.kt`; other codes show which system they belong to.
In DEMO mode the page shows example codes.

## Car theme home screen (1280x720 head unit)
The app also installs a home screen launcher, "Mazda MFD Home" (`launcher/`): black background, white text,
blue clock and blue dock icons, laid out like the original head unit theme.
- After installing, press Home on the head unit, pick "Mazda MFD Home", then "Always".
- Left panel: a live map drawn inside the panel (no API key), following your position.
  Offline maps (no internet needed): download a Mapsforge .map file for your area, e.g. Croatia from
  download.mapsforge.org (maps > v5 > europe > croatia.map), copy it to the head unit (USB stick or phone),
  then tap MAP FILE in the top left of the map and pick it. It is copied into the app once and used from then on
  (the button then says OFFLINE MAP; tap it to add or replace maps). Without a .map file the map loads
  OpenStreetMap tiles over the internet. Map data © OpenStreetMap contributors.
  Location access is asked for once. Dark map in the blue and red schemes, normal map in yellow. Pinch to
  zoom, drag to look around, the ◎ button re-centres on you. NAVIGATE (or a tap on the bottom bar) opens your
  navigation app full screen; Home brings you back. Hold the bottom bar for 2 seconds to choose Google Maps,
  Waze or any other navigation app found on the head unit (remembered). Android only lets system apps embed
  another app's screen, which is why Google Maps or Waze themselves can't sit inside the panel.
- Top right panel: the gauge. CUSTOMIZE and OBD DIAG open inside the same panel; BACK returns to the gauges.
- Bottom right panel (x 530-1243, y 505-700, 20 px above the screen edge; the gauge panel above reaches down to
  y 486): the radio, scaled up with its aspect ratio kept, with two modes. SRC switches between them.
  - Music mode plays MP3 files from the head unit's storage. LIST (or a tap on the main display) opens a
    window (folder and note icons, track counts and song lengths, 5 rows at a time, swipe to scroll) with the folders that contain MP3s. Tap a folder for its songs (BACK, top right, returns to the
    folders), and tap a song to play it (the window closes). |<< >>| = previous / next song in that folder; the next song starts by itself.
    EJECT = pause, again = play. Music keeps playing behind other apps (small "Music playing" notification).
    The first LIST asks for access to audio files.
  - Aerial radio mode: BAND/DIM = AM <-> FM. |<< >>| = 0.1 MHz down / up (9 kHz on AM); hold to step fast.
    Preset buttons 1-6: hold 2 s to save the current station, tap to tune to it. EJECT = radio off, again = on.
    The tuner belongs to the head unit and Android only lets system apps drive it directly, so the theme
    controls the head unit's own radio app (the one opened by DAB) through its media session. Switching to
    radio mode opens that app for 2 seconds so the tuner powers up from the car's antenna, then the theme comes
    back. If the radio app accepts exact frequencies, |<< >>| step 0.1 MHz; otherwise they seek to the next
    station and the LCD shows the station the radio app reports. If something is missing the LCD says what
    (no radio app: tap DAB to pick it; no Notification access: tap DISP).
  - Lower LCD line (dot-matrix): frequency and station name in radio mode, song title in music mode; text
    that doesn't fit slides left to its end and back right. The clock above shows the real time.
  - Upper LCD: equalizer of stacked squares, reacting to the MP3 player in music mode and to the head
    unit's sound otherwise. The first tap on it asks for audio access ("Microphone"; nothing is recorded).
  - VOL knob: upper half = louder, lower half = quieter. DAB = head unit radio app, phone = phone app,
    DISP = the head unit's music app.
- COLOR SCHEME: the palette button in the dock opens a small window with seven swatches; tap one to switch. Only one is active at a time, and it is remembered
  after a restart. BLUE, RED, VIOLET, GREEN and ORANGE = black background with that accent; RRT4 = yellow
  background with black accents and text (radio buttons and both LCDs inverted: black with yellow).
  The accent colors the clock, gauge bars, dock icons, EXIT THEME, radio and highlights.
  Each scheme has its own launcher artwork: theme_bg(_red|_yellow|_violet|_green|_orange).png and theme_icons(...).png.
  PS1 = grey-blue background (#9299a9), black frames and text, gauge bars #f69dc8, radio blue #6be4df,
  dock icons and EXIT THEME #f75f66 with a thin black outline, black radio plate, NAVIGATE and the OBD buttons black with #9299a9 text.
- Screen size: designed at 1280 x 720. Larger 16:9 screens get the theme scaled up to fill them; screens with
  another ratio get it scaled to fit without stretching, centred, with the scheme background at the sides.
- Dock, left to right: EXIT THEME, navigation (hold to pick another navigation app), all installed apps, and the
  palette button that opens the COLOR SCHEME window.
  The launcher finds the theme and radio apps by their usual package or app names (`DockApps.kt`). If it
  can't find one, the first tap asks you to pick the app. Long-press an app icon to pick a different app.
  The white cube opens Android settings.
- EXIT THEME switches the theme off completely: it stops the gauge connection and returns to the head
  unit's own home screen, and Home no longer brings the theme back. To turn it on again, open
  "Car Theme ON" from the app list, then pick "Mazda MFD Home" and "Always" the next time you press Home.
- Artwork is `res/drawable-nodpi/theme_bg.png` and `theme_icons.png`, rendered from the HTML mockup.
- The full screen gauge app ("Mazda MFD") still exists. Don't run both at once with the adapter connected,
  since each holds its own Bluetooth connection.
