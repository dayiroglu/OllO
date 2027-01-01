# OllO

**An open-source car launcher for Android head units — a digital cockpit for your car.**

English · [Türkçe](README.tr.md)

[**Download the latest APK**](https://github.com/dayiroglu/OllO/releases/latest) · Android 6.0+ · GPL-3.0

![Scene theme](docs/screenshots/scene.jpg)

## Features

- **Cockpit:** GPS speedometer, analog clock, compass, trip computer, sunrise and sunset
- **Music:** controls your music app, or plays songs from the device and USB with its own player
- **Internet radio** with favourite stations
- **Web browser** inside the cockpit, with shortcuts and zoom
- **Map:** online map with directions, and offline `.map` files
- **Phone:** recent calls, favourites and keypad. If the head unit cannot call by itself, the number goes to the car's phone app
- **Vehicle care:** maintenance reminders by date or distance, fuel log and range
- **Weather** for your location or a chosen city
- **Voice commands:** questions, calls, routes, music and volume, night mode, opening apps
- **Steering wheel keys** can be assigned
- **OBD (experimental):** engine revs, coolant temperature, battery voltage and fault codes through an ELM327 adapter (Bluetooth or Wi-Fi), with a demo mode
- **Yours to set up:** app bar position and buttons, cards, colours, light and dark mode, backup and restore
- **In-app updates** from GitHub releases

Languages: English, Türkçe, Español, Français, Deutsch, Italiano, Русский, العربية, हिन्दी

## Themes

| Theme | | Price |
|---|---|---|
| Classic | All cockpit cards | Free |
| Colorful | 3D look in colour, with trip and compass | Unlocked by donation |
| Scene | Choose your road, car, colour, time of day and plate | Unlocked by donation |

Colorful and Scene are for landscape screens.

## Scene theme

- **7 roads:** steppe, steppe 2, city, city 2, nature, village, forest, each by day, at dusk and at night
- **15 cars** (hatchback, sedan, SUV) in **8 colours**, with your own number plate
- **Weather effects:** rain, snow, fog and overcast, following the forecast automatically or chosen by hand
- The road moves with your speed
- The button beside the clock opens the Scene theme (**<**) and closes it back to Colorful (**>**)

## Screenshots

| | |
|---|---|
| ![Scene theme](docs/screenshots/scene.jpg) | ![Scene theme in rain](docs/screenshots/scene-rain.jpg) |
| ![Scene theme, radio](docs/screenshots/scene-radio.jpg) | ![Colorful theme](docs/screenshots/colorful.jpg) |
| ![Classic theme](docs/screenshots/classic.jpg) | ![Theme settings](docs/screenshots/themes.jpg) |
| ![Radio](docs/screenshots/radio.jpg) | ![Radio, light mode](docs/screenshots/radio-light.jpg) |
| ![Music](docs/screenshots/music.jpg) | ![Maintenance](docs/screenshots/maintenance.jpg) |
| ![App bar settings](docs/screenshots/app-bar.jpg) | ![Browser in the Scene theme](docs/screenshots/scene-browser.jpg) |

## Install

1. Download the APK from [Releases](https://github.com/dayiroglu/OllO/releases/latest).
2. Open it on your head unit and allow installing from that source.
3. Open OllO and set it as the default home screen in **Settings**.

Permissions are used for the feature that needs them: location (speed, trip, map), microphone (voice commands), contacts and phone (calls), Bluetooth (OBD), notification access (song details).

Please set OllO up while parked.

## Build

Every push is built by GitHub Actions (`.github/workflows/build.yml`).

## Data sources

Open-Meteo, OpenStreetMap, OpenFreeMap, OSRM, radio-browser.info, iTunes (album art).

## License

[GPL-3.0](LICENSE). Found a bug or have an idea? [Open an issue](https://github.com/dayiroglu/OllO/issues).
