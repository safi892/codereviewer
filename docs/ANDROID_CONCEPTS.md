# Android Concepts Used in CodeReviewer

This document explains the Android and Kotlin concepts this app actually uses, where they
appear in the code, and **what problem each one solves**. It is written against the real
source files, not generic Android theory.

If you are studying the project for a viva, a report, or an interview, the pattern to
remember is:

> **UI (Compose) → ViewModel → Repository → API / Storage**

Each layer has one job, and the concepts below exist to keep those jobs separate.

---

## 1. Architecture at a glance

```
┌──────────────────────────────────────────────────────────────┐
│  Compose UI                                                  │
│  LoginScreen, EditorScreen, HistoryScreen ...                │
│  - draws state, sends user events up                         │
└───────────────────────────┬──────────────────────────────────┘
                            │ calls / observes
┌───────────────────────────▼──────────────────────────────────┐
│  ViewModel                                                   │
│  EditorViewModel, HistoryViewModel                           │
│  - holds screen state, survives rotation                     │
│  - starts coroutines in viewModelScope                       │
└───────────────────────────┬──────────────────────────────────┘
                            │ suspend calls
┌───────────────────────────▼──────────────────────────────────┐
│  Repository                                                  │
│  AuthRepository, CodeRepository, ShareRepository,            │
│  QuizRepository                                              │
│  - one place for network + cache logic                       │
│  - switches to Dispatchers.IO                                │
└───────────────┬───────────────────────────────┬──────────────┘
                │                               │
┌───────────────▼──────────────┐  ┌─────────────▼──────────────┐
│  Retrofit API                │  │  Local storage             │
│  CodeApiService              │  │  AuthStorage (prefs)       │
│  RetrofitClient (OkHttp)     │  │  HistoryStorage (file)     │
└──────────────────────────────┘  └────────────────────────────┘
```

Why this matters: if networking code lived inside a Composable, the screen could not be
tested without a server, and a rotation would restart the request. Splitting the layers
makes each part replaceable and testable.

---

## 2. Object-Oriented Programming (OOP) concepts

Kotlin is still an OOP language; it just writes common patterns with less boilerplate.
These are the OOP ideas visible in the project.

### 2.1 Encapsulation — hide state, expose only what the UI needs

**Where:** `EditorViewModel.kt`, `HistoryViewModel.kt`, `HistoryStorage.kt`

```kotlin
// HistoryViewModel.kt
var items by mutableStateOf<List<HistoryUiItem>>(emptyList())
    private set

var isLoading by mutableStateOf(false)
    private set
```

The screen can **read** `items` and `isLoading`, but only the ViewModel can **change**
them. Compare that with `EditorViewModel`, where `currentContent` is public and writable
because the editor genuinely needs two-way binding.

Other examples:

- `private val repository = CodeRepository()` — the UI cannot bypass the repository.
- `private val validationInput = MutableStateFlow("")` — the debounce pipeline is an
  implementation detail.
- `HistoryStorage` hides the file name, JSON shape, and atomic-write trick. Callers only
  see `saveHistoryCache(...)` and `getHistoryCache()`.

**Problem solved:** any code in the app can no longer set `isLoading = false` in the middle
of a request. State changes have exactly one owner, so bugs are easier to trace.

### 2.2 Abstraction — an interface instead of concrete HTTP code

**Where:** `data/api/CodeApiService.kt`

```kotlin
interface CodeApiService {
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("analyze")
    suspend fun analyzeCode(@Body request: AnalyzeRequest): Response<AnalyzeResponse>
}
```

There is no class implementing this interface by hand. Retrofit generates the
implementation at runtime from the annotations (`@POST`, `@Body`, `@Query`).

Callers only know *what* endpoint exists, not *how* the HTTP request is built, serialized,
sent, or parsed.

**Problem solved:** if the backend URL changes, or the app switches from Retrofit to
Ktor, the ViewModels do not change. Only the API layer changes.

### 2.3 Inheritance — extend a framework class to plug into its lifecycle

**Where:** `MainActivity.kt`, `EditorViewModel.kt`, `HistoryViewModel.kt`

```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ...
    }
}

class EditorViewModel : ViewModel() { ... }
```

`MainActivity` inherits `ComponentActivity` so Android can call `onCreate`, `onStart`,
`onStop` at the right time. `EditorViewModel` inherits `ViewModel` so it gets
`viewModelScope` and survives configuration changes.

**Problem solved:** the app does not have to manage the Android lifecycle manually. The
framework calls our overrides at the correct moment.

> Rule of thumb used here: **inherit only when the framework requires it**. The project
> does not build an `BaseRepository` / `BaseViewModel` hierarchy, because that would add
> coupling without adding behavior.

### 2.4 Polymorphism — one interface, different behavior at runtime

**Where:** `RetrofitClient.kt`

```kotlin
private val authInterceptor = object : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val header = AuthStorage.getAuthHeader()
        ...
    }
}
```

`OkHttpClient` accepts any `Interceptor`. It calls `intercept(...)` without knowing that
this particular one adds an `Authorization` header. The logging interceptor is another
implementation of the same contract.

Compose also uses this heavily: `onClick: () -> Unit`, `onBack: () -> Unit`. The screen
does not know or care which function is passed; the caller decides.

**Problem solved:** behavior can be swapped or composed without editing the code that
uses it. Adding a retry interceptor later means adding one object, not changing every
network call.

### 2.5 Singletons — one shared instance for process-wide resources

**Where:** `RetrofitClient.kt`, `AuthStorage.kt`, `HistoryStorage.kt`

```kotlin
object RetrofitClient {
    val api: CodeApiService by lazy { ... }
}
```

`object` in Kotlin creates a single instance for the whole process. This is the right fit
for:

- one `OkHttpClient` (connection pool, thread pool, interceptors),
- one `SharedPreferences` handle for auth,
- one cache-file helper.

They receive `applicationContext` in `init(...)`, never an Activity, so they cannot leak
a destroyed screen.

**Problem solved:** creating a new `OkHttpClient` per request would waste memory, sockets
and threads. A single client reuses connections and keeps configuration consistent.

> Trade-off: singletons are global mutable state. They are used only for storage and
> networking infrastructure, not for screen state.

### 2.6 Data classes — DTOs and UI models with generated boilerplate

**Where:** `data/api/*.kt`, `HistoryViewModel.kt`

```kotlin
data class LoginRequest(
    val email: String,
    val password: String
)

data class HistoryUiItem(
    val id: Int,
    val title: String,
    val createdAtEpochMs: Long,
    ...
)
```

A `data class` generates `equals()`, `hashCode()`, `toString()`, `copy()` and
destructuring. That matters for tests (`assertEquals`) and for `distinctBy { it.id }` in
the history list.

There are **two kinds of models on purpose**:

| Model | Example | Purpose |
|---|---|---|
| Network DTO | `AuthResponse`, `HistoryEntry` | mirrors the JSON exactly |
| UI model | `HistoryUiItem` | already parsed, formatted, ready to draw |

`HistoryUiItem` has `createdAtEpochMs` instead of the server's ISO string, and `title`
instead of raw code. The UI never parses JSON or dates.

**Problem solved:** a backend field rename stays inside the mapping function
(`toUiItem`) instead of breaking every Composable that displays history.

### 2.7 Composition — build behavior by using objects, not by extending them

**Where:** every ViewModel

```kotlin
class EditorViewModel : ViewModel() {
    private val repository = CodeRepository()
}
```

Instead of `EditorViewModel : CodeRepository`, the ViewModel **has a** repository.
Repositories likewise **have** `HistoryStorage`.

**Problem solved:** `CodeRepository` can be replaced with a fake in a test without
inheritance tricks. It also avoids the fragile-base-class problem.

### 2.8 Other Kotlin/OOP features used

| Feature | Example | Problem solved |
|---|---|---|
| Extension function | `private fun <T> Response<T>.errorMessage(...)` in `AuthRepository.kt` | adds behavior to a class we do not own, without a subclass |
| Enum | `enum class Screen` in `MainApp.kt` | type-safe navigation instead of string names |
| Companion object | `HistoryViewModel.WHITESPACE` regex | one compiled constant instead of one per item |
| Null safety | `response.body() ?: throw ...` | forces handling of missing data |
| Higher-order function | `onResult: (Boolean) -> Unit = {}` | caller decides what happens after save |
| `by lazy` | `RetrofitClient.api` | expensive object created on first use, then reused |

---

## 3. API handling (Retrofit + OkHttp + Gson)

### 3.1 Retrofit service — declarative HTTP

**File:** `data/api/CodeApiService.kt`

```kotlin
@GET("analyze/history")
suspend fun getHistory(
    @Query("limit") limit: Int = 20,
    @Query("offset") offset: Int = 0
): Response<HistoryListResponse>
```

- `@POST` / `@GET` select the HTTP method and path.
- `@Body` serializes a Kotlin object to JSON.
- `@Query` appends URL parameters (`?limit=20&offset=0`).
- `Response<T>` wraps the HTTP result so the app can inspect status codes, not only the
  parsed body.

**Problem solved:** no manual `URLConnection`, no hand-built JSON strings, no manual
threading. One function declaration is a complete endpoint contract.

### 3.2 Single client with interceptors

**File:** `data/api/RetrofitClient.kt`

```kotlin
private val authInterceptor = object : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val authHeader = AuthStorage.getAuthHeader()
        return if (authHeader != null) {
            chain.proceed(
                chain.request().newBuilder()
                    .header("Authorization", authHeader)
                    .build()
            )
        } else {
            chain.proceed(chain.request())
        }
    }
}
```

Why an interceptor and not a parameter on every API method?

- The token is added in **one place**.
- No caller can forget it.
- Login/register automatically send no header because no token is stored yet.

**Problem solved:** authentication is cross-cutting. Interceptors are the standard place
for cross-cutting HTTP concerns (auth, logging, retries, headers).

### 3.3 Timeouts — the model is slow, so the client waits

```kotlin
private const val CONNECT_TIMEOUT_SECONDS = 30L
private const val MODEL_TIMEOUT_SECONDS = 300L

.connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
.readTimeout(MODEL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
.writeTimeout(MODEL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
.callTimeout(MODEL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
```

A normal REST call finishes in milliseconds. This backend runs an AI model, so 5 minutes
is allowed. `SocketTimeoutException` is then translated into a human message in
`CodeRepository`:

> "Analysis timed out. The backend model took too long to respond."

**Problem solved:** the default OkHttp timeout would kill legitimate long analyses, while
an infinite timeout would leave the UI spinning forever.

### 3.4 Security in logging

```kotlin
private val logging = HttpLoggingInterceptor().apply {
    level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
            else HttpLoggingInterceptor.Level.NONE
    redactHeader("Authorization")
}
```

BODY logging is useful in development but would print passwords and tokens to Logcat.
It is disabled in release builds, and the auth header is redacted even in debug.

**Problem solved:** debuggability without shipping credential leaks.

### 3.5 Response handling and user-facing errors

**File:** `data/repository/CodeRepository.kt`

```kotlin
if (response.isSuccessful) {
    response.body() ?: throw Exception("Empty response from server")
} else {
    throw Exception(response.message().ifBlank { "Failed to analyze code" })
}
```

`isSuccessful` covers 200–299. For history, `401` gets a specific message:

```kotlin
val message = when (response.code()) {
    401 -> "Session expired. Please log in again."
    else -> response.message().ifBlank { "Failed to load history" }
}
```

`AuthRepository` goes further: it parses the backend's JSON error body
(`message` / `detail`) so the user sees the server's reason, not a generic "HTTP 400".

**Problem solved:** network errors are normal, not exceptional crashes. Each one becomes
a message the screen can show.

### 3.6 The Repository pattern

The UI/ViewModel never calls Retrofit directly. `CodeRepository` owns the rules:

- run on `Dispatchers.IO`,
- check HTTP status,
- convert exceptions into readable messages,
- save the first history page to cache,
- treat `/defects` as optional (returns `null` instead of failing the analysis).

**Problem solved:** duplicated error handling. If the history endpoint changes, only
`CodeRepository.getHistory` changes; `HistoryViewModel` and `HistoryScreen` stay untouched.

### 3.7 DTO ↔ JSON mapping

**File:** `data/api/AnalyzeModels.kt`

```kotlin
data class AnalyzeResponse(
    @SerializedName("input_code") val input_code: String,
    @SerializedName("needs_review") val needs_review: Boolean? = null,
    ...
)
```

Kotlin naming is camelCase; the backend uses snake_case. `@SerializedName` maps between
them without renaming Kotlin properties.

Important detail documented in the file: Gson can allocate an object **without calling
the constructor**, so Kotlin defaults are not guaranteed for missing keys. That is why
optional fields are nullable (`Boolean? = null`) and checked at the use site
(`result.needs_review == true`).

**Problem solved:** version skew. An older backend that does not send `functions` or
`needs_review` will not crash the newer app.

---

## 4. Coroutines and `suspend` functions

### 4.1 The problem: the main thread is for UI only

Android has one main thread. It draws frames and delivers input. If it is blocked for
roughly 5 seconds, the system shows an **ANR** (Application Not Responding) dialog. Network
calls and disk reads can take much longer than one frame (16 ms), so they must not run
there.

### 4.2 What `suspend` means

```kotlin
suspend fun analyzeCode(code: String): AnalyzeResponse
```

A `suspend` function can **pause and resume** without blocking the thread that called it.
While it waits for the network, the thread is free to do other work (or stay idle). This is
different from `Thread.sleep`, which blocks a thread.

Only coroutines can call `suspend` functions — that is why the ViewModel wraps calls in
`viewModelScope.launch { ... }`.

**Problem solved:** asynchronous code reads top-to-bottom like synchronous code, with no
callback pyramid and no blocked UI thread.

### 4.3 Dispatchers — choose the right thread pool

**File:** `CodeRepository.kt`

```kotlin
suspend fun analyzeCode(...): AnalyzeResponse = withContext(Dispatchers.IO) {
    ...
}
```

| Dispatcher | Used for | Where |
|---|---|---|
| `Main` | UI state, Compose | default in `viewModelScope.launch` |
| `IO` | network, file reads/writes, SharedPreferences | repositories, `HistoryStorage`, `loadFile` |
| `Default` | CPU work (parsing, mapping) | `HistoryViewModel.toUiItems()` |

`withContext` switches context for the block and **switches back** when it finishes. So
after `repository.analyzeCode(...)` returns, the ViewModel is already on the main thread
and can safely update Compose state.

**Problem solved:** correct threading is decided by the layer that knows the work type,
not by every caller. No `Handler`, no `AsyncTask`, no manual `runOnUiThread`.

### 4.4 `viewModelScope` — lifecycle-bound coroutines

```kotlin
viewModelScope.launch {
    val response = repository.getHistory(...)
    items = response.items.toUiItems()
}
```

When the ViewModel is cleared (screen finished for good), the scope is cancelled and
running requests are cancelled with it.

In `MainActivity`, `lifecycleScope` is used for preloading the editor because it is tied
to the Activity lifecycle, not to a ViewModel.

**Problem solved:** leaks. A request started from a destroyed screen does not keep
running or try to update dead UI.

### 4.5 Structured concurrency — parallel work with automatic cleanup

**File:** `EditorViewModel.analyzeCurrentCode`

```kotlin
val (result, opt, found) = coroutineScope {
    val checked = async { repository.getDefects(code) }
    val optimization = if (runOptimization) async { repository.optimizeCode(code) } else null

    val analysis = repository.analyzeCode(code)
    Triple(analysis, optimization?.await(), checked.await())
}
```

`/analyze` and `/optimize` are independent, so they run **at the same time** instead of one
after the other. `coroutineScope` waits for all children. If the main analysis throws, the
sibling requests are cancelled automatically.

Every network call in that block also rethrows `CancellationException`:

```kotlin
catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    // real failure
}
```

Why: `CancellationException` is control flow, not an error. Swallowing it would make the
coroutine keep running after it was cancelled.

**Problem solved:** faster results (parallel calls) and no orphaned background work
(structured concurrency).

### 4.6 Flow — debounce and cancel stale work

**File:** `EditorViewModel.kt`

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

- `debounce(500)` waits until the user stops typing for 500 ms.
- `distinctUntilChanged()` skips identical text.
- `collectLatest` cancels the previous validation if new text arrives.

The editor screen does something similar with a `MutableSharedFlow<Unit>` so that typing
does **not** copy the whole document into Compose state on every keystroke
(`EditorScreen.kt`).

**Problem solved:** without this, a 10-second typing session would fire dozens of network
requests, waste server capacity, and race to display the answer for old text.

### 4.7 `async` vs `launch`

| Builder | Returns | Used when |
|---|---|---|
| `launch` | `Job` (no result) | fire-and-forget work, state updates |
| `async` | `Deferred<T>` (has `await()`) | running independent tasks in parallel and combining results |

`EditorViewModel` uses `launch` for the overall screen operation and `async` for the
optimization/defect calls whose results are needed.

### 4.8 `runCatching` around disk I/O

```kotlin
val content = withContext(Dispatchers.IO) {
    runCatching { resolver.openInputStream(uri)?.use { it.bufferedReader().readText() } }
        .getOrNull()
}
```

A user can pick a file that is deleted, unreadable, or not a text file. The app logs the
failure and returns `null`; it does not crash.

**Problem solved:** external input (the file system, a content provider) is untrusted and
must fail gracefully.

---

## 5. Compose state and lifecycle

### 5.1 Declarative UI

A Composable is a function of state:

```
state changes  →  recomposition  →  new UI
```

The app never calls `findViewById` or mutates a `TextView`. It updates a state variable and
Compose redraws the affected parts.

### 5.2 `remember` + `mutableStateOf`

**Where:** `LoginScreen.kt`, `MainApp.kt`, `HistoryScreen.kt`

```kotlin
var email by remember { mutableStateOf("") }
var currentScreen by remember { mutableStateOf(Screen.Splash) }
```

- `mutableStateOf` creates observable state.
- `remember` keeps the value across recompositions.

`remember` alone does **not** survive a configuration change (rotation). Screen state that
must survive lives in a ViewModel instead (`EditorViewModel`), which is exactly why the
editor's text is not lost on rotation.

**Problem solved:** UI stays consistent with data, and expensive state survives redraws
without being recreated every frame.

### 5.3 State hoisting

**Where:** `EditorScreen`, `HistoryScreen`, `DocumentationScreen`

The pattern is:

```kotlin
// state lives higher, events go up
HistoryScreen(
    onItemClick = { item -> openDocumentation(item) }
)

DocumentationScreen(
    payload = doc,
    onBack = { currentScreen = docOriginScreen },
    onOpenInEditor = { code -> loadIntoEditor(code) }
)
```

A Composable receives values and callbacks. It does not reach into a global object to
change navigation.

**Problem solved:** the screen becomes reusable and testable; only `MainApp` decides where
a click leads.

### 5.4 `LaunchedEffect` — coroutine tied to composition

```kotlin
LaunchedEffect(editorViewModel.analysisError) {
    editorViewModel.analysisError?.let { err ->
        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
    }
}
```

`LaunchedEffect(key)` starts a coroutine when it enters composition and cancels it when the
key changes or the Composable leaves. Used for:

- the splash delay + login check (`MainApp.kt`),
- initial content loading into the editor,
- observing the debounced editor stream,
- showing error toasts,
- applying the editor language after the heavy setup.

**Problem solved:** side effects have a clear lifetime. No coroutine outlives the screen
that started it by accident.

### 5.5 `rememberCoroutineScope` — work started by a click

**Where:** `LoginScreen.kt`, `SignupScreen.kt`, `SettingsScreen.kt`

```kotlin
val scope = rememberCoroutineScope()
...
scope.launch {
    val result = authRepository.login(email, password)
    ...
}
```

A button click is not a Composable, so it cannot call `LaunchedEffect`. This scope is
cancelled when the Composable leaves.

**Problem solved:** user-triggered async work is bound to the screen's lifetime.

### 5.6 Avoid copying the editor on every keystroke

`EditorViewModel` exposes `externalContentVersion`. It is bumped only when the ViewModel
itself replaces the text (open file, auto-fix, new file). Typing does not bump it, so
`EditorScreen` never pushes the whole document into the editor on each key press.

**Problem solved:** jank and unnecessary recomposition in a large code editor.

---

## 6. Local storage and offline behavior

### 6.1 SharedPreferences for the session

**File:** `data/local/AuthStorage.kt`

Stores token, user id, name, email, and the logged-in flag. `init(applicationContext)` is
called once in `MainActivity`.

`getAuthHeader()` returns `"Bearer $token"`, which is exactly what the interceptor needs.

**Problem solved:** the user stays logged in after closing the app, and every request gets
the token without the UI passing it around.

> Known limitation: `MODE_PRIVATE` SharedPreferences is sandboxed but **not encrypted**.
> For a high-security release, move the token to `EncryptedSharedPreferences` or DataStore
> with encryption. The current choice is simple and works for a course/demo app.

### 6.2 File cache for history

**File:** `data/local/HistoryStorage.kt`

The comment at the top of the file documents a real bug and its fix:

- Old design: history JSON was stored inside the **same** `auth_prefs` file as the token.
- Result: every auth read loaded the whole history blob, every write rewrote it, and
  Android can wait on pending `apply()` writes during `onPause`/`onStop` → jank / ANR risk.
- New design: a plain JSON file in `cacheDir`, read and written only on `Dispatchers.IO`.

The write is atomic:

```kotlin
val tmp = File(appContext.cacheDir, "$FILE_NAME.tmp")
tmp.writeText(json)
tmp.renameTo(cacheFile)
```

**Problem solved:** a crash during a write cannot leave a half-written JSON file that
would break the next launch. And login no longer pays for history storage.

### 6.3 Cache-first, then network

`HistoryViewModel.loadInitial()` shows the cached page immediately, then refetches from the
server. If the network fails and the list is empty, the UI says "Showing cached history
(offline)".

**Problem solved:** offline usability and a fast first paint, without pretending stale data
is live data.

---

## 7. Lifecycle, leaks, and configuration changes

| Concept | Where | Why it matters |
|---|---|---|
| `ViewModel` survives rotation | Editor/History ViewModels | text and results are not lost when the device rotates |
| No Activity reference in ViewModel | `loadFile(uri, resolver)` takes `ContentResolver` | a stored Activity would leak the whole screen |
| `applicationContext` in singletons | `AuthStorage.init`, `HistoryStorage.init` | process-wide objects must not hold a screen |
| `lifecycleScope` for Activity work | `MainActivity` grammar preload | cancelled when the Activity dies |
| `viewModelScope` for screen work | all ViewModels | cancelled when the screen is finished |
| `ActivityResultContracts` | `EditorScreen` open/save file | modern, lifecycle-safe replacement for `onActivityResult` |
| `Dispatchers.IO` for the first prefs read | splash in `MainApp` | first disk read can block; keep it off the main thread |

**Problem solved:** rotation, backgrounding, and screen destruction are normal Android
events. The app must not crash, leak, or lose work because of them.

---

## 8. Testing: why the layers matter

**Where:** `app/src/test/java/...`

Examples:

- `FunctionFallbackTest` tests `deriveFunctionsFromCommentedCode` with plain strings.
- `FunctionModelsTest` / `OptimizeModelsTest` test DTO parsing behavior.

These tests need **no emulator, no server, no Android context**. That is only possible
because:

- parsing/reconstruction logic is a pure function (`FunctionFallback.kt`),
- models are plain Kotlin data classes,
- the repository is the only place that touches Retrofit.

**Problem solved:** fast, reliable feedback. Logic bugs are caught in seconds instead of
after installing the APK.

---

## 9. End-to-end example: analyzing code

1. **UI** — `EditorScreen` detects typing and emits a lightweight signal.
2. **Debounce** — after 500 ms of silence, the editor text is copied once and passed to
   `EditorViewModel.onEditorTextChanged`.
3. **Validation pipeline** — `validationInput` → `debounce` → `distinctUntilChanged` →
   `collectLatest` → `repository.validateCode`.
4. **Repository** — switches to `Dispatchers.IO`, calls `RetrofitClient.api.validateCode`.
5. **Retrofit + OkHttp** — serializes `CodeValidationRequest` to JSON, adds the Bearer
   token, sends `POST /validate-code`, waits up to 5 minutes.
6. **Response** — Gson parses `CodeValidationResponse`; the repository checks
   `isSuccessful` and returns the body.
7. **ViewModel** — updates `isSyntaxValid`, `validationMessage`, `currentSuggestedFix`
   on the main thread.
8. **Compose** — observes those state values and redraws the error banner / fix button.

Analyze is the same flow, with two additions:

- `coroutineScope { async { ... } }` runs optimize and defect checks in parallel,
- the result is stored in `lastAnalysisResponse` and handed to `DocumentationScreen`.

---

## 10. Quick revision table

| Concept | What it buys the app | Main file |
|---|---|---|
| Encapsulation | one owner for mutable state | ViewModels, storage |
| Abstraction / interface | HTTP details hidden from UI | `CodeApiService.kt` |
| Inheritance | lifecycle hooks from the framework | `MainActivity`, ViewModels |
| Polymorphism | swap interceptors / callbacks | `RetrofitClient.kt`, Compose lambdas |
| Singleton | one HTTP client, one prefs handle | `RetrofitClient`, `AuthStorage` |
| Data class | cheap DTOs, equality, mapping | `data/api/*.kt` |
| Composition | testable, no base-class coupling | ViewModel → Repository |
| Retrofit annotations | endpoint declared, not hand-coded | `CodeApiService.kt` |
| OkHttp interceptor | auth token in one place | `RetrofitClient.kt` |
| Repository pattern | centralized errors + caching | `data/repository/` |
| `suspend` | wait without blocking a thread | API + repository |
| `Dispatchers.IO` | network/disk off the main thread | repositories, storage |
| `viewModelScope` | cancel work with the screen | all ViewModels |
| Structured concurrency | parallel calls, auto-cancel | `EditorViewModel` |
| Flow `debounce` + `collectLatest` | no request per keystroke, stale work cancelled | `EditorViewModel` |
| `remember` / `mutableStateOf` | reactive UI | Compose screens |
| `LaunchedEffect` | side effects with a lifetime | `MainApp`, `EditorScreen` |
| ViewModel | survive rotation, no leaks | editor/history |
| SharedPreferences | persist session | `AuthStorage` |
| Atomic file write | cache cannot be corrupted | `HistoryStorage` |
| Pure functions + tests | fast verification without emulator | `FunctionFallback.kt` |
