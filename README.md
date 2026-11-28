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
./gradlew ktlintFormat     # auto-format sources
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
| `core:sync` | Sync engine and backend interface |
| `sync-file` | File-based sync backend (v1) |
| `sync-server-client` | Server sync backend (v2, stubbed) |

Shared build configuration lives in `build-logic/` (`sap.kmp-module` convention plugin).
Dependency versions are in `gradle/libs.versions.toml`.

## Running

On first launch the app asks for your audiobook folder; each sub-folder holding audio files is
one book. Settings are stored in `~/.config/simple-audiobook-player/settings.json` and the
library database in `~/.local/share/simple-audiobook-player/`. Books are played through VLC; your position is saved
while you listen.
