# 22 — Screen anatomy atlas

[← Previous: Design system & UI cookbook](21-design-system-and-ui-cookbook.md) · [Index](../README.md) · [Next: API reference in depth →](23-api-reference-deep-dive.md)

Chapter 5 was a tour: what each screen looks like. This chapter is the **anatomy atlas**: where each screen lives, who owns its state, what it receives, what it sends back, and which code pattern makes it work.

Read a section as a map:

```
Route → File → Contract → State → Layout → Interactions → API → Failure modes → Where to change
```

---

## 1. The navigation shell

**Files:** `MainActivity.kt`, `ui/screens/MainApp.kt`

There is no Navigation-Compose graph. `CodeReviewerApp()` is a hand-written state machine:

```kotlin
enum class Screen {
    Splash, Welcome, Login, Signup,
    Dashboard, History, CodeInput, Editor,
    Favorites, Shared, SentShares,
    Quizzes, CreateQuiz, QuizSubmit, QuizReport,
    MultiFile, TopUsers,
    Documentation, Settings, PrivacyPolicy
}

var currentScreen by remember { mutableStateOf(Screen.Splash) }
```

A `when (currentScreen)` decides which composable is on screen. Because it is a plain `remember`, **rotation resets navigation to Splash**. That is a known limitation, not an accident of this chapter.

### Shell responsibilities

`CodeReviewerApp` owns everything that outlives one screen:

| State | Type | Why it lives here |
|---|---|---|
| `currentScreen` | `Screen` | The route |
| `pendingEditorContent` | `String?` | Code handed from Code Input or Documentation into the editor |
| `pendingEditorFileName` | `String?` | File name for that hand-off |
| `pendingEditorContentKey` | `Int` | Forces the editor to re-open the same text twice |
| `pendingDoc` | `DocumentationPayload?` | A whole result, transferred as one immutable value |
| `docOriginScreen` | `Screen` | Where Back from Documentation should return (Editor, History, Shared or SentShares) |
| `pendingReturnShare` | `ShareItem?` | Non-null while editing a share to send updated code back |
| `pendingReturnOrigin` | `Screen` | Screen to return to after the share is sent back |
| `activeQuizId` | `Int` | Quiz id passed into `QuizSubmit` and `QuizReport` |

### Route table

| Route | Composable | Bottom bar | Enters from | Exits to |
|---|---|---|-----------|-----------|
| `Splash` | `SplashScreen` | no | app start | Welcome / Dashboard |
| `Welcome` | `WelcomeScreen` | no | splash, logout | Login |
| `Login` | `LoginScreen` | no | Welcome, Signup | Dashboard, Signup |
| `Signup` | `SignupScreen` | no | Login | Dashboard, Login |
| `Dashboard` | `DashboardScreen` | yes | splash, login, back | CodeInput, Editor, Favorites, Shared, SentShares, Quizzes |
| `History` | `HistoryScreen` | yes | bottom bar | Documentation |
| `CodeInput` | `CodeInputScreen` | no | Dashboard | Editor, Dashboard |
| `Editor` | `EditorScreen` | yes | bottom bar, CodeInput, Favorites, Shared, SentShares, Documentation | Dashboard, Documentation, MultiFile |
| `Favorites` | `FavoritesScreen` | no | Dashboard | Editor, Dashboard |
| `Shared`, `SentShares` | `SharedScreen(sent = …)` | no | Dashboard | Documentation, Editor, Dashboard |
| `MultiFile` | `MultiFileScreen` | no | Editor | Dashboard |
| `TopUsers` | `TopUsersScreen` | no | **no live entry point** | Dashboard |
| `Quizzes` | `QuizListScreen` | no | Dashboard card | CreateQuiz, QuizSubmit, QuizReport, Dashboard |
| `CreateQuiz` | `CreateQuizScreen` | no | Quizzes | Quizzes |
| `QuizSubmit` | `QuizSubmitScreen` | no | Quizzes (assigned) | Quizzes |
| `QuizReport` | `QuizReportScreen` | no | Quizzes (created) | Quizzes |
| `Documentation` | `DocumentationScreen` | no | Editor, History, Shared, SentShares | `docOriginScreen` |
| `Settings` | `SettingsScreen` | yes | bottom bar | Welcome, PrivacyPolicy |
| `PrivacyPolicy` | `PrivacyPolicyScreen` | no | Settings | Settings |

**Gotcha:** `showBottomBar` is a hard-coded list:

```kotlin
val showBottomBar = currentScreen in listOf(
    Screen.Dashboard, Screen.History, Screen.Editor, Screen.Settings
)
```

Adding a new top-level screen requires adding it here; otherwise it will have no bottom navigation.

### The payload hand-off

```kotlin
Screen.Documentation -> {
    val doc = pendingDoc
    if (doc == null) {
        LaunchedEffect(Unit) { currentScreen = Screen.Editor }
    } else {
        DocumentationScreen(
            payload = doc,
            onBack = { currentScreen = docOriginScreen },
            onOpenInEditor = { code ->
                pendingEditorContent = code
                pendingEditorFileName = doc.fileName
                pendingEditorContentKey += 1
                currentScreen = Screen.Editor
            }
        )
    }
}
```

Two details are deliberate:

1. **Null payload is defensive.** Entering Documentation without a result would otherwise render blank fields; the `LaunchedEffect` bounces to the Editor.
2. **`docOriginScreen` remembers the source.** Back returns to History for history rows and Editor for fresh analyses.

---

## 2. Splash

**File:** `ui/screens/MainApp.kt` → `SplashScreen()`
**Kind:** stateless, full-screen, not in a `Scaffold`

```
┌──────────────────────────────┐
│                              │
│         (code icon)          │  circle, 20% white
│                              │
│   Automatic Code Reviewer    │  headlineMedium, ExtraBold, 2 lines max
│    Intelligent Code Analysis │  bodyMedium, 70% white
│                              │
└──────────────────────────────┘
```

State: none. The wait lives in `CodeReviewerApp`:

```kotlin
LaunchedEffect(currentScreen) {
    if (currentScreen == Screen.Splash) {
        delay(1200)
        val loggedIn = withContext(Dispatchers.IO) { AuthStorage.isLoggedIn() }
        currentScreen = if (loggedIn) Screen.Dashboard else Screen.Welcome
    }
}
```

Why the `Dispatchers.IO` hop: the first `SharedPreferences` read may block while Android loads the XML file from disk. Doing that on the main thread is a measurable start-up stall.

**Gotcha:** the 1.2 s delay is fixed, not tied to real work. The disk read usually finishes sooner, so the splash is mostly brand time. If you remove the delay, keep the IO hop.

---

## 3. Welcome

**File:** `ui/screens/welcome/WelcomeScreen.kt`
**Contract:** `WelcomeScreen(onStart, onLoginClick)`

```
┌──────────────────────────────┐
│ ☰            CppLens      ◎  │  both icons: onClick = {}
│                              │
│        (260 dp radial)       │
│         (code circle)        │
│                              │
│   Professional C++ Analysis  │
│   Advanced AI code review,   │
│   documentation generation…  │
│                              │
│  [AI Scan] [Doc Gen] [Audit] │
│                              │
│      [ Get Started ]         │
│   Enterprise Edition • v2.4.0│
└──────────────────────────────┘
```

State: **none**. Every callback is supplied by `MainApp`. Both `onStart` and `onLoginClick` currently go to Login, but only the **Get Started** button calls `onStart`; no UI element calls `onLoginClick`.

Gotchas:

- The menu and profile icons are decorative placeholders with empty lambdas.
- `v2.4.0` is hard-coded and disagrees with `versionName = "1.0"` in `app/build.gradle.kts`.
- The wordmark still says **CppLens** even though the splash now says **Automatic Code Reviewer**.

**Where to change:** hero copy → this file; destination → `MainApp.kt` `Screen.Welcome` branch.

---

## 4. Login

**File:** `ui/screens/welcome/LoginScreen.kt`
**Contract:** `LoginScreen(onLoginSuccess, onSignupClick)`

### State

| Name | Type | Purpose |
|---|---|---|
| `email` | `String` | Text field |
| `password` | `String` | Text field |
| `showPassword` | `Boolean` | Eye toggle |
| `isLoading` | `Boolean` | Disables the button, swaps it for a spinner |
| `errorMessage` | `String` | Inline error banner |

### Flow

```kotlin
Button(onClick = {
    val cleanEmail = email.trim()
    if (cleanEmail.isEmpty() || password.isEmpty()) {
        errorMessage = "Please fill in all fields"
    } else {
        isLoading = true
        errorMessage = ""
        coroutineScope.launch {
            loginUser(cleanEmail, password, authRepository) { success, error ->
                if (success) onLoginSuccess() else errorMessage = error
                isLoading = false
            }
        }
    }
})
```

`loginUser` calls `AuthRepository.login`, which on success stores the token and user in `AuthStorage` **before** returning.

**Gotcha:** Login only checks “non-empty”. It does not validate the email format; Signup does. If the backend rejects a malformed email, the error arrives as a server message.

### Keyboard and password

```kotlin
keyboardOptions = KeyboardOptions(
    keyboardType = KeyboardType.Email,
    imeAction = ImeAction.Next
)
```

Password uses `KeyboardType.Password` + `PasswordVisualTransformation()` unless `showPassword` is true.

---

## 5. Signup

**File:** `ui/screens/welcome/SignupScreen.kt`
**Contract:** `SignupScreen(onSignupSuccess, onLoginClick)`

State adds `name` and `confirmPassword`, plus two visibility toggles. Validation is a pure function:

```kotlin
private fun validateSignup(
    name: String,
    email: String,
    password: String,
    confirmPassword: String
): String = when {
    name.isEmpty() || email.isEmpty() ||
        password.isEmpty() || confirmPassword.isEmpty() -> "Please fill in all fields"
    password != confirmPassword -> "Passwords do not match"
    password.length < 6 -> "Password must be at least 6 characters"
    !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> "Please enter a valid email address"
    else -> ""
}
```

This is the pattern to copy for any form: **validate locally first, then call the API**, and return a human string (empty means valid).

**Gotcha:** `validateSignup` expects the already-trimmed name and email. The caller does `cleanName` / `cleanEmail`; do not call it with raw field values.

---

## 6. Dashboard

**File:** `ui/screens/dashboard/DashboardScreen.kt`
**Contract:** `DashboardScreen(onNewAnalysis, onOpenEditor)`
**Composed of:** `WelcomeCard`, `StatCard`, `ActionCard`, `RecentActivityCard`

```
CenterAlignedTopAppBar("C++ Code Reviewer")
┌──────────────────────────────┐
│ WelcomeCard (gradient)       │
│ Overview                     │
│ [ StatCard: Analyses 1,284 ] │
│ Actions                      │
│ [Analyze]      [Editor]      │
│ Recent Session               │
│ RecentActivityCard           │
└──────────────────────────────┘
```

State: none. Everything visible is either static or a callback.

**Gotcha:** `Analyses = "1,284"`, the recent file name, the relative time and the bug/warning/debt numbers are **hard-coded demo values**. The screen does not read history or statistics yet. Do not present these as real metrics in a report.

**Where to change:** card composition → this file; visual cards → `ui/components/SharedComponents.kt`.

---

## 7. Code Input

**File:** `ui/screens/codeinput/CodeInputScreen.kt`
**Contract:** `CodeInputScreen(onBack, onAnalyze(code, fileName), onOpenEditor(code, fileName))`

### State

| Name | Type | Purpose |
|---|---|---|
| `code` | `String` | Pasted/loaded source |
| `selectedFileName` | `String?` | Display name of the picked document |
| `fileError` | `String?` | Read failure message |

### Layout

```
TopAppBar("Code Analysis", back)
┌──────────────────────────────┐
│ UploadCard                   │
│ [loaded file banner / error] │
│ "Paste Source Code"          │
│ OutlinedTextField (300 dp)   │
│ [Open in Editor]             │
└──────────────────────────────┘
Bottom bar: [Cancel] [Run AI Scan]
```

### File picker

```kotlin
val openFileLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument()
) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    coroutineScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                try {
                    resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) { /* provider does not support it */ }
                val text = resolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                val name = /* query OpenableColumns.DISPLAY_NAME */
                text to name
            }
        }
        // update state on the main thread
    }
}
```

Three lessons baked into this code:

1. `OpenDocument()` returns a `content://` URI, not a file path.
2. Cloud providers can be slow, so the read runs on `Dispatchers.IO`.
3. `takePersistableUriPermission` can throw for some providers; the immediate read still works, so the exception is swallowed **only** around that call.

### Buttons

| Button | Enabled when | Action |
|---|---|---|
| Cancel | always | `onBack()` |
| Run AI Scan | `code.isNotBlank()` | `onAnalyze(code, selectedFileName)` |
| Open in Editor | `code.isNotBlank()` | `onOpenEditor(code, selectedFileName)` |

Both actions route through `MainApp`, which sets `pendingEditorContent*` and shows the Editor. There is no direct analyze call from this screen; the editor owns that pipeline.

---

## 8. Editor

**File:** `ui/screens/editor/EditorScreen.kt` + `EditorViewModel.kt`
**Contract:** `EditorScreen(onBack, onFileSaved, onOpenMultiFile, initialContent, initialFileName, initialContentKey, onInitialContentConsumed, onOpenDocumentation, returnShareId, returnRecipientName, onReturnSent, onClearReturnShare)`

This is the largest screen. Break it into five zones.

```
TopAppBar: [back] filename + Saved/Unsaved     [New][Open][Save][Multi][Star][More]
┌──────────────────────────────────────────────────────────────┐
│ SyntaxValidationBar: spinner / valid / error + [Apply fix]   │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  Sora CodeEditor (AndroidView, dark canvas, weight = 1)      │
│                                                              │
├──────────────────────────────────────────────────────────────┤
│ [ Optimize ]                         [ Analyze Code ]        │
└──────────────────────────────────────────────────────────────┘
Modal sheet: Explanation | Commented Code | Optimized Code
```

### 8.1 ViewModel state

| Group | Fields |
|---|---|
| Content | `currentContent`, `currentFileName`, `currentUri`, `externalContentVersion` |
| Optimization | `isOptimizationEnabled`, `isOptimizing`, `optimizationResult`, `defects` |
| Validation | `isValidating`, `isSyntaxValid`, `validationMessage`, `validationErrorLine`, `currentSuggestedFix` |
| Analysis | `isAnalyzing`, `analysisError`, `selectedOutputLanguage`, `lastExplanation`, `lastCommentedCode`, `lastAnalysisResponse`, `needsReview` |
| Results sheet | `selectedResultTab`, `showResultsSheet` |

### 8.2 Two-way text sync without per-keystroke recomposition

This is the most important pattern in the file.

**Editor → ViewModel**

```kotlin
val editorChanges = remember {
    MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
}

// inside AndroidView factory
subscribeEvent(ContentChangeEvent::class.java) { _, _ -> editorChanges.tryEmit(Unit) }

LaunchedEffect(editorChanges) {
    editorChanges
        .debounce(EDITOR_SYNC_DEBOUNCE_MS)
        .collect {
            editorRef?.takeIf { !it.isReleased }?.let {
                editorViewModel.onEditorTextChanged(it.text.toString())
            }
        }
}
```

Typing emits a **cheap signal**. Only after the user pauses does the screen copy the whole document once. Copying on every keystroke would push the entire file through Compose state and recompose the screen.

**ViewModel → editor**

```kotlin
LaunchedEffect(editorViewModel.externalContentVersion, editorRef) {
    val editor = editorRef ?: return@LaunchedEffect
    if (editorViewModel.externalContentVersion == 0) return@LaunchedEffect
    editor.setText(editorViewModel.currentContent)
}
```

`externalContentVersion` is bumped only when the ViewModel intentionally replaces the text (open file, auto-fix, new file). It is **not** bumped by typing, which is what prevents an infinite feedback loop.

### 8.3 Validation pipeline

```kotlin
private val validationInput = MutableStateFlow("")

init {
    viewModelScope.launch {
        validationInput
            .debounce(500)
            .distinctUntilChanged()
            .collectLatest { text -> validate(text) }
    }
}
```

- `debounce(500)` waits for a pause.
- `distinctUntilChanged()` avoids duplicate requests.
- `collectLatest` cancels an in-flight validation when new text arrives.
- Blank text short-circuits to valid.

### 8.4 Analyze and optimize in parallel

```kotlin
val (result, opt, found) = coroutineScope {
    val checked = async {
        try { repository.getDefects(code) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
    }
    val optimization = if (runOptimization) {
        isOptimizing = true
        async {
            try { repository.optimizeCode(code) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { null }
            finally { isOptimizing = false }
        }
    } else null

    val analysis = repository.analyzeCode(code = code, outputLanguage = selectedOutputLanguage)
    Triple(analysis, optimization?.await(), checked.await())
}
```

- Analysis, optional optimization, and defect checks are independent, so they run concurrently.
- Structured concurrency means a failed analysis cancels the other requests.
- Optimization and defect failures are **non-fatal**: the analysis result is still shown.

### 8.5 File operations

| Launcher | Contract | Notes |
|---|---|---|
| Open | `ActivityResultContracts.OpenDocument()` | MIME filters: `text/plain`, `text/x-c++src` |
| Save As | `ActivityResultContracts.CreateDocument("text/x-c++src")` | In the **More** menu; suggests the current file name |
| Save | none | Requires `currentUri`; disabled otherwise |

All disk I/O happens in `EditorViewModel` on `Dispatchers.IO`. The ViewModel takes a `ContentResolver`, not an `Activity`, so it never holds a UI reference.

### 8.6 Results sheet

Tab list is built from what actually exists in the result:

```kotlin
val hasOpt = opt != null && (opt.changed || opt.code.isNotBlank())
val hasAnalysis = viewModel.lastExplanation != null || viewModel.lastCommentedCode != null

val tabList = mutableListOf<String>()
if (hasAnalysis) {
    tabList.add("Explanation")
    tabList.add("Commented Code")
}
if (hasOpt) tabList.add("Optimized Code")
if (tabList.isEmpty()) tabList.add("Results")
```

A pure analyze run therefore shows two tabs, a pure optimize run shows one, and a combined run shows three. The sheet also shows “Analysis verified” vs “Human review suggested” from `needsReview`.

**Where to change:** toolbar → top of `EditorScreen`; pipeline → `EditorViewModel`; grammar → `util/EditorSetup.kt`.

---

## 9. Documentation

**Files:** `ui/screens/documentation/*.kt`
**Contract:** `DocumentationScreen(payload, onBack, onOpenInEditor)`

The screen was split from a 1,267-line file into focused files. Each file maps to one UI concept:

| File | Role |
|---|---|
| `DocumentationScreen.kt` | Shell: top bar, tabs, routing, flags |
| `OverviewTab.kt` | Explanation + code stacked |
| `ExplanationTab.kt` | Explanation only |
| `CodeTab.kt` | Code only, with optional tappable calls |
| `FunctionsTab.kt` | List of functions + vertical reader |
| `FunctionDetailView.kt` | One function’s full documentation |
| `FunctionDetailSheet.kt` | Call popup bottom sheet (used when calls are enabled) |
| `DocumentationCommon.kt` | Copy button, diff row, hint |
| `DocumentationPayload.kt` | Immutable input value |
| `CallableCode.kt` | Call detection and clickable code |

### 9.1 Feature flags

At the top of `DocumentationScreen.kt`:

```kotlin
private const val SHOW_FUNCTIONS_TAB = false
private const val SHOW_CALLABLE_CALLS = true
```

- `SHOW_FUNCTIONS_TAB` adds/removes the fourth tab. It is currently **false**, so three tabs show: Overview, Explanation, Code. “Functions” is last on purpose, so hiding it does not renumber the other tabs.
- `SHOW_CALLABLE_CALLS` controls underlining and the popup in Overview/Code. It is currently **true**; when on, function names are tappable in both the commented and optimized views.

Both were verified to compile in either state. They are compile-time constants, not user settings.

### 9.2 State

| Name | Type | Purpose |
|---|---|---|
| `isViewingCommented` | `Boolean` | Optimized vs original chips |
| `selectedTabIndex` | `Int` | Current tab |
| `callPopupName` | `String?` | Pending call popup (only when calls are enabled) |

`selectedTabIndex` uses `remember`, so a rotation returns to Overview. `DocumentationPayload` survives because `MainApp` owns `pendingDoc`.

### 9.3 Active code

```kotlin
val activeCode = remember(isViewingCommented, optimizedCode, commentedCode) {
    if (hasOptimization && (!isViewingCommented || !hasCommentedCode)) {
        optimizedCode ?: commentedCode
    } else {
        commentedCode.ifBlank { optimizedCode ?: "" }
    }
}
```

Default is optimized code when it exists. The “Original Commented” chip flips `isViewingCommented`.

Callable calls are enabled when the displayed string is one of the annotated views — the original commented code or the optimized rewrite:

```kotlin
val isShowingCommentedCode = SHOW_CALLABLE_CALLS &&
    activeCode.isNotBlank() &&
    (activeCode == commentedCode || activeCode == optimizedCode)
```

Comparing strings is more reliable than repeating the toggle logic, especially when optimization returns identical text and the chips are hidden.

### 9.4 Tabs

`ScrollableTabRow` with `maxLines = 1` and `softWrap = false`. This is a direct fix for labels breaking mid-word on narrow phones.

### 9.5 Functions tab and reader

`FunctionsTabView` merges analysis names first, then optimization-only names:

```kotlin
val names = remember(payload.analysisFunctions, payload.optimizationFunctions) {
    (payload.analysisFunctions.map { it.name } +
        payload.optimizationFunctions.map { it.name }).distinct()
}
```

List mode shows one line per function: name, line range, chevron. Tapping a row sets a local `openIndex`.

Reader mode:

```kotlin
val pagerState = rememberPagerState(initialPage = startIndex) { names.size }

VerticalPager(
    state = pagerState,
    modifier = Modifier.weight(1f).fillMaxWidth(),
    pageSpacing = 16.dp,
    key = { page -> names[page] }
) { page ->
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
    ) {
        FunctionDetailView(
            name = names[page],
            analysis = analysisByName[names[page]],
            optimization = optByName[names[page]],
            onOpenInEditor = onOpenInEditor
        )
    }
}
```

- Header: `‹ All functions` and `N / total · swipe`.
- Each page scrolls internally; at its edge the drag hands off to the pager.
- `key` keeps page state stable.

### 9.6 History gap

The backend's `functions[]` array exists only in a live `/analyze` response. History stores `commented_code`, not the array. `DocumentationPayload.fromHistory` therefore rebuilds the list from the Doxygen `Function:` markers:

```kotlin
analysisFunctions = deriveFunctionsFromCommentedCode(code)
```

`FunctionFallback.kt` slices each function up to the next marker and parses `Summary`, `Inputs` and `Returns` into `DocEntry`. Without this, history rows lost both the Functions tab and the clickable calls after a restart.

**Where to change:** tab list/flags → `DocumentationScreen.kt`; one tab → its file; fallback → `data/api/FunctionFallback.kt`.

---

## 10. History

**Files:** `ui/screens/history/HistoryScreen.kt` + `HistoryViewModel.kt`
**Contract:** `HistoryScreen(onItemClick)`

```
TopAppBar("Analysis History", refresh)
┌──────────────────────────────┐
│ [search field]               │
│ LazyColumn                   │
│  AnalysisHistoryItem         │
│  AnalysisHistoryItem         │
│  …                           │
└──────────────────────────────┘
```

### 10.1 ViewModel state

| Name | Type | Notes |
|---|---|---|
| `items` | `List<HistoryUiItem>` | Private setter |
| `isLoading` | `Boolean` | Guards duplicate loads |
| `errorMessage` | `String?` | Shown inline |
| `hasMore` | `Boolean` | Pagination gate |
| `offset` | `Int` | Private cursor |
| `fetchJob` | `Job?` | Cancelled on refresh |

### 10.2 Cache first, network second

```kotlin
fun loadInitial() {
    if (items.isNotEmpty() || isLoading) return
    isLoading = true
    viewModelScope.launch {
        repository.getLocalHistory()?.let { cached ->
            items = cached.items.toUiItems()
            hasMore = false
        }
        fetch(reset = true)
    }
}
```

The cached page renders immediately. The network refresh replaces it when it arrives. If the network fails and the list is empty, the cache is shown again with “Showing cached history (offline)”.

### 10.3 Search without recomputing on every frame

```kotlin
val filteredItems by remember {
    derivedStateOf {
        val q = query.trim()
        if (q.isBlank()) viewModel.items
        else viewModel.items.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.inputCode.contains(q, ignoreCase = true)
        }
    }
}
```

`derivedStateOf` recomputes only when `query` or `items` changes, not on every scroll frame.

### 10.4 Infinite scroll as a Flow

```kotlin
LaunchedEffect(listState) {
    snapshotFlow {
        val info = listState.layoutInfo
        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
        val nearEnd = info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 3
        nearEnd to info.totalItemsCount
    }
        .distinctUntilChanged()
        .filter { (nearEnd, _) -> nearEnd }
        .collect { viewModel.loadMore() }
}
```

This replaces the old “call `loadMore()` during composition” side effect, which fired on every recomposition.

### 10.5 Rows and time

Each row renders `AnalysisHistoryItem` with:

- `title` derived from the first non-blank input line, capped at 48 characters;
- `date` as `"Source · relative time"`;
- a hard-coded **Verified** badge;
- `onClick = { onItemClick(historyItem) }`.

`MainApp` converts the item into `DocumentationPayload.fromHistory(...)` and opens Documentation.

### 10.6 Dead code

`HistoryInspectionSheet` (the tabbed modal sheet) is defined but **never called**. Tapping a row does not open it; it goes straight to Documentation. Treat the sheet as a design reference, not a live screen.

**Gotcha:** the “Verified” status on every row is not computed from `optimization_verified`. It is a literal string. Do not use it as evidence that an optimization was verified.

**Where to change:** query/pagination → `HistoryViewModel`; row UI → `AnalysisHistoryItem`; routing → `MainApp`.

---

## 11. Settings

**File:** `ui/screens/settings/SettingsScreen.kt`
**Contract:** `SettingsScreen(onLogout, onOpenPrivacyPolicy)`

```
TopAppBar("Settings")
┌──────────────────────────────┐
│ Profile header (name/email)  │
│ GENERAL                      │
│  Appearance            ›     │
│  Notifications       [on]    │
│ EDITOR CONFIGURATION         │
│  C++ Preferences       ›     │
│ ABOUT                        │
│  App Version 2.4.0           │
│  Privacy Policy        ›     │
│ [ Logout ]                   │
└──────────────────────────────┘
```

State:

| Name | Type | Persistence |
|---|---|---|
| `isLoggingOut` | `Boolean` | none |
| `notificationsEnabled` | `Boolean` | `rememberSaveable` only (lost on process death) |

Everything else is read directly from `AuthStorage` (`getUserName`, `getUserEmail`).

Logout:

```kotlin
Button(onClick = {
    isLoggingOut = true
    coroutineScope.launch {
        authRepository.logout()
        onLogout()
    }
})
```

`AuthRepository.logout()` calls the backend when a token exists, then **always** clears local auth and the history cache, even if the network call fails. That is the right order: never trap a user in a logged-in state because the server is down.

Gotchas:

- “Appearance”, “C++ Preferences” and “App Version” have empty click handlers or static text.
- The notification switch is not wired to a notification system.
- The version text `2.4.0 (Enterprise Build)` is hard-coded and disagrees with Gradle.

**Where to change:** sections/rows → this file; logout behaviour → `AuthRepository`.

---

## 12. Privacy Policy

**File:** `ui/screens/privacy/PrivacyPolicyScreen.kt`
**Contract:** `PrivacyPolicyScreen(onBack)`

Static, scrollable sections rendered by a private `PolicySection(title, body)`. No state, no network.

Content covers: overview, processed data, how analysis works, local storage, authentication, contact. The effective-date line is commented out.

**Where to change:** copy → the `PolicySection` calls; the screen is linked from Settings only.

---

## 12A. Favourites, Shares, MultiFile, TopUsers, Quizzes

These screens follow the same pattern: local `remember` state + `LaunchedEffect`/`rememberCoroutineScope` + repository, with no shared ViewModel.

| Screen | Files | Contract / data |
|---|---|---|
| Favourites | `ui/screens/favorites/FavoritesScreen.kt`, `data/local/FavoritesDbHelper.kt` | `FavoritesScreen(onBack, onOpenInEditor)` — local SQLite favourites |
| Shared with me / Shared by me | `ui/screens/share/SharedScreen.kt`, `ShareComponents.kt`, `data/repository/ShareRepository.kt` | `SharedScreen(onBack, onOpen, sent = false, onEditAndSendBack)` — `ShareRepository.inbox()` / `.sent()` / `.stats()` |
| Send dialog | `ui/screens/share/ShareCodeDialog.kt` | Opened from the Documentation top bar; uses `ShareRepository.recipients()` and `.share()` |
| Multi-file dedupe | `ui/screens/multifile/MultiFileScreen.kt` | `MultiFileScreen(onBack)` — calls `RetrofitClient.api.deduplicate(...)` directly |
| Top users | `ui/screens/topusers/TopUsersScreen.kt` | `TopUsersScreen(onBack)` — calls `RetrofitClient.api.getTopUsers(sortBy, limit = 20)` directly; routed but **no live entry point** |
| Coding quizzes | `ui/screens/quiz/QuizListScreen.kt`, `CreateQuizScreen.kt`, `QuizSubmitScreen.kt`, `QuizReportScreen.kt`, `data/repository/QuizRepository.kt` | `QuizListScreen(onBack, onCreateQuiz, onOpenAssignedQuiz, onOpenQuizReport)`, `QuizSubmitScreen(quizId, onBack)`, `QuizReportScreen(quizId, onBack)` — report student cards open an attempt-history dialog via `QuizRepository.studentHistory()` with the latest row as fallback |

Documentation also has a **Share** icon in its top bar that opens `ShareCodeDialog` with the active code. The edit icons/buttons call `onOpenInEditor`.

See also: [features/05](../features/05-history-favourites.md), [features/06](../features/06-sharing.md), [features/08](../features/08-quizzes.md).

---

## 13. State ownership matrix

| State | Owner | Survives rotation? | Survives process death? |
|---|---|---|---|
| `currentScreen` | `CodeReviewerApp` (`remember`) | no | no |
| `pendingDoc`, `docOriginScreen` | `CodeReviewerApp` (`remember`) | no | no |
| `pendingReturnShare`, `pendingReturnOrigin`, `activeQuizId` | `CodeReviewerApp` (`remember`) | no | no |
| Favourites | `FavouritesDbHelper` (SQLite) | yes | yes |
| Share lists, quiz lists, quiz detail | screen `remember` (refetched on entry) | no | no |
| Auth token/user | `AuthStorage` (SharedPreferences) | yes | yes |
| History cache | `HistoryStorage` (cache file) | yes | yes (until cache eviction) |
| Editor text | `EditorViewModel` | yes | no |
| Editor content being typed | Sora `CodeEditor` | yes | no |
| History list/query | `HistoryViewModel` / screen `remember` | list yes, query no | no |
| Notifications toggle | `rememberSaveable` | yes | no |
| Documentation tab | `remember` | no | no |

**Beginner note:** a `ViewModel` survives configuration changes but not process death. Only disk (or `SavedStateHandle`) survives process death. The app currently uses disk only for auth and the history cache.

---

## 14. Where do I change …?

| I want to change | Open |
|---|---|
| Splash text/colour | `ui/screens/MainApp.kt` → `SplashScreen` |
| App start destination | `MainApp.kt` → splash `LaunchedEffect` |
| Bottom navigation items | `ui/components/AppBottomNavigation.kt` |
| Which screens show the bottom bar | `MainApp.kt` → `showBottomBar` |
| Login validation | `welcome/LoginScreen.kt` |
| Signup rules | `welcome/SignupScreen.kt` → `validateSignup` |
| Dashboard cards | `dashboard/DashboardScreen.kt` + `ui/components/SharedComponents.kt` |
| File picker MIME types | `codeinput/CodeInputScreen.kt` |
| Editor toolbar actions | `editor/EditorScreen.kt` |
| Analyze/optimize pipeline | `editor/EditorViewModel.kt` |
| C++ grammar/theme | `util/EditorSetup.kt` + `assets/textmate` |
| Documentation tabs/flags | `documentation/DocumentationScreen.kt` |
| One function’s layout | `documentation/FunctionDetailView.kt` |
| Function list/reader | `documentation/FunctionsTab.kt` |
| History row | `ui/components/SharedComponents.kt` → `AnalysisHistoryItem` |
| History pagination/cache | `history/HistoryViewModel.kt` + `data/local/HistoryStorage.kt` |
| Settings rows | `settings/SettingsScreen.kt` |
| Sharing people lists | `settings/SharingPeopleLists.kt` |
| Shared with me / by me | `share/SharedScreen.kt` |
| Send-code dialog | `share/ShareCodeDialog.kt` |
| Favourites | `favorites/FavoritesScreen.kt` |
| Multi-file dedupe | `multifile/MultiFileScreen.kt` |
| Top users | `topusers/TopUsersScreen.kt` |
| Quizzes | `quiz/` + `data/repository/QuizRepository.kt` |
| Privacy copy | `privacy/PrivacyPolicyScreen.kt` |

---

## 15. Exercises

1. **Trace Back from Documentation.** Start in History, open a row, then press Back. Which two variables make it return to History instead of the Editor?
2. **Add a fifth bottom-bar tab.** Create a stub screen, add it to `Screen`, `AppBottomNavigation`, `showBottomBar` and the `when` in `MainApp`. What happens if you miss one place?
3. **Remove the splash delay.** Delete `delay(1200)` and run the app cold. Why does the IO hop still matter?
4. **Fix the Settings version.** Read `BuildConfig.VERSION_NAME` instead of the literal `2.4.0`. Which file exposes it?
5. **Make the History status real.** Replace the hard-coded “Verified” with a value derived from `optimizationVerified` and describe the three possible labels.

---

[← Previous: Design system & UI cookbook](21-design-system-and-ui-cookbook.md) · [Index](../README.md) · [Next: API reference in depth →](23-api-reference-deep-dive.md)
