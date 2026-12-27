# Changelog

All notable changes to RetroidJamesDSP will be documented in this file.

The project version is independent from the upstream RootlessJamesDSP version. The
upstream base used for each RetroidJamesDSP release is recorded explicitly.

## PocketJDSP 1.1 (2026)

- New app icon, also as a round and a themed icon.
- Switches and indicator lights match Pocket_Tweak 1.2.
- Pocket_Tweak can offer the update when a newer version is bundled.

## PocketJDSP 1.0.0 (fork by annoanon2, 2026)

PocketJDSP is a modified version of RetroidJamesDSP 1.0.0-rj1.6.14. Changes made for Pocket_Tweak:

- Renamed to PocketJDSP with its own package (`dev.nova.pocketjdsp`), so it installs next to RetroidJamesDSP.
- Bundled with Pocket_Tweak, which can install it and keep the equalizer running (including after recents "Clear all").
- Speaker profiles, including the "Pocket Tweak Profile", and your own profiles that can be exported and imported as files.
- A redesigned interface to match Pocket_Tweak: black background, Tomorrow and JetBrains Mono fonts, and glowing light strips.
- Fine volume: Pocket_Tweak can ask for a small extra cut on top of your preset's output gain, so volume steps can be finer than Android's own levels. Only apps signed with the same key can use it, and it never changes your presets.

The full list of changes is in the Git history of [Pocket_Tweak](https://github.com/annoanon2/Pocket_Tweak).

## 1.0.0-rj1.6.14 - Initial public release

**Upstream base:** RootlessJamesDSP 1.6.14

### Retroid integration
- Integrated Retroid temporary-root audio setup into the JamesDSP root build.
- Added a compact Retroid-oriented setup screen and one-app workflow.
- Uses the root/global legacy audio-effect session instead of the rootless MediaProjection path.
- Added recovery after Retroid audio-policy / AudioFlinger restarts.
- Added a delayed single legacy-session reopen to avoid detached-engine failures.
- Added a silent MEDIA warm-up after the audio-policy restart so applications can attach to the restored global effect chain reliably.
- Prevented the Retroid setup flow from launching the rootless engine path.
- Added boot-time initialization support for the Retroid audio patch.

### Retroid presets
- Retroid Pocket 5
- Retroid Pocket 6
- Flip 2 Normal
- Flip 2 Quiet
- Flip 2 Sparkle

### Stability and build fixes
- Added DSP preference/profile guarding for the active Retroid preset.
- Added safe Git metadata fallbacks so exported source archives can build without a `.git` directory.
- Standardized the supported release variant on `rootFdroidRelease`.
- Disabled the upstream RootlessJamesDSP self-update service and removed its Play/update entries from the Retroid root About screen.

### Notes
- After a fresh installation or update of the Retroid audio integration, a device reboot is recommended before final audio testing.
- RetroidJamesDSP is an unofficial community project and is not affiliated with or endorsed by Retroid.
