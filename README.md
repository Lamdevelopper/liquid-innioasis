# Liquid Y1

**English** · [Español](README.es.md)

A launcher for the Innioasis Y1 with Apple-style navigation and Liquid Glass materials. It runs on the Y1's own Android 4.2, on top of the original software or Better-Y, and leaves them installed underneath.

| | | |
| --- | --- | --- |
| ![Home](docs/capturas/home.png) | ![Control Center](docs/capturas/control-center.png) | ![Now Playing](docs/capturas/now-playing.png) |
| Home | Control Center | Now Playing |
| ![Apps](docs/capturas/apps.png) | ![Music](docs/capturas/music.png) | ![Control Center on a dark wallpaper](docs/capturas/control-center-dark.png) |
| Apps | Music | Control Center, dark wallpaper |

## What it does

- Home has seven rows that never move, so you can use it without looking. The right side shows a live preview of the selected row.
- Control Center opens when you turn the wheel up three clicks on the first row of Home. It holds the lock, flashlight, sleep timer, brightness, Bluetooth, sound and the song that is playing.
- Now Playing shows the artwork, the track, album and position in the queue. The wheel changes the volume. Hold the center button for Like, Shuffle, Lyrics (`.lrc`) and Repeat.
- The audio engine decodes and equalizes in 64 bits. Sound profiles can follow each song's genre (Auto), or you can pick one.
- The glass adapts to the wallpaper. Over light areas it turns light with dark text; over dark areas it stays smoked with light text.
- The original software is always there. Hold ↩ for five seconds to switch to it (or to Rockbox), and again to come back.
- First start opens a short walkthrough: language, controls, the Control Center and how to add music.
- English and Spanish.

## Install

Liquid Y1 will be listed in [Updater CE](https://github.com/y1-community/updater-ce-neo) as a clean install. The listing is not live yet.

Until then, install the APK with adb on a Y1 running the original software or Better-Y:

```sh
adb install -r LiquidY1.apk
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

In the chooser, pick **Liquid Y1** and then **Always**.

## Build

You need JDK 17 and the Android SDK.

```sh
cd firmware/android
./gradlew assembleDebug
```

The APK ends up in `firmware/android/app/build/outputs/apk/debug/`. Wallpapers come from `fotos/fondos-ia/`; two more (Liquid and Liquid light) are drawn in code.

`firmware/rom/` builds the `rom.zip` that Updater CE installs: it puts the APK into the system image of the original software or Better-Y. GitHub Actions runs it when a `v*` tag is pushed. The details are in [firmware/rom/README.md](firmware/rom/README.md) (Spanish).

## How it works

![How Liquid Y1 works](docs/blueprint/liquid-y1.png)

1. Android 4.2 starts and looks for the home screen.
2. The original software (or Better-Y and Rockbox) stays installed as the base and the way back.
3. Inicio is the home screen Android picks. It draws nothing and opens Liquid or the launcher you chose.
4. LiquidActivity draws every screen by hand at 480 × 360.
5. KeyRouter reads each button by its physical scan code, because every launcher loads a different key map.
6. The audio engine processes the music on its way to the headphones.
7. Atajo checks every half second what is on screen. If a stock screen (the radio, for example) left you in the original launcher, it brings you back to Liquid.

## Credits

- [Better-Y](https://github.com/Leska1337/better-Y) by Leska1337 and [Rockbox for the Y1](https://github.com/rockbox-y1/rockbox), which Liquid runs alongside.
- [y1-community](https://github.com/y1-community) for Updater CE and the original software archive.
- [Inter](https://github.com/rsms/inter), under the SIL Open Font License 1.1.
- The Pearl and Onyx wallpapers were generated with AI for this project.

## License

The code is under the [MIT license](LICENSE). The Inter font keeps its own license, in `fotos/componentes/tipografia/`.

Liquid Y1 is not affiliated with Apple or Innioasis.
