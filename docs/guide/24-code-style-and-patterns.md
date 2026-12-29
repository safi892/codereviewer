# 24 — Code style & patterns

[← Previous: API reference in depth](23-api-reference-deep-dive.md) · [Index](../README.md)

This chapter is the project's **unwritten style guide, written down**. It covers package layout, naming, composable design, state rules, coroutine rules, testing, and the specific patterns that already solved a problem here.

When two approaches are possible, prefer the one shown in this chapter. When you deliberately deviate, leave a comment that explains **why**, the way the existing code does.

---

## 1. Architecture and dependency direction

```
ui/screens ──► ui/components, ui/theme
     │
     ▼
ViewModels ──► data/repository
                    │
        ┌───────────┴───────────┐
        ▼                       ▼
   data/api                 data/local
 (Retrofit, DTOs)      (SharedPreferences, cache file)
```

Rules:

1. **UI should not call Retrofit directly.** A composable calls a ViewModel or a callback; the ViewModel calls a repository. Current exceptions: `TopUsersScreen` calls `RetrofitClient.api.getTopUsers(...)` and `MultiFileScreen` calls `RetrofitClient.api.deduplicate(...)` directly.
2. **Repositories own threading.** Every network/disk function wraps its body in `withContext(Dispatchers.IO)`.
3. **DTOs are dumb.** No formatting, no Android imports, no business logic.
4. **`ui/theme` imports nothing from `ui/screens`.** The dependency arrow only points one way.
5. **Shared UI goes up, not sideways.** A composable used by two screens moves to `ui/components`; one used by one screen stays `private`/`internal` beside it.

**Beginner note:** “dependency direction” means who is allowed to import whom. If `data/api` imported a composable, the networking layer would depend on Android UI and become impossible to unit-test on the JVM.

---

## 2. Package and file layout

```
com.secure.codereviewer
├── MainActivity.kt                 # process entry, storage init, preload
├── AppConfig.kt                    # SHOW_FAVORITES, SHOW_SHARES
├── data
│   ├── HistoryEvents.kt            # shared history-saved event
│   ├── api     AnalyzeModels.kt, AuthModels.kt, CodeApiService.kt,
│   │           RetrofitClient.kt, FunctionFallback.kt, ShareModels.kt, QuizModels.kt
│   ├── local   AuthStorage.kt, HistoryStorage.kt, FavoritesDbHelper.kt
│   └── repository  AuthRepository.kt, CodeRepository.kt,
│                   ShareRepository.kt, QuizRepository.kt
├── ui
│   ├── components  AppBottomNavigation.kt, SharedComponents.kt
│   ├── theme       Color.kt, Theme.kt, Type.kt
│   └── screens
│       ├── MainApp.kt            # navigation shell + splash
│       ├── dashboard/
│       ├── codeinput/
│       ├── editor/               # screen + ViewModel
│       ├── documentation/        # shell + one file per tab/atom
│       ├── history/
│       ├── favorites/
│       ├── share/                # SharedScreen, ShareCodeDialog, ShareComponents
│       ├── multifile/
│       ├── topusers/
│       ├── quiz/                 # list, create, submit, report
│       ├── welcome/              # welcome, login, signup
│       ├── settings/
│       └── privacy/
└── util  EditorSetup.kt
```

Two conventions are worth copying:

- **One screen package = one feature folder.** Its ViewModel lives beside it.
- **Big screens get split by UI concept, not by line count.** The documentation screen became `DocumentationScreen.kt` (shell), `OverviewTab.kt`, `ExplanationTab.kt`, `CodeTab.kt`, `FunctionsTab.kt`, `FunctionDetailView.kt`, `FunctionDetailSheet.kt`, `DocumentationCommon.kt`, `CallableCode.kt`, `DocumentationPayload.kt`.

The split rule: if a function is only meaningful in one tab, it belongs in that tab’s file. If two files call it, move it to `*Common.kt` and mark it `internal`.

---

## 3. Naming conventions

| Kind | Style | Examples |
|---|---|---|
| Package | lowercase, feature-first | `ui.screens.documentation` |
| Class / object | PascalCase | `HistoryViewModel`, `AuthStorage` |
| Composable | PascalCase, noun phrase | `FunctionDetailView`, `AnalysisHistoryItem` |
| Screen composable | `<Feature>Screen` | `SettingsScreen`, `LoginScreen` |
| ViewModel | `<Feature>ViewModel` | `EditorViewModel` |
| Function | camelCase, verb phrase | `analyzeCurrentCode`, `saveToUri` |
| Boolean | `is` / `has` / `can` | `isLoading`, `hasMore`, `canRetry` |
| Callback | `on` + event | `onBack`, `onItemClick`, `onOpenInEditor` |
| Constant | `SCREAMING_SNAKE_CASE` | `SHOW_FUNCTIONS_TAB`, `VALIDATION_DEBOUNCE_MS` |
| Test name | backticked sentence | `` `a name in a comment is not annotated` `` |
| DTO field | match JSON exactly | `commented_code`, `start_line` |
| Raw token | `CppTheme` + role | `CppThemeSurfaceMuted` |

### UI text names

String resources exist only for `app_name`. The rest of the UI is hard-coded English. If you add localization, the migration is mechanical but large: move every user-facing literal into `res/values/strings.xml`.

**Gotcha:** two names in this project are easy to confuse.

- `commented_code` = the source **plus** generated Doxygen comments.
- `code` = the source without the generated comments.

They are not interchangeable, and `FunctionAnalysisItem` contains both.

---

## 4. Composable design

### 4.1 Parameter order

Follow the Compose convention: required inputs first, optional inputs with defaults next, trailing `content` last.

```kotlin
@Composable
fun SurfaceCard(
    title: String,                  // required
    modifier: Modifier = Modifier,  // optional, conventional slot
    onAction: (() -> Unit)? = null, // optional behaviour
    content: @Composable ColumnScope.() -> Unit
)
```

`modifier` is always a parameter with `Modifier` default, and the caller's modifier is applied at the **root** of the composable, not to an inner child.

### 4.2 Stateless by default, stateful at the boundary

A reusable component should not decide its own selection.

```kotlin
// Good: the caller owns which tab is open.
@Composable
fun FunctionList(
    names: List<String>,
    openIndex: Int?,
    onOpen: (Int) -> Unit
)
```

Screen-level composables may own temporary UI state (`selectedTabIndex`, `query`, `showPassword`). Anything that must survive navigation or be shared goes up.

### 4.3 Visibility

| Keyword | Use |
|---|---|
| `private` | Only this file |
| `internal` | This module, but another file/package in the app needs it |
| default (`public`) | Only for entry points used outside the module (`DocumentationScreen`, `LoginScreen`) or shared UI |

The split documentation package uses `internal` for tab views and atoms, `private` for row-level helpers. Do not make something `public` just to silence a compiler error; move it or use `internal`.

### 4.4 One composable, one job

`FunctionDetailView` renders one function. `FunctionsTabView` decides list vs reader. `DocumentationScreen` wires tabs. Keeping those separate is why the reader could be added without touching the header, top bar or other tabs.

---

## 5. State rules

### 5.1 Choosing the right holder

| Need | Use | Example |
|---|---|---|
| Temporary UI toggle | `remember { mutableStateOf(...) }` | `showPassword`, `selectedTabIndex` |
| Survive rotation only | `rememberSaveable` | `notificationsEnabled` |
| Business state + async work | `ViewModel` + `viewModelScope` | `EditorViewModel` |
| Derived from other state | `remember { derivedStateOf { ... } }` | filtered history |
| Survive process death | `SavedStateHandle` or disk | (not used yet) |
| Shared across screens | Hoist to `CodeReviewerApp` | `pendingDoc`, `currentScreen` |

**Beginner note:** `remember` survives recomposition, not rotation. `rememberSaveable` writes into the saved-instance-state bundle, so it survives rotation and process recreation, provided the value is `Bundle`-friendly.

### 5.2 Mutating state from a ViewModel

The project exposes Compose state directly:

```kotlin
var items by mutableStateOf<List<HistoryUiItem>>(emptyList())
    private set
```

That is compact and works. The trade-offs:

- The ViewModel depends on `androidx.compose.runtime`, so pure JVM tests must still have Compose runtime on the classpath.
- There is no single immutable `UiState` snapshot, so partial updates can render intermediate combinations.

For a new complex screen, prefer one immutable state object:

```kotlin
data class UiState(
    val items: List<Item> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

var state by mutableStateOf(UiState())
    private set
```

### 5.3 Do not launch work during composition

Bad:

```kotlin
// runs on every recomposition
viewModel.loadMore()
```

Good:

```kotlin
LaunchedEffect(listState) {
    snapshotFlow { nearEnd }
        .distinctUntilChanged()
        .filter { it }
        .collect { viewModel.loadMore() }
}
```

`LaunchedEffect(Unit)` for a one-time load, `LaunchedEffect(key)` for a reaction to a key, and `snapshotFlow` for “observe this state as a stream”.

---

## 6. Modifier rules

### 6.1 Order matters

```kotlin
Modifier
    .fillMaxWidth()
    .padding(16.dp)
    .background(color)
```

This adds padding **outside** the background. Swap the last two and the colour fills the padding too.

General order:

```
size / fill / weight
  → padding (outer)
  → background / border / clip
  → padding (inner)
  → clickable
  → semantics
```

### 6.2 `fillMaxSize` vs `weight`

- Inside a `Column`/`Row` with finite space, use `Modifier.weight(1f)` for the flexible child.
- Inside a scrolling `Column`, `fillMaxSize()` is effectively unbounded; it will not expand as you expect. Use `fillMaxWidth()` and let content define height.
- Never put a `LazyColumn` inside a `verticalScroll` `Column` with `fillMaxSize`; the lazy list gets infinite constraints and crashes or measures badly. Use a single `LazyColumn` with multiple item types instead.

### 6.3 Clickable surfaces

Prefer `Surface(onClick = ...)` or `Card(onClick = ...)` over `Modifier.clickable`:

- ripple
- minimum touch target
- accessibility role
- shape clipping

Use `Modifier.clickable` only for small inline elements where a Material component would add visual weight.

### 6.4 Text overflow

Every label that can receive user data gets:

```kotlin
maxLines = 1,
softWrap = false,
overflow = TextOverflow.Ellipsis
```

Tabs and chips especially: without `softWrap = false`, narrow phones break words mid-syllable.

---

## 7. Coroutines and concurrency

### 7.1 Scope choice

| Scope | Lifetime | Use |
|---|---|---|
| `viewModelScope` | until ViewModel cleared | requests, parsing, file I/O |
| `rememberCoroutineScope()` | until composable leaves | UI-triggered work that must not outlive the screen |
| `LaunchedEffect` | until key changes / leaves | reacting to state |
| `lifecycleScope` | Activity/Fragment | preload at startup (`EditorSetup`) |

### 7.2 Dispatchers

- Network and disk: `Dispatchers.IO`.
- CPU-heavy pure work: `Dispatchers.Default` (history date/regex mapping).
- Main: state updates and UI only.

### 7.3 Cancellation

```kotlin
try {
    val response = repository.getHistory(...)
    // ...
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    // real failure
} finally {
    isLoading = false
}
```

Rules:

1. Never swallow `CancellationException`.
2. Put loading flags in `finally`.
3. When launching parallel work, use `coroutineScope { async { ... } }` so a failure cancels siblings.
4. When work is supplementary (optimization during analysis), catch its failure and return `null` rather than failing the whole operation.

### 7.4 Debounce + latest

```kotlin
flow
    .debounce(500)
    .distinctUntilChanged()
    .collectLatest { validate(it) }
```

This trio is the standard for “validate while typing”. `collectLatest` cancels the previous request, so the UI never shows a result for stale text.

### 7.5 Flow for editor events

Typing uses a `MutableSharedFlow<Unit>` with `extraBufferCapacity = 1` and `DROP_OLDEST`. The event carries no text; the collector takes **one** snapshot after the debounce. Copying the document per keystroke would be the single biggest performance mistake in this app.

---

## 8. Error handling

### 8.1 Two repository styles

```kotlin
// Expected, user-actionable failure → Result
suspend fun login(...): Result<AuthData>

// Content request → exception, caught by the ViewModel
suspend fun analyzeCode(...): AnalyzeResponse
```

Both are acceptable. Do not mix them inside one call chain without converting.

### 8.2 Message extraction

`AuthRepository.errorMessage` tries, in order:

1. body `message`
2. parsed error body `message`
3. parsed error body `detail`
4. HTTP status message
5. `"Request failed. Please try again."`

Copy this ladder for new endpoints. “Something went wrong” without the server message wastes debugging time.

### 8.3 UI error surfaces

| Context | Pattern |
|---|---|
| Auth forms | Inline banner above the button |
| Editor analysis | `Toast` (legacy) |
| History first load | Full error row + Retry |
| History with cached data | Banner “Showing cached history (offline)” |
| Validation | Silent; it is advisory |

A toast is acceptable for transient actions, but not for errors the user must act on. Prefer an inline banner.

---

## 9. JSON and DTO rules

1. Response fields that may be missing are **nullable**.
2. Use `orEmpty()`, `== true`, `?: false`, `?: 0.0` at the use site.
3. Add `@SerializedName` when the Kotlin name differs from JSON.
4. Keep DTOs free of Android imports so they work in JVM tests.
5. Guard the contract with a Gson parsing test (`FunctionModelsTest` is the model).
6. Never use `!!` on a response field.

```kotlin
// Good
val reasons = response.review_reasons.orEmpty()
val needsReview = response.needs_review == true
```

```kotlin
// Bad: crashes on an older server
val reasons = response.review_reasons!!
```

---

## 10. Comments and KDoc

The codebase uses comments for **why**, not **what**.

Good:

```kotlin
// Gson allocates Kotlin data classes without calling the constructor, so
// defaults are NOT applied for missing JSON keys. Optional fields must be
// nullable and defaulted at the use site or an older backend will NPE.
```

```kotlin
// Write to a temp file and rename so a crash never leaves a half-written cache.
```

Avoid:

```kotlin
// Increment i
i++
```

KDoc is used for public APIs, tricky pure functions and DTOs that encode a backend contract. `buildCallableCode` and `deriveFunctionsFromCommentedCode` are the standard: explain the problem, the rules, and the reason for the implementation choice.

**Gotcha:** Kotlin supports **nested** block comments. A `/**` inside a KDoc keeps the comment open and swallows code. That already broke `FunctionFallback.kt` once. When documenting a Doxygen block, use a text diagram (as that file now does) instead of literal `/**`.

---

## 11. Testing

### 11.1 Current suite

```
app/src/test/java/com/secure/codereviewer/
├── ExampleUnitTest.kt
├── data/api/FunctionModelsTest.kt          (3 tests)
├── data/api/FunctionFallbackTest.kt        (8 tests)
├── data/api/OptimizeModelsTest.kt          (2 tests)
└── ui/screens/documentation/CallableCodeTest.kt (13 tests)
```

Total: **27 JVM tests** in 5 files. The instrumented test is still the Android Studio template.

Run:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:testDebugUnitTest --tests '*FunctionFallbackTest'
```

Reports: `app/build/reports/tests/testDebugUnitTest/index.html`.

### 11.2 What to unit-test here

Pure logic that is hard to verify by tapping:

| Function | Why |
|---|---|
| `deriveFunctionsFromCommentedCode` | Marker parsing and slicing rules |
| `buildCallableCode` / `codeMask` | False links vs missing links |
| Gson DTO parsing | A typo in `@SerializedName` silently yields an empty list |
| Badge/status rules | Small conditional logic with many branches |

Do **not** unit-test Compose layout on the JVM. Use instrumentation tests for that, or a `@Preview` for visual checks.

### 11.3 Test style

```kotlin
@Test
fun `a name in a line comment is not annotated`() {
    val code = "// call calculateTotal(x) right here\nint main() { return 0; }"

    assertTrue(tags(code, "calculateTotal").isEmpty())
}
```

- Backticked names describe the behaviour.
- Arrange / act / assert separated by blank lines.
- One behaviour per test.
- Test names read as sentences in the report.

### 11.4 Test the compatibility path

The most valuable tests in this repo are the “older server” cases:

```kotlin
@Test
fun `old servers and history rows produce empty function lists`() {
    val response = gson.fromJson(jsonWithoutFunctions, AnalyzeResponse::class.java)
    assertTrue(response.functions.orEmpty().isEmpty())
}
```

Whenever you add an optional field, add the missing-key test at the same time.

---

## 12. Performance patterns already applied

Copy these instead of rediscovering them.

| Pattern | File | Problem it solved |
|---|---|---|
| Preload TextMate grammar on IO | `MainActivity` + `EditorSetup` | Editor froze on first open (550 KB JSON parsed twice on main) |
| Shared signal + debounce for typing | `EditorScreen` | Whole-document state copy per keystroke |
| `externalContentVersion` | `EditorViewModel` | Feedback loop between editor and ViewModel |
| `derivedStateOf` for search | `HistoryScreen` | Filtering on every recomposition |
| `snapshotFlow` for pagination | `HistoryScreen` | `loadMore()` called during composition |
| Cache history in a file, not prefs | `HistoryStorage` | Main-thread JSON parse and `apply()` stalls |
| Compiled regex constants | `HistoryViewModel`, `FunctionFallback` | Regex rebuilt per item |
| `distinctBy { id }` | `HistoryViewModel` | Duplicate LazyColumn keys after page shifts |
| Parallel analyze + optimize | `EditorViewModel` | Sequential waits doubled latency |
| `collectLatest` validation | `EditorViewModel` | Stale validation results |

The next performance wins, if needed:

1. Save `currentScreen` in `rememberSaveable` to survive rotation.
2. Cache parsed `DocumentationPayload` per history id.
3. Replace the editor’s full-string snapshot with an incremental diff API.

---

## 13. Known code smells (honest inventory)

These are real, current, and intentionally documented so nobody mistakes them for patterns to copy.

| Smell | Where | Impact | Suggested fix |
|---|---|---|---|
| Dead `HistoryInspectionSheet` | `HistoryScreen.kt` | ~200 lines never called | Delete or wire it behind a flag |
| Dead `buildHistoryContent` | `MainApp.kt` | Unused formatter | Delete |
| Dead `RecentSavedFile` | `ui/screens/RecentSavedFile.kt` | Unused model | Delete |
| Unused `LogoutRequest`, `TokenResponse` | `AuthModels.kt` | Confusing DTO surface | Delete or document |
| Unused `AuthRepository.getCurrentUser` | `AuthRepository.kt` | Endpoint not exercised | Wire into Settings or remove |
| Hard-coded demo metrics | Dashboard / `RecentActivityCard` | Looks like real data | Load from history or label as demo |
| Hard-coded version `2.4.0` | Welcome + Settings | Disagrees with Gradle | Use `BuildConfig.VERSION_NAME` |
| Empty click handlers | Welcome menu/profile, Settings rows | Taps do nothing | Disable/hide, or implement |
| Two colour APIs (`CppTheme*` vs `MaterialTheme`) | Multiple screens | Inconsistent theming | Standardize on Material where mapped |
| No dark theme | `Theme.kt` | `darkTheme` is ignored | Build a real `darkColorScheme` or remove the parameter |
| Token in plain prefs | `AuthStorage` | Security | Encrypted storage |
| Fixed splash delay | `MainApp.kt` | Wasted 1.2 s | Tie to real initialization |
| `onFileSaved = { _ -> }` | `MainApp.kt` | Save feedback is invisible | Toast/snackbar |
| Redundant `AuthStorage.logout()` | `MainApp.kt` after `AuthRepository.logout()` | Double clear | Remove one |
| `Toast` for analysis errors | `EditorScreen` | Not persistent/accessible | Inline banner |

**Beginner note:** a “code smell” is not a bug. It is a design choice that makes future changes harder. Documenting it is better than pretending it does not exist.

---

## 14. Git and review hygiene

Not enforced by tooling today, but recommended:

1. One concern per commit (docs split, feature, fix).
2. Build before committing: `./gradlew :app:testDebugUnitTest :app:assembleDebug`.
3. Do not commit `local.properties`, `*.apk`, or `.idea/` churn unless intentional.
4. Keep generated docs in sync when changing a documented API or screen.
5. When fixing a bug, add the smallest test that would have caught it.

Self-review checklist:

- [ ] No unused imports or dead functions introduced.
- [ ] Optional JSON fields are nullable.
- [ ] `CancellationException` is rethrown.
- [ ] Loading flags settle in `finally`.
- [ ] New UI has loading / empty / error / content states.
- [ ] Long text uses `maxLines` + ellipsis.
- [ ] No network or disk call on the main thread.
- [ ] No `!!` on response data.
- [ ] Tests pass and the debug APK builds.
- [ ] Docs updated if behaviour or contracts changed.

---

## 15. Refactor exercise

Pick one item from section 13 and do it end to end:

1. **Delete the dead code** (`HistoryInspectionSheet`, `buildHistoryContent`, `RecentSavedFile`, unused DTOs).
2. Run `./gradlew :app:testDebugUnitTest :app:assembleDebug`.
3. Explain why the compiler did not warn about them (private/internal visibility, unused public API).
4. Add a one-line note to chapter 22 if a screen’s anatomy changed.

A second exercise with more design value: make the History “Verified” badge truthful.

```kotlin
val (label, color) = when {
    item.optimizationVerified -> "Verified" to CppThemeSuccess
    item.optimizedCode != null -> "Optimized" to CppThemePrimary
    else -> "Analyzed" to CppThemeTextSecondary
}
```

Then update `AnalysisHistoryItem` to accept `status`/`statusColor` (it already does) and add a unit test for the mapping.

---

[← Previous: API reference in depth](23-api-reference-deep-dive.md) · [Index](../README.md)
