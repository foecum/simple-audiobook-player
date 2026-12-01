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
touched by a no-op rescan), soft-deletes books whose folder vanished (only books seen on this device's disk before, kept in
`seen-books.txt`: a book that arrived through sync from a device with a different library is
not on this disk and is left alone; with no file yet, nothing counts as seen, so a first scan never
removes books that sync brought in meanwhile), and revives tombstones whose folder returns. If the library root itself is missing or unreadable (for example an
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

### Speed, volume boost and skipping silence

- **Speed** (0.5× to 3×, steps of 0.05) goes to LibVLC as the playback rate, which time-stretches
  so the pitch stays natural. VLC may reset the rate when a file starts, so `TimelinePlayer`
  gives it the speed again at every file start (`startFile`); a test plays two files at 2× against
  real VLC to prove it. Positions, chapters, bookmarks and the waveform stay in book time. Things
  that must follow the clock do: the end-of-chapter sleep timer divides the book time left by
  the speed, the fade is always 5 real seconds, and the timer's countdown was already real time.
  Auto-rewind goes back by audio time.
- **Where the speed is kept.** Each book remembers its own speed in its progress row
  (`ProgressRecorder` saves it with the position, and a change is saved at once). A book that
  has never been played starts at `Settings.playbackSpeed`, which every explicit choice updates
  (so it is the speed last chosen). `PlayerViewModel.open` sets the speed *before* loading, so
  opening a book never looks like a change that needs saving.
- **Volume boost** (0 to +6 dB, steps of 1 dB; `Settings.volumeBoostDb`) becomes an engine volume
  of 100 to 200% (`volumeForBoost`; +6 dB is 199.5%, which VLC's software gain tops out at).
  It is applied when set and after every file start. The fade-out ramps from the boosted level and
  restores to it. Loud audio can clip above +3 dB; the menu says so.
- **Skip silence** (`Settings.skipSilence`) is best effort and uses the waveform: LibVLC 3 has no
  silence filter. While playing, if the current second and its neighbours are silent
  (level ≤ 6, about −65 dBFS) for 3 seconds or more, `SilenceSkipper` jumps to half a second
  before the sound resumes, after keeping the first second of the silence. It never jumps past
  the next chapter start, never over a silence that runs to the end of the book, and does
  nothing until the waveform is ready. The limits follow from the one-second waveform: breaths
  and short pauses are never skipped, and a recording with a high noise floor may never count as
  silent. After a jump the engine may still report a few times from before it; the player ignores
  up to three of them, so the position does not flicker back or jump twice.
- **Testing note.** The tests run LibVLC on its silent "dummy" audio output, which does not report
  a volume, so the boost level is covered by tests of the calls made, not of what VLC reports.

### Waveform (`WaveformService`, `VlcPeakAnalyzer`)

The player screen shows the loudness of the whole book under the controls: bars across the full
width, the heard part in the accent colour, following the same progress as the seek bar. It is
display only (no click, no seeking); seeking stays with the seek bar.

- **Measuring.** `VlcPeakAnalyzer` has LibVLC decode each file to 1 kHz mono PCM in a temporary
  file (`#transcode{acodec=s16l,channels=1,samplerate=1000}:std{access=file,mux=raw}` with the
  dummy audio output), which runs thousands of times faster than playing: about 0.5 s per hour,
  about 7 MB of temporary file per hour, deleted at once. `PcmLevels` turns that PCM into one
  level per second, `sqrt(rms) * 255` (the square root gives quiet speech more steps). Files are
  laid end to end by their durations, padded or cut to whole seconds. A file that VLC cannot open
  or decodes to nothing makes the whole analysis fail (logged), not guess.
- **Caching.** `FileWaveformCache` keeps `<data dir>/waveforms/<bookId>.wf`: a version string, a
  SHA-256 fingerprint of the files (paths, sizes, modification times, durations) and the level
  bytes (one byte per second: 36 KB for ten hours). A changed book, a different version, or a
  damaged file is simply analysed again. It is derived data: not in the database, not synced.
- **Service.** `WaveformService.waveformFor(book)` answers from the cache, or analyses in its own
  scope, one book at a time. Requests for a book already being analysed share the work. Because
  the work belongs to the service, a caller that stops waiting (you opened another book) does not
  cancel it and the result is still cached. A failure returns null and is tried again next time.
- **Drawing.** `Waveform.bars(count)` takes the loudest second under each bar and stretches
  heights so the loud parts reach near the top whatever the book's overall volume; silence is a
  thin line. Until the waveform is ready (or if it cannot be made) the view shows thin flat bars,
  with "Analysing audio…" only while the analysis runs. The waveform shows in the player pane
  and in the immersive view.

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

### Look and feel

- **Settings page.** The gear (the right end of the bottom strip, or "Settings" in the library
  header on narrow windows) opens a page over the whole window; Back or Escape returns, and
  playback is untouched. It holds: *Library* (the folder path, "Change folder…", and the scan
  status), *Appearance* (mode, accent, cover tint) and *About* (logo, version). Changing the
  folder happens only here; the one exception is first run, when the books pane shows a "Choose
  library folder" button because there is nothing else to show yet. If the folder becomes
  unreadable the books pane shows one thin "Library folder unavailable. Open settings" line.
  Sections are badged "Shared with your other devices" (Appearance, Playback; saved with
  `updateSynced`) or "This device only" (Library, Sync, This device; `updateLocal`, which does not
  bump `updatedAt`). Playback sliders show the value while dragging and save when the drag ends.
  The default speed there is what books without a speed of their own start at; the Audio menu
  changes only the open book's speed (kept with its position), never that default. The chapters
  switch and the Audio menu's boost and silence options change the same settings as this page.
- **Bottom strip.** In the two- and three-pane layouts the waveform, speed, sleep timer, audio,
  bookmark and art buttons and the settings button sit in one strip across the bottom of the
  window (the waveform beside the buttons from 900 dp, above them below that). In the one-pane
  layout they stay under the player controls.
- **Tabs and search.** The books pane has underlined tabs (All, In progress, New, Done; screen
  readers get "Not started" and "Completed"), a round search button that opens a compact one-line
  field in place of the tabs (closing it clears the search), and a single thumbnails/list toggle.
- **Opening on your last book.** At startup `PlayerViewModel.restoreLastListened` opens (paused,
  at its saved position and speed) the unfinished book with the most recent saved position past
  the start (`lastListened`). A finished book is never chosen, because opening one starts it over.
  Nothing is opened if nothing has been listened to, or if a book is already open.
- **Logo.** An open book with a sound wave in a purple tile, drawn in code (`drawAppLogo`) so the
  window icon, About and the missing-LibVLC screen share one source. `packaging/icons` holds the
  same drawing as SVG and PNG (16 to 512 px, for the `.desktop` file and the package); a test
  redraws each size and fails if a shipped file has drifted. Below 40 px the wave is two thick
  bars so it stays readable.

### Layout

One main screen replaces the old Library and Player screens. `layoutFor(width)` picks the layout
from the window width, so panes appear and disappear as it is resized:

| Width        | Layout      | Contents                                                              |
|--------------|-------------|-----------------------------------------------------------------------|
| 1100 dp up   | Three panes | Chapters and bookmarks, player, books                                  |
| 720–1099 dp  | Two panes   | Player with chapters and bookmarks under it, books                     |
| under 720 dp | One pane    | Library, Playing or Chapters page, a compact bar, bottom navigation    |

State that must survive a resize lives above the layout switch: the open book and playback (in
the view models), the search text, and the current page and immersive flag (in `MainScreen`).
The window's minimum size is 360×560 dp. Long titles wrap to two lines and then truncate; the
scrollable player keeps every control reachable on short windows.

- **Books pane.** Search (title or author), a thumbnails/list toggle (saved as the device-local
  `libraryView`), and tabs: All, In progress, New, Done. All shows the shelves: *In progress* (saved progress past the start,
  newest listening first), *Not started* (newest added first) and *Completed* (collapsed by
  default, most recently finished first). `groupBooks` is a pure function over the books, the
  progress rows (`ProgressRepository.observeAll`) and the query. A tile is the cover with a
  translucent caption band, and a thin progress line.
- **Opening a book** (`PlayerViewModel.open`) pauses the current one, cancels the sleep timer,
  flushes progress (so the book you leave keeps its place), then loads the new one paused at its
  saved position. Opening the book that is already open does nothing. A finished book starts over,
  is no longer finished, and its saved progress is reset to 0. Playback continues while you browse.
- **Player pane.** Art in a rounded frame, title, author, chapter line, seek bar, transport
  (previous chapter, −30 s, play/pause, +30 s, next chapter) and the sleep timer, bookmark and art
  buttons. Controls expose descriptions ("Play", "Pause", …) for accessibility.
- **Immersive player.** Clicking the art of the loaded book covers the whole window with the same
  controls over a blurred, darkened copy of the art (a tint of the tile colour if there is none).
  Escape, the back button, or a click on the art closes it; playback never stops. Below 600 dp the
  card stacks vertically. It is an in-window overlay, not OS fullscreen.

### Art (local only)

`LibraryArtStore` finds a book's art in this order: an image the user chose (copied to
`<data dir>/covers/<bookId>.<ext>`, so the library folder is never touched), the cover image
beside the book (`BookArt.folderCover`, the scanner's rule), art embedded in the first audio file
(`BookArt.embedded`), else a coloured tile with the book's initial. Images are decoded off the UI
thread, scaled down to what is needed, and kept in a 200-entry in-memory cache; the cache key
includes a version that bumps whenever art is chosen or cleared. Nothing is downloaded.
Embedded art is read from the tags each session; it is not written to disk.

### Themes

`Theme` (System, Light, Dark) and `Accent` (Purple, Teal, Coral, Blue, Green, Glass) are synced
settings; `ambientBackground` optionally tints the window with the playing book's art. `Glass` is
always dark and has translucent-looking panels. Palettes are hand-picked (every primary/on-primary
pair is tested for 4.5:1 contrast). The Appearance section of the settings page changes them at once.

### Settings and platform seams

- **`SettingsHolder`** is the single owner of `Settings` while the app runs: everything reads from
  it without suspending, and changes go through `updateSynced` (bumps `updatedAt`) or
  `updateLocal` (library folder, library view: does not), which save to disk in order.
  `JsonConfigStore` ignores unknown keys and defaults new ones, so settings files from older
  versions still load.
- **Seams.** `ConfigStore`, `FolderPicker`, `ImagePicker`, `ArtStore` and `LibraryStatusSource`
  are interfaces in `commonMain` (so view models stay portable and testable); the JVM
  implementations are `JsonConfigStore`, `SwingFolderPicker`, `SwingImagePicker`,
  `LibraryArtStore` and `WatcherStatusSource`.
- **View models** are plain classes with an injected `CoroutineScope`, exposing a `StateFlow` of
  immutable UI state; `AppViewModels` bundles them for the main screen.
- **Config.** Settings live in `settings.json` under the platform config dir
  (`$XDG_CONFIG_HOME` or `~/.config` on Linux). First launch generates the device id. An
  unparseable file is moved to `settings.json.corrupt` and replaced by defaults (logged).
  The database lives under the data dir (`$XDG_DATA_HOME` or `~/.local/share`).
- **DI.** One Koin module (`di/AppModule.kt`, JVM) wires everything; the app scope runs on
  `Dispatchers.Main` and logs uncaught errors.
- **Sync.** `SyncService` (commonMain) runs the engine at start-up, every 5 minutes, on request
  and once on quit (3 s limit), and exposes a `SyncStatus` for the Sync section of the settings
  page. `ConfiguredSyncBackend` picks the folder backend from the settings on every call;
  `JsonSyncStateStore` keeps the pull cursor and push position in `sync-state.json`, reset when
  the folder changes. `SettingsHolder.applyRemote` takes another device's synced settings.
  The database, settings and engine share one `HybridClock`.
- There is no master volume slider: the system volume does that.

### Logging

Common code logs through Napier. The desktop `main` installs `DebugAntilog`; without an antilog
Napier discards messages.

## Sync (`core:sync`, `sync-file`)

The full contract is in [SYNC.md](SYNC.md); in short:

- `SyncEngine` pulls (a snapshot the first time, then from the cursor), merges every change set
  with the pure rules in `SyncMerge`, then pushes what changed here. Book identity across
  devices is resolved by `BookIdentity` (same folder path = same book, smaller UUID wins).
  `PullMerger` applies the merges, `EchoKeys` keeps what came from elsewhere from being sent
  back, `DatabaseSyncStore` is the SQL side (`merge(...)` writes exactly as given).
- `WireFormat` is the versioned JSON. `FileSyncBackend` writes one file per push into a shared
  folder and compacts them into `state.json` under `state.lock`.
- `HybridClock` is the `Clock` behind every write, so stamps never fall behind what was seen.
- Tests: merge rules, identity, wire format, engine and a randomized two-device convergence test
  in `core:sync` (in-memory fakes); backend layout, compaction, locking and damaged files in
  `sync-file`; two real databases syncing through a real folder in `TwoDeviceSyncTest`.

## Packaging (`composeApp`, `packaging/`)

- **`.deb`.** `packageDeb` (Compose Desktop, which runs jpackage) builds a runtime image with
  only the JRE modules the app needs (`modules(...)` in `composeApp/build.gradle.kts`; re-run
  `suggestRuntimeModules` when dependencies change) and installs under
  `/opt/simple-audiobook-player`. The `Depends` list is what jpackage finds plus `libvlc5` and
  `vlc-plugin-base`: LibVLC is never bundled, as AGENTS.md §2 says. jpackage's own menu entry is
  poor (lower-case name, an invalid category), so a step after `packageDeb` unpacks the `.deb`,
  puts `packaging/simple-audiobook-player.desktop` in place (with the installed `Exec` and `Icon`
  paths) and packs it again with `dpkg-deb`, which therefore must be installed to build a `.deb`.
- **AppImage.** In the Compose plugin `packageAppImage` only makes an app *folder*.
  `assembleAppDir` lays that folder out as an AppDir (`AppRun`, the entry, the 512 px icon) and
  `packageAppImageFile` wraps it with `appimagetool`, which is not a dependency and fails with
  instructions when missing. Neither task is part of `check`, so `check` stays offline. The AppImage
  path is shelved for now (the `.deb` is the supported package) and the final wrapping step has
  not been run end to end.
- **Window class.** The entry's `StartupWMClass` is `simple-audiobook-player`. Java would name the
  X11 window `java-lang-Thread`, so `WindowClass` sets the toolkit's class at start-up through
  reflection (needs `--add-opens java.desktop/sun.awt.X11=ALL-UNNAMED`, passed by the launcher
  via `jvmArgs`). If that fails the app runs normally and only the dock icon is generic.
- **Checks.** `PackagingTest` keeps the entry, the package name, the icon, the window class and
  `AppRun` consistent and runs `desktop-file-validate` when installed. `VersionTest` ties the
  packaged version to the one in About.

### Publishing the APT repository

`.github/workflows/apt-repo.yml` runs when a GitHub release is published (or by hand with a tag).
It downloads the release's `.deb`, adds it to the site on the `gh-pages` branch with
`packaging/apt/build-repo.sh`, and pushes that branch as one fresh commit. GitHub Pages serves it
at `https://foecum.github.io/simple-audiobook-player/`. The script:

- copies the package into `pool/main/s/simple-audiobook-player/` and keeps the newest three
  versions (by version order, so `0.1.10` is newer than `0.1.3`);
- writes `dists/stable/main/binary-amd64/Packages(.gz)` and `dists/stable/Release` with
  `apt-ftparchive` (settings in `packaging/apt/release.conf`);
- signs `Release` as `InRelease` and `Release.gpg`, and publishes the public key as
  `simple-audiobook-player.asc` next to a small `index.html` with the install steps.

It can be run locally against a folder to try a change; apt can then read the folder through a
`file://` source. The package is built on Debian 13, so its dependencies use the `t64` library
names of Debian 13 and Ubuntu 24.04; older releases cannot install it.

One-time setup by the maintainer (the key never enters the repository):

1. Create a signing key: `gpg --quick-gen-key "Simple Audiobook Player APT <you@example.com>"
   ed25519 sign never`.
2. Store it as a secret: `gpg --armor --export-secret-keys <fingerprint> | gh secret set
   APT_SIGNING_KEY`, and the passphrase as `APT_SIGNING_PASSPHRASE` if it has one.
3. Run the workflow once for the latest release (`gh workflow run apt-repo.yml -f tag=v0.1.1`),
   which creates `gh-pages`, then turn on Pages for that branch.

Changing the key later means every user must download the new public key, so keep it safe.

