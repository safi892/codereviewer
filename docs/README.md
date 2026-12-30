# CppLens Documentation

This folder holds three kinds of documentation:

1. **Reference notes** (`docs/*.md`) — short specs for the backend API, auth, sharing and setup.
2. **Functionality guides** (`docs/features/`) — one page per feature: screens, data, restyle, hide/unhide, reuse.
3. **The beginner guide** (`docs/guide/`) — a long, beginner-friendly explanation of how the Android app actually works, written from the source code in this repository.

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
| 13 | [End-to-end walkthroughs](guide/13-end-to-end-walkthroughs.md) | Numbered traces of the main user journeys (A–I) |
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

### Research notes

| # | Chapter | What it covers |
|---|---------|----------------|
| 20 | [Function-level breakdown: research and design](guide/20-function-level-breakdown-research.md) | Feasibility of a per-function documentation view, backed by a real 110-line example, with a functionality inventory and phased roadmap |

### Deep-dive reference (code, UI, screens, APIs)

Chapters 21–24 are reference manuals rather than a linear story. Use them when you are building or reviewing something specific.

| # | Chapter | What it answers |
|---|---------|-----------------|
| 21 | [Design system & UI cookbook](guide/21-design-system-and-ui-cookbook.md) | Every colour/text/spacing token, the full component catalogue, layouts, states, accessibility and the design review checklist |
| 22 | [Screen anatomy atlas](guide/22-screen-anatomy-atlas.md) | Per-screen route, state, layout, code pattern, API touchpoints, failure modes and “where do I change X?” |
| 23 | [API reference in depth](guide/23-api-reference-deep-dive.md) | Every endpoint, DTO field, error path, compatibility rule, curl recipe and security fix |
| 24 | [Code style & patterns](guide/24-code-style-and-patterns.md) | Package layout, naming, composable/state/modifier rules, coroutines, testing, performance patterns and an honest smell inventory |

### Suggested reading paths

- **Total beginner:** 01 → 02 → 03 → 04 → 05 → 13 → 06 → 07 → 08 → 09 → 10 → 11 → 12 → 14 → 15 → 16
- **Android developer, new to this repo:** 01 → 03 → 04 → 13 → 06 → 07 → 16
- **Just need to change something:** [16 — Code map](guide/16-code-map.md) → the relevant chapter
- **Building a new feature (API + screen + UI):** 07 → 17 → 18 → 19
- **Designing or restyling UI:** 11 → 21 → 22
- **Touching networking or contracts:** 07 → 17 → 23
- **Writing/reviewing code:** 02 → 10 → 24
- **Planning the per-function documentation view:** 06 → 19 → 20
- **Reviewing quality/security:** 07 → 08 → 14 → 23 (section 10)

---

## Reference notes (pre-existing)

| File | Contents |
|------|----------|
| [API.md](API.md) | Backend endpoints and JSON payloads |
| [AUTH.md](AUTH.md) | SQLite schema for users/sessions and what Android should store |
| [ANDROID.md](ANDROID.md) | Minimal integration notes for the analyze/register/login flows |
| [ANDROID_HISTORY.md](ANDROID_HISTORY.md) | History endpoint contract and pagination |
| [SHARING.md](SHARING.md) | Code sharing between users end to end: table, API, service rules, Android screens, tests |
| [SHARING_UI.md](SHARING_UI.md) | Sharing screens: where they show, restyling, hide/unhide switches |
| [SHARE_UPDATES_AND_HISTORY.md](SHARE_UPDATES_AND_HISTORY.md) | Returning updated code and the per-share update history |
| [QUIZZES.md](QUIZZES.md) | Coding quizzes: endpoints, rules, tables, known limits |
| [features/](features/README.md) | Per-functionality UI + data guides: where each feature shows, how to restyle it, hide/unhide it, and reuse it on other screens (includes [08-quizzes.md](features/08-quizzes.md)) |
| [CALLABLE_CODE.md](CALLABLE_CODE.md) | How function names in the code block become tappable, and how to link definitions again |
| [SETUP.md](SETUP.md) | Android app build setup and how to start the separate Python backend |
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

*Generated from the source at commit `63c6f83` (branch `main`), covering the per-function reader, splash title, sharing updates/history, favourites, coding quizzes (incl. attempt history) and documentation.*
