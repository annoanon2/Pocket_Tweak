# Changelog

Pocket_Tweak was developed through more than 20 internal test builds before its first public release. Each build was installed and tested on a Retroid Pocket 5 with the Dual Screen Add-on. Versions before 1.0.0 were never published; this list is the record of how the app got here.

PocketJDSP, the equalizer companion, has its own changelog in [`PocketJDSP/CHANGELOG.md`](PocketJDSP/CHANGELOG.md).

## 1.2.1

Hotfix for a warm device and fast battery drain.

- Fixed: after the controller reconnected, for example when switching the button layout, a background process could keep one processor core at 100% until the device was restarted. It could happen in 1.2 and earlier. Updating also stops one that is already running.

## 1.2
- **Pocket_LED:** every LED around the sticks on its own (Retroid Pocket 5), new Rainbow, Comet and Tilt effects, LED Lab with layers and saved mixes, calibration, Ambient follows the open dashboard.
- **Pick your features:** setup only asks for what your choices need, and the app also works without the dashboard.
- **Setup:** start animation, pairing keypad in the notification, accessibility switches itself on, Redo setup and Reset.
- **Settings:** one list with icons, search by option name.
- **Dashboard:** move and resize widgets freely, new volume widget, power in watts in the status bar, swipe down twice for notifications.
- **Pocket_Charge:** charges or drains to the limit, Top up. **Pocket_Protect:** starts without input, 60 Hz, mute, pauses the app. **Pocket_Colour:** picture beside the sliders.
- Second screen switches by itself (optional), brightness steps down to 1%, backlight test, polling rate, backup as an installable app, Report a problem, optional update check.
- Fixes: black LEDs after switching off and on, the move button on the top screen, see-through themes after setup, leftover pairing notification.
- PocketJDSP 1.1 bundled. New icons and themes.

## 1.1
- **Burn-in protection:** an optional screensaver (clock, black or dim) when nothing on screen changes and nothing is pressed. The press that wakes it doesn't reach the game.
- **Obtainium:** a new Settings page and an Add to Obtainium button on GitHub for automatic updates.
- **Second display:** one switch turns the Dual Screen Add-on, a TV or a monitor into its own screen (Android's Force desktop mode).
- Tap the album cover to open the playing app. Hold a widget to resize it.
- Setup: the helper starts more reliably, has its own process name, and a Copy setup log button explains failures.
- Fixes: pairing notification clears, the dashboard no longer disappears on a mirrored top screen, the keypad stays off a mirrored screen, Night light keeps your colour profile, the dashboard stays landscape over portrait apps, possible fix for TV flicker.
- PocketJDSP 1.0.0 bundled. Versions are now numbered 1.1, 1.2, 1.3.

## 1.0.0: first public release
- First signed release build, published on GitHub.
- The Licensing page links to this repository and states the GPL-3.0 licence.

## 0.9.13
- **Fine volume steps:** with PocketJDSP running, volume can move in steps finer than Android's 15 levels.
- **Brightness:** the Main slider is always available. The dashboard on the top screen follows the Upper brightness.
- **New option:** *Remember brightness per display* (off by default). Brightness and volume now stay the same when you plug in or unplug a screen.
- More reliable controller input on the dashboard. The move-to-other-screen button was reworked.
- The pairing notification is cleared once setup is finished.
- Lower capture load on TVs and external screens with Ambient LEDs.

## 0.9.12 (experimental, discarded)
- A full redesign of the dashboard, tried and then dropped in favour of the 0.9.11 look.

## 0.9.11
- New visual style with glowing light strips, calculator-style digits for the clock and weather, and segmented sliders.
- Three new dashboard presets: **Music first**, **Metrics** and **The Works**. Older presets carry over automatically.

## 0.9.10
- The app got its final name, **Pocket_Tweak**.
- Volume: every press moves the same amount, and a low volume never turns into mute.
- **Maintain high refresh rate:** brings 120 Hz back when Android drops it.
- Ambient LEDs hold their colour on dark scenes instead of blinking, and can sample the other screen.
- New **Privacy** page explaining every permission.

## 0.9.9
- Tried an all-lowercase look (dropped again in 0.9.10).

## 0.9.8
- Closing the dashboard with a button no longer also presses the tile under the cursor (no more accidental pause or skip).
- Navigation fixes for controller buttons.

## 0.9.7
- **Keep EQ alive:** PocketJDSP keeps running, even after clearing recent apps.
- Music-reactive LEDs flash on beats and stay calm on steady sound.

## 0.9.6
- **Game / Focus mode**, a **sleep timer** and hotkey tips.
- The pairing code can be typed straight into a notification during setup.
- Better haptics and preset fixes.

## 0.9.5
- Music-reactive LEDs react to bass, mids and treble separately.
- On-screen button hints. A pairing overlay to make Wireless debugging setup easier.

## 0.9.4
- Fixes and polish across the dashboard and setup.

## 0.9.3
- **Album theme:** a theme that takes its colours from the cover of the music that's playing.
- Adjustable widget sizes, and a safer hotkey system.

## 0.9.2
- **Hotkeys**, **saved layouts**, and **backup / import** of your whole configuration.
- Custom images on the dashboard. A device check during setup, and a shortcut that opens the dashboard.

## 0.9.1
- A built-in keypad for the Wireless debugging pairing code.

## 0.9.0
- **Per-app volume mixer.**
- About pages with credits and licences, and setup hints.

## 0.8.1
- Fixes for where the pairing panel appears.

## 0.8.0
- **Ambient LEDs** that follow the colours on screen, plus LED settings.
- Dashboard presets with a live preview, fonts, haptics and the device information page.

## 0.7.0
- **PocketJDSP** included and installable from the app.
- **Stick LED** control and **display colour** tweaks (saturation, contrast, brightness, white balance).

## 0.6.0
- First build of Pocket_Tweak, starting from [DuoDash](https://github.com/gevky/DuoDash) 0.1.0-beta by gevky.
- Rebuilt for the Retroid Pocket 5 and Dual Screen Add-on, with a new look, themes and a dashboard redesign.
