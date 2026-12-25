# Custom Android build (0.13.5)

Patches the official v0.13.5 APK. The published source stops at v0.11.3, so these are changes to the finished app rather
than to `source/`. They fit that one build only; `patch.py` checks and refuses any other. The result installs next to the
official app, as "Halo 3 (custom)" (`io.github.xtopher1049.halo3`).

## What it adds

In the game's settings, and in the launcher's Settings:

| Setting | Choices |
|---|---|
| Left / Right Stick Dead Zone | 0 to 50%, by 1% |
| Improve AR Single Shot Delay | Off, On (133 ms) |
| Aim Style | Halo 3, Halo CE. Everyone in a game must use the same one |
| Field of View | 60 to 120 |
| Weapon Size | Shrinks with wider FOV, same as standard |
| Flashlight | Original, Realistic |
| Louder Guns | 1x to 10x, your own guns only |

With the Realistic flashlight, tap the button for the helmet flood on or off, and hold it 200 ms for the spotlight on the
assault rifle or shotgun on or off.

The spotlight dims as the light around the player gets brighter, read from the level's own baked lighting.

The main menu has an Exit Game entry that closes the game and the launcher, and settings pages show 10 rows instead of 7.

In the launcher only: skip intro videos, and start the game right away. With the second, long-press the app icon and tap
Launcher Settings to get back to the launcher.

## Building

Needs `clang`, `lld`, `llvm-objcopy`, `apktool`, `dalvik-exchange`, `apksigner`, a JDK, Python 3 and Debian's
`libandroid-23-java` (for `/usr/share/java/com.android.android-23.jar`). The official APK is not included; get it from the
project's releases.

    keytool -genkeypair -keystore my.keystore -alias halo3 -keyalg RSA -keysize 4096 -validity 10000   # once
    KEYSTORE=my.keystore KEYSTORE_PASS=... ./build.sh official-v0.13.5.apk Halo3-v0.13.5-custom.apk

Never commit the key.

## Files

- `patch.py`: applies the changes to the APK
- `src/tuning.c`, `src/tables.h`: the settings and everything they do in the game
- `src/stick.s`, `src/hooks.s`, `src/cap.s`: the small pieces that connect the game to `tuning.c`
- `src/Tuning.java`: the launcher's side
