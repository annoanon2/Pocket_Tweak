![Pocket_Tweak](docs/images/social-preview.png)

# Pocket_Tweak

**An all-in-one dashboard and system tweaks for Retroid handhelds, including the Dual Screen Add-on.**

**[⬇ Download the latest release](https://github.com/annoanon2/Pocket_Tweak/releases/latest)** · Android 13+ · GPL-3.0

[![Add to Obtainium](https://img.shields.io/badge/Add_to-Obtainium-6750A4?style=for-the-badge)](https://apps.obtainium.imranr.dev/redirect.html?r=obtainium://app/%7B%22id%22%3A%22dev.nova.deck%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fannoanon2%2FPocket_Tweak%22%2C%22author%22%3A%22annoanon2%22%2C%22name%22%3A%22Pocket_Tweak%22%2C%22additionalSettings%22%3A%22%7B%5C%22apkFilterRegEx%5C%22%3A%5C%22Pocket_Tweak%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%7D%22%7D)

## Introduction

Pocket_Tweak is an all-in-one software solution for Retroid devices. Its main feature is an interactive dashboard with independent brightness sliders and hotkeys, for single-screen and dual-screen setups (including the Retroid Dual Screen Add-on).

It also brings useful features to older devices, like charging separation for the Retroid Pocket 5 and Flip 2. Newer devices benefit too: things that were hard to set up before now take one switch. That includes an ambient LED mode that matches your joystick LEDs to whatever is on screen, without casting your screen to an app every time. It can also make the LEDs react to whatever you're listening to, music or games.

![Dashboard layouts](docs/images/layouts-overview.png)

## Features

- **Dashboard:** independent brightness for each screen, volume, quick toggles, now playing, clock and weather, in three layouts (Music first, Metrics, The Works)
- **Charging separation** for older devices (RP5, Flip 2)
- **Refresh rate toggle:** 60 Hz / 120 Hz on compatible devices
- **Ambient joystick LEDs** that react to video and sound
- **Per-app volume mixer**
- **Equalizer companion app** (PocketJDSP, optional) that greatly improves audio on supported devices
- **Media player** with working controls
- **24 themes,** including one that changes with the music you're listening to
- **Full customization:** animation, speed, font, slider style, widget size, highlight style, transparency and more
- **Hotkeys** for most dashboard features
- **Display colour tweaks:** system-wide saturation, contrast, brightness and white balance
- **Dashboard music** (your own .mp3s) and customizable navigation sounds
- **Controller tester** and **device information**
- **Dual-screen animations** that adapt to your theme

## How does it do this?

Some of these features work through Android's **Wireless debugging** option. The setup walks you through it, and after that it's set and forget. Setup also explains what Wireless debugging is used for and why.

I collect no data from this app. The APK and the source code are the only things I have access to.

## Setup

1. Install the APK from [Releases](https://github.com/annoanon2/Pocket_Tweak/releases/latest), or tap **Add to Obtainium** above to get updates automatically ([Obtainium](https://github.com/ImranR98/Obtainium) needs to be installed).
2. If Android blocks the accessibility service, go to App info → ⋮ → **Allow restricted settings**.
3. Open Pocket_Tweak and follow the setup wizard.

## Supported devices

I **currently only own a 120 Hz Retroid Pocket 5 with the Dual Screen Add-on**, which is how this app has been tested. I've also confirmed 4:3 screen support with a private developer build. Other devices may work, but that isn't guaranteed. Feedback is warmly welcome!

| Device | Status |
|---|---|
| Retroid Pocket 5 + Dual Screen Add-on | ✅ Fully supported |
| Retroid Pocket Nova | 🧪 Should work, needs testing |
| Retroid Pocket 6 | 🧪 Should work, needs testing |
| Retroid Pocket Duo and Duo Lite | 🧪 Should work, needs testing |

On the **Retroid Pocket 6**, I strongly recommend Retroid's built-in charging separation over this app's version. Devices from other makers, like AYN, might partly work, but development won't focus on them.

## Privacy

No accounts, ads, analytics, crash reporting or logs.

- **Wireless debugging** only starts a local helper on your handheld. The connection never leaves the device.
- **Ambient LEDs** turn a tiny 32×18 snapshot of the screen into two colours, which is discarded at once. **Music-reactive LEDs** read the loudness of what's playing; the microphone is never used.
- **Nothing is uploaded.** The only internet use is the optional weather widget ([Open-Meteo](https://open-meteo.com)).

## AI disclaimer

This app was made with the help of AI. My goal with this project was not to create a replacement for a potential human-coded version that could do the same thing. It was rather to fix my biggest issues on devices such as the RP5, which lack a dedicated software ecosystem that lets you tweak all these settings in one place. This app has been through over 20 internal builds, and I've spent well over 10 hours testing it in total.

If your device is not supported or you don't want to use something created with AI: fork it! I'd be very glad to see someone make something like this with proper human-made code, and I will link to any project I find doing so below.

*No human-made alternatives yet.*

## Building

```sh
cd PocketJDSP && ./gradlew :app:assembleRootFdroidRelease   # optional equalizer
cp app/build/outputs/apk/rootFdroid/release/*universal-release.apk ../app/src/main/assets/pocketjdsp.apk
cd .. && ./gradlew assembleStandardRelease
```

JDK 17 and Android SDK 35 are needed. Release signing is read from the `DUODASH_KEYSTORE`, `DUODASH_KEYSTORE_PASSWORD`, `DUODASH_KEY_ALIAS` and `DUODASH_KEY_PASSWORD` environment variables.

## Credits

Thank you to these projects for their public source code:

- [DuoDash](https://github.com/gevky/DuoDash) by gevky, which Pocket_Tweak grew out of
- RetroidJamesDSP (Andiweli), [RootlessJamesDSP](https://github.com/timschneeb/RootlessJamesDSP) (Tim Schneeberger) and JamesDSP (James Fung), which PocketJDSP is built on
- Jesty RP Charging Separation (JestyLabs) and OdinTools (langerhans)
- [libadb-android](https://github.com/MuntashirAkon/libadb-android), [AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass), Bouncy Castle and Conscrypt

Full licence texts are in [`app/src/main/assets`](app/src/main/assets).

## License

© 2026 annoanon2, under the [GPL-3.0](LICENSE). Not affiliated with Retroid.
