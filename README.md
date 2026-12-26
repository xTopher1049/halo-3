# Halo3 - Topher's Mod

An **Android** mod of [summers-aaron's Halo 3 port](https://github.com/summers-aaron/halo-3), made to be played with a **controller**. It adds aiming down sights, sprint, recoil, louder and more realistic gunfire, a better flashlight, and more control over how the game feels. Nearly all of it can be changed or turned off in the in-game settings.

It is built on the official Android v0.13.5 app, and installs next to it. The mod is for Android only. No game files are included: you need your own Halo 3 disc, as with the original.

This is an unofficial fan project. All credit for the port itself goes to the [original project](https://github.com/summers-aaron/halo-3). Its page covers everything about the port itself.

![Raising the Assault Rifle to aim down its sights, and firing a burst](port/packaging/android/custom/images/aim-down-sights.gif)

## Download

Get the APK from the [releases page](https://github.com/xTopher1049/Halo3-TophersMod/releases/latest) and install it on your Android device. That is all you need besides your own Halo 3 disc; the setup screen imports it. When there is a newer version, the main menu asks whether to install it; the launcher can too.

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

![Sprinting through the jungle with the gun lowered](port/packaging/android/custom/images/sprint.gif)

- **Sprint:** click the left stick while running for 35% more speed. The gun drops, the view widens and moves with each step, footsteps get louder, and your gear rattles: loose ammo, a holstered pistol or a bit of metal, at random.
- **Stick dead zones:** left and right, 0 to 50% in steps of 1%.
- **Aim style:** Halo 3, or one that turns, sticks and bends bullets the way Halo CE does.
- **Assault Rifle single shots:** a short pause after the first bullet makes it easier to fire just one.

### Graphics

![The rifle's spotlight coming on in the dark](port/packaging/android/custom/images/flashlight.gif)

- **Field of view:** 60 to 120.
- **Weapon size:** the same at any field of view, or scaled with it.
- **Realistic flashlight:** tap for a warm 3700 K helmet light, hold for a spotlight on the Assault Rifle or Shotgun. The spotlight dims in bright places.

### Sound
- **Louder guns:** 1x to 10x for everyone's guns, and for your reloading and handling. Your own are 40% louder than other people's.
- **Distant gun effect:** other people's gunfire gets duller and echoes with distance, starting at 15 m.
- **Spiker:** 30% louder.
- **Volume settings:** separate ones for music, dialogue and footsteps, 0 to 200%.

### Menus and launcher
- Exit Game in the main menu, and "Really exit?" on B or Back.
- Yes is highlighted first for End Game and Save and Quit.
- Settings pages show 10 rows instead of 7.
- Updates come from this repository.
- Skip the intro videos, or go straight into the game past the launcher.

### Playing together
Everyone should run this same version and use the same Aim Style.

## Building it yourself

Only for those who want to change the mod; to play, use the download above. The source and the steps are in [`port/packaging/android/custom`](port/packaging/android/custom/README.md).
