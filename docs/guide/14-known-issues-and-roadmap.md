# 14 — Known issues & roadmap

[← Previous: End-to-end walkthroughs](13-end-to-end-walkthroughs.md) · [Index](../README.md) · [Next: Glossary →](15-glossary.md)

This chapter is an honest review of the code as it exists at commit `02f416e`. Nothing here is hypothetical: each item was verified in the source. Use it as a backlog, a code-review checklist, or a set of beginner exercises.

Severity: **P0** = fix before any real user data, **P1** = broken/confusing core UX, **P2** = polish/maintainability, **P3** = nice to have.

---

## 1. Security & privacy

| # | Issue | Evidence | Impact | Fix | Severity |
|---|---|---|---|---|---|
| S1 | Session token stored in plaintext `SharedPreferences` | `AuthStorage.kt` | Anyone with device backup/root access reads the token | `EncryptedSharedPreferences` or Keystore-encrypted DataStore | **P0** |
| S2 | Token may be included in cloud backup | `allowBackup=true`, template backup rules | Token exfiltration via Google backup | Exclude `auth_prefs` in `backup_rules.xml` + `data_extraction_rules.xml` | **P0** |
| S3 | All traffic is cleartext HTTP | Manifest + `local.properties` URL | Passwords, tokens and source code visible on the network | HTTPS; cleartext only in debug via network security config | **P0** for production |
| S4 | Debug logging prints the login body and token | `RetrofitClient.kt` (`BODY` in debug) | Credentials in logcat | Use `BASIC` or redact JSON bodies | P1 |
| S5 | Token expiry is never validated at startup | `MainApp` uses `isLoggedIn()` only | Stale session looks valid; confusing 401s | Call `AuthRepository.getCurrentUser()` on splash; logout on failure | P1 |
| S6 | No global 401 handling | repositories | Every protected screen fails with a generic error | Interceptor/authenticator that clears session and navigates to login | P1 |
| S7 | Unused/over-broad storage permissions | Manifest declares `READ_EXTERNAL_STORAGE`, legacy `WRITE_EXTERNAL_STORAGE` | Unnecessary permission prompts/Play policy risk | Remove them (SAF needs none) | P1 |
| S8 | Weak client password rule (6 chars) | `SignupScreen.validateSignup` | Weak passwords | Enforce server-side policy; improve client hint | P2 |

---

## 2. Core UX & correctness

| # | Issue | Evidence | Impact | Fix | Severity |
|---|---|---|---|---|---|
| U1 | Android system back exits the app from any screen | No `BackHandler` anywhere (`grep` confirms) | Back gesture/button does not behave like a normal app | `BackHandler(enabled = currentScreen != Dashboard)` in `CodeReviewerApp` mapping screens to parents | **P1** |
| U2 | Rotation returns to the splash screen | `currentScreen` uses `remember`; 1.2 s splash | Losing your place on every rotation | `rememberSaveable` + remove artificial splash delay | **P1** |
| U3 | Optimization toggle is not wired to the UI | `isOptimizationEnabled` never set from `EditorScreen` | “Analyze Code” never also optimizes, despite the VM support | Add a visible switch or always enable from the Optimize button | **P1** |
| U4 | “Run AI Scan” does not run AI | `CodeInputScreen.onAnalyze` only navigates | Misleading label; users expect analysis to start | Rename to “Open in Editor”, or trigger analyze on arrival | P1 |
| U5 | Syntax validation failures are silent | `EditorViewModel.validate` catch block | No feedback when the server is unreachable; looks like “no issues” | Show a subtle “validation unavailable” state | P2 |
| U6 | File open failure is silent; save failure ignored | `EditorViewModel.loadFile` logs only; `MainApp.onFileSaved = { _ -> }` | User thinks a file saved when it did not | Toasts/snackbars for both paths | P1 |
| U7 | Offline history shows no warning when rows exist | `HistoryViewModel.fetch` + `HistoryScreen` only renders error when empty | User reads stale data believing it is current | Persistent banner when `errorMessage != null` | P2 |
| U8 | Analyze is enabled on a fresh editor | `DEFAULT_SNIPPET` is inserted and synced in `AndroidView.factory` | User can analyze the sample without typing | Don’t sync the default snippet into the VM, or start empty | P2 |
| U9 | Hard-coded dashboard metric “1,284” | `DashboardScreen` | Fake data erodes trust | Use `GET /analyze/history` → `total`, or remove the card | P2 |
| U10 | Every history row says “Verified” | `HistoryScreen` | Badge is meaningless | Use a real field or remove it | P2 |
| U11 | Version strings disagree | Gradle `1.0`; Welcome/Settings say `2.4.0` | Confusing build identification | Read `BuildConfig.VERSION_NAME` everywhere | P2 |
| U12 | Results bottom sheet is unreachable | `showResultsSheet` set only when `onOpenDocumentation == null`; `MainApp` always passes it | ~300 lines of unused UI | Delete it or expose it intentionally | P2 |
| U13 | “Get Started” goes to Login, not Signup | `WelcomeScreen` wiring | Extra step for new users | Add a “Create account” action or route to Signup | P2 |
| U14 | Historical prices/explanation of optimize-only path duplicates code | Optimize button passes `opt.code` twice | Toggle hidden; harmless but confusing | Pass `null` for commented code when not available | P3 |

---

## 3. Dead code & duplication

| # | Item | Location | Action |
|---|---|---|---|
| D1 | `buildHistoryContent()` | `MainApp.kt` | Delete (never called) |
| D2 | `HistoryInspectionSheet` (~250 lines) | `HistoryScreen.kt` | Delete; Documentation replaced it |
| D3 | `ResultsInspectionSheet` | `EditorScreen.kt` | Delete or wire a “preview” entry point |
| D4 | `RecentSavedFile` data class | `ui/screens/RecentSavedFile.kt` | Delete or use it |
| D5 | Four copy-button implementations | Editor, History, Documentation | Extract one `CopyButton(text, label)` |
| D6 | `getCurrentUser()` | `AuthRepository` / API | Use it for startup validation (S5) |
| D7 | Duplicate `AuthStorage.logout()` call | `SettingsScreen` + `MainApp.onLogout` | Keep one |
| D8 | `RecentSavedFile.kt` file name implies a feature that does not exist | — | Clean up |

Dead code is not just untidy: it misleads readers into thinking features exist. In a teaching codebase, that cost is high.

---

## 4. Architecture & maintainability

| # | Issue | Impact | Suggested direction | Severity |
|---|---|---|---|---|
| A1 | No DI; repositories are constructed with `CodeRepository()` inside ViewModels and `AuthRepository()` inside screens | Untestable, hard to swap fakes | Constructor injection + a simple manual container (or Hilt) | P2 |
| A2 | No Navigation library; hand-written `enum` + shared `remember` vars | System back broken, no arguments, rotation loss, hard to add deep links | Navigation-Compose with typed routes/arguments | P1 |
| A3 | Activity-scoped ViewModels because there is no Nav graph | Editor/History state lives for the whole session; memory grows | Navigation scopes VMs to destinations automatically | P2 |
| A4 | No real tests | Regressions are invisible | Start with pure functions (`validateSignup`) and ViewModels + fakes | P2 |
| A5 | All UI strings hard-coded in Kotlin | No localization; copy changes require recompiling | Move to `strings.xml` | P2 |
| A6 | Mixed error strategies (`Result` vs exceptions) | Inconsistent call sites | Standardise on `Result` or sealed error types | P2 |
| A7 | `CodeRepository` loses server error messages | Users see “Bad Request” | Parse `errorBody()` like `AuthRepository.errorMessage` | P2 |
| A8 | Gson can put `null` into non-null Kotlin fields | Crash on schema changes | Defaults + nullable + validation, or Moshi/Kotlinx Serialization | P2 |
| A9 | Dark theme is a no-op but forces light status-bar icons | Looks broken if dark mode is enabled later | Implement a real `darkColorScheme` | P3 |
| A10 | Nested `Scaffold`s | Double insets/padding bugs | Single app-level Scaffold | P3 |
| A11 | No `@Preview` composables | Slow UI iteration | Add previews for components | P3 |
| A12 | `gradle.properties` hard-codes a personal JDK path | Project does not build on another machine | Remove the line; document JDK 17 | **P1** onboarding |
| A13 | History cache stores only page 1, no TTL | Limited offline usefulness | Cache pages or at least honour the timestamp | P3 |
| A14 | No way to delete/clear history in-app | Privacy/control gap | Add delete + clear endpoints and UI | P2 |
| A15 | Brand duplication (`codeReviewer` vs `CppLens`) | Inconsistent naming in store/UI | Pick one | P3 |

---

## 5. A prioritized plan

### Phase 1 — Safety (before sharing with real users)

1. Encrypt the token (S1) and exclude it from backup (S2).
2. Move to HTTPS or restrict cleartext to debug (S3).
3. Stop logging credentials (S4).
4. Validate the session at startup and handle 401 globally (S5, S6).
5. Remove unused storage permissions (S7).

### Phase 2 — Make navigation behave like an app

1. `BackHandler` mapping every screen to its parent (U1).
2. `rememberSaveable` for `currentScreen`, or migrate to Navigation-Compose (U2/A2).
3. Remove the 1.2 s splash delay.
4. Fix file open/save error feedback (U6).
5. Wire the optimizer toggle (U3) and rename “Run AI Scan” (U4).

### Phase 3 — Clean up

1. Delete D1–D4 (dead code), extract the copy button (D5).
2. Use real data for the dashboard/status badges and version (U9–U11).
3. Show the offline-history banner (U7).
4. Align documentation with reality.

### Phase 4 — Grow safely

1. Add DI + tests (A1/A4).
2. Move strings to resources (A5).
3. Standardise error handling (A6/A7).
4. Add history deletion/clearing.
5. Implement real dark mode.

---

## 6. Beginner exercises (ordered by difficulty)

1. **Copy change:** rename “Run AI Scan” to “Open in Editor” and explain why in a commit message.
2. **Read-only refactor:** delete `buildHistoryContent` and confirm the build still passes.
3. **Real data:** make the Dashboard “Analyses” value come from the history `total`.
4. **State fix:** switch `currentScreen` to `rememberSaveable` and rotate the device.
5. **Back handling:** add a `BackHandler` so system back goes Editor → Dashboard, Documentation → origin, etc.
6. **Error UX:** show a Toast when `saveToUri` returns `false`.
7. **Validation UX:** distinguish “syntax OK” from “validation unavailable”.
8. **Security:** move the token to encrypted storage and verify you stay logged in after restart.
9. **Testing:** extract `validateSignup` into a testable object and write four unit tests.
10. **Architecture:** introduce a `LoginViewModel` and remove the network call from the composable.

Each of these is small, self-contained and teaches a real Android skill. Do them one per branch/PR.

---

## 7. What is genuinely good

To keep the review balanced, these parts are well done:

- The **editor text-sync design** (signal + debounce + version counter) is a thoughtful solution to a hard problem.
- **Structured concurrency** for analyze + optimize, with cancellation correctly rethrown.
- **Grammar preloading** off the main thread, guarded and idempotent.
- **IO discipline** in repositories, file access, and cache writes.
- **Atomic cache writes** (temp + rename) and legacy migration.
- **Pagination** with job cancellation, id de-duplication and `snapshotFlow`.
- **Consistent visual language** and reusable components.
- **Documented performance reasoning** (`docs/PERFORMANCE.md`), which is rare and valuable.

The architecture is appropriate for the app’s size. The main risks are security defaults and the hand-rolled navigation — both fixable without a rewrite.

---

[← Previous: End-to-end walkthroughs](13-end-to-end-walkthroughs.md) · [Index](../README.md) · [Next: Glossary →](15-glossary.md)
