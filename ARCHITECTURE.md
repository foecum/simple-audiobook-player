# Architecture

See [AGENTS.md](AGENTS.md) for the authoritative spec. This file records implementation
decisions that the spec leaves open.

## Persistence (`core:database`)

- Schema lives in `core/database/src/commonMain/sqldelight/voice/desktop/db/*.sq`, one file
  per table, matching AGENTS.md §5. SQLDelight generates `VoiceDatabase`.
- `DatabaseFactory.open(path)` (JVM) creates or migrates the file via SQLDelight's
  `user_version` handling and sets `journal_mode=WAL` and `foreign_keys=true` on **every
  connection** as JDBC properties. AGENTS.md §5 suggested an `afterVersion` migration for WAL;
  that does not work because `journal_mode` cannot change inside a migration transaction and
  is a connection setting, not a schema change.
- Foreign keys are off by default in SQLite, so enabling them per connection is what makes
  `ON DELETE CASCADE` work.

### The `updated_at` rule

Repositories (`BookRepository`, `ProgressRepository`, `BookmarkRepository`) are the only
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
