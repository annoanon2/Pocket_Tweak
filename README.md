<div align="center">

![Pocket_Tweak](docs/images/social-preview.png)

# Pocket_Tweak

**An all-in-one dashboard and system tweaks for Retroid Pocket handhelds.**

[**Download**](https://github.com/annoanon2/Pocket_Tweak/releases/latest) · [Features](#features) · [Supported devices](#supported-devices) · [How it works](#how-does-it-do-this) · [Privacy](#privacy) · [Credits](#credits)

![Android 13+](https://img.shields.io/badge/Android-13%2B-black?style=flat-square)
![Tested on RP5](https://img.shields.io/badge/tested%20on-Retroid%20Pocket%205-black?style=flat-square)
![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-black?style=flat-square)

</div>

---

## Introduction

Pocket_Tweak is an all-in-one software solution for various Retroid devices. Its main feature is an interactive dashboard with independent brightness sliders and hotkeys, for single-screen and dual-screen setups, including the **Retroid Dual Screen Add-on**. The app has been tested exclusively on a Retroid Pocket 5 with the Dual Screen Add-on; see [Supported devices](#supported-devices) for details on compatibility.

Pocket_Tweak also brings useful software features to older devices, like **charging separation** for the Retroid Pocket 5 and Flip 2. Newer devices benefit too, because Pocket_Tweak makes things easy that were previously hard to set up. That includes an **ambient LED mode** that matches your joystick LEDs to whatever is on screen, without having to cast your screen to an app every time! It also has a toggle that makes the LEDs react to whatever you're listening to. Whether it's music or games, your LEDs adapt to whatever you're experiencing on the device.

![Three dashboard layouts](docs/images/layouts-overview.png)

## Features

| | |
|---|---|
| 🎛️ **Dashboard** | Independent brightness sliders for each screen, master and per-screen volume, quick toggles, and three starting layouts: *Music first*, *Metrics* and *The Works* |
| 🔋 **Charging separation** | For older devices (RP5, Flip 2) |
| 🖥️ **Refresh rate toggle** | Switches between 60 Hz and 120 Hz on compatible devices |
| 🌈 **Ambient joystick LEDs** | Follow the colours on screen and react to sound |
| 🔊 **Volume mixer** | Per-app volume control across the system |
| 🎚️ **Equalizer companion** | PocketJDSP, an optional equalizer app that greatly improves audio on supported devices |
| 🎵 **Media player** | A stylish player with working controls |
| 🎨 **24 themes** | Customizable preset themes, including one that changes with the music you're listening to |
| ✏️ **Full customization** | Animation, speed, font, slider style, widget size, highlight style, transparency and much more |
| ⌨️ **Hotkeys** | For most dashboard features |
| 🌗 **Display colour tweaks** | System-wide saturation, contrast, brightness and white balance |
| 🎶 **Dashboard music and sounds** | Your own background music (.mp3) while the dashboard is open, plus customizable navigation sounds |
| 🎮 **Controller tester** | Built in |
| ℹ️ **Device information** | Specs, software information and configuration |
| 🪟 **Dual-screen animations** | Transparent animations that adapt to your theme while you use the dashboard |

### Layouts

<table>
<tr>
<td width="33%"><img src="docs/images/layout-music.png" alt="Music first layout"></td>
<td width="33%"><img src="docs/images/layout-metrics.png" alt="Metrics layout"></td>
<td width="33%"><img src="docs/images/layout-the-works.png" alt="The Works layout"></td>
</tr>
<tr>
<td align="center"><b>Music first</b><br>Now playing up front, quick toggles below</td>
<td align="center"><b>Metrics</b><br>FPS, CPU, GPU, temperatures and power</td>
<td align="center"><b>The Works</b><br>Every slider and toggle on one screen</td>
</tr>
</table>

### Themes

![Themes](docs/images/themes.png)

### Settings

![Settings](docs/images/settings.png)

## How does it do this?

Pocket_Tweak unlocks some of these features using Android's **Wireless debugging** option. The setup process walks you through it, and after that it's set and forget. Setup also explains why Pocket_Tweak uses Wireless debugging and what it uses it for.

I collect no data from this app. The APK and the source code are the only things I have access to.

## Installation

1. Download `Pocket_Tweak-1.0.0.apk` from the [latest release](https://github.com/annoanon2/Pocket_Tweak/releases/latest) and install it.
2. Open Pocket_Tweak and follow the setup wizard: allow the overlay and accessibility access, pair through Wireless debugging, then save a controller shortcut.
3. Optional: install **PocketJDSP**, the equalizer, from inside the app (Settings → Audio) or from the same release.

> **Note:** On Android 13 and later, sideloaded apps need **"Allow restricted settings"** (App info → ⋮) before their accessibility service can be turned on. The setup wizard points you to it.

## Supported devices

I **currently only own a 120 Hz Retroid Pocket 5 with the Dual Screen Add-on**, which is how this app has been tested. I've also confirmed 4:3 screen support with a private developer build. Other devices may work in theory, but their functionality isn't guaranteed. Feedback is warmly welcome!

For features like charging separation on the **Retroid Pocket 6**, I strongly recommend using Retroid's built-in setting instead of this app's version. Devices from other manufacturers, like AYN, could work in theory, although some functions may not, and further development won't focus on supporting them.

| Device | Status |
|---|---|
| Retroid Pocket 5 + Dual Screen Add-on | ✅ Fully supported (tested) |
| Retroid Pocket Nova | 🧪 Should work, needs community testing |
| Retroid Pocket 6 | 🧪 Should work, needs community testing |
| Retroid Pocket Duo and Duo Lite | 🧪 Should work, needs community testing |

## Privacy

Pocket_Tweak has **no accounts, ads, analytics or crash reporting, and collects no logs.**

- **Wireless debugging** is used only to start a local helper on your handheld that runs its own controls. The connection never leaves the device.
- **Restricted settings** must be allowed so its accessibility service can detect your button shortcut, show the dashboard over apps and take screenshots when you ask. It can't read other apps' content.
- **Ambient LEDs** turn a tiny 32×18 snapshot of the screen into two colours, which is discarded at once.
- **Music-reactive LEDs** read the loudness of what's playing. The microphone is never used, and nothing is recorded or saved.
- **Nothing is uploaded.** The app only goes online for the weather widget ([Open-Meteo](https://open-meteo.com)) if you use it.

## AI disclaimer

This app was made with the help of AI. My goal with this project was not to replace a potential human-coded app that could do the same thing. It was to fix my biggest issues on devices like the RP5, which lack a dedicated software ecosystem that lets you tweak all these settings in one place. The app has been through over 20 internal builds, and I've spent well over 10 hours testing it in total.

If your device isn't supported, or you don't want to use something created with AI: **fork it!** I'd be very glad to see someone make something like this with properly human-made code, and I'll link to any project I find doing so below.

## Building from source

This repository has two Android projects: the app itself in the root, and the **PocketJDSP** equalizer in [`PocketJDSP/`](PocketJDSP). You need JDK 17 and the Android SDK (platform 35).

```sh
# 1. Build the equalizer (see PocketJDSP/BUILDING.md for the native toolchain)
cd PocketJDSP
./gradlew :app:assembleRootFdroidRelease

# 2. Bundle it into Pocket_Tweak (optional: without it, the in-app installer is unavailable)
cp app/build/outputs/apk/rootFdroid/release/*universal-release.apk ../app/src/main/assets/pocketjdsp.apk

# 3. Build Pocket_Tweak
cd ..
./gradlew assembleStandardRelease
```

Release builds are signed with your own key, read from the environment: `DUODASH_KEYSTORE`, `DUODASH_KEYSTORE_PASSWORD`, `DUODASH_KEY_ALIAS` and `DUODASH_KEY_PASSWORD`. Never commit a keystore. Without one, builds fall back to the debug key.

## Credits

Thank you to these projects for their public source code, which helped make this one possible:

- **[DuoDash](https://github.com/gevky/DuoDash)** by gevky: the dual-screen dashboard Pocket_Tweak grew out of
- **RetroidJamesDSP** by Andiweli, with Retroid integration from kokoko3k's *jdsp4rp5*: PocketJDSP is a fork of it
- **[RootlessJamesDSP](https://github.com/timschneeb/RootlessJamesDSP)** by Tim Schneeberger and **JamesDSP** by James Fung: the audio engine behind PocketJDSP
- **Jesty RP Charging Separation** by JestyLabs: the reference for charging separation using Retroid's own charge control
- **OdinTools** by Maximilian Keller (langerhans): ideas for per-app controls on handhelds
- **[libadb-android](https://github.com/MuntashirAkon/libadb-android)** by Muntashir Akon: Wireless debugging pairing and the on-device helper connection
- **[AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass)** by LSPosed, plus **Bouncy Castle**, **Conscrypt** and **AndroidX**
- **[Open-Meteo](https://open-meteo.com)** for the free weather data
- **Fonts:** Tomorrow, JetBrains Mono, Doto, VT323, Space Mono, Space Grotesk, Share Tech Mono and Press Start 2P (SIL Open Font License)

Full licence texts are in [`app/src/main/assets`](app/src/main/assets) and are shown in the app under Settings → About → Licensing.

### Human-made alternatives

*None yet. If you make one, let me know!*

## License

Pocket_Tweak © 2026 annoanon2, released under the [GNU General Public License v3.0](LICENSE).
PocketJDSP is GPL-3.0 as well, like the JamesDSP projects it comes from. Bundled libraries and fonts keep their own licences (see [Credits](#credits)).

Pocket_Tweak is not affiliated with or endorsed by Retroid, Nothing or AYN.
