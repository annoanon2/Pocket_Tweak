![Pocket_Tweak](docs/images/social-preview.png)

# Pocket_Tweak

**An all-in-one dashboard, custom stick LEDs and system tweaks for the Retroid Pocket 5 (RP5) and other Retroid handhelds, including the Dual Screen Add-on.**

**[⬇ Download the latest release](https://github.com/annoanon2/Pocket_Tweak/releases/latest)** · Android 13+ · GPL-3.0

<a href="https://apps.obtainium.imranr.dev/redirect.html?r=obtainium://app/%7B%22id%22%3A%22dev.nova.deck%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fannoanon2%2FPocket_Tweak%22%2C%22author%22%3A%22annoanon2%22%2C%22name%22%3A%22Pocket_Tweak%22%2C%22additionalSettings%22%3A%22%7B%5C%22apkFilterRegEx%5C%22%3A%5C%22Pocket_Tweak%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%7D%22%7D"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a>

## Introduction

Pocket_Tweak is an all-in-one software solution for Retroid devices. Its main feature is an interactive dashboard with independent brightness sliders and hotkeys, for single-screen and dual-screen setups (including the Retroid Dual Screen Add-on).

It also brings useful features to older devices, like charging separation for the Retroid Pocket 5 and Flip 2. Newer devices benefit too: things that were hard to set up before now take one switch. You choose what you want to use during setup, and the rest stays out of the way.

## NEW in 1.2: fully customizable LEDs

![Pocket_LED with the LED Lab](docs/images/leds.png)

- **Every LED on its own:** on the Retroid Pocket 5, each light around the sticks can have its own colour
- **Effects:** rainbow, comet, breathing, pulse, colour cycle, battery level, and tilt, where the light follows your stick
- **Ambient:** the LEDs match whatever is on screen, without casting your screen to an app every time
- **Music-reactive:** they follow whatever you're listening to, music or games
- **LED Lab:** stack effects as layers, drag them into order and save your own mixes

## Dashboard

![Dashboard layouts](docs/images/layouts-overview.png)

## Features

- **Dashboard:** independent brightness for each screen, volume, quick toggles, now playing, clock and weather, in three layouts (Music first, Metrics, The Works)
- **Charging separation** for older devices (RP5, Flip 2): charges or drains to your limit, then runs from the charger
- **Refresh rate toggle:** 60 Hz / 120 Hz on compatible devices
- **Stick LEDs** you can fully customize (see above)
- **Burn-in protection** for OLED screens
- **Per-app volume mixer**
- **Equalizer companion app** (PocketJDSP, optional) that greatly improves audio on supported devices
- **Media player** with working controls
- **24 themes,** including one that changes with the music you're listening to
- **Full customization:** move and resize widgets like on a phone, and change animation, font, slider style, transparency and more
- **Hotkeys** for most dashboard features
- **Display colour tweaks:** system-wide saturation, contrast, brightness and white balance
- **Dashboard music** (your own .mp3s) and customizable navigation sounds
- **Controller tester** with polling rate, and **device information**
- **Backup** of all your settings, even as an installable app
- **Dual-screen animations** that adapt to your theme

![Settings](docs/images/settings.png)

![Themes](docs/images/themes.png)

## How do I…?

### How do I get rainbow LEDs on the Retroid Pocket 5?

Install the free app Pocket_Tweak. It drives every light around the RP5 sticks on its own, so the rainbow runs around each ring. The LEDs need no root and no Wireless debugging.

1. Install Pocket_Tweak and turn on **Stick LED control** during setup.
2. Open **Settings → Pocket_LED → LEDs**.
3. Under **Effect**, choose **Rainbow**.
4. Set **Speed** and **Spread around the ring** to taste. **Desync colours** makes the right stick run ahead of the left.

To mix the rainbow with other effects, open the **LED Lab** tab. There you can stack effects as layers and save your own mixes. If a colour shows up in the wrong place, tap **Calibrate** once; it takes about 20 seconds.

### How do I make the stick LEDs match the screen?

Use the Ambient effect in Pocket_Tweak. The left stick follows the left half of the screen and the right stick the right half.

1. Install Pocket_Tweak and connect **system controls** in setup. This uses Android's Wireless debugging and takes about 2 minutes.
2. Open **Settings → Pocket_LED → LEDs**.
3. Under **Effect**, choose **Ambient**.
4. With a second screen, choose which one to follow under **Follow**.

You don't have to start a screen cast each time. The snapshots are tiny, stay on the device and are thrown away at once. Turn on **Pulse with music** to let the brightness follow the sound as well.

### How do I make the stick LEDs react to music?

Use the Audio reactive effect in Pocket_Tweak. It works with music and games, and nothing is recorded.

1. Open **Settings → Pocket_LED → LEDs**.
2. Under **Effect**, choose **Audio reactive**.
3. Pick a style: **Pulse**, **Bass | Treble** or **Spectrum**.
4. Set **Reactivity**. Higher means darker between beats and brighter flashes.

Measuring the sound level needs a permission. Pocket_Tweak grants it by itself once system controls are connected, or you can allow Microphone in Android's App info. Some streaming apps keep their sound from Android; the lights then breathe slowly instead.

### How do I get charging separation on the Retroid Pocket 5 or Flip 2?

Turn on Pocket_Charge in Pocket_Tweak. The battery stops at a level you choose, and the charger then runs the device directly while the battery rests.

1. Install Pocket_Tweak and turn on **Charging separation** during setup.
2. Open **Settings → Pocket_Charge**.
3. Set the **Limit**, for example 80%.
4. Turn on **Top up** to always charge up to the limit, or leave it off and choose a **Charge again at** level.

Above the limit, the charger is cut off until the battery is down to it. This needs Retroid firmware with a charge limit control; the app tells you if yours doesn't have one. On the Retroid Pocket 6, use Retroid's built-in charging separation instead.

### How do I set the brightness of each screen on the Dual Screen Add-on?

Pocket_Tweak gives the handheld and the Dual Screen Add-on their own brightness sliders, on the dashboard and in Settings.

1. Install Pocket_Tweak and connect **system controls** in setup.
2. Plug in the Dual Screen Add-on.
3. Open the dashboard, or go to **Settings → Display**.
4. Move the slider for the handheld or the second screen.

To use the add-on as its own screen instead of a copy, open **Settings → Second screen** and turn on **Use as a second display**. **Choose by what is plugged in** can do that for you each time.

### How do I prevent OLED burn-in on a Retroid Pocket?

Turn on Pocket_Protect in Pocket_Tweak. It covers the screen with a screensaver when a game or menu is left standing still.

1. Install Pocket_Tweak and connect **system controls** in setup.
2. Open **Settings → Pocket_Protect** and turn on **Screensaver when idle**.
3. Choose how long to **Wait**.
4. Under **Starts when**, pick **Nothing moves**, or **No button pressed** to cover games that keep moving too.

Any touch or button brings you straight back, and that press doesn't reach your game. It can also mute the sound, drop to 60 Hz and pause the app behind it.

## How does it do this?

Stick LEDs, charging separation and screen colour work right away on supported Retroid firmware. Other features work through Android's **Wireless debugging** option. The setup walks you through it, and after that it's set and forget. Setup also explains what Wireless debugging is used for and why.

I collect no data from this app. The APK and the source code are the only things I have access to.

## Setup

1. Install the APK from [Releases](https://github.com/annoanon2/Pocket_Tweak/releases/latest), or tap **Get it on Obtainium** above to get updates automatically ([Obtainium](https://github.com/ImranR98/Obtainium) needs to be installed).
2. Open Pocket_Tweak, pick the features you want and follow the setup. After pairing, accessibility switches itself on.
3. If you turn accessibility on by hand and Android blocks it, go to App info → ⋮ → **Allow restricted settings**.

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
- **Nothing is uploaded.** Pocket_Tweak only goes online for things you use: the weather widget ([Open-Meteo](https://open-meteo.com)), the update check (GitHub), and looking up an equalizer download if the bundled one is missing.

## AI disclaimer

This app was made with the help of AI. My goal with this project was not to create a replacement for a potential human-coded version that could do the same thing. It was rather to fix my biggest issues on devices such as the RP5, which lack a dedicated software ecosystem that lets you tweak all these settings in one place. This app has been through over 30 internal builds, and I've spent well over 10 hours testing it in total.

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
- [ROCKNIX](https://github.com/ROCKNIX/distribution) (Teguh Sobirin), whose open drivers showed how the stick LEDs work
- Nikolai Astrup, whose midsummer bonfire paintings inspired the picture in Pocket_Colour
- [libadb-android](https://github.com/MuntashirAkon/libadb-android), [AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass), Bouncy Castle and Conscrypt

Full licence texts are in [`app/src/main/assets`](app/src/main/assets).

## License

© 2026 annoanon2, under the [GPL-3.0](LICENSE). Not affiliated with Retroid.
