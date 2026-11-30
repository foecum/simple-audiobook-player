# Simple Audiobook Player

A local-first, cross-platform audiobook player written in Kotlin Multiplatform,
inspired by *Voice Audiobook Player* by Paul Woitaschek. Linux is the first target.
See [AGENTS.md](AGENTS.md) for the full specification.

## Requirements

- JDK 21 or newer (Gradle uses a JDK 21 toolchain for compilation)
- LibVLC 3 (required to play; the app shows an install hint if it is missing):
  - Debian/Ubuntu: `sudo apt install libvlc-dev vlc-plugin-base`
  - Fedora: `sudo dnf install vlc-devel`

## Build

```bash
./gradlew check            # tests + ktlint + detekt in every module
`./gradlew ktlintFormat`     # auto-format sources
./gradlew :composeApp:run  # start the desktop app
```

## Modules

| Module | Purpose |
|---|---|
| `composeApp` | Compose Multiplatform desktop UI |
| `core:model` | Domain types |
| `core:database` | SQLDelight schema and queries |
| `core:playback` | Player interface and state machine |
| `core:library` | Folder scanner and metadata extraction |
| `core:sync` | Sync engine, merge rules and backend interface (see SYNC.md) |
| `sync-file` | File-based sync backend (v1) |
| `sync-server-client` | Server sync backend (v2, stubbed) |

Shared build configuration lives in `build-logic/` (`sap.kmp-module` convention plugin).
Dependency versions are in `gradle/libs.versions.toml`.

## Running

On first launch the app asks for your audiobook folder; each sub-folder holding audio files is
one book. Settings are stored in `~/.config/simple-audiobook-player/settings.json` and the
library database in `~/.local/share/simple-audiobook-player/`. Books are played through VLC; your position is saved
while you listen.

The window adapts to its width: wide windows show chapters, the player and your books side by
side; narrower ones fold the chapters under the player, and narrow ones show one page at a time.
Click the cover of the playing book for a full-window player. Covers come from the book folder,
from the audio files' tags, or from an image you choose (Art button); nothing is downloaded and
nothing leaves your machine. Pick Light, Dark or System and an accent colour in Settings.

Playback speed (0.5× to 3×) is remembered per book. The Audio menu adds a volume boost (up to +6 dB;
loud audio can distort) and "Skip long silences", which jumps over pauses of three seconds or
longer using the book's waveform: it is best effort, and does nothing until the waveform is
ready (a few seconds the first time a book is opened).

Settings (the gear at the bottom right) hold every setting, in sections that say whether they are
shared with your other devices or belong to this device only. Shared: appearance (mode, accent,
cover tint) and playback (default speed, volume boost, rewind on resume and how long a pause
triggers it, skipping silences, pausing at chapter ends, with a button to reset them). This device
only: the library folder and how books are shown, the sync folder, and the device id (read-only).
The app opens on the book you listened to last, paused where you left it.

Sync is optional. In Settings, turn on "Shared folder" and choose a folder that Dropbox,
Nextcloud, Syncthing or a USB stick carries; use the same folder on each device. Your listening
positions, bookmarks and the appearance/playback settings are kept the same on all of them.
Audio files and covers are not copied, and book titles and folder names are written to the folder
in plain text. See [SYNC.md](SYNC.md).
