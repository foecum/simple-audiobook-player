# Architecture

See [AGENTS.md](AGENTS.md) for the authoritative spec. This file records implementation
decisions that the spec leaves open.

## Persistence (`core:database`)

- Schema lives in `core/database/src/commonMain/sqldelight/sap/desktop/db/*.sq`, one file
  per table, matching AGENTS.md §5. SQLDelight generates `SapDatabase`.
- `DatabaseFactory.open(path)` (JVM) creates or migrates the file via SQLDelight's
  `user_version` handling and sets `journal_mode=WAL` and `foreign_keys=true` on **every
  connection** as JDBC properties. AGENTS.md §5 suggested an `afterVersion` migration for WAL;
  that does not work because `journal_mode` cannot change inside a migration transaction and
  is a connection setting, not a schema change.
- Foreign keys are off by default in SQLite, so enabling them per connection is what makes
  `ON DELETE CASCADE` work.

### The `updated_at` rule

Repositories (`BookRepository`, `ProgressRepository`, `BookmarkRepository`, plus `ChapterRepository` for chapters, which have no `updated_at`) are the only
write API. Every local write takes `now` from an injected `Clock` and sets `updated_at` in
the same SQL statement; callers cannot supply it, and `updatedAt` on a passed model is
ignored. Sync is the one exception: `merge(...)` writes a remote entity exactly as given,
including `updatedAt` and `deleted`. Merge books before their progress and bookmarks, because
of the foreign keys.

### Soft deletes

`softDelete` sets `deleted = 1` and bumps `updated_at`. `observeActive`/`observeForBook` hide
tombstones; `changedSince` returns them so they sync. Saving a soft-deleted book or bookmark
again marks it live. `BookRepository.purgeTombstones(olderThanMs)` hard-deletes old
tombstones, cascading to progress, bookmarks and chapters. It exists for compaction and must
only run once every device has seen the tombstone.

### Threading

Repository suspend functions run on the injected IO dispatcher (`Dispatchers.IO` by default);
`observe*` flows query on that dispatcher too.

## Library scanning (`core:library`)

`LibraryScanner` (JVM) walks the library folder read-only and returns `ScannedBook`s plus a
list of `ScanProblem`s. `LibraryService.sync(root)` reconciles that with the database through
`BookRepository`.

### What is a book

- A directory with exactly one audio file is one folder book (even an `.m4b`).
- Otherwise each `.m4b` is its own book and the other audio files in the directory form one
  folder book, played in natural order (`2.mp3` before `10.mp3`).
- Audio files at the library root are single-file books, since the root cannot be a book.
- Directories that only hold other directories are not books. Hidden entries (`.name`) and
  symlinked directories are skipped.

`Book.folderPath` is the book's folder, or the file itself for a single-file book, relative to
the library root with `/` separators. `coverPath` is an image file name in the directory that
holds the book. Only images already on disk are used; embedded art is not extracted.

### Metadata

Title: album tag, then title tag, then the folder (or file) name. Author: album-artist, then
artist. The first file that has the tag wins. Duration is the sum of the file durations, or null
when any file in the book could not be read. Unreadable files are logged with Napier, left out
of the book and returned as problems; a book with no readable file is dropped.

### Reconciling

A book's identity is its relative `folderPath`. A rescan keeps the stored UUID (so progress and
bookmarks survive), only writes books whose metadata changed (so `updated_at` and sync are not
touched by a no-op rescan), soft-deletes books whose folder vanished, and revives tombstones
whose folder returns. If the library root itself is missing or unreadable (for example an
unmounted drive), `sync` throws `LibraryRootUnavailableException` and deletes nothing.

Known limitation: moving or renaming a folder looks like a delete plus an add, so its progress
does not follow. Matching by tag fingerprint would be a separate change.

### Watching (`LibraryWatcher`, `DirectoryWatcher`)

`LibraryWatcher.watch(root)` returns a `Flow<WatchUpdate>` and keeps the database in sync:

- One sync runs as soon as collection starts, so changes made while the app was closed are
  picked up. After that, change signals are debounced (default 2 s quiet period, so copying a
  whole book causes one scan) and each burst triggers one sync. Syncs never overlap; changes
  that arrive during a sync cause exactly one follow-up.
- `DirectoryWatcher` (the default `ChangeSource`) uses `java.nio.file.WatchService`. inotify is
  not recursive, so it registers every non-hidden directory under the root and registers new
  ones as they appear. Only audio files, images and folders signal; hidden entries and other
  files (for example `.part` downloads) are ignored. After an `OVERFLOW` event it re-registers
  the tree and signals a rescan. Its flow completes when the root itself is removed.
- If the root is unavailable the watcher emits `RootUnavailable`, retries with exponential
  backoff (5 s doubling to 60 s) and resyncs when the folder returns. Nothing is deleted while
  the root is gone (see Reconciling).
- If the OS refuses to watch (for example the inotify watch limit; raise
  `fs.inotify.max_user_watches`) it emits `WatchFailed` and the flow ends, after the initial
  sync. The UI should show this as a non-blocking notice. A database error during a sync is not
  caught and fails the flow.
- Platform note: on macOS the JDK's `WatchService` polls (about every 10 s) and is slow on big
  trees. Linux and Windows use native events.
- The Compose app collects the flow through `LibraryStatusSource` (see below).

## Playback (`core:playback`)

`Player` is the only thing the UI talks to: `load`, `play`, `pause`, `seekTo`, and a
`StateFlow<PlayerState>` (state, book id, position, duration). `FakePlayer` implements it with a
ticking clock and no sound, following the §7 state machine; it is what the app uses until the
VLCJ player (Task 5). `load` resets to `IDLE` at the given position and never autoplays. Playing
a `COMPLETED` book restarts it from the beginning.

## Desktop app (`composeApp`)

- **Screens.** `LibraryScreen` lists the active books (sorted by title) with the state of the
  library folder; tapping one opens `PlayerScreen`. There is no navigation library: `App` holds
  one boolean. Going back pauses playback (there is no mini-player yet).
- **View models** are plain classes with an injected `CoroutineScope`, exposing a `StateFlow` of
  immutable UI state. `LibraryViewModel` combines the database flow, the saved library root and
  the watcher status; `PlayerViewModel` combines the open book with `Player.state`.
- **Platform seams.** `ConfigStore`, `FolderPicker` and `LibraryStatusSource` are interfaces in
  `commonMain` (so view models stay portable and testable); the JVM implementations are
  `JsonConfigStore`, `SwingFolderPicker` and `WatcherStatusSource`.
- **Config.** Settings live in `settings.json` under the platform config dir
  (`$XDG_CONFIG_HOME` or `~/.config` on Linux). First launch generates the device id. An
  unparseable file is moved to `settings.json.corrupt` and replaced by defaults (logged).
  The database lives under the data dir (`$XDG_DATA_HOME` or `~/.local/share`).
- **First run.** With no library root saved the library screen asks for a folder; the choice is
  saved, and the watcher starts on it. "Change folder" does the same later.
- **DI.** One Koin module (`di/AppModule.kt`, JVM) wires everything; the app scope runs on
  `Dispatchers.Main` and logs uncaught errors.
- **Not yet.** Progress is read when a book opens but nothing writes it until Task 5, so the
  library shows no progress bars; covers, bookmarks and chapters come later.

### Logging

Common code logs through Napier. The desktop `main` installs `DebugAntilog`; without an antilog
Napier discards messages.
