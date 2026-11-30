# Simple Audiobook Player

A local-first audiobook player for the desktop, written in Kotlin Multiplatform and inspired by
*Voice Audiobook Player* by Paul Woitaschek. Linux is the first target. It plays your own audio
files, remembers where you stopped in every book, and needs no account: no ads, no telemetry,
nothing leaves your machine unless you choose to sync through a folder of your own.

![Simple Audiobook Player: chapters, the player and the book shelves side by side](docs/images/main-light.png)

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

Build the package from source (there are no prebuilt downloads yet; you need JDK 21 or newer):

```bash
./gradlew :composeApp:packageDeb
```

Then install it. This also installs LibVLC (`libvlc5` and `vlc-plugin-base`), which plays the
audio:

```bash
sudo apt install ./composeApp/build/compose/binaries/main/deb/simple-audiobook-player_0.1.0_amd64.deb
```

"Simple Audiobook Player" now appears in your Audio menu; the program itself is under
`/opt/simple-audiobook-player`. To remove it:

```bash
sudo apt remove simple-audiobook-player
```

The package is built for the machine it is made on (Linux x86-64). Your settings and library
database stay in your home folder when you uninstall.

Not on Debian or Ubuntu? Run it from source (below), after installing LibVLC 3 (Fedora:
`sudo dnf install vlc-devel`).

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

**Where things are stored.** Settings: `~/.config/simple-audiobook-player/settings.json`. The
library database, covers and waveforms: `~/.local/share/simple-audiobook-player/`.

## Sync

Sync is optional and never needs an account. In Settings, turn on "Shared folder" and choose a
folder that your file-sync tool carries; use the same folder on each computer. Listening
positions, bookmarks and the appearance and playback settings are kept the same on all of them.
If two computers are used at the same time, the further position wins, so you are never rewound.

Audio files and covers are not copied. Book titles and folder names are written to the folder in
plain text, so anyone who can read the folder can read them. How it works, and its limits, are in
[SYNC.md](SYNC.md).

## Build from source

Requirements: JDK 21 or newer (Gradle uses a JDK 21 toolchain for compilation) and LibVLC 3,
which the app needs to play (it shows an install hint if it is missing):

- Debian/Ubuntu: `sudo apt install libvlc-dev vlc-plugin-base`
- Fedora: `sudo dnf install vlc-devel`

```bash
./gradlew :composeApp:run      # start the desktop app
./gradlew check                # tests + ktlint + detekt in every module
./gradlew ktlintFormat         # auto-format sources
./gradlew :composeApp:packageDeb
```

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
| `packaging` | Icons, desktop entry, `.deb` and AppImage inputs |

Shared build configuration lives in `build-logic/` (`sap.kmp-module` convention plugin).
Dependency versions are in `gradle/libs.versions.toml`.

## More documentation

- [AGENTS.md](AGENTS.md): the full specification, tech stack and rules for working in this repo
- [ARCHITECTURE.md](ARCHITECTURE.md): how each part works
- [SYNC.md](SYNC.md): the sync protocol, merge rules and limits

## License

MIT; see [LICENSE](LICENSE).
