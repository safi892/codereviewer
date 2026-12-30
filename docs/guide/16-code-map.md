# 16 — File-by-file code map

[← Previous: Glossary](15-glossary.md) · [Index](../README.md) · [Next: Adding a new API →](17-adding-a-new-api.md)

Use this chapter as a lookup table: *“which file do I open to change X?”*

---

## 1. Entry points and build files

| File | Responsibility | Key symbols |
|---|---|---|
| `app/src/main/AndroidManifest.xml` | Declares the launcher Activity, permissions, app theme, backup settings | `<activity .MainActivity>`, `usesCleartextTraffic` |
| `app/src/main/java/.../MainActivity.kt` | Process entry; initialises storage, preloads grammar, sets Compose content | `onCreate` |
| `app/build.gradle.kts` | Module config, API base URL injection, dependencies | `android {}`, `buildConfigField` |
| `build.gradle.kts` | Root plugin declarations | `plugins {}` |
| `settings.gradle.kts` | Module list + repositories | `include(":app")` |
| `gradle/libs.versions.toml` | Version catalog | `[versions]`, `[libraries]`, `[plugins]` |
| `gradle.properties` | AndroidX flags, JVM args, **hard-coded JDK path** | `org.gradle.java.home` |
| `local.properties` | SDK path + backend URL (machine-specific) | `sdk.dir`, `api.base.url` |
| `app/proguard-rules.pro` | Release shrink rules (unused; minify off) | — |

---

## 2. `data/api` — network contract

| File | Responsibility | Key symbols / endpoints |
|---|---|---|
| `RetrofitClient.kt` | Builds the single OkHttp + Retrofit client | `api`, `authInterceptor`, `logging`, timeouts |
| `CodeApiService.kt` | Interface of all 27 HTTP calls | `register`, `login`, `getCurrentUser`, `logout`, `analyzeCode`, `validateCode`, `optimizeCode`, `getDefects`, `getHistory`, `deduplicate`, `getTopUsers`, 9 share methods, 7 quiz methods |
| `AnalyzeModels.kt` | Code-analysis DTOs | `AnalyzeRequest/Response`, `CodeValidationRequest/Response`, `SuggestedFix`, `CodeFixEdit`, `OptimizeRequest/Response`, `DefectsRequest/Response`, `DeduplicateRequest/Response`, `TopUsersResponse`, `HistoryEntry`, `HistoryListResponse` |
| `AuthModels.kt` | Auth DTOs + normalisation helpers | `RegisterRequest`, `LoginRequest`, `AuthResponse.authData()`, `AuthUser`, `CurrentUserResponse`, `ApiErrorResponse` |
| `ShareModels.kt` | Sharing DTOs | `CreateShareRequest`, `ReturnShareRequest`, `ShareItem`, `ShareListResponse`, `ShareStats`, `SharePersonCount`, `ShareUpdateHistoryResponse` |
| `QuizModels.kt` | Quiz DTOs | `CreateQuizRequest`, `SubmitQuizRequest`, `QuizSummary`, `QuizDetailResponse`, `QuizSubmissionResult`, `QuizReportResponse`, `QuizSubmissionAttempt`, `QuizSubmissionHistoryResponse` |
| `FunctionFallback.kt` | Rebuilds functions from Doxygen comments | `deriveFunctionsFromCommentedCode` |

---

## 3. `data/repository` — business logic

| File | Responsibility | Key functions |
|---|---|---|
| `AuthRepository.kt` | Register/login/logout/current user; saves token; error-body parsing | `register`, `login`, `getCurrentUser`, `logout`, `isLoggedIn`, `getCurrentUserInfo`, `errorMessage` |
| `CodeRepository.kt` | Analyze/validate/optimize/defects/history; timeout messages; cache write on page 1 | `analyzeCode`, `validateCode`, `optimizeCode`, `getDefects`, `getHistory`, `getLocalHistory` |
| `ShareRepository.kt` | Sharing calls | `share`, `returnShare`, `recipients`, `inbox`, `sent`, `stats`, `markRead`, `history`, `delete` |
| `QuizRepository.kt` | Quiz calls | `createQuiz`, `created`, `assigned`, `detail`, `submit`, `report`, `studentHistory` |

---

## 4. `data/local` — device storage

| File | Responsibility | Key functions |
|---|---|---|
| `HistoryEvents.kt` | Shared history-change event (in `data/`) | — |
| `AuthStorage.kt` | `auth_prefs` read/write | `init`, `saveAuthData`, `getToken`, `getUserId/Name/Email`, `isLoggedIn`, `logout`, `getAuthHeader` |
| `HistoryStorage.kt` | JSON cache in `cacheDir`; atomic write; legacy migration | `init`, `saveHistoryCache`, `getHistoryCache`, `clearHistoryCache`, `removeLegacyCache` |
| `FavoritesDbHelper.kt` | Local SQLite favourites | — |

---

## 5. `ui/screens` — one folder per screen

| File | Responsibility | Key symbols |
|---|---|---|
| `MainApp.kt` | Router: `Screen` enum (20 routes), shared navigation state, splash, quiz routing | `Screen`, `CodeReviewerApp`, `SplashScreen`, `speedupCalc`, `buildHistoryContent` (dead) |
| `RecentSavedFile.kt` | Unused data class | `RecentSavedFile` |
| `quiz/QuizListScreen.kt` | Quiz list (Assigned / Created tabs + create button) | `QuizListScreen` |
| `quiz/CreateQuizScreen.kt` | Quiz creation form (rules, students, allow-resubmit) | `CreateQuizScreen` |
| `quiz/QuizSubmitScreen.kt` | Student submission form + results | `QuizSubmitScreen` |
| `quiz/QuizReportScreen.kt` | Teacher report (counts + per-student rows + attempt-history dialog) | `QuizReportScreen` |
| `favorites/FavoritesScreen.kt` | Local favourites list | `FavoritesScreen` |
| `share/SharedScreen.kt` | Shared with me / Shared by me lists | `SharedScreen` |
| `share/ShareCodeDialog.kt` | Send-code dialog | `ShareCodeDialog` |
| `share/ShareComponents.kt` | Share cards, people lists, history dialog | `ShareCard`, `SharingPeopleGroup`, … |
| `multifile/MultiFileScreen.kt` | Multi-file duplicate detection | `MultiFileScreen` |
| `topusers/TopUsersScreen.kt` | Leaderboard (routed, no live entry point) | `TopUsersScreen` |
| `settings/SharingPeopleLists.kt` | Settings Code Sharing people lists | `SharingPeopleGroup`, `SharingPersonRow` |
| `welcome/WelcomeScreen.kt` | Marketing/landing screen | `WelcomeScreen` |
| `welcome/LoginScreen.kt` | Email/password login | `LoginScreen`, `loginUser` |
| `welcome/SignupScreen.kt` | Registration + validation | `SignupScreen`, `validateSignup`, `signupUser` |
| `dashboard/DashboardScreen.kt` | Home tab with cards | `DashboardScreen` |
| `codeinput/CodeInputScreen.kt` | Paste/browse code, then go to Editor | `CodeInputScreen`, SAF launcher |
| `editor/EditorScreen.kt` | Editor UI, validation bar, action bar, results sheet | `EditorScreen`, `LabeledTopBarAction`, `SyntaxValidationBar`, `ResultsInspectionSheet`, `ModernCopyButton` |
| `editor/EditorViewModel.kt` | Editor state, validation pipeline, file I/O, analyze/optimize | `EditorViewModel`, `onEditorTextChanged`, `validate`, `analyzeCurrentCode`, `optimizeCurrentCode`, `loadFile`, `saveToUri` |
| `documentation/DocumentationScreen.kt` | Result reader shell + tabs + flags + share action | `DocumentationScreen`, `UnitCallback`, `SHOW_FUNCTIONS_TAB`, `SHOW_CALLABLE_CALLS` |
| `documentation/OverviewTab.kt`, `ExplanationTab.kt`, `CodeTab.kt` | Individual tabs | `OverviewTabView`, `ExplanationTabView`, `CodeTabView` |
| `documentation/FunctionsTab.kt`, `FunctionDetailView.kt`, `FunctionDetailSheet.kt` | Function list/reader + call popup | `FunctionsTabView`, `FunctionDetailView`, `FunctionDetailSheet` |
| `documentation/DocumentationPayload.kt` | Immutable result payload | `DocumentationPayload.fromHistory`, `.fromShare` |
| `documentation/CallableCode.kt` | Tappable function-name detection | — |
| `documentation/DocumentationCommon.kt`, `DocumentationTransition.kt` | Shared copy/diff widgets, enter transition | — |
| `history/HistoryScreen.kt` | History list, search, infinite scroll | `HistoryScreen`, `HistoryInspectionSheet` (dead), `HistoryCopyPill`, `formatRelativeTime` |
| `history/HistoryViewModel.kt` | Pagination, cache fallback, UI mapping | `HistoryUiItem`, `HistoryViewModel`, `loadInitial`, `refresh`, `loadMore`, `fetch` |
| `settings/SettingsScreen.kt` | Profile, toggles, logout, privacy link | `SettingsScreen`, `SettingsProfileHeader`, `SettingsSection`, `SettingsItem`, `SettingsToggleItem` |
| `privacy/PrivacyPolicyScreen.kt` | Static policy text | `PrivacyPolicyScreen`, `PolicySection` |

---

## 6. `ui/components`, `ui/theme`, `util`

| File | Responsibility | Key symbols |
|---|---|---|
| `ui/components/SharedComponents.kt` | Reusable cards and rows | `SectionTitle`, `StatCard`, `ActionCard`, `FeatureBadge`, `UploadCard`, `AnalysisHistoryItem`, `WelcomeCard`, `RecentActivityCard`, `MetricColumn` |
| `ui/components/AppBottomNavigation.kt` | Four-item bottom bar | `AppBottomNavigation` |
| `ui/theme/Color.kt` | Raw colour tokens | `CppTheme*` constants |
| `ui/theme/Type.kt` | Typography overrides | `Typography` |
| `ui/theme/Theme.kt` | Material theme wrapper, status-bar colour | `CodeReviewerTheme`, `LightColorScheme`, `DarkColorScheme` |
| `util/EditorSetup.kt` | Sora/TextMate initialisation | `preload`, `createLanguage`, `applyBaseSettings`, `applyTo` |

---

## 7. Resources and assets

| Path | Contents |
|---|---|
| `res/values/strings.xml` | `app_name` only |
| `res/values/colors.xml` | Legacy colours (unused by Compose) |
| `res/values/themes.xml` | `Theme.CodeReviewer` platform shell |
| `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` | Backup templates (empty) |
| `res/drawable/ic_launcher_*.xml`, `res/mipmap-anydpi-v26/*` | Launcher icon |
| `assets/textmate/languages.json` | Grammar registry |
| `assets/textmate/cpp/cpp.tmLanguage.json` | C++ TextMate grammar (~550 KB) |
| `assets/textmate/themes/light-default.json` | Editor colour theme |

---

## 8. Tests

| File | Contents |
|---|---|
| `app/src/test/.../ExampleUnitTest.kt` | Template `2 + 2 == 4` |
| `app/src/test/.../data/api/FunctionModelsTest.kt` | 3 function/model tests |
| `app/src/test/.../data/api/FunctionFallbackTest.kt` | 8 fallback-parsing tests |
| `app/src/test/.../data/api/OptimizeModelsTest.kt` | 2 optimization-model tests |
| `app/src/test/.../ui/screens/documentation/CallableCodeTest.kt` | 13 callable-name tests |
| `app/src/androidTest/.../ExampleInstrumentedTest.kt` | Template package-name check |

---

## 9. “I want to change X” index

### Behaviour

| Goal | Open |
|---|---|
| Which screen appears next | `MainApp.kt` → `when (currentScreen)` |
| Splash duration / start destination | `MainApp.kt` → splash `LaunchedEffect` |
| Bottom-bar items | `AppBottomNavigation.kt` |
| What “Analyze” sends | `EditorViewModel.analyzeCurrentCode` |
| What “Optimize” sends | `EditorViewModel.optimizeCurrentCode` |
| Validation debounce | `EditorViewModel` → `VALIDATION_DEBOUNCE_MS` |
| Editor→VM sync debounce | `EditorScreen` → `EDITOR_SYNC_DEBOUNCE_MS` |
| Default sample code | `EditorScreen` → `DEFAULT_SNIPPET` |
| Auto-fix behaviour | `EditorViewModel.applySuggestedFix` |
| Login validation | `LoginScreen` |
| Signup validation rules | `SignupScreen.validateSignup` |
| Logout cleanup | `AuthRepository.logout` |
| History page size | `HistoryViewModel.limit` |
| Infinite-scroll threshold | `HistoryScreen` (`totalItemsCount - 3`) |
| Search matching fields | `HistoryScreen` → `derivedStateOf` |
| Documentation default tab or code version | `DocumentationScreen` → `selectedTabIndex`, `isViewingCommented` |
| Copy-report format | `DocumentationScreen` → top-bar copy action |

### Networking

| Goal | Open |
|---|---|
| Backend URL | `local.properties` → `api.base.url` |
| Timeouts | `RetrofitClient` → `*_TIMEOUT_SECONDS` |
| Add a header to all requests | `RetrofitClient` → `authInterceptor` |
| Logging level | `RetrofitClient` → `logging.level` |
| Add an endpoint | `CodeApiService` + models + `CodeRepository` |
| Error messages shown to users | `AuthRepository.errorMessage`, `CodeRepository` + the relevant screen |
| Response JSON shape | `AnalyzeModels.kt`, `AuthModels.kt` |

### Storage & security

| Goal | Open |
|---|---|
| Token/user keys | `AuthStorage` |
| Encrypt the token | `AuthStorage` (replace with encrypted prefs/DataStore) |
| History cache format/location | `HistoryStorage` |
| Cache TTL | `HistoryStorage.CachePayload.timestamp` (currently unused) |
| Backup inclusion | `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` |
| Cleartext policy | `AndroidManifest.xml` → `usesCleartextTraffic` |
| Permissions | `AndroidManifest.xml` |

### UI

| Goal | Open |
|---|---|
| Brand colours | `ui/theme/Color.kt` (+ mapping in `Theme.kt`) |
| Typography | `ui/theme/Type.kt` |
| Shared card styles | `ui/components/SharedComponents.kt` |
| Editor syntax colours | `assets/textmate/themes/light-default.json` |
| Editor font size / wrap | `util/EditorSetup.applyBaseSettings` |
| Dashboard fake stats | `DashboardScreen` → `StatCard(value = "1,284")` |
| Displayed version | `WelcomeScreen` + `SettingsScreen` (should become `BuildConfig.VERSION_NAME`) |
| Add a screen | `Screen` enum + `when` in `MainApp.kt` + new package under `ui/screens` |
| Strings/localization | Move literals to `res/values/strings.xml` |

### Build

| Goal | Open |
|---|---|
| App id / version | `app/build.gradle.kts` → `applicationId`, `versionCode`, `versionName` |
| Min/target SDK | `app/build.gradle.kts` |
| Add a dependency | `gradle/libs.versions.toml` + `app/build.gradle.kts` |
| Enable shrinking | `app/build.gradle.kts` → `isMinifyEnabled` + `proguard-rules.pro` |
| Fix JDK on a new machine | `gradle.properties` → remove `org.gradle.java.home` |

---

## 10. Suggested reading order in the code

1. `AndroidManifest.xml` (30 lines)
2. `MainActivity.kt` (42 lines)
3. `ui/screens/MainApp.kt` (274 lines)
4. `ui/screens/welcome/LoginScreen.kt` (278 lines) — a complete UI + network example
5. `data/api/RetrofitClient.kt` + `CodeApiService.kt` (115 lines together)
6. `data/repository/CodeRepository.kt` (129 lines)
7. `ui/screens/history/HistoryViewModel.kt` (152 lines) — lists/pagination
8. `ui/screens/editor/EditorViewModel.kt` (294 lines) — the core logic
9. `ui/screens/editor/EditorScreen.kt` (892 lines) — read in chunks
10. `util/EditorSetup.kt` (120 lines)

That path goes **entry point → navigation → simple screen → network → repository → list logic → complex logic → complex UI → infrastructure**. It is roughly how the app itself is layered.

---

[← Previous: Glossary](15-glossary.md) · [Index](../README.md) · [Next: Adding a new API →](17-adding-a-new-api.md)
