# 07 — Data & networking

[← Previous: The editor explained](06-the-editor.md) · [Index](../README.md) · [Next: Authentication →](08-authentication.md)

Everything that leaves the device goes through this layer. It is small, so it is a good place to learn the app’s conventions.

```
UI / ViewModel
     │  suspend calls
     ▼
Repository          AuthRepository, CodeRepository, ShareRepository, QuizRepository
     │              • Dispatchers.IO
     │              • error mapping / caching
     ▼
RetrofitClient.api  (singleton Retrofit + OkHttp)
     │
     ▼
CodeApiService      (interface of endpoints)
     │
     ▼
HTTP + JSON  ──▶  Python backend
```

---

## 1. The HTTP client

**File:** `data/api/RetrofitClient.kt`

```kotlin
object RetrofitClient {
    private val BASE_URL = BuildConfig.API_BASE_URL
    private const val CONNECT_TIMEOUT_SECONDS = 30L
    private const val MODEL_TIMEOUT_SECONDS = 300L

    private val logging = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) BODY else NONE
        redactHeader("Authorization")
    }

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

    private val client = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .addInterceptor(logging)
        .connectTimeout(30, SECONDS)
        .readTimeout(300, SECONDS)
        .writeTimeout(300, SECONDS)
        .callTimeout(300, SECONDS)
        .build()

    val api: CodeApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(CodeApiService::class.java)
    }
}
```

### What each piece does

| Piece | Explanation |
|---|---|
| `BuildConfig.API_BASE_URL` | Build-time constant from `local.properties` (fallback `http://10.0.2.2:8000/`) |
| `baseUrl` | Retrofit requires a trailing `/`; endpoint paths are relative to it |
| Auth interceptor | Reads the token **synchronously** from `SharedPreferences` on OkHttp’s worker thread and adds `Authorization: Bearer <token>` to every request |
| Logging | `BODY` in debug (full request/response JSON), `NONE` in release |
| `redactHeader("Authorization")` | Prevents the token from appearing in logcat |
| `connectTimeout = 30s` | A dead server fails in 30 s instead of hanging |
| `read/write/call = 300s` | AI inference can take minutes; this is the reason for the long timeout |
| `by lazy` | One Retrofit instance for the process |

**Gotcha:** debug logging still prints the **login request body** (email + password) and the token in the response, because `redactHeader` only hides the header, not the JSON body. Debug only, but do not demo with logcat mirrored to a screen.

**Beginner note:** interceptors are just functions that receive a request/response chain. The auth interceptor is the standard place for cross-cutting concerns (tokens, headers, retries).

---

## 2. Endpoints

**File:** `data/api/CodeApiService.kt`

| Method | Path | Request | Response | Purpose |
|---|---|---|---|---|
| POST | `auth/register` | `RegisterRequest` | `AuthResponse` | Create account |
| POST | `auth/login` | `LoginRequest` | `AuthResponse` | Log in |
| GET | `auth/me` | — | `CurrentUserResponse` | Current user (defined, **not used by UI**) |
| POST | `auth/logout` | — | `AuthResponse` | Invalidate session |
| POST | `analyze` | `AnalyzeRequest` | `AnalyzeResponse` | Explain + comment code |
| POST | `validate-code` | `CodeValidationRequest` | `CodeValidationResponse` | Syntax check + fix |
| POST | `optimize` | `OptimizeRequest` | `OptimizeResponse` | Recursion → loop |
| POST | `defects` | `DefectsRequest` | `DefectsResponse` | Compiler/static defect findings |
| GET | `analyze/history?limit&offset` | — | `HistoryListResponse` | Paginated history |
| POST | `deduplicate` | `DeduplicateRequest` | `DeduplicateResponse` | Multi-file duplicate detection |
| GET | `users/top?sort_by&limit` | — | `TopUsersResponse` | Leaderboard (called directly from `TopUsersScreen`) |
| POST | `shares` | `CreateShareRequest` | `ShareItem` | Send code to another user |
| GET | `shares/recipients?q` | — | `ShareRecipientsResponse` | People you can share with |
| GET | `shares/stats` | — | `ShareStats` | Distinct-counterparty counts |
| GET | `shares/inbox?limit&offset` | — | `ShareListResponse` | Shared with me |
| GET | `shares/sent?limit&offset` | — | `ShareListResponse` | Shared by me |
| POST | `shares/{id}/read` | — | `ShareItem` | Mark a share as read |
| POST | `shares/{id}/return` | `ReturnShareRequest` | `ShareItem` | Send updated code back |
| GET | `shares/{id}/history` | — | `ShareUpdateHistoryResponse` | Per-share update history |
| DELETE | `shares/{id}` | — | `ShareActionResponse` | Delete a share |
| POST | `quizzes` | `CreateQuizRequest` | `QuizSummary` | Create a quiz |
| GET | `quizzes/created` | — | `QuizListResponse` | Quizzes I created |
| GET | `quizzes/assigned` | — | `QuizListResponse` | Quizzes assigned to me |
| GET | `quizzes/{id}` | — | `QuizDetailResponse` | Quiz + my submission |
| POST | `quizzes/{id}/submit` | `SubmitQuizRequest` | `QuizSubmissionResult` | Submit a solution |
| GET | `quizzes/{id}/report` | — | `QuizReportResponse` | Teacher report |
| GET | `quizzes/{id}/report/{studentId}/history` | — | `QuizSubmissionHistoryResponse` | Teacher: per-student attempt history |

All are `suspend`, so Retrofit runs them off the main thread automatically (on OkHttp’s dispatcher) — but the repositories still wrap them in `withContext(Dispatchers.IO)` for clarity and to include local-side work.

### Why `Response<T>`?

Retrofit can return either the parsed body `T` (throwing `HttpException` on non-2xx) or `Response<T>` (giving you `code()`, `isSuccessful`, `errorBody()`). This app uses `Response<T>` everywhere so it can read server error messages instead of relying on exception text.

---

## 3. Models and JSON naming

**Files:** `data/api/AnalyzeModels.kt`, `data/api/AuthModels.kt`, `data/api/ShareModels.kt`, `data/api/QuizModels.kt`

The backend uses **snake_case**; Kotlin properties are snake_case too for the DTOs (not idiomatic Kotlin, but it keeps the mapping obvious). Where the JSON name differs, `@SerializedName` is used:

```kotlin
data class AnalyzeRequest(
    @SerializedName("code") val code: String,
    @SerializedName("output_language") val output_language: String = "english",
    @SerializedName("source") val source: String = "android"
)

data class AnalyzeResponse(
    @SerializedName("input_code") val input_code: String,
    @SerializedName("commented_code") val commented_code: String,
    @SerializedName("explanation") val explanation: String,
    @SerializedName("needs_review") val needs_review: Boolean = false
)
```

### Validation models

```kotlin
data class CodeValidationResponse(
    val valid: Boolean,
    val message: String,
    val line: Int? = null,
    val suggested_fix: SuggestedFix? = null
)

data class SuggestedFix(
    val code: String,                 // full corrected document
    val description: String,
    val edits: List<CodeFixEdit> = emptyList()
)

data class CodeFixEdit(val line: Int, val before: String, val after: String)
```

### Optimization model

```kotlin
data class OptimizeResponse(
    val input_code: String,
    val code: String,
    val changed: Boolean,
    val verified: Boolean,
    val speedup: Double = 0.0,
    val note: String = "",
    val explanation: String = ""
)
```

**Important:** Kotlin non-null types are not enforced by Gson. If the server omits a field, a non-null `String` property silently becomes `null` at runtime and crashes on first use. Defaults + nullable types are the safe pattern for anything optional. `needs_review`, `line`, `suggested_fix` and `note` do this correctly; most required fields do not need it.

### Auth models are deliberately flexible

The backend may return either:

```json
{ "message": "...", "data": { "token": "...", "user": { ... } } }
```

or a flatter shape:

```json
{ "message": "...", "token": "...", "user": { ... } }
```

`AuthResponse.authData()` normalises both:

```kotlin
fun authData(): AuthData? =
    data ?: if (!token.isNullOrBlank() && user != null) AuthData(token, user) else null
```

That tolerance is why the app works with slightly different backend versions.

---

## 4. Repositories: two error styles

### `AuthRepository` — `Result<T>`

```kotlin
suspend fun login(email: String, password: String): Result<AuthData> =
    withContext(Dispatchers.IO) {
        try {
            val response = RetrofitClient.api.login(LoginRequest(email, password))
            val body = response.body()
            val authData = body?.authData()
            if (response.isSuccessful && body?.isSuccessfulAuth() == true && authData != null) {
                AuthStorage.saveAuthData(authData.token, authData.user)
                Result.success(authData)
            } else {
                Result.failure(Exception(response.errorMessage(body?.message)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
```

- Never throws; callers use `onSuccess`/`onFailure`.
- Saves the token as a side effect on success.
- `errorMessage()` tries, in order: the body message → parsed error body (`message` then `detail`) → HTTP status message → generic fallback.

### `CodeRepository` — exceptions

```kotlin
suspend fun analyzeCode(code: String, outputLanguage: String = "english"): AnalyzeResponse =
    withContext(Dispatchers.IO) {
        try {
            val response = RetrofitClient.api.analyzeCode(AnalyzeRequest(code, outputLanguage, "android"))
            if (response.isSuccessful) response.body() ?: throw Exception("Empty response from server")
            else throw Exception(response.message().ifBlank { "Failed to analyze code" })
        } catch (e: SocketTimeoutException) {
            throw Exception("Analysis timed out. The backend model took too long to respond.", e)
        }
    }
```

- Throws; the ViewModel catches and turns it into `analysisError`.
- `getHistory` special-cases 401: `"Session expired. Please log in again."`
- `getHistory` also writes the **first page** (`offset == 0`) to the offline cache.

`ShareRepository` and `QuizRepository` also use `Result<T>` and parse `{detail}`/`{message}` from the error body (like `AuthRepository`).

Both are valid patterns. The inconsistency is worth knowing when adding code.

**Direct API calls (exceptions to the repository rule):** `TopUsersScreen` calls `RetrofitClient.api.getTopUsers(...)` directly, and `MultiFileScreen` calls `RetrofitClient.api.deduplicate(...)` directly. `CodeRepository.getDefects` exists but returns a nullable response (`DefectsResponse?`) and is used by the editor.

### What is not handled

- No automatic retry.
- No token refresh.
- `errorBody()` is only parsed in `AuthRepository`; `CodeRepository` uses `response.message()`, which is the HTTP reason phrase (often “Bad Request”), not the server’s JSON message. A missing-feature improvement is to parse the body like `AuthRepository` does.

---

## 5. Common request/response examples

### Analyze

```http
POST /analyze
Authorization: Bearer <token>
Content-Type: application/json

{ "code": "int main(){}", "output_language": "english", "source": "android" }
```

```json
{
  "input_code": "int main(){}",
  "commented_code": "// Entry point\nint main(){}",
  "explanation": "Defines the program entry point.",
  "needs_review": false
}
```

### Validate

```json
{ "code": "int main() { return 0 }" }
```

```json
{
  "valid": false,
  "message": "Expected ';' after return statement",
  "line": 1,
  "suggested_fix": {
    "code": "int main() { return 0; }",
    "description": "Add missing semicolon",
    "edits": [ { "line": 1, "before": "return 0 }", "after": "return 0; }" } ]
  }
}
```

### Optimize

```json
{ "code": "int f(int n){ return n<=1?1:n*f(n-1); }", "source": "android", "mode": "auto" }
```

```json
{
  "input_code": "...",
  "code": "int f(int n){ int r=1; for(int i=2;i<=n;i++) r*=i; return r; }",
  "changed": true,
  "verified": true,
  "speedup": 2.4,
  "note": "Converted recursion to iteration.",
  "explanation": "..."
}
```

### History

```http
GET /analyze/history?limit=20&offset=0
Authorization: Bearer <token>
```

```json
{
  "items": [ { "id": 1, "input_code": "...", "commented_code": "...", "explanation": "...", "source": "android", "created_at": "2026-05-01T10:00:00+00:00" } ],
  "total": 42,
  "limit": 20,
  "offset": 0
}
```

---

## 6. Adding a new endpoint — recipe

1. **Model** the request/response in `data/api/AnalyzeModels.kt` (or a new file) with `@SerializedName` where needed. Give optional fields defaults and nullable types.
2. **Add the method** to `CodeApiService`:

   ```kotlin
   @POST("explain-line")
   suspend fun explainLine(@Body request: ExplainLineRequest): Response<ExplainLineResponse>
   ```

3. **Add a repository function** in `CodeRepository` (or a new repository). Wrap in `withContext(Dispatchers.IO)`, check `isSuccessful`, map errors and timeouts.
4. **Call it from a ViewModel** inside `viewModelScope.launch`, guard against double-submits, store the result in `mutableStateOf`.
5. **Render it** in the screen. Keep the UI dumb: it should only read VM state and call VM functions.
6. **Test manually** with curl against the real backend first — it isolates client bugs from server bugs.

---

## 7. Debugging network problems

| Symptom | Likely cause | Check |
|---|---|---|
| `Connection refused` | Backend not running / wrong host | `curl http://<host>:8000/health` |
| `Cleartext HTTP not permitted` | `usesCleartextTraffic` turned off or an `https` URL with a bad cert | Manifest / URL |
| Requests hang ~30 s then fail | Wrong port or firewall | Connect timeout is 30 s |
| Request hangs ~300 s | Backend is running but the model is slow/unavailable | Server logs; 300 s is the call timeout |
| 401 on history | Token missing/expired | Log out and in again |
| JSON parse crash | Server shape changed | Compare with the DTOs; watch logcat for Gson errors |
| Emulator cannot reach laptop | `localhost` inside the emulator is the emulator | Use `10.0.2.2` or `adb reverse` |

Useful logcat filters:

```bash
adb logcat | grep -i okhttp
adb logcat | grep -i "EditorViewModel\|AuthRepository\|Retrofit"
```

In debug builds, OkHttp prints the full request/response (minus the auth header).

---

[← Previous: The editor explained](06-the-editor.md) · [Index](../README.md) · [Next: Authentication →](08-authentication.md)
