# 13 — End-to-end walkthroughs

[← Previous: Build, run & debug](12-run-and-debug.md) · [Index](../README.md) · [Next: Known issues & roadmap →](14-known-issues-and-roadmap.md)

This is the “glue” chapter: numbered traces that connect everything you learned. Follow one at a time with the code open beside you.

---

## Walkthrough A — Cold start to Dashboard (already logged in)

**Goal:** understand every step from tapping the icon to seeing the Dashboard.

| # | What happens | File / function |
|---|---|---|
| 1 | Android reads the manifest and starts the launcher Activity | `AndroidManifest.xml` |
| 2 | `MainActivity.onCreate` runs | `MainActivity.kt` |
| 3 | `AuthStorage.init(applicationContext)` opens `auth_prefs` | `data/local/AuthStorage.kt` |
| 4 | `HistoryStorage.init(applicationContext)` stores the app context | `data/local/HistoryStorage.kt` |
| 5 | `lifecycleScope.launch { EditorSetup.preload(...) }` starts parsing the grammar on IO | `util/EditorSetup.kt` |
| 6 | `setContent { CodeReviewerTheme { ... CodeReviewerApp() } }` composes the UI | `MainActivity.kt`, `ui/theme/Theme.kt` |
| 7 | `currentScreen = Screen.Splash` → `SplashScreen()` draws | `ui/screens/MainApp.kt` |
| 8 | `LaunchedEffect` waits 1200 ms | `MainApp.kt` |
| 9 | `withContext(Dispatchers.IO) { AuthStorage.isLoggedIn() }` returns `true` | `AuthStorage` |
| 10 | `currentScreen = Screen.Dashboard` triggers recomposition | `MainApp.kt` |
| 11 | Dashboard renders; bottom bar appears because Dashboard is in the allowed set | `DashboardScreen.kt`, `AppBottomNavigation.kt` |

**If not logged in:** step 9 returns false → `Welcome`.

**What is *not* checked:** whether the token is valid. Expiry is discovered later on a 401.

---

## Walkthrough B — Sign up, then log in

```
Welcome → Get Started → Login → "Sign Up" → Signup → success → Dashboard
```

| # | Action | Code path |
|---|---|---|
| 1 | Tap **Get Started** | `WelcomeScreen` → `onStart` → `Screen.Login` |
| 2 | Tap **Sign Up** | `LoginScreen` → `onSignupClick` → `Screen.Signup` |
| 3 | Fill fields, tap **Sign Up** | `SignupScreen` → `validateSignup()` |
| 4 | Validation passes | `isLoading = true` |
| 5 | `authRepository.register(...)` | `AuthRepository.register` on IO |
| 6 | `POST /auth/register` | `CodeApiService.register` |
| 7 | Response contains token + user | `AuthResponse.authData()` |
| 8 | `AuthStorage.saveAuthData(...)` writes 5 prefs keys | `AuthStorage` |
| 9 | `Result.success` → `onSignupSuccess()` | `SignupScreen` |
| 10 | `currentScreen = Screen.Dashboard` | `MainApp.kt` |

**Failure path:** validation fails → inline error; server fails → `Result.failure(message)` → red error box; `isLoading = false` in the callback.

**Later logins:** same but `POST /auth/login` and no confirm-password field.

---

## Walkthrough C — Paste code → Analyze → Documentation → Editor → Save

The main happy path.

### C1 — Get the code into the Editor

| # | Action | Code |
|---|---|---|
| 1 | Dashboard → **Analyze** | `onNewAnalysis` → `Screen.CodeInput` |
| 2 | Paste code into the text field | local `code` state |
| 3 | Tap **Run AI Scan** | `onAnalyze(code, fileName)` |
| 4 | `MainApp` stores `pendingEditorContent`, bumps `pendingEditorContentKey` | `MainApp.kt` |
| 5 | `currentScreen = Screen.Editor` | `MainApp.kt` |
| 6 | `EditorScreen` composes; `LaunchedEffect(initialContentKey)` fires | `EditorScreen.kt` |
| 7 | `EditorViewModel.openContent(content, fileName)` → `setContentFromViewModel` | `EditorViewModel.kt` |
| 8 | `externalContentVersion++` → editor `setText(content)` | `EditorScreen.kt` |
| 9 | `onInitialContentConsumed()` clears `pending*` in `MainApp` | `MainApp.kt` |
| 10 | `validationInput` emits → after 500 ms → `/validate-code` | `EditorViewModel.validate` |

### C2 — Analyze

| # | Action | Code |
|---|---|---|
| 11 | Tap **Analyze Code** | `EditorScreen` |
| 12 | `syncFromEditor(editorRef.text.toString())` flushes the latest text | `EditorViewModel.syncFromEditor` |
| 13 | `analyzeCurrentCode { result, opt -> ... }` | `EditorViewModel` |
| 14 | Guards: not already analyzing, content non-blank | same |
| 15 | Snapshot `code`, set `isAnalyzing = true` | same |
| 16 | `coroutineScope { ... }`; `/analyze` (and `/optimize` if enabled) | `CodeRepository` |
| 17 | Response stored: `lastExplanation`, `lastCommentedCode`, `needsReview` | `EditorViewModel` |
| 18 | Callback fires with `(result, opt)` | same |
| 19 | `onOpenDocumentation(payload)` sets `pendingDoc = payload`, origin = Editor | `MainApp.kt` |
| 20 | `currentScreen = Screen.Documentation` | `MainApp.kt` |

### C3 — Read results

| # | Action | Code |
|---|---|---|
| 21 | Documentation renders Overview tab | `DocumentationScreen` |
| 22 | `activeCode` picks optimized if present, else commented | same |
| 23 | User switches to Explanation or Code tab | local `selectedTabIndex` |
| 24 | **Copy full report** | builds header + `/* explanation */` + code → clipboard |
| 25 | Back arrow | `onBack()` → `docOriginScreen` (Editor) |

### C4 — Round-trip to the editor

| # | Action | Code |
|---|---|---|
| 26 | Tap **Open in Code Editor** | `onOpenInEditor(activeCode)` |
| 27 | `MainApp` sets `pendingEditorContent = activeCode`, bumps key | `MainApp.kt` |
| 28 | `currentScreen = Screen.Editor` | `MainApp.kt` |
| 29 | `LaunchedEffect(initialContentKey)` loads it into the Sora editor | `EditorScreen`, `EditorViewModel.openContent` |

### C5 — Save to disk

| # | Action | Code |
|---|---|---|
| 30 | Tap **More → Save As** | `saveFileLauncher.launch(currentFileName)` |
| 31 | System SAF dialog creates a document | `CreateDocument` contract |
| 32 | Uri returned; screen flushes text | `syncFromEditor` |
| 33 | `saveToUri(uri, resolver)` on IO, mode `"wt"` | `EditorViewModel` |
| 34 | Success → `currentUri` set → dot turns **Saved** | `EditorScreen` |
| 35 | `onFileSaved(name)` (currently a no-op in `MainApp`) | `MainApp.kt` |

**Note:** “Run AI Scan” in step 3 did not call AI; the AI call was step 13.

---

## Walkthrough D — Open a real file, auto-fix a syntax error

| # | Action | Code |
|---|---|---|
| 1 | Dashboard → Analyze → **Browse Files** | `CodeInputScreen` |
| 2 | SAF picker; choose a `.cpp` | `OpenDocument` |
| 3 | `Dispatchers.IO`: persist permission, read text, query display name | `CodeInputScreen` |
| 4 | File content appears in the text area + “Loaded file.cpp” chip | same |
| 5 | **Open in Editor** | `onOpenEditor(code, name)` → Editor |
| 6 | Validation runs after 500 ms | `/validate-code` |
| 7 | Server returns `valid=false`, message, `suggested_fix` | `CodeValidationResponse` |
| 8 | Red bar shows the message + **Auto-Fix** | `SyntaxValidationBar` |
| 9 | Tap Auto-Fix | `applySuggestedFix()` |
| 10 | `setContentFromViewModel(fix.code)` replaces the document; version bumps | `EditorViewModel` |
| 11 | A new validation request confirms the fix | pipeline |
| 12 | **Save** (enabled because a Uri exists) writes back to the same file | `saveCurrentFile` |

**If validation silently hides:** the `/validate-code` call failed (network). Nothing is shown by design.

---

## Walkthrough E — Optimize only

| # | Action | Code |
|---|---|---|
| 1 | Editor with recursive code | — |
| 2 | Tap **Optimize** | `EditorScreen` |
| 3 | Flush text, `optimizeCurrentCode` | `EditorViewModel` |
| 4 | `POST /optimize` (mode `auto`) and `/defects` run concurrently | `CodeRepository` |
| 5 | Response stored; `optimizationResult` / `defects` set; `lastExplanation = opt.explanation`, `lastCommentedCode = opt.code` | `EditorViewModel` |
| 6 | Callback → `onOpenDocumentation(DocumentationPayload.fromOptimization(opt, fileName, defects))` | `EditorScreen` |
| 7 | Documentation shows optimized code by default; toggle hidden because `commentedCode == optimizedCode` in this payload | `DocumentationScreen` |
| 8 | If `changed == false`, the server’s note explains “already iterative” | `OptimizeResponse.note` |

---

## Walkthrough F — History → detail

| # | Action | Code |
|---|---|---|
| 1 | Bottom bar → **History** | `Screen.History` |
| 2 | `HistoryScreen` composes, `LaunchedEffect(historyRevision)` calls `loadInitial()` | `HistoryScreen`, `HistoryViewModel` |
| 3 | `getLocalHistory()` reads `cacheDir/history_cache.json` on IO | `HistoryStorage` |
| 4 | Cached rows render immediately | `HistoryViewModel` |
| 5 | `GET /analyze/history?limit=20&offset=0` | `CodeRepository.getHistory` |
| 6 | First page saved to cache (atomic temp+rename) | `HistoryStorage.saveHistoryCache` |
| 7 | Rows replaced; `offset=20`; `hasMore = 20 < total` | `HistoryViewModel` |
| 8 | Scroll near the bottom → `snapshotFlow` → `loadMore()` | `HistoryScreen` |
| 9 | Next page appended, duplicates removed by id | `HistoryViewModel` |
| 10 | Type in search → `derivedStateOf` filters title + input code | `HistoryScreen` |
| 11 | Tap a row | `onItemClick(item)` |
| 12 | `MainApp` sets `pendingDoc = DocumentationPayload.fromHistory(...)`, origin = History, opens Documentation | `MainApp.kt` |
| 13 | Back arrow returns to History | `docOriginScreen` |

**Offline:** if the network fails and no rows are shown yet, `HistoryViewModel` loads the cached page and sets `errorMessage = "Showing cached history (offline)"`, which renders as the empty-state error row. If rows are already shown, they stay on screen and `errorMessage` appears as a warning line above the list. When a new analysis is saved, `HistoryEvents.revision` bumps and the open History screen reloads.

---

## Walkthrough G — Favourite, share, MultiFile and quiz flows (short)

**Favourite:** Editor → star icon saves to local SQLite (`FavoritesDbHelper`). Dashboard → Favourites (`Screen.Favorites`) lists them; opening one sets `pendingEditorContent` and returns to Editor. Logout does **not** clear favourites.

**Share:** Documentation top-bar share icon (also History row icon and Editor share action) opens `ShareCodeDialog`. It calls `ShareRepository.recipients(query)` (`GET /shares/recipients`) and on send `ShareRepository.share(...)` (`POST /shares`). Dashboard → Shared with me / Shared by me (`Screen.Shared` / `Screen.SentShares`) shows `SharedScreen(sent = ...)`; opening a share builds `DocumentationPayload.fromShare(...)` and sets `docOriginScreen` to the list. The pencil action sets `pendingReturnShare` + `pendingReturnOrigin`, opens Editor, and the send-back path calls `POST /shares/{id}/return`.

**MultiFile:** Editor → multi-file action (`Screen.MultiFile`) → `MultiFileScreen` collects files and calls `RetrofitClient.api.deduplicate(...)` (`POST /deduplicate`) directly. Back returns to Dashboard, not Editor.

**Quiz:** Dashboard → Coding Quizzes (`Screen.Quizzes`) → `QuizListScreen` loads `assigned()` and `created()` via `QuizRepository`. Create opens `Screen.CreateQuiz` (student picker uses `ShareRepository.recipients("")`), open assigned opens `Screen.QuizSubmit` with `activeQuizId`, open report opens `Screen.QuizReport` with `activeQuizId`.

---

## Walkthrough H — Logout

| # | Action | Code |
|---|---|---|
| 1 | Bottom bar → **Settings** | `Screen.Settings` |
| 2 | Profile header reads name/email from `AuthStorage` | `SettingsScreen` |
| 3 | Tap **Logout** | `isLoggingOut = true` |
| 4 | `authRepository.logout()` | `AuthRepository` |
| 5 | `POST /auth/logout` (failure ignored) | `CodeApiService` |
| 6 | `AuthStorage.logout()` clears prefs | `AuthStorage` |
| 7 | `HistoryStorage.clearHistoryCache()` deletes the JSON + legacy keys | `HistoryStorage` |
| 8 | `onLogout()` in `MainApp` clears prefs again and sets `Screen.Welcome` | `MainApp.kt` |
| 9 | System back from Welcome exits the app (no back stack) | — |

---

## Walkthrough I — Device rotation (what actually happens)

| # | What happens | Why |
|---|---|---|
| 1 | Activity is destroyed and recreated | Android configuration change |
| 2 | `onCreate` runs again | — |
| 3 | Compose state created with `remember` is lost | Not saveable |
| 4 | `currentScreen` resets to `Splash` | `remember`, not `rememberSaveable` |
| 5 | 1.2 s splash, then `isLoggedIn()` | — |
| 6 | You land on Dashboard — **not** where you were | No saved state / no back stack |
| 7 | Editor text survives if you return to the Editor | `EditorViewModel` is Activity-scoped… but the Activity was recreated, so its ViewModel store is new too |

**Correction on step 7:** a configuration change destroys the Activity but **retains** the `ViewModelStore` via `NonConfigurationInstances`. So `EditorViewModel.currentContent` **does survive rotation**. What does not survive is `currentScreen`, so you are sent to Dashboard and must navigate back to the Editor to see the text. That distinction is important:

- ViewModels survive rotation.
- Plain `remember` does not.
- `rememberSaveable` would.

---

## Quick reference: who calls whom

```mermaid
flowchart LR
    A[MainActivity] --> B[CodeReviewerApp]
    B --> C[Welcome/Login/Signup]
    B --> D[Dashboard]
    B --> E[CodeInput]
    B --> F[EditorScreen]
    B --> G[Documentation]
    B --> H[HistoryScreen]
    B --> I[Settings]

    C --> J[AuthRepository]
    I --> J
    J --> K[RetrofitClient]
    J --> L[AuthStorage]

    F --> M[EditorViewModel]
    M --> N[CodeRepository]
    N --> K
    N --> O[HistoryStorage]
    M --> P[EditorSetup]

    H --> Q[HistoryViewModel]
    Q --> N

    K --> R[(Python backend)]
```

---

[← Previous: Build, run & debug](12-run-and-debug.md) · [Index](../README.md) · [Next: Known issues & roadmap →](14-known-issues-and-roadmap.md)
