# AGENT.md — `codeReviewer` Android App Complete Guide

Single-file reference for AI models (including small local models) to understand the entire Android app without reading every file.

## 1. What This Project Is

Native Android client (`com.secure.codereviewer`) built with **Kotlin + Jetpack Compose + Material 3** that talks to the `fyp_backend` FastAPI server.
- Edit C++ code (Sora Editor + TextMate C++ highlighting), analyze, optimize, validate, and view per-function documentation.
- Offline favourites (local SQLite via `SQLiteOpenHelper` — no Room).
- Multi-file duplicate detection & removal (supports picking local files).
- Top Users leaderboard (Total / Optimize / Analyze).
- Code sharing between users (inbox/sent, optional title, in-place update & return, edit history).
- Teacher coding quizzes (create with built-in + custom `include:`/`exclude:` rules, assign, submit/upload `.cpp`, teacher report with full code & attempt history).

## 2. Tech Stack & Build Config

- **Language / UI:** Kotlin, Jetpack Compose, Material 3, `material-icons-extended`.
- **SDK:** `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36`, Java/Kotlin target `17`, core library desugaring enabled.
- **Networking:** Retrofit `2.11.0`, Gson converter, OkHttp logging interceptor `4.12.0` (`BODY` in debug only, `Authorization` redacted).
- **Editor:** Sora Editor `0.23.0` + `language-textmate` `0.23.0`.
- **Async:** Kotlin Coroutines (`kotlinx-coroutines-android:1.7.3`).
- **Base URL:** Set `api.base.url=...` in `local.properties` (defaults to `http://10.0.2.2:8000/` for Android emulator). Exposed as `BuildConfig.API_BASE_URL`.
- **Timeouts (`RetrofitClient.kt`):** Connect `30s`; read/write/call `0L` (no timeout limit, so slow local LLM calls don't fail).
- **Build switches (`AppConfig.kt`):** `SHOW_FAVORITES = true`, `SHOW_SHARES = true`.
- **Local storage:** No Room dependency. Auth & history use `SharedPreferences`; Favourites uses raw `SQLiteOpenHelper` (`FavoritesDbHelper.kt`).

## 3. Commands

```bash
./gradlew testDebugUnitTest      # fast compile + unit test check
./gradlew assembleDebug          # build debug APK
```

Do not stage `.idea/deploymentTargetSelector.xml` if committing.

## 4. Directory & File Map

Base package: `app/src/main/java/com/secure/codereviewer/`

```text
AppConfig.kt                         # Feature toggle flags (SHOW_FAVORITES, SHOW_SHARES)
MainActivity.kt                      # Entry Activity hosting CodeReviewerApp()
util/EditorSetup.kt                  # Sora Editor + TextMate C++ setup

data/
├── HistoryEvents.kt                 # Event/refresh notifier for analysis history
├── api/
│   ├── RetrofitClient.kt            # Singleton OkHttp + Retrofit; auto-attaches Bearer token from AuthStorage
│   ├── CodeApiService.kt            # ALL Retrofit endpoints (auth, analyze, optimize, defects, history, deduplicate, top users, shares, quizzes)
│   ├── AnalyzeModels.kt             # Analyze/Optimize/Validate/Defects/Deduplicate/TopUsers models
│   ├── AuthModels.kt                # Register/Login/AuthResponse/CurrentUserResponse
│   ├── QuizModels.kt                # Quiz create/detail/submit/report/history models
│   ├── ShareModels.kt               # Share create/return/list/stats/history models
│   └── FunctionFallback.kt          # Rebuilds function list locally from commented code when loading history
├── local/
│   ├── AuthStorage.kt               # SharedPreferences session token + user info (isLoggedIn, getAuthHeader, logout)
│   ├── FavoritesDbHelper.kt         # Offline SQLiteOpenHelper DB for starred code snippets (CRUD + Flow/refresh)
│   └── HistoryStorage.kt            # Local history cache helper
└── repository/                      # Wraps Retrofit calls into Result<T> with error parsing
    ├── AuthRepository.kt
    ├── CodeRepository.kt
    ├── QuizRepository.kt
    └── ShareRepository.kt

ui/
├── theme/                           # Color.kt (CppTheme* tokens), Theme.kt, Type.kt
├── components/
│   ├── AppBottomNavigation.kt       # Bottom bar for Dashboard, History, Editor, Settings
│   └── SharedComponents.kt          # Reusable cards/buttons/helpers
└── screens/
    ├── MainApp.kt                   # Screen enum + state-based navigation router (NO Jetpack Navigation lib)
    ├── RecentSavedFile.kt           # Recent file helper
    ├── welcome/                     # Splash (in MainApp), WelcomeScreen, LoginScreen, SignupScreen
    ├── dashboard/DashboardScreen.kt # Main hub cards (New Analysis, Editor, Favorites, Shares, Quizzes, Top Users)
    ├── codeinput/CodeInputScreen.kt # Paste/upload code before opening Editor
    ├── editor/
    │   ├── EditorScreen.kt          # Sora Editor, Analyze/Optimize/Star/Multi buttons, "Send back" share return mode
    │   └── EditorViewModel.kt       # Calls analyze/optimize/validate/defects
    ├── documentation/               # Read-only results view (Tabs: Overview, Code, Explanation, Functions, FunctionDetail)
    ├── favorites/FavoritesScreen.kt # Offline-first list of starred code from FavoritesDbHelper
    ├── history/                     # HistoryScreen + HistoryViewModel (server /analyze/history)
    ├── multifile/MultiFileScreen.kt # Add/pick local C++ files, call /deduplicate, view/copy deduplicated code
    ├── topusers/TopUsersScreen.kt   # Leaderboard with FilterChips (total / optimize / analyze)
    ├── share/
    │   ├── SharedScreen.kt          # Inbox & Sent lists, delete, open read-only, Edit & Send Back (in-place return)
    │   ├── ShareCodeDialog.kt       # Pick recipient + optional title + note
    │   └── ShareComponents.kt       # Share cards & ShareHistoryDialog
    ├── quiz/
    │   ├── QuizListScreen.kt        # Assigned & Created quiz tabs + Create button
    │   ├── CreateQuizScreen.kt      # Title, instructions, 9 built-in rule chips, custom Must include / Must not use rules, allow resubmit, assign users
    │   ├── QuizSubmitScreen.kt      # View question/rules, upload .cpp or paste code, submit, view pass/fail details
    │   └── QuizReportScreen.kt      # Summary counts, student rows, pending list, StudentSubmissionDialog (full code + attempt history chips)
    ├── settings/                    # SettingsScreen (logout, privacy, sharing people) + SharingPeopleLists
    └── privacy/PrivacyPolicyScreen.kt
```

## 5. Navigation Architecture (`MainApp.kt`)

There is **no** Jetpack Navigation Compose dependency. Navigation is a single `enum class Screen` + `var currentScreen by remember { mutableStateOf(Screen.Splash) }` inside `CodeReviewerApp()`.

All `Screen` values:
`Splash`, `Welcome`, `Login`, `Signup`, `Dashboard`, `History`, `CodeInput`, `Editor`, `Favorites`, `Shared`, `SentShares`, `Quizzes`, `CreateQuiz`, `QuizSubmit`, `QuizReport`, `MultiFile`, `TopUsers`, `Documentation`, `Settings`, `PrivacyPolicy`.

Bottom bar is shown only on: `Dashboard`, `History`, `Editor`, `Settings`.

Shared state passed between screens via variables in `CodeReviewerApp()`:
- `pendingEditorContent`, `pendingEditorFileName`, `pendingEditorContentKey` — loads code into `EditorScreen`.
- `pendingDoc` (`DocumentationPayload?`) + `docOriginScreen` — opens read-only results in `DocumentationScreen`.
- `pendingReturnShare` (`ShareItem?`) + `pendingReturnOrigin` — puts `EditorScreen` into in-place share update/return mode.
- `activeQuizId` (`Int`) — passed to `QuizSubmitScreen` and `QuizReportScreen`.

## 6. API Layer (`CodeApiService.kt`)

`RetrofitClient.authInterceptor` automatically attaches `Authorization: Bearer <token>` on every request when logged in.

| Group | Endpoints called |
|---|---|
| Auth | `POST auth/register`, `POST auth/login`, `GET auth/me`, `POST auth/logout` |
| Analysis | `POST analyze`, `POST validate-code`, `POST optimize`, `POST defects` |
| History | `GET analyze/history` |
| Multi-file | `POST deduplicate` |
| Leaderboard | `GET users/top?sort_by=total\|optimize\|analyze&limit=10` |
| Shares | `POST shares`, `GET shares/recipients`, `GET shares/stats`, `GET shares/inbox`, `GET shares/sent`, `POST shares/{id}/read`, `POST shares/{id}/return`, `GET shares/{id}/history`, `DELETE shares/{id}` |
| Quizzes | `POST quizzes`, `GET quizzes/created`, `GET quizzes/assigned`, `GET quizzes/{id}`, `POST quizzes/{id}/submit`, `GET quizzes/{id}/report`, `GET quizzes/{id}/report/{studentId}/history` |

## 7. Key Conventions & Patterns

- **Repositories return `Result<T>`:** Parse error JSON bodies (`detail` or message) safely inside repositories; screens handle `.onSuccess {}` / `.onFailure {}`.
- **Theme colors:** Use `CppThemeBackground`, `CppThemeTextPrimary`, `CppThemeTextTertiary`, `CppThemePrimary`, `CppThemeSuccess`, `CppThemeError`, `CppThemeWarning` from `ui/theme/Color.kt` + `MaterialTheme.colorScheme`.
- **Shared code safety:** Opening a shared snippet opens `DocumentationScreen` (read-only), not the editor, so users don't accidentally overwrite their work. Editing uses `onEditAndSendBack` which sets `pendingReturnShare`.
- **Quiz rules format:** Built-in keys are `linked_list`, `bst`, `recursion`, `no_loops`, `array`, `vector`, `stack`, `queue`, `map`. Custom rules are sent in the same `required_rules` list as `include:<term>` or `exclude:<term>` (max 20 rules).
- **Offline Favourites:** Stored purely locally in `FavoritesDbHelper.kt`; no backend endpoint is needed.
- **No unnecessary dependencies:** Keep using `SQLiteOpenHelper` + `SharedPreferences` + manual `Screen` enum unless explicitly asked to migrate.

## 8. How to Add a New Feature Safely

Follow this exact order (matches `Quiz` and `TopUsers`):

1. **Models (`data/api/<Feature>Models.kt`):** Add `@SerializedName(...)` Kotlin data classes matching backend snake_case JSON fields.
2. **API (`data/api/CodeApiService.kt`):** Add `suspend fun` Retrofit methods returning `Response<...>`.
3. **Repository (`data/repository/<Feature>Repository.kt`):** Wrap `RetrofitClient.api.<call>()` calls in `Result<T>` (catch network errors + non-2xx responses).
4. **Screen (`ui/screens/<feature>/<Feature>Screen.kt`):** Build the Compose screen using `Scaffold`, `TopAppBar` with back arrow, `CppTheme*` colors, loading/error/empty states, and `LaunchedEffect` / `rememberCoroutineScope`.
5. **Navigation (`ui/screens/MainApp.kt`):**
   - Add entry to `enum class Screen`.
   - Add `Screen.<Feature> -> ...` branch inside `when (currentScreen)`.
   - Pass any needed ID/callback state from `CodeReviewerApp()`.
6. **Entry point (`DashboardScreen.kt` or existing screen):** Add a `DashboardLinkCard` (and callback parameter wired in `MainApp.kt`).
7. **Verify:** Run `./gradlew testDebugUnitTest` and confirm `BUILD SUCCESSFUL`.
8. **Backend pairing:** Match endpoint paths/schemas in `/Volumes/Data/saffi/fyp_backend/agent.md`.

## 9. Rules — Do Not Break

- Keep `MODEL_TIMEOUT_SECONDS = 0L` in `RetrofitClient.kt` so long local model runs never time out.
- Never log `Authorization` header or credentials in release builds.
- Keep `MainApp.kt`'s `Screen` state handling clean; always clear `pendingReturnShare` when navigating away from return-edit mode.
- Read first `SharedPreferences` check on `Dispatchers.IO` (already done in `Splash`).
- Match backend `snake_case` field names using `@SerializedName`.
