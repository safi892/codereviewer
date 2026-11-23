# 05 — Screens tour

[← Previous: Startup & navigation](04-startup-and-navigation.md) · [Index](../README.md) · [Next: The editor explained →](06-the-editor.md)

A guided tour of every screen: what the user sees, what state it owns, and what it does. The Editor, History and Documentation screens are summarised here and covered in depth in their own chapters.

---

## 1. Splash

**File:** `ui/screens/MainApp.kt` → `SplashScreen()`
**Shown when:** the app starts (and after rotation, because navigation is not saveable).

- Full-screen vertical gradient in the brand blue.
- A circular code icon, the word **CppLens**, and the tagline “Intelligent Code Analysis”.
- No interaction. `CodeReviewerApp` waits 1.2 s, checks `AuthStorage.isLoggedIn()`, and moves on.

**Why it exists:** brand moment + a place to hide the first disk read. The delay is artificial; removing it is one of the suggested improvements.

---

## 2. Welcome

**File:** `ui/screens/welcome/WelcomeScreen.kt`

```
┌─────────────────────────────────────────┐
│ ☰              CppLens            ◎     │   ← menu/profile icons (no-ops)
│                                         │
│              (big code circle)          │
│                                         │
│      Professional C++ Analysis          │
│  Advanced AI code review, documentation │
│  generation, and quality auditing ...   │
│                                         │
│  [ AI Scan ] [ Doc Gen ] [ Audit ]      │
│                                         │
│  ┌───────────────────────────────────┐  │
│  │           Get Started             │  │
│  └───────────────────────────────────┘  │
│      Enterprise Edition • v2.4.0        │
└─────────────────────────────────────────┘
```

| Input | Output |
|---|---|
| “Get Started” | `onStart()` → Login |
| “Login” (the same destination) | `onLoginClick()` → Login |

Notes:

- Both callbacks go to **Login**, not Signup. There is no direct “create account” link here; Signup is reached from Login.
- The ☰ and profile icons have empty click handlers — decorative placeholders.
- The version text “2.4.0” is hard-coded and disagrees with `versionName = "1.0"` in Gradle.

---

## 3. Login

**File:** `ui/screens/welcome/LoginScreen.kt`

**Fields:** email, password (with show/hide toggle).
**State:** `email`, `password`, `showPassword`, `isLoading`, `errorMessage` — all local `remember`.
**Dependencies:** `remember { AuthRepository() }`, `rememberCoroutineScope()`.

Flow:

1. User taps **Login** (or the keyboard “Done” action on the password field).
2. Validation is minimal: both fields must be non-empty.
3. `isLoading = true` disables the button and shows a spinner.
4. `authRepository.login(email, password)` runs on `Dispatchers.IO`.
5. On success: `onLoginSuccess()` → Dashboard. The repository has already saved the token and user data.
6. On failure: `errorMessage` is shown in a red `errorContainer` box. The message comes from the server when available, otherwise a generic one.

**Beginner note:** this screen does **not** use a ViewModel. It keeps state with `remember` and launches work with `rememberCoroutineScope()`. That is acceptable for a small form, but it means state is lost on rotation mid-request, and the network logic is not unit-testable.

The helper that performs the call is a private top-level `suspend fun loginUser(...)` that converts the repository’s `Result` into `(success, error)` for the UI.

---

## 4. Signup

**File:** `ui/screens/welcome/SignupScreen.kt`

**Fields:** full name, email, password, confirm password (two independent show/hide toggles).
**Extra logic:** `validateSignup()` checks:

| Rule | Message |
|---|---|
| All four fields non-empty | “Please fill in all fields” |
| `password == confirmPassword` | “Passwords do not match” |
| `password.length >= 6` | “Password must be at least 6 characters” |
| Valid email via `android.util.Patterns.EMAIL_ADDRESS` | “Please enter a valid email address” |

On success the register request includes `confirmPassword`, and the response is saved exactly like login. Then `onSignupSuccess()` → Dashboard.

Same architectural shortcut as Login: local state + `rememberCoroutineScope`, no ViewModel.

**Gotcha:** the password rules are client-side only. The server may enforce different rules; always treat server errors as authoritative (they are displayed).

---

## 5. Dashboard

**File:** `ui/screens/dashboard/DashboardScreen.kt`

The home tab. A vertically scrolling column of reusable cards:

| Section | Component | Behaviour |
|---|---|---|
| Welcome banner | `WelcomeCard()` | Static greeting |
| Overview | `StatCard(title = "Analyses", value = "1,284")` | **Hard-coded number** |
| Actions | `ActionCard` “Analyze” | → Code Input |
| | `ActionCard` “Editor” | → Editor |
| Recent Session | `RecentActivityCard(onClick = onOpenEditor)` | → Editor |

Observations:

- No data is loaded. The “1,284 analyses” is a placeholder.
- The top bar title is “C++ Code Reviewer”, while the brand elsewhere is CppLens.
- This is the only screen with no top-bar back arrow, because it is a root destination.

**Good first exercise:** wire `StatCard` to a real count — the history endpoint returns `total`.

---

## 6. Code Input

**File:** `ui/screens/codeinput/CodeInputScreen.kt`

A preparation screen between Dashboard and Editor.

```
┌──────────────────────────────────────┐
│ ←  Code Analysis                     │
│ ┌──────────────────────────────────┐ │
│ │ ☁ Upload C++ file                │ │
│ │ Supports .cpp, .h, .hpp          │ │
│ │ [ Browse Files ]      (icon)     │ │
│ └──────────────────────────────────┘ │
│  Loaded main.cpp        ← status chip│
│  Paste Source Code                   │
│ ┌──────────────────────────────────┐ │
│ │ (300dp text area)                │ │
│ └──────────────────────────────────┘ │
│ [ Open in Editor ]                   │
│ ─────────────────────────────────── │
│ [ Cancel ]      [ Run AI Scan › ]    │
└──────────────────────────────────────┘
```

### State

| Variable | Purpose |
|---|---|
| `code` | The pasted/loaded text |
| `selectedFileName` | Name of the file loaded via SAF |
| `fileError` | Error message if reading failed |

### Browse Files

Uses `rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument())` with MIME filters (`text/plain`, `text/x-c++src`, `text/x-c++hdr`, `text/*`, `application/octet-stream`). On selection:

1. Run on `Dispatchers.IO`:
   - try to take persistable read permission (some providers refuse — ignored),
   - read the whole stream as text,
   - query the display name via `OpenableColumns.DISPLAY_NAME`.
2. On success, fill `code` and `selectedFileName`; on failure, show `fileError`.

**Why IO?** Document providers can be backed by Google Drive or a network; reading on the main thread could freeze the app for seconds.

### Buttons

| Button | Enabled when | Action |
|---|---|---|
| Browse Files | always | SAF picker |
| Open in Editor | `code` non-blank | `onOpenEditor(code, fileName)` → Editor (no analysis) |
| Cancel | always | `onBack()` → Dashboard |
| Run AI Scan | `code` non-blank | `onAnalyze(code, fileName)` → Editor |

**Important:** “Run AI Scan” does **not** start the AI call. It simply navigates to the Editor with the code preloaded. The user still presses **Analyze Code** there. The label is misleading.

---

## 7. Editor (summary)

**File:** `ui/screens/editor/EditorScreen.kt` + `EditorViewModel.kt`

The core screen. Contains:

- Top bar: filename + Saved/Unsaved dot, and four labelled actions (New, Open, Save, Save As).
- A thin **syntax validation bar** that appears while validating, when there is a message, or when a fix is available.
- The **Sora** code editor filling the middle.
- A bottom action bar with **Optimize** and **Analyze Code**.
- A modal results sheet (rarely reachable; see chapter 06).

Full explanation: [chapter 06](06-the-editor.md).

---

## 8. Documentation

**File:** `ui/screens/documentation/DocumentationScreen.kt`

The results reader, reached after Analyze/Optimize or by tapping a History row.

**Top bar:** back arrow, “Code Documentation”, filename, “copy full report”, “edit in IDE”.
**Tabs:** Overview · Explanation · Code.

| Tab | Content |
|---|---|
| Overview | Explanation card followed by the active code block (stacked, web-style) |
| Explanation | Full explanation text with a copy button |
| Code | Code block plus a toggle between **Commented** and **Optimized** versions when both exist |

- `activeCode` is computed from `isViewingCommented`, `optimizedCode` and `commentedCode`. If an optimized version exists, it is shown by default.
- Bottom sticky button **Open in Code Editor** passes `activeCode` back to the Editor.
- “Copy full report” builds a header (`// FILE: ...`), wraps the explanation in `/* ... */`, then appends the code.
- Back returns to `docOriginScreen` (Editor or History).

Full explanation: [chapter 09](09-history-and-offline-cache.md) covers shared cache mechanics; result composition is described in [chapter 06](06-the-editor.md#results-and-documentation).

---

## 9. History (summary)

**File:** `ui/screens/history/HistoryScreen.kt` + `HistoryViewModel.kt`

- Top bar: “Analysis History” + refresh.
- Search field filters by title or input code.
- `LazyColumn` of `AnalysisHistoryItem` rows (title, source · relative time, hard-coded “Verified” badge).
- Infinite scroll: when within 3 items of the end, loads the next page.
- Loading / error / empty states each render a dedicated row.
- Tapping a row calls `onItemClick(item)`; `MainApp` then opens Documentation.

Full explanation: [chapter 09](09-history-and-offline-cache.md).

**Gotcha:** this file also defines a `HistoryInspectionSheet` composable that is **never called**. The real inspection happens in Documentation. It is dead code.

---

## 10. Settings

**File:** `ui/screens/settings/SettingsScreen.kt`

| Section | Item | Behaviour |
|---|---|---|
| Profile header | avatar, name, email from `AuthStorage` | static |
| General | Appearance | empty `onClick` |
| | Notifications toggle | local `rememberSaveable` only — not persisted, does nothing |
| Editor Configuration | C++ Preferences | empty `onClick` |
| About | App Version | displays hard-coded “2.4.0 (Enterprise Build)” |
| | Privacy Policy | opens the policy screen |
| Logout | full-width red button | calls repository logout, shows spinner, then Welcome |

The screen reads the profile directly from `AuthStorage` in composition (`AuthStorage.getUserName()`), so it depends on the singleton being initialised in `MainActivity`.

---

## 11. Privacy Policy

**File:** `ui/screens/privacy/PrivacyPolicyScreen.kt`

A static, scrollable page of `PolicySection(title, body)` blocks: Overview, Data we process, How analysis works, Local storage, Authentication, Questions.

There is a commented-out “Effective date” line — a hint that the text is provisional. The content correctly states that code is sent to the configured analysis server.

---

## 12. Screen-by-screen dependency cheat sheet

| Screen | ViewModel | Repository | Local storage | Network |
|---|---|---|---|---|
| Splash | — | — | AuthStorage | — |
| Welcome | — | — | — | — |
| Login | — | AuthRepository | AuthStorage (via repo) | `/auth/login` |
| Signup | — | AuthRepository | AuthStorage | `/auth/register` |
| Dashboard | — | — | — | — |
| Code Input | — | — | SAF only | — |
| Editor | EditorViewModel | CodeRepository | SAF + HistoryStorage? (no) | `/analyze`, `/optimize`, `/validate-code` |
| Documentation | — | — | — | — |
| History | HistoryViewModel | CodeRepository | HistoryStorage (cache) | `/analyze/history` |
| Settings | — | AuthRepository | AuthStorage | `/auth/logout` |
| Privacy | — | — | — | — |

**Reading tip:** any screen without a ViewModel keeps its state with `remember`, which is lost when the screen is disposed or the device rotates. Only Editor and History have durable screen state.

---

[← Previous: Startup & navigation](04-startup-and-navigation.md) · [Index](../README.md) · [Next: The editor explained →](06-the-editor.md)
