# Functionality guides — UI + data, hide/unhide, restyle, reuse

One file per functionality. Each answers the same four questions:

1. **How does it work?** — screens/routes, key composables/functions, where data comes from.
2. **How do I update the UI design?** — the exact file/token/literal to change.
3. **How do I hide / unhide it?** — entry-point hide vs whole-feature hide, and how to reverse.
4. **How do I show the same thing on another screen?** — the reuse steps.

| # | File | Covers |
|---|------|--------|
| 01 | [Auth & navigation](01-auth-navigation.md) | Splash, Welcome, Login, Signup, `Screen` routing in `MainApp`, bottom navigation |
| 02 | [Dashboard](02-dashboard.md) | Welcome card, stat/action cards, Library cards, Recent Session |
| 03 | [Code input & editor](03-editor.md) | CodeInput screen, Editor + `EditorViewModel`, MultiFile dedupe |
| 04 | [Analysis & documentation](04-analysis-documentation.md) | Analyze/validate/optimize/defects, Documentation tabs, tappable function names |
| 05 | [History & favourites](05-history-favourites.md) | server history + local cache, local SQLite favourites |
| 06 | [Code sharing](06-sharing.md) | send dialog, Shared with me / Shared by me, stats header, Settings people lists (**deep dive:** [../SHARING.md](../SHARING.md), [../SHARING_UI.md](../SHARING_UI.md)) |
| 07 | [Settings, top users & privacy](07-settings-and-misc.md) | Settings sections, TopUsers, PrivacyPolicy |
| 08 | [Coding quizzes](08-quizzes.md) | teacher-assigned C++ quizzes, automated compile + rule checks, per-student reports |

These files are **not committed by an automatic process** — they are plain docs in
the repo. Nothing in this folder runs.

---

## Universal recipes (used by every functionality)

### Where the switches live

`app/src/main/java/com/secure/codereviewer/AppConfig.kt` — compile-time `const val`
flags, e.g. `SHOW_SHARES`, `SHOW_FAVORITES`. Change value + rebuild = hide/unhide.
There is no runtime/server toggle for UI visibility.

The standard pattern for a new toggle:

```kotlin
// AppConfig.kt
/** Show the "X" card/section. false = hidden; data/API unaffected. */
const val SHOW_X = true

// Call site
if (AppConfig.SHOW_X) {
    XCard(...)
}
```

### Routing pattern (MainApp.kt)

Screens are a hand-written state machine, not Navigation Component:

```kotlin
enum class Screen { Splash, Welcome, Login, /* … */ Documentation, Settings }

var currentScreen by remember { mutableStateOf(Screen.Splash) }
when (currentScreen) {
    Screen.Dashboard -> DashboardScreen(onOpenX = { currentScreen = Screen.X })
    Screen.X -> XScreen(onBack = { currentScreen = Screen.Dashboard }, /* data callbacks */)
}
```

- **Add a screen:** add the enum value → add the `when` branch → add a callback on
  the screen that links to it → if it is reached by the bottom bar, add a
  `Triple(Screen.X, "Label", icon)` in `AppBottomNavigation.kt`.
- **Data into a screen:** pass a payload object (`pendingDoc`, `pendingEditorContent`
  style `remember` state in `MainApp`), or let the screen load its own data with
  `LaunchedEffect` + repository (preferred — see Sharing/Settings).
- **Back target:** `onBack` sets the previous screen. System back exits the app on
  screens without a `BackHandler` — that is pre-existing behaviour, not a bug in
  your feature.

### Data pattern (repository)

```
Screen (state: remember/LaunchedEffect or ViewModel)
  -> Repository (Dispatchers.IO, Result<T>, parses {detail}/{message} errors)
       -> RetrofitClient.api.<endpoint>()     (bearer token added by interceptor)
            -> FastAPI backend
```

New features follow this. **Exceptions in the current code:** `TopUsersScreen` and
`MultiFileScreen` call `RetrofitClient.api` directly — copy the repository pattern
for new code, not that one.

### Design tokens

| Concern | File |
|---------|------|
| Colours | `ui/theme/Color.kt` (`CppThemePrimary`, `CppThemePrimarySubtle`, `CppThemeBackground`, text/divider/success/error/warning tokens) |
| Typography | `ui/theme/Type.kt` (`MaterialTheme.typography.*`) |
| Shared widgets | `ui/components/SharedComponents.kt` (`DashboardLinkCard`, `AnalysisHistoryItem`, `StatCard`, `ActionCard`, …), `ui/components/AppBottomNavigation.kt` |

⚠ Shared widgets/tokens affect **every** screen using them (e.g. restyling
`DashboardLinkCard` also restyles Favourites). For a one-screen change, edit the
call site (pass different colours/icons/text) or copy the composable.

### Hide levels (pick the smallest that does the job)

| Level | What it does | How |
|-------|--------------|-----|
| 1. Entry point | card/row/menu item disappears; screen unreachable from UI but still in code | `AppConfig` flag, or wrap the entry composable in `if (false)` |
| 2. Section inside a screen | one block of a screen disappears | wrap that block in `if (AppConfig.SHOW_X)` / delete its call + restore from git |
| 3. Whole screen | route gone | remove the `when` branch in `MainApp`, its callbacks, and entry points; unhide = git revert |

Hiding UI never deletes data and never disables the backend/API.

### Show the same thing on another screen (checklist)

1. Does a composable already render it? Reuse it (most lists/cards are functions:
   `ShareCard`, `SharingPeopleGroup`, `AnalysisHistoryItem`, `DashboardLinkCard`…).
   If it takes data as parameters, just call it with the new screen’s data.
2. Screen is screen-private (`private fun`)? Change it to `internal fun` and move
   it to a `*Components.kt` file in the same package (see `ShareComponents.kt`).
3. Needs data? Add/extend a repository call (`ShareRepository`-style `Result<T>`
   on IO). Never compute counts/groups on the client from a page — ask the API
   (see `/shares/stats`).
4. Needs navigation? Add callback parameters up to `MainApp` and a `when` branch.
5. Rebuild, install on the emulator, and check **both** the old and new screens.
