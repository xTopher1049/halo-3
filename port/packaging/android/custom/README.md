# Halo3 - Topher's Mod: the Android build (0.13.5)

Patches the official v0.13.5 APK. The published source stops at v0.11.3, so these are changes to the finished app rather
than to `source/`. They fit that one build only; `patch.py` checks and refuses any other. The result installs next to the
official app, as "Halo3 - Topher's Mod" (`io.github.xtopher1049.halo3`).

What the mod adds is listed on the [main page](../../../../README.md).

## Settings

In the game's settings, and in the launcher's Settings (all but Bot Difficulty):

| Page | Setting | Choices | Default |
|---|---|---|---|
| Game Controls | Left / Right Stick Dead Zone | 0 to 50%, by 1% | 5% |
| Game Controls | Improve AR Single Shot Delay | Off, On (133 ms) | On |
| Game Controls | Aim Style | Halo 3, Halo CE | Halo 3 |
| Game Controls | Sprint | Off, On | On |
| Game Controls | Aim Down Sights | Off, On | On |
| Game Controls | Gyro Aiming | Off, Aiming, Always | Aiming |
| Game Controls | Gyro Horizontal / Gyro Vertical | Off, 25 to 300%, by 25% | 100% |
| Game Controls | Invert Gyro | Off, Vertical, Horizontal, Both | Off |
| Game Controls | Recoil | Off, On | On |
| Game Controls | Vibration | Off, Device, Controller, Both | Both |
| Game Controls | Device Strength | 25 to 100%, by 25% | 100% |
| Game Controls | Controller Strength (USB controllers in Xbox mode) | 25 to 200%, by 25% | 100% |
| Graphics | Field of View | 60 to 120 | 85 |
| Graphics | Weapon Size | Scales with FOV, or 50 to 150%, by 10% | Scales with FOV |
| Graphics | Flashlight | Original, Realistic | Realistic |
| Display | FPS Meter | Off, FPS, FPS + Graph | Off |
| Display | Reticle Size | 50 to 200%, by 10% | 100% |
| Display | Reticle Growth | Off, On | On |
| Display | Centered Crosshair | Off, On | Off |
| General | Unlock All Armor | Off, On | On |
| Bots, in a custom game's options | Bot Difficulty | Recruit, Easy, Casual, Normal, Heroic, Legendary, Mythic, Nightmare | Normal |
| Audio & Network | Louder Weapons | 1x to 10x | 5x |
| Audio & Network | Enhanced Weapon Effects | Off, 1x to 10x | 5x |
| Audio & Network | Music / Dialogue / Footsteps Volume | 0 to 200%, by 10% | 100% |

In the launcher only: skip intro videos, and start the game right away. With the second, long-press the app icon and tap
Launcher Settings to get back to the launcher.

## Building

Needs `clang`, `lld`, `llvm-objcopy`, `llvm-nm`, `apktool`, `dalvik-exchange`, `apksigner`, a JDK, Python 3 and Debian's
`libandroid-23-java` (for `/usr/share/java/com.android.android-23.jar`). The official APK is not included; get it from the
[original project's releases](https://github.com/summers-aaron/halo-3/releases).

    keytool -genkeypair -keystore my.keystore -alias halo3 -keyalg RSA -keysize 4096 -validity 10000   # once
    KEYSTORE=my.keystore KEYSTORE_PASS=... ./build.sh official-v0.13.5.apk Halo3-TophersMod.apk

Never commit the key. An app only updates over one signed with the same key.

## Releasing

The launcher looks for updates in the releases of the repository named in `patch.py` (`REPO`). For each release, raise `MOD` there,
build, and publish a release whose tag is the app's version, such as `v0.13.5.2`, with the APK attached.

## Files

- `patch.py`: applies the changes to the APK
- `src/tuning.c`, `src/tables.h`: the settings and everything they do in the game
- `src/stick.s`, `src/hooks.s`, `src/more.s`, `src/bots.s`, `src/cap.s`: the small pieces that connect the game to `tuning.c`. Where `tuning.c`
  is not loaded, they do what the game did before
- `src/xma_decoder.c`, `src/xma_decoder.h`, `src/wmapro_tables.h`: the port's own audio decoder, copied from `port/sdk/audio` (LGPL 2.1 or
  later). It reads the rattle of a sprinter's gear from the player's own `shared.map`; no game audio is in the mod
- `src/Tuning.java`: the launcher's side, and what passes the device's motion to the game
- `src/UsbPad.java`: reads a USB controller in Xbox mode and makes it rumble
- `src/Shake.java`: the device's own vibration
- `src/Meter.java`: the FPS meter
- `src/icon`: the app's icon, and `draw.py`, the drawing behind it (needs `cairosvg` and Pillow)
