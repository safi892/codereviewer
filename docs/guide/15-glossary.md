# 15 — Glossary

[← Previous: Known issues & roadmap](14-known-issues-and-roadmap.md) · [Index](../README.md) · [Next: File-by-file code map →](16-code-map.md)

Every term used in this guide, in plain English, with where it appears in CppLens.

---

## A

**Activity** — A single screen/window managed by Android. CppLens has exactly one, `MainActivity`. Everything else is Compose UI swapped inside it.

**`AndroidView`** — A Compose function that hosts a traditional Android `View`. Used to embed the Sora `CodeEditor`.

**`applicationContext`** — A `Context` that lives as long as the app process. Safe to store in singletons (unlike an Activity context).

**APK** — The installable Android package produced by the build.

**API** — Application Programming Interface. Here: the HTTP endpoints the backend exposes (`/analyze`, `/auth/login`, …).

**`apply()`** — `SharedPreferences` write that returns immediately and writes asynchronously. Used by `AuthStorage`.

**`async` / `await`** — Coroutine builders for concurrent work. `async` starts a job and returns a `Deferred`; `await` gets its result. Used so `/analyze` and `/optimize` overlap.

---

## B

**Bearer token** — A credential sent as `Authorization: Bearer <token>`. The server uses it to identify the session.

**BuildConfig** — A generated class holding build-time constants. CppLens reads `BuildConfig.API_BASE_URL` and `BuildConfig.DEBUG`.

**`build.gradle.kts`** — Gradle build script in Kotlin DSL. `app/build.gradle.kts` configures the Android module.

---

## C

**Cache** — A copy of data kept for speed/offline use that may be discarded. CppLens caches the first page of history in `cacheDir`.

**`cacheDir`** — App-private directory Android may clear when storage is low.

**`CancellationException`** — The exception used to cancel coroutines. Must be rethrown, never treated as a normal error.

**Cleartext traffic** — Unencrypted HTTP. Enabled in CppLens for local development via `usesCleartextTraffic="true"`.

**Collect / `collectLatest`** — Terminal operators on a Flow. `collectLatest` cancels the previous block when a new value arrives; used for validation.

**Composable** — A function annotated `@Composable` that describes UI.

**Compose (Jetpack Compose)** — Android’s declarative UI toolkit. UI = Kotlin functions that re-run when state changes.

**`ContentResolver`** — Android API for reading/writing content URIs (`content://...`). Used for SAF file I/O.

**Coroutine** — A lightweight asynchronous task. Started with `launch`, `async`, or a scope.

**`coroutineScope { }`** — Groups child coroutines; if one fails, the others are cancelled.

**`created_at`** — Timestamp string from the backend, parsed with `OffsetDateTime`.

---

## D

**`debounce`** — Flow operator that emits only after a quiet period. CppLens waits 250 ms for typing and 500 ms for validation.

**`derivedStateOf`** — Compose helper for a value computed from other state; recomputes only when inputs change.

**`DocumentationPayload`** — Immutable data object passed from `MainApp` to the Documentation screen. Factories: `fromAnalysis`, `fromOptimization`, `fromHistory`, `fromShare`.

**Dispatcher** — A coroutine thread pool. `Main` (UI), `IO` (blocking work), `Default` (CPU work).

**DTO** — Data Transfer Object: a class that mirrors a JSON payload (e.g. `AnalyzeResponse`).

**`dp`** — Density-independent pixel, used for layout sizes.

---

## F

**Favourites** — Code snippets saved locally in SQLite (`favorites.db`, via `FavoritesDbHelper`). They are not tied to the account and are not cleared on logout.

**`finally`** — Kotlin block that always runs; used to reset loading flags after success/failure/cancellation.

**Flow** — A cold asynchronous stream of values. Used for validation input and editor changes.

---

## G

**Gson** — JSON serialization library used with Retrofit. Maps JSON to Kotlin data classes.

**Gradle** — The build system. Configured by `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, and the wrapper.

**Gradle wrapper** — Scripts (`gradlew`) + pinned Gradle version (8.14.5) so everyone builds with the same Gradle.

---

## H

**`hasMore`** — History flag indicating another page exists.

**History** — Server-side record of past analyses, fetched from `GET /analyze/history`.

---

## I

**Interceptor (OkHttp)** — A function that can inspect/modify every HTTP request and response. CppLens uses one for the auth header and one for logging.

**`isLoggedIn()`** — Local boolean flag in `AuthStorage`; does not prove the token is valid.

---

## J

**JSON** — Text data format used between app and backend.

**`json` (Gson)** — Also the serialized history cache format.

---

## K

**Kotlin** — The programming language used for the app.

**`kotlinx-coroutines`** — The coroutine library.

---

## L

**`LaunchedEffect`** — Compose function that starts a coroutine tied to the composition; re-runs when its key changes.

**`LazyColumn`** — Compose list that only composes visible items. Needs stable `key`s.

**`limit` / `offset`** — Pagination parameters: page size and starting index.

---

## M

**Manifest** — `AndroidManifest.xml`; declares the app’s components and permissions.

**`minSdk` / `targetSdk` / `compileSdk`** — Oldest supported API / behavioural target / SDK used to compile.

**`Modifier`** — A chain of layout/appearance instructions passed to Compose elements.

**`mutableStateOf`** — Creates an observable value that triggers recomposition when changed.

---

## N

**Namespace** — The Kotlin/Java package for generated classes; here same as the application id.

**Navigation** — Moving between screens. CppLens uses a custom `enum Screen` state machine, not the Navigation library.

---

## O

**OkHttp** — The HTTP engine under Retrofit. Provides interceptors, timeouts and connection pooling.

**`OffsetDateTime`** — `java.time` class for timestamps with an offset. Enabled on API 24 via desugaring.

---

## P

**Pagination** — Loading data page by page (`limit`/`offset`).

**ProGuard / R8** — Tools that shrink/obfuscate release code. Currently **disabled** (`isMinifyEnabled = false`).

---

## Q

**Quiz** — Teacher-assigned coding quiz flows (`/quizzes/*`) in `ui/screens/quiz/`: list, create, submit, report.

---

## R

**`recomposition`** — Compose re-running composables whose observed state changed.

**`remember`** — Keeps a value across recompositions.

**`rememberSaveable`** — Like `remember`, but also survives Activity recreation (rotation/process death).

**Repository** — A class that hides data sources from the UI: `AuthRepository`, `CodeRepository`, `ShareRepository`, and `QuizRepository`. `AuthRepository`, `ShareRepository`, and `QuizRepository` return `Result<T>`; `CodeRepository` throws exceptions on failure.

**Retrofit** — Library that turns an annotated interface into HTTP calls.

**`runCatching`** — Kotlin helper that runs a block and returns `Result<T>`.

---

## S

**SAF (Storage Access Framework)** — Android’s system file picker. Returns a `content://` URI with scoped permission.

**Scaffold** — Material 3 layout providing top bar, bottom bar and content insets.

**`@SerializedName`** — Gson annotation mapping a Kotlin property to a different JSON field name.

**Session** — A logged-in state represented by a token.

**Share** — Code sharing between users (`/shares/*`) in `ui/screens/share/`: send, inbox/sent lists, open read-only, edit and return, history, delete.

**SQLite** — Local on-device database. Used by the app only for favourites.

**`SharedPreferences`** — Simple key–value storage. Used for auth data.

**Sora Editor** — The third-party code editor `View` used in `EditorScreen`.

**`sp`** — Scale-independent pixel; scales with the user’s font-size setting.

**`snapshotFlow`** — Converts reads of Compose state (e.g. list scroll position) into a Flow.

**`snapshotFlow` + `distinctUntilChanged`** — Pattern used to trigger `loadMore()` only when the end is reached.

**`suspend`** — Marks a function that can pause (e.g. during network I/O) without blocking a thread.

**Structured concurrency** — The rule that child coroutines are scoped to their parent; cancelling the parent cancels children.

---

## T

**TextMate** — Grammar/theme format used for syntax highlighting. CppLens ships a C++ grammar and `light-default` theme.

**Token** — The opaque string returned by login, stored locally, sent as a Bearer header.

**TTL (time to live)** — How long cached data is considered valid. The history cache stores a timestamp but does not enforce a TTL.

---

## U

**UI state** — Data that determines what is on screen (`isLoading`, `items`, `currentScreen`).

**`Uri`** — Android identifier for a resource; SAF returns `content://` URIs.

---

## V

**View** — A traditional Android UI element (as opposed to a Composable). Sora is a View.

**ViewModel** — An object that holds screen state and survives configuration changes; cleared when its owner is finished.

**`viewModelScope`** — Coroutine scope tied to a ViewModel’s lifetime.

---

## W

**`withContext`** — Switches coroutine dispatcher for a block, e.g. `withContext(Dispatchers.IO) { ... }`.

---

## Numbers & symbols

**401** — HTTP “Unauthorized”; means missing/invalid token.

**`@Composable`** — Annotation marking UI functions.

**`@OptIn(ExperimentalMaterial3Api::class)`** — Opts into experimental Material 3 APIs.

**`->`** — Lambda arrow; also used in `when` branches.

**`::`** — Function reference, e.g. `map(::toUiItem)`.

**`!!`** — Non-null assertion; crashes if the value is null. Avoid adding new ones.

---

[← Previous: Known issues & roadmap](14-known-issues-and-roadmap.md) · [Index](../README.md) · [Next: File-by-file code map →](16-code-map.md)
