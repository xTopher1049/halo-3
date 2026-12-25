# Halo3 - Topher's Mod

A mod of the [Halo 3 PC Port](https://github.com/summers-aaron/halo-3) for **Android and controllers**. It adds aiming down sights, sprint, recoil, louder and more realistic gunfire, a better flashlight, and more control over how the game feels. Nearly all of it can be changed or turned off in the in-game settings.

It is built on the official Android v0.13.5 app, and installs next to it. The Linux and Windows versions are not modded. No game files are included: you need your own Halo 3 disc, as with the original.

This is an unofficial fan project. All credit for the port itself goes to the original project.

## What the mod adds

### Aiming down sights
- **Hold LT to aim.** All ten guns without a scope come up to your eye, with the sights on the crosshair.
- **Zoom:** 1.7x for pistols and 2x for the other guns without a scope.
- **While aiming:** you walk 50% slower, the gun is held steadier, the reticle shrinks and the edges of the screen blur.
- **Truer shots:** 30% less spread and 30% more range with guns that have no scope.
- **Scoped guns** use LT too. On the Sniper Rifle and Beam Rifle, a light pull gives 5x and a full pull 10x. On triggers that are only on or off, click the right stick to switch.
- **Moved buttons:** right stick click is the helmet's 2x zoom, and grenades are on LB. Dual wielding is off while this setting is on.
- **Recoil:** your aim climbs with each shot, half as much from the hip. Not for guns with a scope.

### Movement and controls
- **Sprint:** click the left stick while running for 35% more speed. The gun drops, the view moves with each step, and footsteps get louder.
- **Stick dead zones:** left and right, 0 to 50% in steps of 1%.
- **Aim style:** Halo 3, or one that turns, sticks and bends bullets the way Halo CE does.
- **Assault Rifle single shots:** a short pause after the first bullet makes it easier to fire just one.

### Graphics
- **Field of view:** 60 to 120.
- **Weapon size:** the same at any field of view, or scaled with it.
- **Realistic flashlight:** tap for a warm 3700 K helmet light, hold for a spotlight on the Assault Rifle or Shotgun. The spotlight dims in bright places.

### Sound
- **Louder guns:** 1x to 10x for everyone's guns, and for your reloading and handling. Your own are 40% louder than other people's.
- **Distant gun effect:** other people's gunfire gets duller and echoes with distance, starting at 15 m.
- **Spiker:** 30% louder.

### Menus and launcher
- Exit Game in the main menu, and "Really exit?" on B or Back.
- Yes is highlighted first for End Game and Save and Quit.
- Settings pages show 10 rows instead of 7.
- Skip the intro videos, or go straight into the game past the launcher.

### Playing together
Everyone should run this same version and use the same Aim Style.

## Building the mod

The source and the steps are in [`port/packaging/android/custom`](port/packaging/android/custom/README.md). You need the official v0.13.5 APK and a signing key of your own.

---

*The rest of this page is from the original project. Its downloads are the original game, without the mod.*

# Halo 3 PC Port

Native 64-bit port of **Halo 3** for Linux, Windows, and Android, compiled directly from C++ game source with a clean-room Xbox 360 SDK replacement, load-time retail `.map` conversion, and a Vulkan 1.3 renderer.

No proprietary game assets or Microsoft XDK files are included. Supply your own retail Xbox 360 Halo 3 disc as an ISO or extracted folder containing `default.xex` and `maps/`, plus an optional **Halo 3: ODST Disc 2** ISO for all 13 multiplayer DLC maps.

## Highlights

- **Platforms:** Linux x86-64 AppImage/Flatpak/tarball, Windows x86-64 installer/portable ZIP, Android ARM64 APK, and macOS Apple Silicon cross-build support.
- **Graphics:** Native Vulkan 1.3, render resolution up to 4K and ultrawide, draw distance, shadow resolution, anisotropic filtering, and HD Assets with 4K UI fonts, menu logos, and lobby map banners.
- **Dual shader packs:** Switch live in Settings or with `F10`.
  - **Performance Shaders:** Prebuilt performance shader pack bundled in releases for GPU water tessellation and integrated/mobile GPU compatibility.
  - **Original Shaders:** Ahead-of-time Xenos microcode translator in `port/tools/xenos_spirv` targeting SPIR-V ABI 5/6, built from your retail disc.
- **High frame rate:** 30, 60, 120, 144, 240 FPS, or uncapped rendering with bit-exact 30 Hz simulation and 240 Hz Saved Film determinism.
- **Controls and split-screen:** Raw mouse input, MCC Modern and Classic presets, full keyboard/mouse rebinding across gameplay, vehicles, Forge, Theater, and menus, plus 1-4 player local split-screen and controllers.
- **Multiplayer and media:** System Link over UDP, SlopBox Live, voice chat, Theater films/clips/screenshots, Bink video, and XMA2 audio.

## Install & Play

### RecompLauncher

Install **Halo 3 PC Port** in RecompLauncher. Open Easy Setup, select your retail Halo 3 ISO or extracted disc folder, optionally add your Halo 3: ODST Disc 2 ISO, select **Set Up**, then **Play**. Keep an extracted disc folder on disk.

### Linux

Download from the [releases page](https://github.com/summers-aaron/halo-3/releases) or run the user installer:

```bash
curl -fLO https://github.com/summers-aaron/halo-3/releases/latest/download/install-linux.sh && bash install-linux.sh
```

From a local checkout, run `bash port/packaging/install-linux.sh`.

| Flag | Effect |
|---|---|
| `--from-file ./Halo3-x86_64.AppImage` | Offline install |
| `--version TAG` | Install a specific release |
| `--uninstall` | Remove installation while keeping disc files, saves, profiles, shaders, and settings |

Other Linux packages:
- **AppImage:** `chmod +x Halo3-x86_64.AppImage && ./Halo3-x86_64.AppImage`, or prefix with `APPIMAGE_EXTRACT_AND_RUN=1` if FUSE is unavailable.
- **Flatpak:** `flatpak install --user ./Halo3-x86_64.flatpak`, then launch **Halo 3** from Applications.
- **Tarball:** Extract `Halo3-*-Linux-x86_64.tar.gz` and run the launcher inside.

### Windows

Download `Halo3-Setup.exe` or `Halo3-Windows-Portable.zip` from the [releases page](https://github.com/summers-aaron/halo-3/releases), run `Halo3.exe`, and point Easy Setup at your retail Halo 3 ISO or extracted disc folder.

### Android

Download `Halo3-Android-arm64.apk` from the [releases page](https://github.com/summers-aaron/halo-3/releases), install it, and import your retail disc in the setup screen.

## Configuration & Controls

Settings save automatically to `halo3.ini` under `~/.config/halo3/` on Linux, `%APPDATA%\Halo3\` on Windows, or beside the executable in portable mode. Open **Start Menu > Settings** in-game with `F1` in menus, `Esc` in play, or `Home` / `` ` `` for the Guide.

Common CLI flags (pass `--help` for all options):

| Flag | Description |
|---|---|
| `--iso PATH` / `--disc PATH` | Retail `.iso` or extracted disc directory (`HALO3_DISC`) |
| `--data PATH` | Saves, profiles, `dlc/`, and caches (`~/.local/share/halo3` or `%LOCALAPPDATA%\halo3`) |
| `--res WxH` | Render resolution |
| `--window-mode MODE` | `windowed`, `borderless`, or `fullscreen` |
| `--fps N` | Frame rate cap |
| `--players 1..4` / `--coop-4p` | Local split-screen and 4-player Campaign co-op |
| `--live URL` / `--lan` | Online server URL or System Link LAN |

## Building from Source

### Container Build

The pinned container build uses `podman` or `docker` with Debian 11 glibc 2.31, LLVM/Clang/LLD 22, MinGW-w64, Odin, AppImage, Flatpak, and NSIS:

```bash
# Playable 0-stub 64-bit binaries
HALO3_DISC=/path/to/halo3-disc ./port/build/container/build.sh linux      # build-pc/lin64/probe/halo3_probe
HALO3_DISC=/path/to/halo3-disc ./port/build/container/build.sh windows    # build-pc/win64/probe/halo3_probe.exe

# Release packages under build-pc/dist/
HALO3_DISC=/path/to/halo3-disc ./port/build/container/build.sh appimage
HALO3_DISC=/path/to/halo3-disc ./port/build/container/build.sh flatpak
HALO3_DISC=/path/to/halo3-disc ./port/build/container/build.sh windows-exe
HALO3_DISC=/path/to/halo3-disc ./port/build/container/build.sh windows-zip
HALO3_DISC=/path/to/halo3-disc ./port/build/container/build.sh release    # all desktop packages
```

Pass `CLEAN=1` for a fresh rebuild. Run Linux and Windows container builds sequentially, not concurrently.

### Native Build & Shader Packs

Native Linux builds require `clang`, `lld`, `cmake`, `ninja`, `odin`, `gawk`, Python 3.9+ with `Pillow` and `fontTools`, `inkscape`, and `mingw-w64` for Windows cross-builds:

```bash
# Linux 64-bit binary -> tmp/probe64/halo3_probe
cmake -S port/build -B build-pc/lin64 -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE=port/build/toolchains/x86_64-linux-gnu.cmake \
  -DHALO3_RETAIL_PE=/path/to/default.pe
ninja -C build-pc/lin64
bash port/app/link_linux.sh

# Windows 64-bit binary -> build-pc/win64/probe/halo3_probe.exe
cmake -S port/build -B build-pc/win64 -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE=port/build/toolchains/x86_64-windows-msvc.cmake \
  -DHALO3_RETAIL_PE=/path/to/default.pe
ninja -C build-pc/win64
bash port/app/link_windows.sh

# Shader pack from your retail disc
odin build port/tools/shaderpack -o:speed -out:build-pc/shaderpack
build-pc/shaderpack --xenos --xenos-abi 5 --all --executable /path/to/default.pe \
  --maps-dir /path/to/maps --out halo3_shaders_xenos.pack
```

Android and macOS cross-toolchains live in `port/build/toolchains/` with packaging scripts in `port/packaging/android/` and `port/packaging/macos/`.

## Repository Layout

| Path | Description |
|---|---|
| `source/` | Halo 3 Blam! engine and game C++ source (`.h` and `.cpp` organized by subsystem) |
| `third_party/` | Middleware and console libraries (`havok`, `bink`, `zlib`, `recastnavigation`, `xdk`) |
| `port/app/` | Playable 0-stub linkers, PC title features (mouse UI, high-Hz interpolation, bots, Guide, HD logos), and menu assets |
| `port/sdk/` | Clean-room Xbox 360 SDK replacement: Vulkan/Metal, audio, Bink, input, kernel, networking, VMX, XAM, XHV |
| `port/data/` | Load-time `.map` endian swapper, texture untiler/transcoder, and HD fonts |
| `port/shaders/` | Shader pack loader and Xenos SPIR-V ABI header |
| `port/build/` | CMake/Ninja build, cross-toolchains, stage-1 linker, retail PE symbol tables (`symbols/`), and container build script |
| `port/packaging/` | Desktop launchers, AppImage/Flatpak/NSIS packaging, Android APK, and macOS bundle scripts |
| `port/tools/` | Build and packaging tools: `shaderpack`, `xenos_spirv`, `xex2pe`, `xiso`, `extract-odst-dlc`, `stubgen`, `datagen`, `png2ico` |
| `recomplauncher.json` | RecompLauncher integration manifest |

## Origin

This codebase began as a 100% byte-matching decompilation of retail Xbox 360 **Halo 3** (`4D5307E6`, 17,945 functions across 1,095 translation units, 0 post-header byte differences against retail `default.pe`). Active development is now exclusively on the multi-platform native port.
