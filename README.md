# Simple Audiobook Player

A local-first, cross-platform audiobook player written in Kotlin Multiplatform,
inspired by *Voice Audiobook Player* by Paul Woitaschek. Linux is the first target.
See [AGENTS.md](AGENTS.md) for the full specification.

## Requirements

- JDK 21 or newer (Gradle uses a JDK 21 toolchain for compilation)
- Linux packages for playback (needed from the playback task onward):
  - Debian/Ubuntu: `sudo apt install libvlc-dev vlc-plugin-base`
  - Fedora: `sudo dnf install vlc-devel`

## Build

```bash
./gradlew check            # tests + ktlint + detekt in every module
./gradlew ktlintFormat     # auto-format sources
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
