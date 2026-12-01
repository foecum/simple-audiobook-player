# AGENTS.md — Simple Audiobook Player (Kotlin Multiplatform Audiobook Player)

This file is the single source of truth for any AI coding agent (DeepSeek Harness,
Claude Code, Cursor, Aider, etc.) working on this repository. Read it fully before
writing any code. Ambiguity in this file is a bug in this file — flag it, don't guess.

---

## 1. Project Summary

**Simple Audiobook Player** is a cross-platform, local-first audiobook player inspired by the
Android app *Voice Audiobook Player* by Paul Woitaschek. Linux is the primary target
platform for the first release; macOS and Windows follow. Mobile targets are out of
scope for v1 but the shared code layer must not preclude them later.

Core principles:

- **Local-first.** The app works fully offline. Sync is an optional enhancement.
- **No accounts required to listen.** A user can use the app forever without syncing.
- **Sync is pluggable.** The app must not depend on any single sync provider.
- **Listening experience first.** Position memory, sleep timer, speed control,
  bookmarks, auto-rewind, chapter navigation.
- **No ads, no telemetry, no DRM circumvention.**

---

## 2. Tech Stack (locked — do not change without updating this file)

| Concern              | Choice                                                           |
|----------------------|------------------------------------------------------------------|
| Language             | Kotlin 2.x                                                       |
| UI                   | Compose Multiplatform (JetBrains)                                |
| Local database       | SQLDelight 2.x (SQLite driver)                                   |
| Audio playback       | VLCJ (Java binding for LibVLC) — required for M4B chapters       |
| Metadata / covers    | `jaudiotagger` for tags; VLC parses chapters                     |
| File watching        | `java.nio.file.WatchService` (JDK built-in)                      |
| Dependency injection | Koin                                                             |
| Async                | Kotlin Coroutines + Flow                                         |
| Serialization        | kotlinx-serialization (JSON)                                     |
| Config storage       | kotlinx-serialization to a JSON file in platform config dir      |
| HTTP client          | Ktor Client (for the optional server sync backend)               |
| Logging              | Napier (common), SLF4J + Logback (JVM)                           |
| Testing              | kotlin.test + kotlinx-coroutines-test + JUnit5 + Turbine (Flow) + Ktor MockEngine          |
| Build                | Gradle (Kotlin DSL) with version catalogs                        |
| Packaging (Linux)    | `packageDeb` + `packageAppImageFile` (Compose Desktop + appimagetool) |

Rationale for VLCJ: LibVLC is the only mainstream backend that reliably exposes M4B
chapter markers on Linux, macOS, and Windows with the same API. Do not substitute
JavaFX Media, GStreamer, or a pure-Kotlin audio library unless you update this section
with a written justification and a chapter-navigation fallback plan.

### Required system packages (Linux)

```
libvlc-dev, vlc-plugin-base  (Debian/Ubuntu)
vlc-devel                    (Fedora)
```

The app must detect a missing LibVLC at startup and show a clear, actionable error
dialog with the install command for the user's distro. Never crash silently.

---

## 3. Repository Layout (target)

```
simple-audiobook-player/
├── AGENTS.md
├── README.md
├── ARCHITECTURE.md
├── SYNC.md                         # sync protocol + backend contract
├── gradle/
│   └── libs.versions.toml
├── settings.gradle.kts
├── build.gradle.kts
├── composeApp/                     # Compose Multiplatform application
│   ├── build.gradle.kts
│   └── src/
│       ├── commonMain/kotlin/sap/desktop/
│       │   ├── App.kt
│       │   ├── di/
│       │   ├── ui/
│       │   │   ├── main/           # responsive layout, panes, immersive player
│       │   │   ├── books/          # shelves, search, tiles and rows
│       │   │   ├── library/        # library view model
│       │   │   ├── player/         # transport, chapters, bookmarks, sleep timer
│       │   │   ├── art/            # art store interface, image helpers
│       │   │   ├── theme/          # palettes, theme
│       │   │   ├── logo/           # the app logo, drawn in code
│       │   │   └── settings/       # the settings page
│       │   └── platform/           # interfaces (ConfigStore, FolderPicker, ...)
│       ├── jvmMain/kotlin/sap/desktop/
│       │   ├── Main.kt             # desktop entry point
│       │   └── platform/           # JVM implementations (VLCJ, paths, config)
│       └── commonTest/kotlin/sap/desktop/
├── build-logic/                    # convention plugin `sap.kmp-module` (ktlint, detekt)
├── config/detekt/detekt.yml
├── core/                           # pure Kotlin business logic (no UI)
│   ├── model/                      # Book, Chapter, Bookmark, Settings
│   ├── database/                   # SQLDelight schema + queries
│   ├── playback/                   # Player interface + state machine
│   ├── library/                    # scanner, metadata extraction
│   └── sync/                       # sync engine + backend interface
├── sync-file/                      # file-based sync backend (v1)
├── sync-server-client/             # Ktor client backend (v2, stubbed)
├── packaging/
│   ├── icons/                      # logo as SVG and PNG (16 to 512), checked by a test
│   ├── simple-audiobook-player.desktop
│   ├── AppRun                      # entry point inside the AppImage
│   └── apt/                        # APT repository build script, release config, landing page
└── docs/
```

Any deviation must be reflected here in the same commit.

---

## 4. Domain Model (authoritative)

```kotlin
data class Book(
    val id: String,                 // stable UUID, survives moves across devices
    val folderPath: String,         // relative to library root, portable across devices
    val title: String,
    val author: String?,
    val coverPath: String?,         // relative to book folder
    val durationMs: Long?,
    val addedAt: Long,              // unix epoch ms
    val completed: Boolean,
    val updatedAt: Long,            // for sync conflict resolution
    val deleted: Boolean = false    // soft delete, tombstone for sync
)

data class Progress(
    val bookId: String,
    val positionMs: Long,
    val speed: Float,
    val updatedAt: Long
)

data class Bookmark(
    val id: String,
    val bookId: String,
    val positionMs: Long,
    val label: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false
)

data class Chapter(
    val bookId: String,
    val title: String?,
    val startMs: Long
)

data class Settings(
    val libraryRootPath: String?,           // absolute; NOT synced
    val theme: Theme,                       // SYNCED
    val playbackSpeed: Float,               // SYNCED
    val autoRewindMs: Long,                 // SYNCED
    val autoRewindThresholdMs: Long,        // SYNCED
    val skipSilence: Boolean,               // SYNCED
    val volumeBoostDb: Float,               // SYNCED
    val stopAtChapterEnd: Boolean,          // SYNCED
    val syncBackend: SyncBackendType,       // NOT synced
    val syncPath: String?,                  // NOT synced
    val deviceId: String,                   // NOT synced, generated once
    val updatedAt: Long,                    // SYNCED
    val accent: Accent,                     // SYNCED (colour palette; GLASS is always dark)
    val ambientBackground: Boolean,         // SYNCED (tint the window with the cover)
    val libraryView: LibraryView            // NOT synced (thumbnails or list)
)
```

### Rules

- **All syncable entities use string UUIDs, not autoincrement integers.** Autoincrement
  IDs collide across devices and make sync merge logic intractable.
- **`folderPath` and `coverPath` are stored relative to `Settings.libraryRootPath`.**
  The absolute root path is per-device and never synced, because different devices
  mount the library at different paths (e.g., `/home/me/Audiobooks` vs `D:\Books`).
- **Soft deletes are mandatory.** A `deleted=true` row with a bumped `updatedAt` is
  the tombstone that tells other devices to remove the record. Hard deletes break sync.
- **`updatedAt` is the conflict key.** Last-write-wins per entity, with the tie broken
  by `deviceId` lexicographic comparison to guarantee convergence.

---

## 5. SQLDelight Schema (authoritative)

Put this in `core/database/src/commonMain/sqldelight/sap/desktop/db/`.

```sql
CREATE TABLE book (
    id           TEXT NOT NULL PRIMARY KEY,
    folder_path  TEXT NOT NULL,
    title        TEXT NOT NULL,
    author       TEXT,
    cover_path   TEXT,
    duration_ms  INTEGER,
    added_at     INTEGER NOT NULL,
    completed    INTEGER NOT NULL DEFAULT 0,
    updated_at   INTEGER NOT NULL,
    deleted      INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE progress (
    book_id      TEXT NOT NULL PRIMARY KEY REFERENCES book(id) ON DELETE CASCADE,
    position_ms  INTEGER NOT NULL,
    speed        REAL NOT NULL,
    updated_at   INTEGER NOT NULL
);

CREATE TABLE bookmark (
    id           TEXT NOT NULL PRIMARY KEY,
    book_id      TEXT NOT NULL REFERENCES book(id) ON DELETE CASCADE,
    position_ms  INTEGER NOT NULL,
    label        TEXT,
    created_at   INTEGER NOT NULL,
    updated_at   INTEGER NOT NULL,
    deleted      INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE chapter (
    book_id      TEXT NOT NULL REFERENCES book(id) ON DELETE CASCADE,
    title        TEXT,
    start_ms     INTEGER NOT NULL,
    PRIMARY KEY (book_id, start_ms)
);

CREATE INDEX idx_book_updated_at ON book(updated_at);
CREATE INDEX idx_bookmark_updated_at ON bookmark(updated_at);
```

Rules:

- Use SQLDelight's `PRAGMA journal_mode=WAL` via an `afterVersion` migration.
- Progress writes are **debounced to at most once every 5 seconds during playback**,
  plus immediately on pause, seek, book close, and app quit.
- Every write to a synced table must set `updated_at = <now>` in the same statement.
  Never trust the caller to do it.

---

## 6. Sync Architecture (authoritative — see SYNC.md for protocol detail)

The sync engine is **backend-agnostic**. The app talks only to this interface:

```kotlin
interface SyncBackend {
    suspend fun push(changes: ChangeSet): Result<Unit>
    suspend fun pull(since: Long): Result<PullResult>
    suspend fun snapshot(): Result<PullResult>   // full state, for first sync
}

// One ChangeSet per writing device and push, kept apart because an exact-tie conflict is
// decided by the writer's deviceId. `cursor` is the position to pass back as `since`.
data class PullResult(val changeSets: List<ChangeSet>, val cursor: Long)

data class ChangeSet(
    val books: List<Book>,
    val progress: List<Progress>,
    val bookmarks: List<Bookmark>,
    val settings: Settings?,
    val deviceId: String,
    val cursor: Long          // high-water mark; opaque to the backend
)
```

### v1 backend: `sync-file`

Writes the same `ChangeSet` as a JSON file into a user-chosen folder (Dropbox,
Nextcloud, Syncthing, a USB stick, whatever). One file per device per push, plus a
compacted `state.json` written periodically. This is deliberately simple: no server
to run, no auth to build, works with any file-sync tool the user already trusts.

Concurrency rule: before writing `state.json`, acquire a lockfile
(`state.lock` created with `O_CREAT | O_EXCL`, stale after 60s). If the lock is held,
retry with backoff, then surface a non-blocking UI notice.

### v2 backend: `sync-server-client`

Ktor client against a server implementing the contract in `SYNC.md`. Do not implement
the server in this repo for v1. Leave the client code stubbed with a clear error if
selected in settings.

### Merge rules (must implement exactly)

- **Per-entity last-write-wins** on `updatedAt`. On exact tie, the entity with the
  lexicographically smaller `deviceId` wins.
- **Deletes win over edits** if the delete's `updatedAt` is newer.
- **Progress merges by max `positionMs` when `updatedAt` is within 60 seconds** on
  both devices (both are "current"), otherwise last-write-wins. This prevents a
  stale device from rewinding the user's progress.
- **Settings sync excludes all device-local fields** (see §4 `Settings` doc comments).
- **Never sync `libraryRootPath`.** It is intentionally device-local.
- **Scanner deletes are not synced.** A book whose folder is missing on this device may exist on
  another; only books seen on this device's disk are removed, and the removal stays local.
- **Writes use a hybrid logical clock** (system time, or one more than the newest stamp seen),
  so a local write is never stamped older than what was already pushed. See SYNC.md.

---

## 7. Playback State Machine (must match)

```
IDLE ──play──▶ PLAYING ──pause──▶ PAUSED ──play──▶ PLAYING
                  │                  │
                  ├──sleep timer────▶ FADING ──▶ PAUSED (auto-rewind armed)
                  │                     ├──cancel timer──▶ PLAYING
                  │                     └──end of book───▶ COMPLETED
                  ├──end of chapter─▶ PAUSED (if stop-at-chapter enabled)
                  └──end of book───▶ COMPLETED
```

Invariants:

- Pausing for longer than `autoRewindThresholdMs` rewinds `autoRewindMs` on resume.
  Both configurable; defaults 30000 and 15000.
- Sleep timer fade-out is 5 seconds, linear, then hard pause. Fade must not alter the
  saved position.
- Bookmarking during playback records the position at the moment of the click.
- All player callbacks (VLC events) must be marshalled to the Compose main dispatcher
  before touching UI state.

---

## 8. Coding Standards

- **Formatting:** `ktlint` clean, `detekt` clean. Line length 100.
- **No silent failures.** Every `catch` either rethrows, logs, or surfaces a
  user-visible message. No empty catch blocks.
- **No placeholder implementations.** Every UI control is wired to working code. If a
  feature is deferred, remove it from the UI; do not stub it.
- **Coroutines discipline:** UI-facing work on `Dispatchers.Main`; disk IO on
  `Dispatchers.IO`; VLC callbacks bridged via `callbackFlow`. Never `runBlocking`
  in production code.
- **No `GlobalScope`.** Scopes are injected (Koin) or tied to a lifecycle.
- **Logging:** `Napier` in common code, `Slf4j` in JVM-only modules.
- **Public API is minimal.** Mark everything `internal` unless a test or another
  module truly needs it.

---

## 9. Testing Requirements

- `./gradlew check` must pass before any commit is "done."
- `core/database` requires tests for: fresh DB creation, schema idempotency, soft
  delete + cascade behaviour, updated_at auto-set.
- `core/sync` requires tests for every merge rule in §6, using in-memory
  `SyncBackend` fakes. **Conflict scenarios are non-negotiable tests.**
- `core/playback` tests use a 10-second generated silence file, not real audiobooks.
- UI tests via Compose UI test cover: library loads, book opens, play/pause toggles,
  bookmark create/delete, sleep timer set/cancel, settings round-trip.

---

## 10. Definition of Done (per task)

A task is done only when:

1. Code is written, formatted, `ktlint` + `detekt` clean.
2. `./gradlew check` passes.
3. The feature is manually exercised on Linux (X11 and, if available, Wayland).
4. `README.md`, `ARCHITECTURE.md`, or `SYNC.md` updated if behavior or contract changed.
5. No new dependency added without updating `gradle/libs.versions.toml` and this file.

---

## 11. Explicit Non-Goals

Do **not** implement, and do not accept PRs for:

- User accounts, OAuth, login screens. (Device ID is the identity.)
- A hosted sync service in this repository. (v2 server lives elsewhere.)
- DRM-protected formats (Audible `.aa`/`.aax`).
- Streaming, podcasts, radio, online catalogs.
- Mobile (Android/iOS) targets in v1 — shared code must remain portable, but do not
  add mobile UI.
- Auto-update mechanisms inside the app (it never downloads or installs updates itself). The
  signed APT repository is not one: there the system's package manager updates the app, when
  the user runs it.
- Cover art fetched from the internet.

If a request implies one of these, surface the conflict and ask before proceeding.

---

## 12. How an Agent Should Work in This Repo

1. **Plan first.** For any task larger than a single file, post a short plan
   (files + signatures) before editing.
2. **One concern per change.** Do not mix refactors with features.
3. **Update docs in the same change** if behavior, schema, contract, or layout changed.
4. **Run the checks** from §10 locally before declaring done.
5. **Ask, don't guess,** on anything ambiguous. Ambiguity here is a bug here.

---

## 13. Kickoff Ordering (recommended task sequence)

Build in this order unless told otherwise. Tick a box only when the task meets §10:

- [x] 1. Gradle skeleton: `settings.gradle.kts`, version catalog, empty modules, CI check.
- [x] 2. `core/model` + `core/database` (SQLDelight schema, queries, migrations), tests.
- [x] 3. `core/library` scanner (walk folders, jaudiotagger metadata), metadata extraction,
      cover discovery, tests with a fixture folder.
- [x] 3b. Library file watching: `java.nio.file.WatchService` on the library root, debounced,
      triggering `LibraryService.sync`; handle root unmount and recursive registration.
- [x] 4. Minimal Compose app: library list → open book → player screen with play/pause,
      wired to a `Player` interface with a fake implementation.
- [x] 5. `core/playback` VLCJ implementation; position callbacks; progress debounce.
- [x] 6. Auto-rewind, sleep timer, bookmarks (DB + UI).
- [x] 7. Chapters (VLCJ chapter enumeration + UI).
- [x] 7b. UI redesign: responsive three-pane layout (chapters | player | books), books grouped
      into In progress / Not started / Completed with search and thumbnail or list view,
      local cover art, themes (Light/Dark/System + accents), immersive full-window player.
- [x] 7c. Waveform under the seek bar from real audio peaks, computed in the background and
      cached.
- [x] 8. Speed control, volume boost, skip silence (skip-silence last; may ship as
      "best effort" with a documented limitation).
- [x] 7d. Look and feel: settings page (library folder, appearance, About), the logo, the
      bottom strip, underlined tabs and compact search, last listened book opened at startup.
- [x] 9. `core/sync` engine + `sync-file` backend + UI settings for choosing sync folder.
      Sync tests come before any UI wiring.
- [x] 10. Settings screen with all synced fields + per-device fields clearly separated.
- [x] 11. Packaging: `.desktop` file, `packageDeb`, `packageAppImage`, README install steps.
