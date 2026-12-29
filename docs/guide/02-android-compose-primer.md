# 02 — Android & Compose crash course

[← Previous: What is CppLens?](01-what-is-cpplens.md) · [Index](../README.md) · [Next: Project map & build →](03-project-map-and-build.md)

This chapter is not a full Android course. It explains **only the concepts this app uses**, in the order you will meet them, with pointers to real files. Read it once and the rest of the guide will make sense.

---

## 1. An Android app is a set of components

| Concept | Plain-English meaning | In this app |
|---|---|---|
| **Activity** | One screen “window” managed by Android. | Exactly one: `MainActivity`. |
| **Manifest** | XML file that tells Android what the app contains and what permissions it needs. | `app/src/main/AndroidManifest.xml` |
| **Resource** | Files under `res/`: strings, colors, icons, themes. | `app/src/main/res/` |
| **Asset** | Raw file bundled in the APK, read by path. | `app/src/main/assets/textmate/` (C++ grammar) |
| **Application ID** | Unique package name on the device/Play Store. | `com.secure.codereviewer` |

This app uses **one Activity and zero Fragments**. All screens are Compose functions swapped inside that Activity. That is why there is no `navigation` library or XML layout files for screens.

### `MainActivity` at a glance

```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AuthStorage.init(applicationContext)
        HistoryStorage.init(applicationContext)
        lifecycleScope.launch { EditorSetup.preload(applicationContext) }
        setContent {
            CodeReviewerTheme { Surface { CodeReviewerApp() } }
        }
    }
}
```

- `onCreate` is the app’s entry point.
- `setContent { ... }` is where Compose takes over.
- `applicationContext` is a context that lives as long as the process (safe to keep in a singleton; an Activity context is not).

---

## 2. Compose: UI as functions

In the old Android world you wrote XML layouts and mutated views in Java. In Compose, **UI is Kotlin code**: a function annotated `@Composable` describes what should appear on screen.

```kotlin
@Composable
fun WelcomeScreen(onStart: () -> Unit, onLoginClick: () -> Unit) {
    Column {
        Text("CppLens")
        Button(onClick = onStart) { Text("Get Started") }
    }
}
```

Three things to internalise:

1. **Composables are functions, not objects.** They can take parameters (including lambdas such as `onStart`).
2. **Composables are re-executed.** When state they read changes, Compose calls them again. This is called **recomposition**.
3. **Composables should be free of side effects.** Do not write to a database directly in the middle of a composable body; use `LaunchedEffect` or callbacks.

### `Modifier`

Almost every Compose element accepts a `Modifier`. It is a chain of layout/appearance instructions:

```kotlin
Text(
    text = "Hello",
    modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp)
)
```

`Modifier.fillMaxWidth().padding(16.dp)` means “take all available width, then add 16dp padding inside”. Order matters.

### Units

- `dp` = density-independent pixel (layout sizes).
- `sp` = scale-independent pixel (text sizes, affected by the user’s font-size setting).

---

## 3. State and recomposition

This is the heart of Compose, and the app uses it everywhere.

```kotlin
var query by remember { mutableStateOf("") }

OutlinedTextField(
    value = query,
    onValueChange = { query = it }
)
```

- `mutableStateOf("")` creates an observable value.
- `by` is Kotlin property delegation: reading `query` reads the value, writing it updates it.
- `remember { ... }` keeps the value across recompositions. Without `remember`, it would reset to `""` every time the function runs again.
- When `query` changes, any composable that *read* it recomposes. Here, the text field updates.

### State hoisting

Good Compose code moves state **up** to a caller that can own it, and passes values down with callbacks up:

```
Caller owns state  ──value──▶  Child composable
       ▲                            │
       └──────── event ─────────────┘
```

Example from `MainApp.kt`:

```kotlin
var currentScreen by remember { mutableStateOf(Screen.Splash) }

WelcomeScreen(onStart = { currentScreen = Screen.Login })
```

`CodeReviewerApp` owns `currentScreen`; `WelcomeScreen` only reports “the user pressed start”.

### `remember` vs `rememberSaveable`

- `remember` survives recomposition, **not** Activity recreation (rotation, process death).
- `rememberSaveable` also survives those, by writing to the saved-instance-state bundle.

**Gotcha:** the app’s main navigation state uses plain `remember`:

```kotlin
var currentScreen by remember { mutableStateOf(Screen.Splash) }
```

So rotating the device restarts the app at the splash screen. See [chapter 14](14-known-issues-and-roadmap.md).

### `derivedStateOf`

When a value is *computed from* other state and expensive, wrap it:

```kotlin
val filteredItems by remember {
    derivedStateOf {
        if (query.isBlank()) viewModel.items
        else viewModel.items.filter { it.title.contains(query, ignoreCase = true) }
    }
}
```

`derivedStateOf` recomputes only when its inputs change, not on every recomposition. This is used in `HistoryScreen.kt`.

---

## 4. ViewModel: state that outlives a screen

A **ViewModel** is an object Android keeps alive across recompositions and configuration changes. It is the standard place for screen state and for starting background work.

```kotlin
class HistoryViewModel : ViewModel() {
    var items by mutableStateOf<List<HistoryUiItem>>(emptyList())
        private set

    fun loadInitial() {
        viewModelScope.launch { /* ... */ }
    }
}
```

Use it from Compose with:

```kotlin
val viewModel: HistoryViewModel = viewModel()
```

- `viewModel()` asks the current `ViewModelStoreOwner` (here, the Activity) for this VM, creating it if needed.
- Because there is no Navigation library, the store is the **Activity**. So `EditorViewModel` and `HistoryViewModel` survive leaving and re-entering their screens.
- `viewModelScope` is a coroutine scope that is cancelled automatically when the ViewModel is cleared.

### Compose state inside a ViewModel

The app declares VM properties as `mutableStateOf`:

```kotlin
var isAnalyzing by mutableStateOf(false)
```

Compose can observe these directly — no `LiveData` or `StateFlow` conversion needed. It is simple and works well for this app’s size.

---

## 5. Coroutines: doing work without freezing the UI

Android has a **main thread** that draws the UI. Anything slow on it (network, disk, JSON parsing, a 550 KB grammar file) freezes the app.

Kotlin **coroutines** let you write asynchronous code that looks sequential:

```kotlin
viewModelScope.launch {                 // starts on Main
    val response = withContext(Dispatchers.IO) {
        repository.getHistory()         // network/disk on a background thread
    }
    items = response.items.toUiItems()  // back on Main, safe to touch UI state
}
```

### The dispatcher rule used in this codebase

| Kind of work | Dispatcher |
|---|---|
| Network, disk, `ContentResolver`, first `SharedPreferences` read | `Dispatchers.IO` |
| CPU-heavy parsing/mapping/regex | `Dispatchers.Default` |
| Touching Compose state / Views | `Dispatchers.Main` (default in `viewModelScope` and `LaunchedEffect`) |

### Key building blocks you will see

| API | Purpose | Example file |
|---|---|---|
| `suspend fun` | A function that can pause without blocking a thread | `CodeRepository.analyzeCode` |
| `launch` | Fire-and-forget coroutine | `HistoryViewModel.fetch` |
| `async` / `await` | Run work concurrently and get a result | `EditorViewModel.analyzeCurrentCode` |
| `coroutineScope { }` | Group child coroutines; one failure cancels the rest | same |
| `withContext(IO)` | Switch dispatcher for a block | repositories, file I/O |
| `Flow` + `debounce` | React to rapid changes, only act after a pause | validation, editor sync |
| `collectLatest` | Cancel the previous collector body when a new value arrives | validation |
| `CancellationException` | Must be **rethrown**, never swallowed | all VM `catch` blocks |

### `LaunchedEffect`

A composable cannot call `suspend` functions directly. `LaunchedEffect(key)` starts a coroutine tied to the composition:

```kotlin
LaunchedEffect(initialContentKey) {
    if (initialContent != null) {
        editorViewModel.openContent(initialContent, initialFileName ?: "main.cpp")
        onInitialContentConsumed()
    }
}
```

It re-runs when `key` changes and is cancelled when the composable leaves the screen.

---

## 6. `AndroidView`: embedding a classic View

Sora is a traditional Android `View`, not a Compose component. Compose bridges the gap with `AndroidView`:

```kotlin
AndroidView(
    factory = { ctx -> CodeEditor(ctx).apply { /* set up once */ } },
    update = { editor -> /* called on recomposition */ },
    onRelease = { editor -> editor.release() }
)
```

- `factory` runs **once** and must be cheap — it runs on the main thread while the screen is appearing.
- `onRelease` is where you free native resources. Here it calls `editor.release()` to stop Sora’s analyzer thread.
- This app deliberately keeps `factory` minimal and does grammar loading asynchronously. See [chapter 06](06-the-editor.md).

---

## 7. Networking in one minute

**Retrofit** turns an interface into HTTP calls:

```kotlin
interface CodeApiService {
    @POST("analyze")
    suspend fun analyzeCode(@Body request: AnalyzeRequest): Response<AnalyzeResponse>
}
```

**Gson** converts JSON ↔ Kotlin data classes. Field-name differences are mapped with annotations:

```kotlin
data class AnalyzeResponse(
    @SerializedName("commented_code") val commented_code: String
)
```

**OkHttp interceptors** run on every request; this app uses one to attach the login token and one to log traffic in debug builds.

Full detail in [chapter 07](07-data-and-networking.md).

---

## 8. Local storage options used here

| Mechanism | Used for | File |
|---|---|---|
| `SharedPreferences` | Login token, user id/name/email | `data/local/AuthStorage.kt` |
| File in `cacheDir` | Last page of history as JSON | `data/local/HistoryStorage.kt` |
| Storage Access Framework (SAF) | User-picked `.cpp` files | `EditorViewModel`, `CodeInputScreen` |

**Beginner note:** `SharedPreferences` is a simple key–value file. `cacheDir` is a directory Android may delete when storage is low — fine for a cache, wrong for data the user expects to keep.

SAF is the modern Android way to open/save files: the user picks a file in a system dialog, and the app receives a `content://` **Uri** plus temporary permission. No broad storage permission is required.

---

## 9. How the layers fit together

```
┌──────────────────────────────────────────────┐
│  Compose UI  (ui/screens, ui/components)     │
│  • draws things, owns transient input state  │
└──────────────────────┬───────────────────────┘
                       │ calls functions / reads state
┌──────────────────────▼───────────────────────┐
│  ViewModel  (EditorViewModel, HistoryViewModel) │
│  • screen state, validation, orchestration    │
└──────────────────────┬───────────────────────┘
                       │ suspend calls
┌──────────────────────▼───────────────────────┐
│  Repository  (Auth, Code, Share, Quiz)       │
│  • error mapping, caching, IO dispatcher     │
│  Note: Favourites/Shares/Quiz screens call    │
│  their repository from the screen directly.   │
└───────────┬──────────────────────┬───────────┘
            │                      │
┌───────────▼─────────┐  ┌─────────▼───────────┐
│  Retrofit API       │  │  Local storage      │
│  (data/api)         │  │  (data/local)       │
└───────────┬─────────┘  └─────────────────────┘
            │ HTTPS/HTTP
            ▼
      Python backend
```

Not every screen uses every layer. Login/Signup skip ViewModels and call `AuthRepository` directly from a `rememberCoroutineScope()`. That is a shortcut, explained in [chapter 08](08-authentication.md).

---

## 10. Things that will look strange but are normal

| You will see | Meaning |
|---|---|
| `remember { mutableStateOf(...) }` | State that resets when the composable is recreated |
| `by` after a `var` | Kotlin delegation; lets you use the state as a normal variable |
| `Modifier.weight(1f)` inside a `Row`/`Column` | Share leftover space proportionally |
| `@OptIn(ExperimentalMaterial3Api::class)` | Acknowledge use of an experimental API |
| `!!` | “Trust me, not null” — avoid adding more of these |
| `runCatching { }` | Kotlin try/catch that returns a `Result` |
| `onSuccess` / `onFailure` | Consumers of a `Result` |
| `Dispatchers.IO` | Background thread pool for blocking work |
| `snapshotFlow { }` | Turns Compose state reads into a cold `Flow` |

---

[← Previous: What is CppLens?](01-what-is-cpplens.md) · [Index](../README.md) · [Next: Project map & build →](03-project-map-and-build.md)
