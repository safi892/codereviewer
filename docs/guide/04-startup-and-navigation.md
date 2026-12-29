# 04 — Startup & navigation

[← Previous: Project map & build](03-project-map-and-build.md) · [Index](../README.md) · [Next: Screens tour →](05-screens-tour.md)

This chapter follows the app from the moment Android launches it to the moment you can tap a button, and explains the entire navigation system (`CodeReviewerApp` in `ui/screens/MainApp.kt`).

---

## 1. The launch sequence

```mermaid
sequenceDiagram
    participant OS as Android
    participant MA as MainActivity
    participant AS as AuthStorage
    participant HS as HistoryStorage
    participant ES as EditorSetup
    participant UI as CodeReviewerApp

    OS->>MA: onCreate()
    MA->>AS: init(applicationContext)
    MA->>HS: init(applicationContext)
    MA->>ES: preload(applicationContext)  (background)
    MA->>UI: setContent { CodeReviewerTheme { ... } }
    UI->>UI: Screen.Splash (1.2 s)
    UI->>AS: isLoggedIn() on Dispatchers.IO
    alt logged in
        UI->>UI: Screen.Dashboard
    else not logged in
        UI->>UI: Screen.Welcome
    end
```

### Step 1 — `MainActivity.onCreate`

```kotlin
AuthStorage.init(applicationContext)
HistoryStorage.init(applicationContext)
```

Both are `object` singletons that hold an `applicationContext`. They must be initialised before any other code reads preferences or the cache file.

Why not pass a Context into every function? Because `AuthStorage` is called from an OkHttp interceptor, where no Activity/Context is available. A singleton initialised once is the pragmatic choice at this app’s size.

### Step 2 — Preload the editor grammar

```kotlin
lifecycleScope.launch { EditorSetup.preload(applicationContext) }
```

- `lifecycleScope` is tied to the Activity.
- `preload` immediately switches to `Dispatchers.IO` and parses the 550 KB grammar and the theme **once**.
- This makes the first open of the Editor fast; without it, the parse would happen on the main thread and freeze the UI.

It is fire-and-forget: the splash screen does not wait for it.

### Step 3 — Compose takes over

```kotlin
setContent {
    CodeReviewerTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            CodeReviewerApp()
        }
    }
}
```

`CodeReviewerTheme` installs the colour scheme and typography; `Surface` paints the background; `CodeReviewerApp` is the whole app.

---

## 2. `CodeReviewerApp` — the router

File: `ui/screens/MainApp.kt`

### The screen list

```kotlin
enum class Screen {
    Splash, Welcome, Login, Signup,
    Dashboard, History, CodeInput, Editor,
    Favorites, Shared, SentShares,
    Quizzes, CreateQuiz, QuizSubmit, QuizReport,
    MultiFile, TopUsers,
    Documentation, Settings, PrivacyPolicy
}
```

That is the complete navigation graph: **20 routes**. There are no route paths, no arguments and no back stack.

### The current screen

```kotlin
var currentScreen by remember { mutableStateOf(Screen.Splash) }
```

Every navigation action is just an assignment:

```kotlin
onStart = { currentScreen = Screen.Login }
```

### Splash → next screen

```kotlin
LaunchedEffect(currentScreen) {
    if (currentScreen == Screen.Splash) {
        delay(1200)
        val loggedIn = withContext(Dispatchers.IO) { AuthStorage.isLoggedIn() }
        currentScreen = if (loggedIn) Screen.Dashboard else Screen.Welcome
    }
}
```

- `LaunchedEffect(currentScreen)` restarts whenever the screen changes; the `if` makes it a no-op unless we are on Splash.
- The 1200 ms delay is purely cosmetic (a brand splash).
- The first `SharedPreferences` read can block on disk, so it runs on IO. After that, reads are served from memory.
- “Logged in” is just the boolean stored at login — the app does **not** validate the token at startup. An expired token is only discovered when a request returns 401.

**Gotcha:** the splash delay plus `remember` (not `rememberSaveable`) means every rotation shows the splash again for 1.2 s and then re-checks login.

### The bottom bar

```kotlin
val showBottomBar = currentScreen in listOf(
    Screen.Dashboard, Screen.History, Screen.Editor, Screen.Settings
)
```

Only the four primary destinations show the bottom navigation. All other screens are “pushed” screens with their own top-bar back arrow.

The bar itself (`ui/components/AppBottomNavigation.kt`) is a Material 3 `NavigationBar` with four items. Selecting an item simply sets `currentScreen`.

---

## 3. Full navigation map

| From | Action | To |
|---|---|---|
| Splash | not logged in | Welcome |
| Splash | token stored | Dashboard |
| Welcome | Get Started | Login |
| Login | success | Dashboard |
| Login | Sign Up | Signup |
| Signup | success | Dashboard |
| Signup | Login | Login |
| Dashboard | Analyze | CodeInput |
| Dashboard | Editor card | Editor |
| Dashboard | Favourites | Favorites |
| Dashboard | Shared with me | Shared |
| Dashboard | Shared by me | SentShares |
| Dashboard | Coding Quizzes | Quizzes |
| CodeInput | back | Dashboard |
| CodeInput | Analyze / Open in Editor | Editor |
| Editor | back | Dashboard |
| Editor | Multi-file dedupe | MultiFile |
| Editor | Analyze / Optimize | Documentation |
| History | tap a row | Documentation |
| Favorites | back | Dashboard |
| Favorites | open in editor | Editor |
| Shared / SentShares | back | Dashboard |
| Shared / SentShares | open a share | Documentation |
| Shared / SentShares | edit and send back | Editor |
| Documentation | back | `docOriginScreen` (Editor, History, Shared or SentShares) |
| Quizzes | back | Dashboard |
| Quizzes | Create Quiz | CreateQuiz |
| Quizzes | open assigned quiz | QuizSubmit |
| Quizzes | open report (teacher) | QuizReport |
| CreateQuiz | back / created | Quizzes |
| QuizSubmit / QuizReport | back | Quizzes |
| MultiFile | back | Dashboard |
| TopUsers | back | Dashboard (**no live entry point** in UI) |
| Settings | Privacy Policy | PrivacyPolicy |
| PrivacyPolicy | back | Settings |
| Settings | Logout | Welcome |

Bottom bar (visible only on Dashboard, History, Editor, Settings):

```
Dashboard ⇄ History ⇄ Editor ⇄ Settings
```

`Documentation` has a defensive guard: if `pendingDoc` is null it immediately sends the user back to `Editor`.

---

## 4. How data travels between screens

There is no navigation library to pass arguments, so `CodeReviewerApp` keeps **`remember` variables** that the next screen reads. This is the most important mechanic to understand in `MainApp.kt`.

### A) Content pushed into the Editor

```kotlin
var pendingEditorContent by remember { mutableStateOf<String?>(null) }
var pendingEditorFileName by remember { mutableStateOf<String?>(null) }
var pendingEditorContentKey by remember { mutableIntStateOf(0) }
```

When Code Input or Documentation wants to open code in the Editor:

```kotlin
pendingEditorContent = code
pendingEditorFileName = fileName
pendingEditorContentKey += 1      // forces the LaunchedEffect to re-run
currentScreen = Screen.Editor
```

Inside `EditorScreen`:

```kotlin
LaunchedEffect(initialContentKey) {
    if (initialContent != null) {
        editorViewModel.openContent(initialContent, initialFileName ?: "main.cpp")
        onInitialContentConsumed()          // clears pending values in MainApp
    }
}
```

Why the `key` counter? Suppose the user opens code A, edits it, then opens code B from History. Both actions set `pendingEditorContent`, but if the screen was already showing the Editor, a `LaunchedEffect(initialContent)` would not re-run because… actually it would, since the string changes. The counter also handles the case where the *same* string is opened twice, and makes the intent explicit. After consumption the content is set back to `null`, so the counter is the reliable trigger.

**Beginner note:** this pattern is a manual replacement for navigation arguments. A Navigation-Compose route with an argument would do the same thing more safely.

### B) Analysis results pushed into Documentation

```kotlin
var pendingDoc by remember { mutableStateOf<DocumentationPayload?>(null) }
var docOriginScreen by remember { mutableStateOf(Screen.Editor) }
```

`DocumentationPayload` is one immutable object (it replaces the old seven `pendingDoc*` variables). `docOriginScreen` implements a one-level back stack: Documentation’s back arrow returns to wherever the user came from.

- From **Editor** → Analyze/Optimize builds the payload, sets `docOriginScreen = Screen.Editor`.
- From **History** → `DocumentationPayload.fromHistory(...)` rebuilds the payload (function names are derived from the saved commented code), sets `docOriginScreen = Screen.History`.
- From **Shared / SentShares** → `DocumentationPayload.fromShare(...)` builds a read-only payload, sets `docOriginScreen` to that list.

Documentation also receives `onOpenInEditor`, which pushes code back into the Editor using mechanism A.

### D) Editing a share to return

```kotlin
var pendingReturnShare by remember { mutableStateOf<ShareItem?>(null) }
var pendingReturnOrigin by remember { mutableStateOf(Screen.Shared) }
var activeQuizId by remember { mutableIntStateOf(0) }
```

`pendingReturnShare` is non-null while the Editor is editing a share to send updated code back. `pendingReturnOrigin` chooses the back/return destination. `activeQuizId` passes the selected quiz id into `QuizSubmit` and `QuizReport`; it is `remember` state, so it is lost on rotation.

### C) Bottom-bar warnings

Because navigation is a plain `when`, there is no “back stack” to pop:

- Documentation → back → `docOriginScreen`, then that variable is left as-is. If you then navigate somewhere else and return to Documentation via a different path, the newly chosen origin overwrites it.
- Android’s **system back button / gesture is not handled at all** (no `BackHandler`). Pressing it exits the Activity from any screen. This is a known issue ([chapter 14](14-known-issues-and-roadmap.md)). Users must use the in-app arrows.

---

## 5. The `when` block

```kotlin
when (currentScreen) {
    Screen.Splash        -> SplashScreen()
    Screen.Welcome       -> WelcomeScreen(...)
    Screen.Login         -> LoginScreen(...)
    ...
}
```

Each branch constructs a composable and passes lambdas for navigation. There is no `NavHost`, no `NavController`, no back stack — switching screens **disposes** the previous composable’s UI tree (but not its ViewModel, see next section).

### What survives screen switches?

| Thing | Survives? | Why |
|---|---|---|
| Compose UI of the screen | ❌ | It leaves the composition |
| `remember` state inside a screen | ❌ | Destroyed with the composition |
| `remember` state in `CodeReviewerApp` | ✅ | Parent stays in composition |
| Activity-scoped ViewModels (`EditorViewModel`, `HistoryViewModel`) | ✅ | Owned by the Activity store |
| Module singletons (`AuthStorage`, `HistoryStorage`) | ✅ | Process-wide |
| Auth token | ✅ | Written to disk |

This is why the Editor keeps your text when you visit History and come back: the **ViewModel** survives, even though `EditorScreen` was destroyed and is recreated. The `AndroidView` is recreated and seeded from `editorViewModel.currentContent`.

**Subtle consequence:** if you type and immediately switch tabs before the 250 ms debounce fires, the last few keystrokes may not reach the ViewModel and are lost when the screen is recreated. Pressing Analyze/Save flushes synchronously, so those paths are safe. See [chapter 06](06-the-editor.md#5-text-synchronisation).

---

## 6. Scaffolding and insets

`CodeReviewerApp` wraps everything in a `Scaffold` whose only job is the bottom bar:

```kotlin
Scaffold(bottomBar = { if (showBottomBar) AppBottomNavigation(...) }) { padding ->
    Box(modifier = Modifier.padding(bottom = if (showBottomBar) padding.calculateBottomPadding() else 0.dp)) {
        when (currentScreen) { ... }
    }
}
```

Each individual screen also has its own `Scaffold` (for its top bar). So the UI is **nested scaffolds**. It works, but it is a common source of double padding/inset bugs. A cleaner design would have a single Scaffold and let screens provide only content + top bar.

---

## 7. Logout path

1. Settings → Logout button.
2. `SettingsScreen` sets `isLoggingOut = true`, launches a coroutine, calls `authRepository.logout()`.
3. `AuthRepository.logout()` calls `POST /auth/logout` (ignoring failure), then:
   - `AuthStorage.logout()` — clears all preferences,
   - `HistoryStorage.clearHistoryCache()` — deletes the cache file.
4. `onLogout()` in `MainApp` calls `AuthStorage.logout()` **again** (harmless) and sets `currentScreen = Screen.Welcome`.
5. Because route state is not a real back stack, pressing system back from Welcome exits the app rather than returning to Settings. That is the desired privacy behaviour anyway.

---

## 8. Mental checklist while reading `MainApp.kt`

When you open the file, read it in this order:

1. `enum Screen` — all destinations.
2. `remember` variables — state shared between screens.
3. `LaunchedEffect` — splash logic.
4. `showBottomBar` — where navigation is visible.
5. The `when` — every screen and its callbacks.
6. `SplashScreen()` — the only screen defined in this file.

If you understand those six pieces, you understand navigation in CppLens.

---

[← Previous: Project map & build](03-project-map-and-build.md) · [Index](../README.md) · [Next: Screens tour →](05-screens-tour.md)
