# Sync

How devices share listening positions, bookmarks and settings. The app works fully without it;
sync is optional and never needs an account. This file is the contract: the code in `core:sync`
(engine, merge rules, wire format) and `sync-file` (the folder backend) follows it, and a change
here is a change there.

## What is shared

| Shared | Not shared |
|---|---|
| Books as records (id, folder path, title, author, duration, completed), listening progress, bookmarks (and their deletes), the synced settings (theme, accent, ambient background, speed, auto-rewind, skip silence, volume boost, stop at chapter end) | The audio files, covers and waveforms. The library folder, sync folder and backend choice, device id, library view. A book's removal because its folder is missing on one device |

Titles, authors and folder names are written to the sync folder in plain text. Anyone who can read
the folder can read them. There is no encryption in v1.

## Identity

- Every device has a random `deviceId`, made once and never synced. It is the only identity.
- Entities have string UUIDs. A **book** is also known by its relative `folderPath`: two devices
  that scanned the same-named folder each made their own UUID. When they meet, the books with the
  same `folderPath` are one book and the lexicographically smaller UUID is canonical. The other
  device renames its book (moving its bookmarks along, and keeping the further position if both
  ids had one). If that book is open, the player switches to the new id without stopping. Paths compare exactly, so
  `Dune` and `dune` are different books.

## The wire format (version 1)

JSON, UTF-8. Unknown fields are ignored; a file whose `version` is higher than the reader knows
is skipped (and logged), never half-read.

```json
{
  "version": 1,
  "deviceId": "…",
  "cursor": 1767225600000,
  "books":     [{ "id": "…", "folderPath": "…", "title": "…", "updatedAt": 0, "deleted": false }],
  "progress":  [{ "bookId": "…", "positionMs": 0, "speed": 1.0, "updatedAt": 0 }],
  "bookmarks": [{ "id": "…", "bookId": "…", "positionMs": 0, "label": null, "createdAt": 0,
                  "updatedAt": 0, "deleted": false }],
  "settings":  { "theme": "DARK", "updatedAt": 0 }
}
```

`settings` is absent when settings did not change. Only the synced fields are in it.

## The folder backend (`sync-file`)

The user picks a folder that any file-sync tool carries. Layout:

```
<folder>/
  1767225600000-<deviceId>.json   one file per push: <push time, 13 digits>-<deviceId>.json
  state.json                      compacted state: {"version":1,"writtenAt":…,"changeSets":[…]}
  state.lock                      only while a device is compacting
```

- **Pushing only ever creates a file.** It is written to a temporary dot-file and moved into
  place, so a reader never sees half a file. Two devices can push at the same moment without
  touching each other. Two pushes in the same millisecond get consecutive names.
- **Pulling** reads the other devices' files from `since − 24 h` on (the overlap absorbs clock
  differences and sync tools that deliver files late), plus `state.json` when it was written after
  `since`. A device's own files are skipped. Damaged, unreadable and newer-format files are logged
  and ignored; they never fail the sync. A missing folder fails the sync with a clear message
  (an unmounted USB stick is the usual cause); nothing is lost and the next sync tries again.
- **First sync** reads everything: `state.json` and all push files.
- **Compaction** keeps the folder small. After a push, if there are 20 or more push files (or
  `state.json` is more than 24 h old and there are files), the device takes `state.lock`, folds
  `state.json` and every push file into one change set per device (newest version of each
  entity), writes `state.json` atomically and deletes push files older than 24 h. The lock is
  created with `CREATE_NEW`, holds its creation time and a random owner token, and is broken
  after 60 s; a device only removes the lock if it still holds its own token. If the lock stays
  held through four attempts with backoff, compaction is skipped; the push already succeeded. An
  unreadable `state.json` is never overwritten. A device that was offline across a compaction
  reads `state.json` and misses nothing.

## Merge rules

Applied per entity when a pulled version meets the local one; the result is the same on every
device whatever the order, so devices converge (a randomized test checks this).

1. **Last write wins** on `updatedAt`. On an exact tie the version from the smaller `deviceId`
   wins.
2. **A delete is just a version** (`deleted = true`, newer `updatedAt`), so it beats an older edit
   and loses to a newer one.
3. **Progress**: when both versions are within 60 s of each other, both devices are "current"; the
   result keeps the **larger `positionMs`** and the newer `updatedAt`, so a stale device never
   rewinds you. Otherwise last write wins.
4. **Settings**: only the synced fields move; last write wins on `updatedAt`. A device's
   first-launch defaults carry `updatedAt = 0`, so adding a device never resets the others. Device-local fields
   (`libraryRootPath`, `syncBackend`, `syncPath`, `deviceId`, `libraryView`) are never sent and
   never overwritten.
5. Progress or bookmarks for a book this device has never heard of are skipped (logged).
6. **Remote progress never moves the playhead** of the book that is open; it is used the next
   time the book is opened.

## What a device sends

The engine remembers, per sync folder, a **pull cursor**, a **push position** (everything this
device wrote up to there has been sent) and the entities it took from others (so it does not send
them straight back). This lives in `sync-state.json` next to the settings and is device-local.
Pointing a device at another folder starts over: it takes a snapshot and sends everything.

- Changes are everything stamped after the push position, minus what came from elsewhere.
- A progress or bookmark change also sends its book, so the receiver can store it.
- A failed push leaves the push position where it was; the next sync sends the same changes.
  Merging is idempotent, so sending or reading something twice is harmless.
- **Book deletes made by the library scanner are not sent.** A book whose folder is missing here
  may well be present on another device. The scanner only removes books it has seen on this
  device's disk before (`seen-books.txt`, device-local), and that removal stays local.
  Bookmark deletes, which only a person can cause, are sent.

## Clocks

`updatedAt` is the conflict key, so clocks matter.

- Every write on a device is stamped by a **hybrid logical clock**: the system time, or one more
  than the newest stamp this device has seen from anyone, whichever is larger. A write is always
  newer than the row it replaces and than everything already pushed, even if this device's
  clock is behind. Without it a late-stamped edit could fall under the push position and never
  leave the device.
- A device whose clock is far ahead wins conflicts it should lose until the others catch up with
  it. Keep clocks roughly right (automatic time does).
- The 24 h overlap assumes clocks within a day of each other.

## When the engine runs

At start-up, every 5 minutes, on "Sync now", when the sync folder changes, and once as the app
quits (3 s at most). Syncs never overlap. The result, or the reason it failed, is shown in
Settings. A failure is never fatal.

## Known limits

- Three or more devices listening to one book within the same minute may keep the largest
  position, not strictly "the latest"; the 60-second rule is not transitive.
- A book renamed on disk is a new book (it keeps no progress), as locally.
- No conflict UI, no way yet to delete a book everywhere, no encryption, and the folder is not
  watched (changes arrive at the next round).
- `sync-server-client` (v2) is a stub; the settings page does not offer it.
