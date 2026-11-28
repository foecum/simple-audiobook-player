# AGENTS.md — Voice Desktop (Kotlin Multiplatform Audiobook Player)

This file is the single source of truth for any AI coding agent (DeepSeek Harness,
Claude Code, Cursor, Aider, etc.) working on this repository. Read it fully before
writing any code. Ambiguity in this file is a bug in this file — flag it, don't guess.

---

## 1. Project Summary

**Voice Desktop** is a cross-platform, local-first audiobook player inspired by the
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
| Logging              | SLF4J + Logback (or Napier for multiplatform)                    |
| Testing              | kotlin.test + JUnit5 + Turbine (for Flow) + Ktor MockEngine      |
| Build                | Gradle (Kotlin DSL) with version catalogs                        |
| Packaging (Linux)    | `packageDeb` + `packageAppImage` via Compose Desktop plugin      |

Rationale for VLCJ: LibVLC is the only mainstream backend that reliably exposes M4B
chapter markers on Linux, macOS, and Windows with the same API. Do not substitute
JavaFX Media, GStreamer, or a pure-Kotlin audio library unless you update this section
with a written justification and a chapter-navigation fallback plan.

### Required system packages (Linux)
