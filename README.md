# Quest Battery

Shows your Meta Quest 3 battery: the level, how fast it drains or charges, and how long is left. It can
also keep that in view on top of your VR games.

- **Level and rate:** for example 62%, -38% an hour, about 1 h 35 min left
- **Readout over games:** choose the corner and the size. Turns red at 20%, green while charging
- **Details:** how much was used while measuring, power in watts, temperature, voltage, charge cycles
- **Small window:** shrink the window and it shows just the level and rate
- Works offline, with no account

## Install on Windows with one file

1. Turn on developer mode for the headset and plug it into your PC.
2. Put these in the folder with Google's [Platform Tools](https://developer.android.com/tools/releases/platform-tools), next to
   `adb.exe`: the APK file, and [`2027-01-02-quest-battery-setup.bat`](setup/2027-01-02-quest-battery-setup.bat).
3. Double-click the setup file and follow what it says.

It also works from your Downloads folder, if `platform-tools` is in there too.

It installs Quest Battery, opens the store page of Meta's tool if that is missing, and turns on the overlay.
Two switches stay manual, and it tells you which: **Battery readout** in Quest Battery, and **Display Debug
Data on Overlay** in Meta's tool.

## Install by hand

1. Turn on developer mode for the headset and connect it to your computer by USB.
2. In the Platform Tools folder, run this with the name of the APK file:

   ```bash
   .\adb install -r 2027-01-02-quest-battery-v1.0.apk
   ```

3. In the headset, open **Library**, **Unknown Sources**, **Quest Battery**.

## Turn on the readout over games

Meta documents no way for an ordinary app to draw over a VR game. Its own free **OVR Metrics Tool** can,
so Quest Battery sends the battery there.

1. Install [OVR Metrics Tool](https://www.meta.com/experiences/ovr-metrics-tool/2372625889463779/) from the Meta store.
2. Open Quest Battery and switch on **Battery readout**. Pick a corner and a size.
3. Open OVR Metrics Tool once. Switch on **Enable Persistent Overlay** and **Display Debug Data on Overlay**.
4. Start or restart your game.

If the level is missing from the readout, tick **Battery Level** on the tool's **Stats** tab. If a frame
rate graph shows, switch off **Display Graphs on Overlay**.

## Good to know

- The rate needs about 2 minutes. If the headset only reports whole percents, it waits until the level has
  moved a few percent.
- It starts afresh when you plug in, unplug or wake the headset, so old numbers do not blur new ones.
- It measures while the app is open, or all the time while the readout is on.
- Anything the headset does not report is left out.

## Building

Needs JDK 17 or newer and the Android SDK with platform 37.1.

```bash
./gradlew test :app:assembleRelease
```

The install file lands in `app/build/outputs/apk/release`, signed with your computer's own debug key.
Android only installs an update signed with the same key, so switching computers means uninstalling first.
