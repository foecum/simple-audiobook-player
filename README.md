# Simple Audiobook Player

A local-first audiobook player for the desktop, written in Kotlin Multiplatform and inspired by
*Voice Audiobook Player* by Paul Woitaschek. Linux is the first target (Windows and macOS can be [built from source](#build-from-source)). It plays your own audio
files, remembers where you stopped in every book, and needs no account: no ads, no telemetry,
nothing leaves your machine unless you choose to sync through a folder of your own.

![Simple Audiobook Player: chapters, the player and the book shelves side by side](docs/images/main-light.png)

**Debian and Ubuntu:** [install from the APT repository](#option-1-from-the-apt-repository-recommended)
to get updates with `apt upgrade`, or
[download the .deb](https://github.com/foecum/simple-audiobook-player/releases/latest).

## Features

- **Picks up where you left off.** Your position is saved while you listen, and the app opens on
  the book you listened to last, paused at that spot. After a long pause it steps back a few
  seconds so you hear the last sentence again (both amounts are yours to set).
- **Chapters.** Chapters embedded in M4B files are read through VLC; in a book made of many
  MP3s every file is a chapter. Jump between chapters, or pause at the end of each one.
- **Bookmarks, sleep timer, speed.** Bookmark the moment you click; the sleep timer fades out
  before it pauses; speed runs from 0.5× to 3× and is remembered per book.
- **Audio extras.** A volume boost of up to +6 dB for quiet recordings, and a best-effort
  "skip long silences".
- **A waveform** of the whole book under the seek bar, computed in the background.
- **Books in shelves.** In progress, New and Completed (tabs: All, In progress, New, Done), with search, and thumbnails or a
  list. A folder watcher picks up books you add while the app is open.
- **Covers from your files only.** From the book folder, from the audio tags, or from an image you
  pick. Nothing is downloaded.
- **Looks.** Light, Dark or Match system, six accent colours, and an optional tint of the window
  from the cover. The window adapts from a three-pane desktop layout down to a phone-width column.
- **Optional sync.** Keep positions, bookmarks and settings the same on several computers through
  any folder a file-sync tool carries (Dropbox, Nextcloud, Syncthing, a USB stick).

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/images/main-dark.png" alt="Dark theme with a teal accent"></td>
    <td width="50%"><img src="docs/images/immersive.png" alt="The full-window player"></td>
  </tr>
  <tr>
    <td align="center">Dark, teal accent</td>
    <td align="center">The full-window player: click the cover</td>
  </tr>
  <tr>
    <td><img src="docs/images/narrow-library.png" alt="Narrow window: one page at a time" width="260"></td>
    <td><img src="docs/images/settings.png" alt="The settings page" width="260"></td>
  </tr>
  <tr>
    <td align="center">A narrow window shows one page at a time</td>
    <td align="center">Settings: shared and this-device-only sections</td>
  </tr>
</table>

The pictures show a made-up library and are produced from the real interface (see
[Screenshots](#regenerating-the-screenshots) below).

## Install (Debian and Ubuntu)

For **Debian 13 (trixie) or newer, and Ubuntu 24.04 or newer**, on x86-64. Older releases (Debian
12, Ubuntu 22.04) are not supported by the package yet; [build from source](#build-from-source)
there.

### Option 1: from the APT repository (recommended)

Add the repository once; after that, new versions arrive with your normal system updates
(`sudo apt update && sudo apt upgrade`).

```bash
sudo install -d -m 0755 /etc/apt/keyrings
wget -qO- https://foecum.github.io/simple-audiobook-player/simple-audiobook-player.asc | sudo tee /etc/apt/keyrings/simple-audiobook-player.asc > /dev/null
echo "deb [arch=amd64 signed-by=/etc/apt/keyrings/simple-audiobook-player.asc] https://foecum.github.io/simple-audiobook-player stable main" | sudo tee /etc/apt/sources.list.d/simple-audiobook-player.list
sudo apt update
sudo apt install simple-audiobook-player
```

The key only lets apt check that packages really come from this project. The repository keeps the
three newest versions.

### Option 2: download the `.deb`

Download the latest `.deb` from the
[Releases page](https://github.com/foecum/simple-audiobook-player/releases/latest), or from a
terminal, and install it:

```bash
cd /tmp && wget https://github.com/foecum/simple-audiobook-player/releases/download/v0.1.1/simple-audiobook-player_0.1.1_amd64.deb
sudo apt install /tmp/simple-audiobook-player_0.1.1_amd64.deb
```

Downloading to `/tmp` avoids apt's harmless notice that the file "couldn't be accessed by user
'_apt'", which appears for files in your home folder. To update this way, install the newer
`.deb` the same way; it replaces the old version and keeps your library and settings.

### Either way

Both install LibVLC (`libvlc5` and `vlc-plugin-base`), which plays the audio. "Simple Audiobook
Player" appears in your Audio menu; the program itself is under `/opt/simple-audiobook-player`.
To **remove** it:

```bash
sudo apt remove simple-audiobook-player
```

Your settings and library database stay in your home folder when you uninstall. To also stop
using the repository, delete `/etc/apt/sources.list.d/simple-audiobook-player.list` and
`/etc/apt/keyrings/simple-audiobook-player.asc`.

Another distribution, or want to change the code? See [Build from source](#build-from-source).

## Using it

**Your books.** On first launch the app asks for your audiobook folder. Each sub-folder that holds
audio files is one book (a single M4B, or many MP3s played in natural order, so `2.mp3` comes before `10.mp3`). Add or remove
books while the app is open and the shelves follow.

**Listening.** Click a book to open it. The player shows the cover, the chapter, the whole-book
waveform and the transport controls. The strip along the bottom holds speed, the sleep timer, the
Audio menu (volume boost, skip long silences), Bookmark, Art (choose a cover) and Settings. Click
the cover for the full-window player; Escape or Back returns.

**Skipping silences** jumps over pauses of three seconds or longer using the book's waveform. It
is best effort and does nothing until the waveform is ready, a few seconds the first time a book
is opened.

**Settings** (the gear at the bottom right) hold every setting, in sections that say whether they
are shared with your other devices or belong to this device only:

| Section | Shared? | Holds |
|---|---|---|
| Library | This device only | Audiobook folder, thumbnails or list |
| Appearance | Shared | Mode, accent colour, cover tint |
| Playback | Shared | Default speed, volume boost, rewind on resume and how long a pause triggers it, skip silences, pause at chapter ends, reset |
| Sync | This device only | Off or shared folder, "Sync now", status |
| This device | This device only | The device id (read-only) |

**Where things are stored.**

| System | Settings | Library database, covers, waveforms |
|---|---|---|
| Linux | `~/.config/simple-audiobook-player/` | `~/.local/share/simple-audiobook-player/` |
| macOS | `~/Library/Application Support/simple-audiobook-player/` | the same folder |
| Windows | `%APPDATA%\simple-audiobook-player\` | `%LOCALAPPDATA%\simple-audiobook-player\` |

## Sync

Sync is optional and never needs an account. In Settings, turn on "Shared folder" and choose a
folder that your file-sync tool carries; use the same folder on each computer. Listening
positions, bookmarks and the appearance and playback settings are kept the same on all of them.
If two computers are used at the same time, the further position wins, so you are never rewound.

Audio files and covers are not copied. Book titles and folder names are written to the folder in
plain text, so anyone who can read the folder can read them. How it works, and its limits, are in
[SYNC.md](SYNC.md).

## Build from source

You only need this to run the latest code, change it, or build a package for Windows or macOS.
To just use the app on Debian or Ubuntu, [install the release](#install-debian-and-ubuntu) instead.

> **Platform status.** Linux is where the app is developed and tested. The Windows and macOS
> builds are set up in the project but have not been run by the maintainer yet, so expect rough
> edges there and please report them as issues.

### Requirements

| You need | Linux (Debian/Ubuntu) | Windows 10/11 | macOS |
|---|---|---|---|
| **JDK 21** | `sudo apt install openjdk-21-jdk` | `winget install EclipseAdoptium.Temurin.21.JDK` | `brew install --cask temurin@21` |
| **VLC 3**, which plays the audio | `sudo apt install libvlc-dev vlc-plugin-base` | `winget install VideoLAN.VLC` or the installer from [videolan.org](https://www.videolan.org/vlc/) | `brew install --cask vlc` or the disk image from [videolan.org](https://www.videolan.org/vlc/) |
| **Git**, to get the code | `sudo apt install git` | `winget install Git.Git` | `xcode-select --install` |

Good to know:

- **The JDK must be version 21.** Gradle compiles with a JDK 21 toolchain and does not download
  one for you, so a newer JDK alone is not enough. Check with `java -version`; if several JDKs
  are installed, Gradle finds the 21 one by itself.
- **Gradle needs no install.** The project's wrapper (`gradlew`, `gradlew.bat`) fetches it on the
  first run, together with all libraries, so the first build needs an internet connection and
  takes a few minutes.
- **VLC must be version 3.0.x**; VLC 4 is not supported yet. It must match your JDK's CPU type:
  64-bit on Windows, and on a Mac with Apple silicon the Apple silicon build of VLC with an
  `aarch64` JDK (an Intel VLC with an Intel JDK also works).
- **Other Linux distributions:** Fedora `sudo dnf install java-21-openjdk-devel vlc-devel`, Arch
  `sudo pacman -S jdk21-openjdk vlc`, openSUSE `sudo zypper install java-21-openjdk-devel vlc`.
  If VLC is missing when the app starts, it shows a window with the command for your system.

### Get the code and run it

```bash
git clone https://github.com/foecum/simple-audiobook-player.git
cd simple-audiobook-player
```

Then start the app:

| System | Command |
|---|---|
| Linux, macOS | `./gradlew :composeApp:run` |
| Windows (PowerShell or Command Prompt) | `.\gradlew.bat :composeApp:run` |

Run the tests and code checks (ktlint and detekt) with `./gradlew check`
(`.\gradlew.bat check` on Windows); `./gradlew ktlintFormat` fixes formatting.

### Build an installable package

A package can only be built on the system it is for, with these extra tools:

| System | Command | Extra tools | Result |
|---|---|---|---|
| Linux | `./gradlew :composeApp:packageDeb` | `dpkg-deb` (part of `dpkg`, already there on Debian and Ubuntu) | `composeApp/build/compose/binaries/main/deb/*.deb` |
| Windows | `.\gradlew.bat :composeApp:packageMsi` | [WiX Toolset 3](https://wixtoolset.org/) on the `PATH` | `composeApp\build\compose\binaries\main\msi\*.msi` |
| macOS | `./gradlew :composeApp:packageDmg` | Xcode command line tools (`xcode-select --install`) | `composeApp/build/compose/binaries/main/dmg/*.dmg` |

All of them need VLC installed on the machine that runs the app; the packages do not bundle it
(on Debian the `.deb` installs it for you). The Windows and macOS packages are not signed, so
Windows SmartScreen or macOS Gatekeeper will warn on first start (on a Mac: right-click the app,
then Open). The macOS package carries version `1.0.1` (for 0.1.1) because macOS does not accept a version
starting with 0.

### Regenerating the screenshots

The pictures in `docs/images` come from the real UI with a made-up library and are not rewritten
by `check`. After changing how the app looks:

```bash
SAP_SCREENSHOTS=1 ./gradlew :composeApp:jvmTest --tests '*ScreenshotGenerator*'
```

## Project layout

| Module | Purpose |
|---|---|
| `composeApp` | Compose Multiplatform desktop UI |
| `core:model` | Domain types |
| `core:database` | SQLDelight schema and queries |
| `core:playback` | Player interface and state machine (VLC through vlcj) |
| `core:library` | Folder scanner, metadata extraction, folder watching |
| `core:sync` | Sync engine, merge rules and backend interface |
| `sync-file` | Folder-based sync backend (v1) |
| `sync-server-client` | Server sync backend (v2, stubbed) |
| `packaging` | Icons (PNG, `.ico`, `.icns`), desktop entry, `.deb`, AppImage and APT repository inputs |

Shared build configuration lives in `build-logic/` (`sap.kmp-module` convention plugin).
Dependency versions are in `gradle/libs.versions.toml`.

## More documentation

- [AGENTS.md](AGENTS.md): the full specification, tech stack and rules for working in this repo
- [ARCHITECTURE.md](ARCHITECTURE.md): how each part works
- [SYNC.md](SYNC.md): the sync protocol, merge rules and limits

## License

MIT; see [LICENSE](LICENSE).
