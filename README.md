# Liquid Y1

**English** · [Español](README.es.md)

A launcher for the Innioasis Y1 with Apple-style navigation and Liquid Glass materials. It runs on the Y1's own Android 4.2, on top of the original software or Better-Y, and leaves them installed underneath.

<table>
<tr><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/home.png"><img src="docs/capturas/claro/home.png" width="260" alt="Home"></picture><br><sub>Home</sub></td><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/control-center.png"><img src="docs/capturas/claro/control-center.png" width="260" alt="Control Center"></picture><br><sub>Control Center</sub></td><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/now-playing.png"><img src="docs/capturas/now-playing.png" width="260" alt="Now Playing"></picture><br><sub>Now Playing</sub></td></tr>
<tr><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/apps.png"><img src="docs/capturas/claro/apps.png" width="260" alt="Apps"></picture><br><sub>Apps</sub></td><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/music.png"><img src="docs/capturas/claro/music.png" width="260" alt="Music"></picture><br><sub>Music</sub></td><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/menu.png"><img src="docs/capturas/claro/menu.png" width="260" alt="Hold the center: options"></picture><br><sub>Hold the center: options</sub></td></tr>
<tr><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/settings.png"><img src="docs/capturas/claro/settings.png" width="260" alt="Settings"></picture><br><sub>Settings</sub></td><td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/capturas/oscuro/walkthrough.png"><img src="docs/capturas/claro/walkthrough.png" width="260" alt="First start"></picture><br><sub>First start</sub></td></tr>
</table>

The screenshots follow your GitHub theme. Open a section below to see every screen in the other mode.

<details>
<summary>Light mode (Pearl wallpaper)</summary>

<table>
<tr><td align="center"><img src="docs/capturas/claro/home.png" width="260" alt="Home"><br><sub>Home</sub></td><td align="center"><img src="docs/capturas/claro/control-center.png" width="260" alt="Control Center"><br><sub>Control Center</sub></td><td align="center"><img src="docs/capturas/now-playing.png" width="260" alt="Now Playing"><br><sub>Now Playing</sub></td></tr>
<tr><td align="center"><img src="docs/capturas/claro/apps.png" width="260" alt="Apps"><br><sub>Apps</sub></td><td align="center"><img src="docs/capturas/claro/music.png" width="260" alt="Music"><br><sub>Music</sub></td><td align="center"><img src="docs/capturas/claro/menu.png" width="260" alt="Hold the center: options"><br><sub>Hold the center: options</sub></td></tr>
<tr><td align="center"><img src="docs/capturas/claro/settings.png" width="260" alt="Settings"><br><sub>Settings</sub></td><td align="center"><img src="docs/capturas/claro/walkthrough.png" width="260" alt="First start"><br><sub>First start</sub></td></tr>
</table>

</details>

<details>
<summary>Dark mode (Onyx wallpaper)</summary>

<table>
<tr><td align="center"><img src="docs/capturas/oscuro/home.png" width="260" alt="Home"><br><sub>Home</sub></td><td align="center"><img src="docs/capturas/oscuro/control-center.png" width="260" alt="Control Center"><br><sub>Control Center</sub></td><td align="center"><img src="docs/capturas/now-playing.png" width="260" alt="Now Playing"><br><sub>Now Playing</sub></td></tr>
<tr><td align="center"><img src="docs/capturas/oscuro/apps.png" width="260" alt="Apps"><br><sub>Apps</sub></td><td align="center"><img src="docs/capturas/oscuro/music.png" width="260" alt="Music"><br><sub>Music</sub></td><td align="center"><img src="docs/capturas/oscuro/menu.png" width="260" alt="Hold the center: options"><br><sub>Hold the center: options</sub></td></tr>
<tr><td align="center"><img src="docs/capturas/oscuro/settings.png" width="260" alt="Settings"><br><sub>Settings</sub></td><td align="center"><img src="docs/capturas/oscuro/walkthrough.png" width="260" alt="First start"><br><sub>First start</sub></td></tr>
</table>

</details>

## What it does

- Home has seven rows that never move, so you can use it without looking. The right side shows a live preview of the selected row.
- Control Center opens when you turn the wheel up three clicks on the first row of Home. It holds the lock, flashlight, sleep timer, brightness, Bluetooth, sound and the song that is playing.
- Now Playing shows the artwork, the track, album and position in the queue. The wheel changes the volume. Hold the center button for Like, Shuffle, Lyrics (`.lrc`) and Repeat.
- The audio engine decodes and equalizes in 64 bits. Sound profiles can follow each song's genre (Auto), or you can pick one.
- The glass adapts to the wallpaper. Over light areas it turns light with dark text; over dark areas it stays smoked with light text.
- The original software is always there. Hold ↩ for five seconds to switch to it (or to Rockbox), and again to come back.
- First start opens a short walkthrough: language, controls, the Control Center and how to add music.
- English and Spanish.

## Controls

The Y1 has a wheel, a center button, ↩ (back), ⏮, ⏭ and ⏯. A short press acts on release; a hold starts at 0.4 s.

| Button | Press | Hold |
| --- | --- | --- |
| Wheel | Moves through lists. In Now Playing, changes the volume. | |
| Center | Selects. Wakes the screen when it is off. | Release after 0.4 s: options for the current screen (⋯ menu). 2 s: turns the screen off; the music keeps playing. 5 s: shuts the Y1 down. |
| ↩ | Goes back one screen. | Goes straight to Home. 5 s: switches to the original software (or Rockbox); hold 5 s there to come back. |
| ⏮ ⏭ | Previous or next song. In lists sorted by name, jumps to the previous or next letter. | Rewinds or fast-forwards 5 s at a time. |
| ⏯ | Plays or pauses. | Opens Now Playing; hold again to go back to where you were. |
| Volume | Changes the volume, also with the screen off. | |

Gestures and screens:

- To open the Control Center, turn the wheel up three clicks on the first row of any list.
- In Now Playing, the center shows Like, Shuffle, Lyrics and Repeat. The wheel picks one, the center applies it and ↩ closes the row.
- In the Control Center, the wheel moves between buttons and the center acts. Brightness and Sound open a sheet you adjust with the wheel.
- Lock buttons, in the ⋯ menu, makes every button do nothing until you hold ↩. Holding the center still turns the screen off.
- With the screen off, ⏮ ⏭ ⏯ and volume still work.

## Your own wallpapers

1. Connect the Y1 to your computer and open its card.
2. Create the folder `Liquid/Wallpapers` (it may already exist).
3. Copy your images there as PNG or JPG. Any size works: Liquid crops them to 4:3 from the center and scales them to the 480 × 360 screen.
4. On the Y1, go to Settings → Display → Wallpaper. Your images appear at the end of the list, named after their file, with a preview. Press the center to use one.

The glass and text adapt to each image on their own. To remove a wallpaper, delete its file.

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

```mermaid
flowchart TD
    A["Android 4.2"] --> I{"Inicio"}
    I -->|by default| L["LiquidActivity<br/>draws every screen"]
    I -->|"↩ held 5 s"| S["Original software<br/>Better-Y · Rockbox"]
    B["Wheel and buttons"] --> K["KeyRouter<br/>physical scan codes"] --> L
    L --> M["Audio engine<br/>64-bit EQ"] --> H["Headphones"]
    S -. "stock screen left open" .-> G["Atajo<br/>checks every 0.5 s"] -.-> L
```

- Inicio is the home screen Android opens. It draws nothing: it opens Liquid, or the launcher you switched to.
- LiquidActivity draws every screen by hand at 480 × 360.
- KeyRouter reads buttons by their physical scan code, because each launcher loads a different key map.
- Atajo brings you back to Liquid when a stock screen (the radio, for example) leaves you in the original launcher.

## Credits

- [Better-Y](https://github.com/Leska1337/better-Y) by Leska1337 and [Rockbox for the Y1](https://github.com/rockbox-y1/rockbox), which Liquid runs alongside.
- [y1-community](https://github.com/y1-community) for Updater CE and the original software archive.
- [Inter](https://github.com/rsms/inter), under the SIL Open Font License 1.1.
- The Pearl and Onyx wallpapers were generated with AI for this project.

## License

The code is under the [MIT license](LICENSE). The Inter font keeps its own license, in `fotos/componentes/tipografia/`.

Liquid Y1 is an independent project, not affiliated with, endorsed by or sponsored by Apple Inc. or Innioasis. Apple, iPod and iOS are trademarks of Apple Inc. "Liquid Glass" is the name of Apple's design language; this project takes inspiration from it and contains no Apple code, fonts, icons or images.
