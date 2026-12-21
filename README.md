![Pocket_Tweak](docs/images/social-preview.png)

# Pocket_Tweak

A quick-access dashboard and system tweaks for Retroid handhelds, including the Dual Screen Add-on.

**[⬇ Download the latest release](https://github.com/annoanon2/Pocket_Tweak/releases/latest)** · Android 13+ · GPL-3.0

![Dashboard layouts](docs/images/layouts-overview.png)

## What it does

- **Dashboard** with a hotkey or button: separate brightness for each screen, volume, quick toggles, now playing, clock and weather
- **Charging separation** on the RP5 and Flip 2
- **60/120 Hz toggle**, with an option to hold 120 Hz
- **Ambient stick LEDs** that follow the screen colours or the music
- **Per-app volume mixer** and an optional **equalizer** (PocketJDSP, included)
- **Display colour**: saturation, contrast, brightness and white balance
- **24 themes** and a fully customizable layout
- Hotkeys, controller tester and device info

## Devices

| Device | Status |
|---|---|
| Retroid Pocket 5 + Dual Screen Add-on | ✅ Tested |
| Retroid Pocket 6, Nova, Duo / Duo Lite | 🧪 Should work, untested |

On the RP6, use Retroid's built-in charging separation instead of this app's.

## Setup

1. Install the APK.
2. If Android blocks the accessibility service, go to App info → ⋮ → **Allow restricted settings**.
3. Open the app and follow the wizard. It pairs with **Wireless debugging** once; after that it runs on its own.

## Privacy

No accounts, ads, analytics or logs. Wireless debugging only connects the app to a helper on the device itself. The only internet use is the optional weather widget ([Open-Meteo](https://open-meteo.com)).

## Made with AI

This app was built with the help of AI to fix what I was missing on my own RP5. Human-made alternatives and forks are welcome, and I'll link them here.

## Build

```sh
cd PocketJDSP && ./gradlew :app:assembleRootFdroidRelease   # optional equalizer
cp app/build/outputs/apk/rootFdroid/release/*universal-release.apk ../app/src/main/assets/pocketjdsp.apk
cd .. && ./gradlew assembleStandardRelease
```

JDK 17 and Android SDK 35 are needed. Release signing is read from the `DUODASH_KEYSTORE`, `DUODASH_KEYSTORE_PASSWORD`, `DUODASH_KEY_ALIAS` and `DUODASH_KEY_PASSWORD` environment variables.

## Credits

Based on [DuoDash](https://github.com/gevky/DuoDash) by gevky. PocketJDSP is a fork of RetroidJamesDSP (Andiweli), RootlessJamesDSP (Tim Schneeberger) and JamesDSP (James Fung). Thanks also to Jesty RP Charging Separation, OdinTools, libadb-android and AndroidHiddenApiBypass. Full licence texts are in [`app/src/main/assets`](app/src/main/assets).

## License

© 2026 annoanon2. [GPL-3.0](LICENSE). Not affiliated with Retroid.
