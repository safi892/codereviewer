# CppLens Documentation

This folder holds two kinds of documentation:

1. **Reference notes** (`docs/*.md`) — short specs for the backend API, auth and setup.
2. **The beginner guide** (`docs/guide/`) — a long, beginner-friendly explanation of how the Android app actually works, written from the source code in this repository.

If you are new to Android, Kotlin or this project, **start with the guide** and read it in order. Each chapter builds on the previous one and links to the next.

---

## The beginner guide

| # | Chapter | What it answers |
|---|---------|-----------------|
| 01 | [What is CppLens?](guide/01-what-is-cpplens.md) | What the app does, who talks to whom, the big picture |
| 02 | [Android & Compose crash course](guide/02-android-compose-primer.md) | The minimum Android/Kotlin concepts you need to read this code |
| 03 | [Project map & build system](guide/03-project-map-and-build.md) | Every folder, Gradle file, dependency and config value |
| 04 | [Startup & navigation](guide/04-startup-and-navigation.md) | `MainActivity`, splash, the hand-written screen state machine |
| 05 | [Screens tour](guide/05-screens-tour.md) | What each screen shows and what it calls |
| 06 | [The editor explained](guide/06-the-editor.md) | Sora, syntax highlighting, text sync, validation, analyze/optimize |
| 07 | [Data & networking](guide/07-data-and-networking.md) | Retrofit, Gson, repositories, errors, timeouts |
| 08 | [Authentication](guide/08-authentication.md) | Signup, login, token storage, logout, security caveats |
| 09 | [History & offline cache](guide/09-history-and-offline-cache.md) | Pagination, caching, search, offline fallback |
| 10 | [State, coroutines & performance](guide/10-state-and-concurrency.md) | Who owns which state, threads, debounce, cancellation |
| 11 | [Theme & UI components](guide/11-theme-and-components.md) | Colors, typography, reusable cards, layout patterns |
| 12 | [Build, run & debug](guide/12-run-and-debug.md) | First run checklist and a troubleshooting table |
| 13 | [End-to-end walkthroughs](guide/13-end-to-end-walkthroughs.md) | Numbered traces of the 6 main user journeys |
| 14 | [Known issues & roadmap](guide/14-known-issues-and-roadmap.md) | Bugs, dead code, security gaps and suggested fixes |
| 15 | [Glossary](guide/15-glossary.md) | Every term used in the guide, in plain English |
| 16 | [File-by-file code map](guide/16-code-map.md) | “I want to change X — which file do I open?” |

### How-to chapters (extending the app)

These three are practical recipes. Read 17 → 18 → 19 if you want to add a feature end to end; each one stands alone if you only need one piece.

| # | Chapter | What it teaches |
|---|---------|-----------------|
| 17 | [Adding a new API](guide/17-adding-a-new-api.md) | DTO → Retrofit method → repository → ViewModel, plus error handling and a POST example |
| 18 | [Adding a new screen](guide/18-adding-a-new-screen.md) | `Screen` enum, `when` branch, navigation, data passing, back handling, previews |
| 19 | [New UI with API data](guide/19-ui-with-api-data.md) | Async dropdowns, searchable dropdowns, loading/error/empty states, forms, dialogs, accessibility |

### Suggested reading paths

- **Total beginner:** 01 → 02 → 03 → 04 → 05 → 13 → 06 → 07 → 08 → 09 → 10 → 11 → 12 → 14 → 15 → 16
- **Android developer, new to this repo:** 01 → 03 → 04 → 13 → 06 → 07 → 16
- **Just need to change something:** [16 — Code map](guide/16-code-map.md) → the relevant chapter
- **Building a new feature (API + screen + UI):** 07 → 17 → 18 → 19
- **Reviewing quality/security:** 07 → 08 → 14

---

## Reference notes (pre-existing)

| File | Contents |
|------|----------|
| [API.md](API.md) | Backend endpoints and JSON payloads |
| [AUTH.md](AUTH.md) | SQLite schema for users/sessions and what Android should store |
| [ANDROID.md](ANDROID.md) | Minimal integration notes for the analyze/register/login flows |
| [ANDROID_HISTORY.md](ANDROID_HISTORY.md) | History endpoint contract and pagination |
| [SETUP.md](SETUP.md) | How the Python backend is installed and started |
| [PERFORMANCE.md](PERFORMANCE.md) | Detailed notes on the performance fixes already applied |

> **Important:** the Python backend is **not** in this repository. This repo contains only the Android client. The backend lives at the URL configured in `local.properties` (`api.base.url`).

---

## Conventions used in the guide

- File paths are always relative to the repository root, e.g. `app/src/main/java/com/secure/codereviewer/MainActivity.kt`.
- “VM” means ViewModel.
- Diagrams are [Mermaid](https://mermaid.js.org); GitHub and most Markdown viewers render them. If yours does not, the same flow is always described in text underneath.
- Line numbers are avoided on purpose (they drift). Functions and classes are named instead.
- **Beginner note** boxes explain a concept the first time it appears.
- **Gotcha** boxes point at something that looks like a bug or is easy to misread.

---

*Generated from the source at commit `02f416e` (branch `main`).*
