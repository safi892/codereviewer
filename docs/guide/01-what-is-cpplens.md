# 01 — What is CppLens?

[Index](../README.md) · [Next: Android & Compose crash course →](02-android-compose-primer.md)

## The one-paragraph version

**CppLens** is an Android app for reviewing C++ code. You paste code, open a file from your phone, or write code in a built-in editor. The app sends that code to a separate **analysis server** (a Python program running on a laptop or server). The server uses an AI model to explain the code, produce a commented version, check syntax, and optionally rewrite recursive functions into loops. The app displays the results in a documentation screen and keeps a history of past analyses.

The Android application ID is `com.secure.codereviewer`, but the product name shown in the UI is **CppLens**.

## Two programs, one feature

This is the single most important idea to understand before reading any code:

```
┌──────────────────────────────┐        HTTP / JSON        ┌──────────────────────────────┐
│  Android app (this repo)     │  ───────────────────────▶ │  Analysis backend            │
│  Kotlin + Jetpack Compose    │                           │  Python + AI model           │
│                              │  ◀─────────────────────── │  (NOT in this repo)          │
│  • UI, editor, navigation    │                           │  • /analyze                  │
│  • login + token storage     │                           │  • /validate-code            │
│  • sends code, shows results │                           │  • /optimize                 │
│  • caches history offline    │                           │  • /defects, /deduplicate    │
│  • sharing + quizzes         │                           │  • /shares/*, /quizzes/*     │
└──────────────────────────────┘                           │  • /users/top, /auth/*       │
                                                           └──────────────────────────────┘
```

- **The client does no AI work.** It is a well-dressed HTTP client with a code editor.
- **The backend does all the heavy work.** Syntax parsing, AI inference, database, user accounts.
- If the backend is not running, the app can still start, but login and analysis will fail.

The backend’s contract is documented in [../API.md](../API.md), [../AUTH.md](../AUTH.md) and [../ANDROID_HISTORY.md](../ANDROID_HISTORY.md). Its install steps are in [../SETUP.md](../SETUP.md).

## What a user can do

| Feature | Where in the UI | What happens behind the scenes |
|---|---|---|
| Create an account | Signup screen | `POST /auth/register`, token saved locally |
| Log in | Login screen | `POST /auth/login`, token saved locally |
| Paste code | Dashboard → Analyze → Code Input | Local text field only |
| Open a `.cpp`/`.h` file | Code Input → Browse Files, or Editor → Open | Android Storage Access Framework |
| Write/edit C++ | Editor | Embedded Sora code editor with C++ syntax highlighting |
| Get live syntax feedback | Editor, thin status bar | Debounced `POST /validate-code` (tree-sitter on server) |
| Apply a suggested auto-fix | Editor, “Auto-Fix” pill | Server returns corrected code; app replaces editor text |
| Explain + comment code | Editor → Analyze Code | `POST /analyze` (long-running AI call) |
| Convert recursion to a loop | Editor → Optimize | `POST /optimize`, returns rewritten code + verification |
| Read the results | Documentation screen | Three tabs: Overview, Explanation, Code |
| Copy results | Documentation / results sheet | Android clipboard |
| Re-open results in the editor | Documentation → Open in Code Editor | Navigation back to Editor with new content |
| Find deterministic defects | Editor analysis | `POST /defects` |
| Remove duplicates across files | Editor → Multi-file dedupe | `POST /deduplicate` |
| Save favourites | Editor star / Favourites card | Local SQLite (`FavoritesDbHelper`) |
| Share code with another user | Documentation share icon, Shared with me / Shared by me | `POST /shares`, inbox/sent/stats/history/read/return/delete |
| Create, submit and grade quizzes | Dashboard → Coding Quizzes | 7 `/quizzes/*` endpoints (incl. per-student attempt history) |
| Browse past analyses | History tab | `GET /analyze/history` with pagination + local cache |
| Review/change account, log out | Settings | `POST /auth/logout`, local storage cleared |

## What the app is **not**

Setting expectations correctly prevents a lot of confusion:

- **Not a compiler.** It never builds or runs your C++.
- **Not offline.** Analysis, optimization, validation, sharing and quizzes all need the server. Only the *last fetched page* of history is cached; favourites live in local SQLite.
- **Not a git client.** There is no repository, branch or diff support.
- **Not a multi-language editor.** The syntax grammar loaded is C++ (`source.cpp`); the backend is C++-focused too.
- **Not using Android Navigation.** Screens are switched by a hand-written `enum` + `when` block (see [chapter 04](04-startup-and-navigation.md)).

## The core loop in one picture

```
User has C++ code
        │
        ▼
┌───────────────────┐     POST /analyze       ┌──────────────────┐
│  Editor screen    │ ──────────────────────▶ │  AI backend      │
│  (Sora editor)    │                         │                  │
│                   │ ◀────────────────────── │  explanation     │
│  optional:        │     commented code      │  commented code  │
│  POST /optimize   │                         │  needs_review    │
└─────────┬─────────┘                         └──────────────────┘
          │
          ▼
┌───────────────────┐
│ Documentation     │  Overview / Explanation / Code
│ screen            │  Copy · Open in editor
└───────────────────┘
          │
          ▼
   (server also stores it → History tab)
```

## A concrete example

The user writes:

```cpp
int factorial(int n) {
    if (n <= 1) return 1;
    return n * factorial(n - 1);
}
```

and taps **Analyze Code**. The app sends roughly:

```json
{
  "code": "int factorial(int n) {\n    if (n <= 1) return 1;\n    return n * factorial(n - 1);\n}",
  "output_language": "english",
  "source": "android"
}
```

The server replies with an `AnalyzeResponse`:

```json
{
  "input_code": "int factorial(int n) { ... }",
  "commented_code": "// Computes n! recursively.\nint factorial(int n) { ... }",
  "explanation": "This function computes the factorial of n ...",
  "needs_review": false
}
```

If the user also enabled the optimizer (or pressed **Optimize**), the app additionally sends `POST /optimize` and receives a loop-based rewrite plus `changed`, `verified`, `speedup` and `note` fields. The Documentation screen shows both versions and lets the user switch between them.

## Key facts

| Fact | Value |
|---|---|
| Language | Kotlin 2.0.21 |
| UI toolkit | Jetpack Compose + Material 3 |
| Min Android version | 7.0 (API 24) |
| Target/compile SDK | 36 |
| Editor library | Sora Editor 0.23.0 + TextMate grammar |
| Networking | Retrofit 2.11 + OkHttp + Gson |
| Local persistence | `SharedPreferences` (auth) + one JSON file (history cache) + local SQLite (favourites) |
| Navigation | Custom `enum Screen` state machine (20 routes) |
| Tests | 5 JVM test files (27 tests) + 1 instrumented template |
| Backend | Separate Python service, configured in `local.properties` |

## Where the app starts

If you only remember one thing: execution begins in:

```
app/src/main/AndroidManifest.xml      → declares MainActivity as the launcher
app/.../MainActivity.kt               → onCreate(): init storage, preload grammar, show Compose UI
app/.../ui/screens/MainApp.kt         → CodeReviewerApp(): decides which screen to show
```

Everything else is reached from there. [Chapter 04](04-startup-and-navigation.md) walks through it step by step.

---

[Index](../README.md) · [Next: Android & Compose crash course →](02-android-compose-primer.md)
