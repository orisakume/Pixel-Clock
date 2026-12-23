# Pixel Clock

A clock for Android 8.0 and later. Set alarms, compare cities, time a task or record lap splits. Pixel Clock uses native Android views and works offline unless you opt into weather.

[Download the signed APK](https://github.com/orisakume/Pixel-Clock/releases/latest) · [Report a problem](https://github.com/orisakume/Pixel-Clock/issues)

<img src="app/src/main/res/drawable-nodpi/preview_cinder.png" width="160" alt="Cinder analog clock"> <img src="app/src/main/res/drawable-nodpi/preview_violet.png" width="160" alt="Violet digital clock"> <img src="app/src/main/res/drawable-nodpi/preview_tower.png" width="160" alt="Tower weather clock">

## Get started

1. Install the APK from Releases. If Android asks, allow the app you used to download the file to install it.
2. Open Pixel Clock and check Settings → Permissions. Allow alarms and notifications when prompted. On supported versions, full-screen access controls whether the ringing screen can appear over a locked phone.
3. Set a short test alarm before relying on Pixel Clock. Check your device's battery restrictions if background alerts are delayed.

The release uses a dedicated signing key. Android cannot install it over a development build with a different signature. Uninstalling a development build clears local alarms, timers and preferences.

## Clocks and widgets

Open Settings → Clock widgets to choose from 30 designs. You can also long-press an empty space on the home screen and open the launcher's widget picker. Long-press a placed widget and drag the handles to resize it. Grid sizes, previews and available resize handles depend on the launcher.

| Collection | Designs |
| --- | --- |
| Analog | Porcelain, Midnight, Prism, Hex, Orbit, Pebble |
| Digital | Ember, Stack, Mist, Serif, Dots, London |
| Wide | Matrix, Daybreak, Atlas, Flip, Meridian, Eclipse |
| Faces | Dusk, Halo, Cinder, Violet, City, Tower |
| Panels | Ribbon, Horizon, Quartet, Wake, Journal, Block |

**Atlas** follows the saved cities in World clock. Tap the page number to cycle through more cities. Narrow layouts give the list more room by hiding the decorative map. With no saved cities, Atlas shows local time. Clock widgets use the phone's time format. Android controls second-hand support and refresh timing. Some older launchers only display hours and minutes.

**Flip** uses split panels, **Meridian** compares local time with UTC, and **Eclipse** pairs a dial with the weekday and date.

**Quartet** shows up to four saved cities. On Android 8–11 it uses digital times because those versions lack time-zone support for analog widget hands. **Journal** shows two cities and local time. **Wake** shows the next scheduled alarm and a countdown.

## Optional weather

Dusk, Halo, Tower, Ribbon and Horizon support current conditions in Celsius. Select a weather style or tap a placed weather widget. Enter a city, choose **Allow & search** and pick the matching result. The app only sends a city search or requests forecasts after your consent. No GPS permission is required. Weather data comes from [Open-Meteo](https://open-meteo.com/) and city search uses its [geocoding service](https://open-meteo.com/en/docs/geocoding-api) with GeoNames data. A network-connected system job requests updates about hourly while weather widgets are placed. To clear the saved city and forecast and cancel updates, open Settings → Clock widgets → Weather settings → Turn off.

## Other features

- Schedule repeating alarms with snooze limits, custom sounds, gradual volume and advance reminders.
- Try button or swipe dismissal silently in Settings.
- Long-press an alarm or city to select items for removal.
- Run multiple timers and record stopwatch laps. The stopwatch controls stay above the navigation bar.
- Switch between light and dark themes or change the time format inside the app.

## Build and check

Use JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0 and Gradle 8.9. The project uses Android Gradle Plugin 8.7.3. Set `ANDROID_HOME` or configure the SDK path in Android Studio. Use an installed Gradle distribution, as this project does not include a wrapper.

```sh
gradle :app:assembleDebug
javac -encoding UTF-8 -d build/tests tests/ClockMathTest.java app/src/main/java/com/tempclock/app/ClockMath.java
java -cp build/tests com.tempclock.app.ClockMathTest
python tests/widget_resources.py
```

The debug APK is in `app/build/outputs/apk/debug/`. The package ID remains `com.tempclock.app` for compatibility. The minimum API is 26 and the target API is 34.

## Data

Alarm settings, city choices, timer state and laps stay in the app's local storage. Custom sounds use Android's document or ringtone picker. Home screen widgets display your configured clock information where other people may see it. No account is required.
