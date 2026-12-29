# 10 — State, coroutines & performance

[← Previous: History & offline cache](09-history-and-offline-cache.md) · [Index](../README.md) · [Next: Theme & UI components →](11-theme-and-components.md)

This chapter explains **who owns what state**, **which thread runs what**, and **why the app stays smooth** despite parsing grammars, downloading large JSON and calling slow AI endpoints.

---

## 1. Four kinds of state

| Kind | Where it lives | Lifetime | Examples |
|---|---|---|---|
| **Navigation state** | `remember` in `CodeReviewerApp` | Activity instance | `currentScreen`, `pendingEditorContent`, `pendingEditorFileName`, `pendingEditorContentKey`, `pendingDoc`, `docOriginScreen`, `pendingReturnShare`, `pendingReturnOrigin`, `activeQuizId` |
| **Screen state** | ViewModel | Activity (because no Navigation) | `EditorViewModel.currentContent`, `HistoryViewModel.items` |
| **Transient UI state** | `remember` inside a screen | Composition | `query` in History, `email`/`password` in Login, `selectedTab`, selected card/tab in quiz and share screens |
| **Persistent state** | `SharedPreferences`, cache file, SQLite | Until cleared | token, user, history cache, favourites |

### The rule of thumb used here

- If losing it when the screen closes is fine → `remember`.
- If it must survive switching tabs or a request in flight → ViewModel.
- If it must survive app restarts → storage.

**Consequence:** Login/Signup put form state in `remember`, so a rotation mid-request loses the form and the coroutine is cancelled. Acceptable for a prototype; a `LoginViewModel` would fix it.

---

## 2. Threads: the complete rule set

| Work | Dispatcher | Why |
|---|---|---|
| Compose drawing / state writes | Main | UI is not thread-safe |
| Retrofit calls | OkHttp's own pool (already off main) | Network |
| `withContext(Dispatchers.IO)` in repositories | IO | Uniform, includes local side-effects (cache save) |
| File read/write, SAF, `ContentResolver` | IO | Blocking I/O, possibly cloud-backed |
| Grammar parsing (`EditorSetup.preload`) | IO | Large file read + parse |
| `TextMateLanguage.create` | Default | CPU work |
| History mapping, regex | Default | CPU work |
| First `SharedPreferences` read | IO | Disk |
| Favourites SQLite read/write (`FavoritesDbHelper`) | IO (callers in `FavoritesScreen`) | Blocking disk |
| Debounce/collect pipelines | Main by default in `viewModelScope`/`LaunchedEffect` | They only set state; no blocking work |

### How the app enforces it

1. **Repositories** wrap everything in `withContext(Dispatchers.IO)`.
2. **ViewModels** launch in `viewModelScope` (Main) and delegate blocking work.
3. **Compose effects** use `LaunchedEffect` (Main) but call `suspend` functions that switch dispatchers internally.
4. **Editor setup** explicitly uses IO/Default.

**Beginner rule:** never call `readText()`, `openInputStream()`, `SharedPreferences` first read, `Thread.sleep`, or a blocking network call directly in a composable or on the main thread.

---

## 3. The two reactive pipelines

### Validation

```
typing ──(250 ms editor debounce)──▶ VM.onEditorTextChanged
                                        │
                                        ▼
                              validationInput (StateFlow)
                                        │ debounce 500 ms
                                        │ distinctUntilChanged
                                        ▼
                              collectLatest { validate(text) }
                                        │
                                        ▼
                                   POST /validate-code
```

- Two debounces: 250 ms for copying text out of Sora, 500 ms before hitting the server.
- `collectLatest` cancels an in-flight request when the user types again.
- `CancellationException` is rethrown so cancellation is not mistaken for a failure.

### Analysis

```
Analyze button ──▶ syncFromEditor(flush) ──▶ analyzeCurrentCode()
                                                   │ snapshot code
                                                   ▼
                                          coroutineScope {
                                            async { /defects }    (supplementary)
                                            async { /optimize }   (only if flag is on)
                                            /analyze
                                          }
```

- Concurrent, not sequential.
- Structured concurrency guarantees no orphan request if one fails.
- `/optimize` and `/defects` are optional: their failure returns `null` and keeps the analysis. `isOptimizationEnabled` defaults to `false` and has no visible switch, so the Optimize button is the main `/optimize` path.

---

## 4. Coroutine scopes used in the app

| Scope | Created by | Cancelled when | Used for |
|---|---|---|---|
| `lifecycleScope` | `MainActivity` | Activity destroyed | Grammar preload |
| `viewModelScope` | `EditorViewModel`, `HistoryViewModel` | ViewModel cleared (Activity finish) | Analysis, validation, history, file I/O |
| `rememberCoroutineScope` | Login, Signup, Settings, CodeInput, Favorites, Shared, Editor, MultiFile, Quiz screens, Share dialog | Composable leaves composition | Form submits, file read, share/return, quiz actions, favourites delete |
| `LaunchedEffect` | Compose | Composable leaves or key changes | Splash, editor sync, list pagination |
| `coroutineScope { }` | inside `analyzeCurrentCode` | Block completes / child fails | Group analyze + optimize |

### Lifecycle nuance

Because there is no Navigation library, `viewModel()` resolves to the **Activity** store. So:

- `EditorViewModel` is **not** cleared when you leave the Editor tab.
- `HistoryViewModel` is **not** cleared when you leave History.

They are only cleared when `MainActivity` finishes. That is why editor text and loaded history persist across tab switches. It also means memory is held for the whole session — fine here, but worth knowing.

---

## 5. Cancellation rules followed in this code

```kotlin
try {
    ...
} catch (e: CancellationException) {
    throw e                       // 1. never swallow
} catch (_: Exception) {
    // handle real failure
} finally {
    isLoading = false             // 2. always reset flags
}
```

1. **Rethrow `CancellationException`.** Swallowing it makes `collectLatest` and structured concurrency misbehave (cancelled work appears to have failed, parents keep waiting).
2. **Reset loading flags in `finally`.** Otherwise a cancelled/failed operation leaves the UI permanently disabled.
3. **Cancel previous jobs on refresh.** `fetchJob?.cancel()` prevents stale results from overwriting new ones.
4. **Guard double submission.** `if (isAnalyzing || currentContent.isBlank()) return`.

---

## 6. Why `mutableStateOf` in ViewModels

The app could use `StateFlow` + `collectAsState()`, but `mutableStateOf` is simpler:

```kotlin
var isAnalyzing by mutableStateOf(false)
```

- Compose reads it directly; changing it schedules recomposition.
- No collector lifecycle to manage.
- Works well for a small app with a handful of screens.

Trade-offs: `StateFlow` is better for streams, transformations and testability (`runTest` + `Turbine`). If the project grows, migrating VM state to `StateFlow` + `UiState` data classes is a natural step.

---

## 7. The performance fixes, in plain language

`docs/PERFORMANCE.md` has the full technical write-up. Summary of what was wrong and why it mattered:

| # | Problem | Fix | Beginner explanation |
|---|---|---|---|
| 1 | 550 KB C++ grammar parsed twice on the main thread | One-time `preload` on IO, guarded by a mutex; manual parse only if needed | Big JSON parsing is slow; do it once, off the UI thread |
| 2 | Whole document copied + whole screen recomposed per keystroke | Emit a cheap signal, debounce 250 ms, copy once; VM→view only on programmatic edits | Typing should not trigger heavy work per character |
| 3 | Manual `Job` + `delay` for validation | `debounce` + `distinctUntilChanged` + `collectLatest` | Declarative pipelines handle cancellation correctly |
| 4 | Analyze then Optimize sequentially | `async` + `await` in `coroutineScope` | Independent slow calls should overlap |
| 5 | File open/save on main thread | `withContext(IO)`; VM takes `ContentResolver` not Activity | Cloud files can take seconds; main thread = frozen UI |
| 6 | History cache blob inside `auth_prefs` | Separate file in `cacheDir`, atomic write, Gson, suspend IO | Keep the small auth file small; don’t rewrite MBs on every save |
| 7 | History did work during composition | `derivedStateOf`, `snapshotFlow` pagination, item keys, Default dispatcher, precompiled regex, job cancellation | Composition must be side-effect-free |
| 8 | `BODY` logging in all builds | Debug only; redact `Authorization` | Don’t ship credentials and huge logs |

### Still recommended (from `PERFORMANCE.md`)

- Measure on a **release** build; debug Compose is much slower.
- Add a **Baseline Profile** and Macrobenchmark.
- Use `isMinifyEnabled = true` with Retrofit/Gson keep rules.
- Add `StrictMode` in debug to catch accidental main-thread I/O:

```kotlin
if (BuildConfig.DEBUG) {
    StrictMode.setThreadPolicy(
        StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build()
    )
}
```

- Replace the 1200 ms artificial splash.
- Use a `LazyColumn` of lines for very large analysis outputs (they are currently one giant `Text` in `verticalScroll`).
- Inject repositories into ViewModels for testability.

---

## 8. Checklist for new code

Before merging a feature, ask:

- [ ] Does it touch disk/network? → `Dispatchers.IO`.
- [ ] Does it parse/regex/map a large list? → `Dispatchers.Default`.
- [ ] Does it write Compose state? → Main.
- [ ] Does it launch from a screen? → ViewModel or `rememberCoroutineScope`, not the composable body.
- [ ] Does it call `loadMore()` or similar? → never during composition; use `LaunchedEffect`/`snapshotFlow`.
- [ ] Does it catch `Exception`? → rethrow `CancellationException` first.
- [ ] Does it set a loading flag? → reset in `finally`.
- [ ] Can it run twice from double taps? → guard.
- [ ] Does it add a list? → stable `key`.
- [ ] Does it add a big computed value? → `derivedStateOf` / `remember`.
- [ ] Does it add a long-lived object? → does it hold a Context/Activity?

---

[← Previous: History & offline cache](09-history-and-offline-cache.md) · [Index](../README.md) · [Next: Theme & UI components →](11-theme-and-components.md)
