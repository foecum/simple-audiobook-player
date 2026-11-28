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
`StateFlow<PlayerState>` (state, book id, position, duration, error). Positions are book-wide
milliseconds.

- **`TimelinePlayer`** is the real player. It lays a book's files end to end (`Timeline`), maps
  a book-wide position to a file and an offset, starts the next file when one ends, and
  enforces the §7 state machine. `load` leaves the player `IDLE` at the given position and
  starts nothing; the engine is first used by `play`. Playing a `COMPLETED` book restarts it.
  It is single-threaded: call it, and collect its scope, on the UI thread.
- **`AudioEngine`** plays one file: `start(path, startMs)`, `resume`, `pause`, `seekTo`,
  `stop`, and a flow of `EngineEvent`s (`TimeChanged`, `Ended`, `Failed`). Each `start` returns
  an id and events carry it, so a late event from a file that was replaced is ignored.
- **`VlcEngine`** is the vlcj implementation (`--no-video`). VLC's callbacks arrive on its own
  threads and become flow emissions (`callbackFlow`); the player collects them on its scope.
  Nothing calls VLC from inside a callback. `LibVlc.isAvailable()` must be true first.
- **`BookSource`** supplies a book's files and durations. The app's implementation uses
  `BookFiles` (core:library): a folder book is the non-`.m4b` audio files of the folder in
  natural order (the scanner's own grouping), a single-file book is that file; durations come
  from jaudiotagger. Unreadable files are skipped; a missing folder gives a message.
- **Errors** never throw out of the player: an unavailable book or an engine failure is
  published as `PlayerState.error`, and a failure during playback pauses.
- **`FakePlayer`** is a silent clock used in tests of code above the player.

### Auto-rewind, fade-out and the sleep timer

- **Auto-rewind.** Pausing arms `AutoRewindPolicy` with a monotonic timestamp. On the next
  resume, if the pause lasted *longer than* `autoRewindThresholdMs`, the position moves back
  `autoRewindMs` (clamped at 0, and across a file boundary if needed). It is used once, and any
  explicit position (a seek, a bookmark jump, loading a book, restarting a finished one)
  disarms it. The values come from `SettingsHolder` (defaults 30 s / 15 s until loaded).
  A sleep-timer pause is a pause like any other: the rule applies by threshold.
- **Fade-out.** `Player.fadeOutAndPause` enters `FADING` and `Fader` lowers the engine volume
  linearly in 100 ms steps over 5 s, then pauses and restores full volume. The position keeps
  advancing during the fade and the fade never changes it. Pausing, playing (which cancels the
  fade and keeps playing), loading another book, closing, or the book ending all end the fade
  and restore the volume. `FADING` also counts as playing for position events and progress saves.
- **`SleepTimer`** counts down in whole seconds, only while the player is `PLAYING`, and starts
  the fade when 5 s remain so the sound is gone exactly when the time is up. A timer of 5 s or
  less fades at once. Cancelling during the fade keeps playing. Leaving the player screen
  cancels it. It is not saved across restarts.

### Chapters

`Player.chapters` is the loaded book's chapter list in book-wide milliseconds (the model's
`Chapter`: book id, optional title, start). It is derived each time a book loads; nothing is
stored in the `chapter` table yet.

- **Every file is a chapter**, titled by its title tag (`AudioFile.title`, from `BookFiles`); the
  UI calls an untitled one "Chapter N". The list is available as soon as `load` returns.
- **Embedded chapters.** Files in container formats that can carry them (`.m4b`, `.m4a`, `.mp4`,
  `.mka`) are then probed through `ChapterProbe`. A file that reports two or more chapters is
  replaced by them (offset by the file's start; a late first marker gets a leading entry so the
  file stays covered) and the list is republished. A probe for a book that has since been replaced
  is cancelled. `VlcChapterProbe` plays the file on a private VLC player using the `dummy` audio
  output (LibVLC 3 only lists chapters for a player that has opened the file), polls for the list,
  stops, and gives up after 4 s.
- **Navigation** is pure logic in `ChapterNavigation`: next goes to the following chapter;
  previous restarts the chapter when more than 3 s into it, otherwise goes to the one before.
  Jumping seeks and saves progress, like a bookmark jump.
- **Stop at chapter end** (`Settings.stopAtChapterEnd`, read through `PlaybackSettings`): playing
  across a chapter start pauses exactly there (the engine is seeked to the boundary first), with
  the position on the new chapter's start, so resuming plays the next chapter and the stop does
  not repeat. A file end always ends a chapter, so it pauses there too. No auto-rewind is armed
  by this pause. The last chapter still ends in `COMPLETED`. The switch is on the player screen
  and saved immediately (with a fresh `updatedAt`); the settings screen comes later.
- **Sleep timer, end of chapter.** `SleepTimer.startAtChapterEnd` counts the book time left in the
  current chapter and fades so the sound is gone at the boundary; it follows seeks. Fixed timers
  and this one wait out their last step exactly, so the fade ends at the chosen moment, not up to
  a second late. (It is book time: speed control will have to divide by speed.)
- **Screen.** With two or more chapters the player shows "Chapter N of M · title", previous/next
  buttons, the stop switch, the "End of chapter" timer option and a Chapters tab beside
  Bookmarks. A single-chapter book shows none of these.

### Bookmarks

`BookmarkViewModel` follows the book open in the player. "Add bookmark" reads the position at
the moment of the click (before any asynchronous work) and stores an unlabeled bookmark through
`BookmarkRepository` (which stamps `updated_at`). The list shows each bookmark's time; clicking
one seeks there and saves progress; Delete soft-deletes (a tombstone for sync). There is no
rename yet.

### Progress

`ProgressRecorder` watches `Player.state` and writes through a `ProgressSink`: at most once
every 5 s while playing, at once on pause, and on completion (which also marks the book
finished). `flush()` writes immediately; the app calls it when the seek bar is released, when
leaving the player screen, and on quit (before the database closes). A position equal to the one
already stored is not written, so just opening a book never touches the database. Speed is
recorded as 1.0 until speed control exists.

Opening a finished book starts it from the beginning and clears its finished mark.

If LibVLC cannot be loaded at startup the app shows only an error window with the install
command for the distro (from `/etc/os-release`), which can be selected and copied.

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
- **Settings loading.** `ConfigStore` serializes loads and saves with a mutex, so two startup
  loads on a first launch cannot invent two device ids.
- **Not yet.** The library shows no progress bars; covers, a settings screen and
  background playback after leaving the player screen come later.

### Logging

Common code logs through Napier. The desktop `main` installs `DebugAntilog`; without an antilog
Napier discards messages.
