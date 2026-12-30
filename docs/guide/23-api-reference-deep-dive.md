# 23 — API reference in depth

[← Previous: Screen anatomy atlas](22-screen-anatomy-atlas.md) · [Index](../README.md) · [Next: Code style & patterns →](24-code-style-and-patterns.md)

Chapter 7 explained the networking layers. Chapter 17 showed how to add an endpoint. This chapter is the **reference**: every request, every response field, every DTO, every error path, and the compatibility rules that keep older servers working.

The backend is a separate repository. Everything below describes what the Android client **sends and expects**, not how the Python service is implemented.

---

## 1. Connection setup

### 1.1 Base URL

`app/build.gradle.kts` reads `local.properties`:

```kotlin
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}

val apiBaseUrl = localProperties.getProperty("api.base.url", "http://10.0.2.2:8000/")

android {
    defaultConfig {
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    }
}
```

```properties
# local.properties (never commit real hosts)
api.base.url=http://192.168.31.207:8000/
```

Rules:

| Rule | Why |
|---|---|
| Must end with `/` | Retrofit resolves `@POST("analyze")` relative to it; a missing slash drops the last path segment |
| Emulator uses `10.0.2.2` | `localhost` inside the emulator is the emulator itself |
| Physical device uses the computer's LAN IP | Both must be on the same network |
| `http://` works because `usesCleartextTraffic="true"` | Remove that flag before shipping over HTTPS |

**Gotcha:** changing `local.properties` requires a Gradle sync/rebuild. `BuildConfig.API_BASE_URL` is generated at compile time, not read at runtime.

### 1.2 Timeouts

```kotlin
private const val CONNECT_TIMEOUT_SECONDS = 30L
private const val MODEL_TIMEOUT_SECONDS = 300L

.connectTimeout(30, SECONDS)
.readTimeout(300, SECONDS)
.writeTimeout(300, SECONDS)
.callTimeout(300, SECONDS)
```

The 5-minute call timeout exists because `/analyze` runs a local language model; real inference has been measured in the **minutes** range. Validation is fast but shares the same client.

### 1.3 Interceptors

```kotlin
private val authInterceptor = Interceptor { chain ->
    val original = chain.request()
    val authHeader = AuthStorage.getAuthHeader()
    if (authHeader != null) {
        chain.proceed(original.newBuilder().header("Authorization", authHeader).build())
    } else {
        chain.proceed(original)
    }
}
```

Order matters:

```kotlin
.addInterceptor(authInterceptor)   // adds the header
.addInterceptor(logging)           // logs the final request
```

`logging` runs in `BODY` mode only in debug builds and calls `redactHeader("Authorization")`.

**Gotcha:** redacting the header does **not** hide the login body. In debug logs, passwords and full code payloads are printed. Never ship a debug build with a real account, and treat logs as sensitive.

### 1.4 Request pipeline

```
Composable
   │ (user action)
   ▼
ViewModel ── viewModelScope.launch ──► Repository ── withContext(IO)
                                            │
                                            ▼
                                   RetrofitClient.api
                                            │
                              ┌─────────────┴─────────────┐
                              │ OkHttp                    │
                              │  auth interceptor         │
                              │  logging interceptor      │
                              │  timeouts                 │
                              └─────────────┬─────────────┘
                                            ▼
                                     HTTP backend
```

---

## 2. Endpoint map

All **26** methods live in `data/api/CodeApiService.kt`.

| # | Method | Path | Auth | Called from |
|---:|---|---|---|---|
| 1 | `POST` | `auth/register` | no | `AuthRepository.register` |
| 2 | `POST` | `auth/login` | no | `AuthRepository.login` |
| 3 | `GET` | `auth/me` | yes | `AuthRepository.getCurrentUser` (currently unused) |
| 4 | `POST` | `auth/logout` | yes | `AuthRepository.logout` |
| 5 | `POST` | `analyze` | yes | `CodeRepository.analyzeCode` |
| 6 | `POST` | `validate-code` | yes | `CodeRepository.validateCode` |
| 7 | `POST` | `optimize` | yes | `CodeRepository.optimizeCode` |
| 8 | `POST` | `defects` | yes | `CodeRepository.getDefects` |
| 9 | `GET` | `analyze/history` | yes | `CodeRepository.getHistory` |
| 10 | `POST` | `deduplicate` | yes | `RetrofitClient.api.deduplicate` directly in `MultiFileScreen` |
| 11 | `GET` | `users/top` | yes | `RetrofitClient.api.getTopUsers` directly in `TopUsersScreen` |
| 12 | `POST` | `shares` | yes | `ShareRepository.share` |
| 13 | `GET` | `shares/recipients` | yes | `ShareRepository.recipients` |
| 14 | `GET` | `shares/stats` | yes | `ShareRepository.stats` |
| 15 | `GET` | `shares/inbox` | yes | `ShareRepository.inbox` |
| 16 | `GET` | `shares/sent` | yes | `ShareRepository.sent` |
| 17 | `POST` | `shares/{id}/read` | yes | `ShareRepository.markRead` |
| 18 | `POST` | `shares/{id}/return` | yes | `ShareRepository.returnShare` |
| 19 | `GET` | `shares/{id}/history` | yes | `ShareRepository.history` |
| 20 | `DELETE` | `shares/{id}` | yes | `ShareRepository.delete` |
| 21 | `POST` | `quizzes` | yes | `QuizRepository.createQuiz` |
| 22 | `GET` | `quizzes/created` | yes | `QuizRepository.created` |
| 23 | `GET` | `quizzes/assigned` | yes | `QuizRepository.assigned` |
| 24 | `GET` | `quizzes/{id}` | yes | `QuizRepository.detail` |
| 25 | `POST` | `quizzes/{id}/submit` | yes | `QuizRepository.submit` |
| 26 | `GET` | `quizzes/{id}/report` | yes | `QuizRepository.report` |
| 27 | `GET` | `quizzes/{id}/report/{studentId}/history` | yes | `QuizRepository.studentHistory` |

All methods return `retrofit2.Response<T>`, so the client can inspect the HTTP status instead of relying on exceptions for 4xx.

```kotlin
interface CodeApiService {
    @POST("analyze")
    suspend fun analyzeCode(@Body request: AnalyzeRequest): Response<AnalyzeResponse>
    // ...
}
```

**Why `Response<T>`?** A 401 with a JSON error body is not a transport failure. `Response<T>` lets the repository decide what to show, while a thrown `HttpException` would lose the body unless parsed immediately.

---

## 3. Authentication endpoints

### 3.1 `POST auth/register`

Request DTO:

```kotlin
data class RegisterRequest(
    val name: String,
    val email: String,
    val password: String,
    @SerializedName("confirmPassword")
    val confirmPassword: String
)
```

JSON:

```json
{
  "name": "John Doe",
  "email": "john@example.com",
  "password": "secret123",
  "confirmPassword": "secret123"
}
```

Note the camelCase `confirmPassword`; it is the only auth field that is not snake_case, and it is pinned with `@SerializedName` so a Kotlin rename cannot break it.

Response DTO:

```kotlin
data class AuthResponse(
    val success: Boolean? = null,
    val message: String,
    val data: AuthData? = null,
    val token: String? = null,
    val user: AuthUser? = null
)

data class AuthData(val token: String, val user: AuthUser)
```

The client accepts **two envelopes**:

```kotlin
fun authData(): AuthData? =
    data ?: if (!token.isNullOrBlank() && user != null) AuthData(token, user) else null

fun isSuccessfulAuth(): Boolean = success != false && authData() != null
```

| Server shape | Accepted? |
|---|---|
| `{ "success": true, "data": { "token", "user" } }` | yes |
| `{ "token": "...", "user": { ... } }` | yes |
| `{ "success": false, "message": "..." }` | no (failure) |
| `{ "data": { ... } }` without `success` | yes (null is not false) |

On success the repository **saves before returning**:

```kotlin
AuthStorage.saveAuthData(authData.token, authData.user)
Result.success(authData)
```

Failure message preference: response body `message` → parsed error `message` → parsed `detail` → HTTP status message → generic fallback.

### 3.2 `POST auth/login`

```json
{ "email": "john@example.com", "password": "secret123" }
```

Same response handling and storage as register. The only difference is the request DTO.

### 3.3 `GET auth/me`

Requires `Authorization: Bearer <token>`.

```kotlin
data class CurrentUserResponse(
    val success: Boolean? = null,
    val message: String? = null,
    val data: AuthUser? = null,
    val user: AuthUser? = null
) {
    fun authUser(): AuthUser? = data ?: user
    fun isSuccessfulUser(): Boolean = success != false && authUser() != null
}
```

`AuthRepository.getCurrentUser()` exists and is correct, but **no current screen calls it**. If you add a profile refresh, this is the endpoint to use.

### 3.4 `POST auth/logout`

The client sends no body it cares about and ignores the response body:

```kotlin
if (AuthStorage.getAuthHeader() != null) {
    RetrofitClient.api.logout()
}
AuthStorage.logout()
HistoryStorage.clearHistoryCache()
Result.success(Unit)
```

The local clear happens in **both** the success and failure paths. Logout must never depend on the network.

**Gotcha:** `LogoutRequest` exists in `AuthModels.kt` but is unused; the server authenticates by header.

---

## 4. Analysis endpoints

### 4.1 `POST analyze`

Request:

```kotlin
data class AnalyzeRequest(
    @SerializedName("code") val code: String,
    @SerializedName("output_language") val output_language: String = "english",
    @SerializedName("source") val source: String = "android"
)
```

The app always sends `output_language = "english"` and `source = "android"`. The field exists for future Roman-Urdu support.

Response:

```kotlin
data class AnalyzeResponse(
    @SerializedName("input_code") val input_code: String,
    @SerializedName("commented_code") val commented_code: String,
    @SerializedName("explanation") val explanation: String,
    @SerializedName("needs_review") val needs_review: Boolean? = null,
    @SerializedName("review_reasons") val review_reasons: List<String>? = null,
    @SerializedName("functions") val functions: List<FunctionAnalysisItem>? = null
)
```

| Field | Required | Meaning |
|---|---|---|
| `input_code` | yes | Original source, echoed back |
| `commented_code` | yes | Source plus generated Doxygen comments |
| `explanation` | yes | Whole-file explanation |
| `needs_review` | no | Backend's honesty signal |
| `review_reasons` | no | Why human review is suggested |
| `functions` | no | Per-function breakdown |

Per-function item:

```kotlin
data class FunctionAnalysisItem(
    @SerializedName("name") val name: String,
    @SerializedName("start_line") val start_line: Int,
    @SerializedName("end_line") val end_line: Int,
    @SerializedName("code") val code: String,
    @SerializedName("commented_code") val commented_code: String,
    @SerializedName("documentation") val documentation: DocEntry? = null,
    @SerializedName("explanation") val explanation: String? = null
)

data class DocEntry(
    @SerializedName("function") val function: String,
    @SerializedName("description") val description: String? = null,
    @SerializedName("parameters") val parameters: List<String>? = null,
    @SerializedName("returns") val returns: String? = null
)
```

**Critical line-number rule:** `start_line` / `end_line` refer to the **original source**, not `commented_code`. Display `commented_code`; never slice `input_code` with these ranges. The backend already sliced the commented text with its own AST.

### 4.2 `POST validate-code`

Request:

```kotlin
data class CodeValidationRequest(@SerializedName("code") val code: String)
```

Response:

```kotlin
data class CodeValidationResponse(
    @SerializedName("valid") val valid: Boolean,
    @SerializedName("message") val message: String,
    @SerializedName("line") val line: Int? = null,
    @SerializedName("suggested_fix") val suggested_fix: SuggestedFix? = null
)

data class SuggestedFix(
    @SerializedName("code") val code: String,
    @SerializedName("description") val description: String,
    @SerializedName("edits") val edits: List<CodeFixEdit> = emptyList()
)

data class CodeFixEdit(
    @SerializedName("line") val line: Int,
    @SerializedName("before") val before: String,
    @SerializedName("after") val after: String
)
```

Client behaviour:

- Called after a 500 ms pause, cancelled if typing continues.
- A blank document is treated as valid without a request.
- **Any validation exception is swallowed** and clears the message/fix. Validation is advisory; it must never block analysis.

```kotlin
try {
    val response = repository.validateCode(text)
    isSyntaxValid = response.valid
    validationMessage = response.message
    validationErrorLine = response.line
    currentSuggestedFix = response.suggested_fix
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    validationMessage = null
    currentSuggestedFix = null
}
```

**Gotcha:** `edits` is parsed but unused. `applySuggestedFix()` replaces the **whole document** with `suggested_fix.code`; it does not apply individual line edits.

### 4.3 `POST optimize`

Request:

```kotlin
data class OptimizeRequest(
    @SerializedName("code") val code: String,
    @SerializedName("source") val source: String = "android",
    @SerializedName("mode") val mode: String = "auto"
)
```

The Android client sends `mode = "auto"`. (`mode = "loop"` makes the backend short-circuit when the code is already iterative.) There is no mode picker in the UI.

Response:

```kotlin
data class OptimizeResponse(
    @SerializedName("input_code") val input_code: String,
    @SerializedName("code") val code: String,
    @SerializedName("changed") val changed: Boolean,
    @SerializedName("verified") val verified: Boolean,
    @SerializedName("speedup") val speedup: Double = 0.0,
    @SerializedName("note") val note: String = "",
    @SerializedName("explanation") val explanation: String = "",
    @SerializedName("functions") val functions: List<FunctionOptimizationItem>? = null
)
```

Per-function optimization:

```kotlin
data class FunctionOptimizationItem(
    @SerializedName("name") val name: String,
    @SerializedName("start_line") val start_line: Int,
    @SerializedName("end_line") val end_line: Int,
    @SerializedName("original_code") val original_code: String,
    @SerializedName("optimized_code") val optimized_code: String,
    @SerializedName("changed") val changed: Boolean = false,
    @SerializedName("verified") val verified: Boolean = true,
    @SerializedName("speedup") val speedup: Double = 1.0,
    @SerializedName("note") val note: String? = null,
    @SerializedName("diff") val diff: List<DiffRow>? = null
)
```

| Badge rule | Condition |
|---|---|
| `⚡ Nx` | `changed && speedup > 1.0` |
| `✓ Rewritten` | `changed && verified` |
| `Rewritten · unverified` | `changed && !verified` |
| `Already optimal` | `!changed` |

The editor shows the Optimize button and results tab only when optimization is enabled; the Documentation screen shows the optimized code first when it exists.

### 4.4 `GET analyze/history`

Query:

| Parameter | Range | Default | Client value |
|---|---|---|---|
| `limit` | 1–100 | 20 | 20 |
| `offset` | ≥ 0 | 0 | incremented by page size |

Response:

```kotlin
data class HistoryListResponse(
    @SerializedName("items") val items: List<HistoryEntry>,
    @SerializedName("total") val total: Int,
    @SerializedName("limit") val limit: Int,
    @SerializedName("offset") val offset: Int
)
```

Entry:

```kotlin
data class HistoryEntry(
    @SerializedName("id") val id: Int,
    @SerializedName("input_code") val input_code: String,
    @SerializedName("commented_code") val commented_code: String,
    @SerializedName("explanation") val explanation: String,
    @SerializedName("source") val source: String?,
    @SerializedName("created_at") val created_at: String,
    @SerializedName("optimized_code") val optimized_code: String? = null,
    @SerializedName("optimization_verified") val optimization_verified: Boolean? = null,
    @SerializedName("speedup") val speedup: Double? = null,
    @SerializedName("optimization_note") val optimization_note: String? = null
)
```

Pagination logic:

```kotlin
offset += response.items.size
hasMore = response.items.isNotEmpty() && offset < response.total
```

Duplicate IDs are removed because server-side inserts can shift pages while the user scrolls:

```kotlin
items = merged.distinctBy { it.id }
```

History is the only endpoint that writes a local cache. Only the **first page** (`offset == 0`) is cached, and only from a successful response.

**Compatibility:** the four optimization fields are optional. Older history rows omit them, so the client defaults to `false` / `0.0` / `null`. They are wired into `DocumentationPayload.fromHistory`, but the Documents screen has no separate optimization tab; it only uses `optimizedCode` when present.

### 4.5 `POST defects`

Request: `DefectsRequest(code)`. Response:

```kotlin
data class DefectsResponse(
    val input_code: String = "",
    val compile_error: String? = null,
    val findings: List<DefectFinding>? = null,
    val tiers_run: Map<String, Boolean>? = null
)

data class DefectFinding(
    val rule: String,
    val line: Int,
    val code: String = "",
    val message: String,
    val certain: Boolean = false,
    val tier: Int = 0
)
```

`CodeRepository.getDefects(code)` returns `DefectsResponse?` (null on failure, it does not throw). The editor calls it during analysis and before optimize.

### 4.6 `POST deduplicate`

Request: `DeduplicateRequest(files = List<CodeFileItem(name, content)>)`. Response:

```kotlin
data class DeduplicateResponse(
    val duplicates: List<DuplicateFinding> = emptyList(),
    val deduplicated_files: List<CodeFileItem> = emptyList(),
    val total_duplicates: Int = 0
)

data class DuplicateFinding(
    val file: String = "",
    val start_line: Int = 0,
    val end_line: Int = 0,
    val duplicate_of_file: String = "",
    val duplicate_of_line: Int = 0,
    val snippet: String = ""
)
```

`MultiFileScreen` calls this endpoint directly (not through a repository).

### 4.7 `GET users/top`

Query: `sort_by` (default `total`), `limit` (default 10). `TopUsersScreen` uses `limit = 20`.

Response: `TopUsersResponse(sort_by, users = List<TopUserItem>)` where each item has
`id`, `name`, `analyze_count`, `optimize_count`, `total_count`.

---

## 4A. Sharing endpoints

DTOs: `data/api/ShareModels.kt`. Wrapper: `ShareRepository` (`Result<T>`, parses
`detail` / `message` from the error body). Shares are **not cached offline**.

| Method | Path | Request / query | Response |
|---|---|---|---|
| `POST` | `shares` | `CreateShareRequest(recipient_id, title, language, code, note?, explanation?, commented_code?)` | `ShareItem` |
| `GET` | `shares/recipients` | `q` (optional search) | `ShareRecipientsResponse(recipients)` |
| `GET` | `shares/stats` | — | `ShareStats` (counts + `received_from` / `sent_to` lists) |
| `GET` | `shares/inbox` | `limit` (default 20, UI uses 50), `offset` | `ShareListResponse(items, total, limit, offset)` |
| `GET` | `shares/sent` | `limit`, `offset` | `ShareListResponse` |
| `POST` | `shares/{id}/read` | — | `ShareItem` |
| `POST` | `shares/{id}/return` | `ReturnShareRequest(code, note?, explanation?, commented_code?)` | `ShareItem` |
| `GET` | `shares/{id}/history` | — | `ShareUpdateHistoryResponse(share_id, updates)` |
| `DELETE` | `shares/{id}` | — | `ShareActionResponse(message)` |

`ShareItem` sends ids and names only, never emails. It carries read/return fields:
`read_at`, `parent_share_id`, `parent_title`, `returned_at`, `returned_by_name`.

For service rules and the update/history flow, see [SHARING.md](../SHARING.md) and
[SHARE_UPDATES_AND_HISTORY.md](../SHARE_UPDATES_AND_HISTORY.md).

## 4B. Quiz endpoints

DTOs: `data/api/QuizModels.kt`. Wrapper: `QuizRepository`. Full contract:
[features/08-quizzes.md](../features/08-quizzes.md).

| Method | Path | Request | Response |
|---|---|---|---|
| `POST` | `quizzes` | `CreateQuizRequest(title, description, required_rules, student_ids, allow_resubmit)` | `QuizSummary` |
| `GET` | `quizzes/created` | — | `QuizListResponse(items)` |
| `GET` | `quizzes/assigned` | — | `QuizListResponse(items)` |
| `GET` | `quizzes/{id}` | — | `QuizDetailResponse(quiz, my_submission)` |
| `POST` | `quizzes/{id}/submit` | `SubmitQuizRequest(file_name, code)` | `QuizSubmissionResult` |
| `GET` | `quizzes/{id}/report` | — | `QuizReportResponse` (counts, `submissions`, `pending_students`) |
| `GET` | `quizzes/{id}/report/{studentId}/history` | — | `QuizSubmissionHistoryResponse(quiz_id, student_id, student_name, attempts)` where each `QuizSubmissionAttempt` has `attempt_number, file_name, code, compiles, compile_error, rules_passed, rules_failed, is_passing, submitted_at` |

Rule ids are a closed set: `recursion, no_loops, linked_list, bst, array, vector,
stack, queue, map`.

---

## 5. DTO ↔ JSON cheat sheet

| Kotlin field | JSON key | Type | Nullable |
|---|---|---|---|
| `output_language` | `output_language` | String | no |
| `input_code` | `input_code` | String | no |
| `commented_code` | `commented_code` | String | no |
| `needs_review` | `needs_review` | Boolean | yes |
| `review_reasons` | `review_reasons` | List<String> | yes |
| `functions` | `functions` | List | yes |
| `start_line` / `end_line` | same | Int | no |
| `documentation` | `documentation` | DocEntry | yes |
| `suggested_fix` | `suggested_fix` | SuggestedFix | yes |
| `optimization_verified` | `optimization_verified` | Boolean | yes |
| `created_at` | `created_at` | String (ISO-8601) | no |
| `confirmPassword` | `confirmPassword` | String | no |

Naming rule: **JSON is snake_case except `confirmPassword`**. Kotlin keeps the JSON names for response models (lowercase with underscores) and uses `@SerializedName` for the camelCase exception. New request models should use camelCase Kotlin properties and explicit `@SerializedName` when the server expects snake_case.

---

## 6. The Gson nullability trap

Gson allocates Kotlin objects **without calling the constructor**. That means a default value is not applied when a key is missing.

```kotlin
// Dangerous if the server is older than the client
data class Response(
    val functions: List<Item> = emptyList()   // default NOT applied by Gson
)
```

For optional response fields, use a nullable type and default at the use site:

```kotlin
@SerializedName("functions")
val functions: List<FunctionAnalysisItem>? = null

// use site
analysisFunctions = result.functions.orEmpty()
    .ifEmpty { deriveFunctionsFromCommentedCode(result.commented_code) }
```

Rules:

1. New response fields are **nullable**.
2. Never trust a non-null default on a response DTO.
3. Compare booleans with `== true`, not `!!`.
4. Use `orEmpty()` for optional lists.
5. Request DTOs may use defaults; they are constructed by Kotlin.

---

## 7. Error handling matrix

| Situation | Repository result | What the user sees |
|---|---|---|
| HTTP 2xx + body | parsed response | normal UI |
| HTTP 2xx + empty body | `Exception("Empty response …")` | toast / inline error |
| HTTP 401 on history | `"Session expired. Please log in again."` | inline error |
| HTTP 4xx/5xx elsewhere | server `message`, else HTTP message | toast / inline error |
| `SocketTimeoutException` | “timed out …” message | toast |
| `UnknownHostException` | exception message | toast / offline cache |
| Malformed JSON | Gson exception → caught | error |
| Validation request fails | swallowed | no banner (advisory) |
| Optimization fails during analyze | `null` optimization | analysis still shown |
| Logout request fails | local still cleared | returns to Welcome |

Two repository styles coexist:

```kotlin
// AuthRepository: Result<T>
suspend fun login(...): Result<AuthData>

// CodeRepository: exceptions
suspend fun analyzeCode(...): AnalyzeResponse
```

For new auth/profile endpoints, prefer `Result<T>`; it forces the caller to handle failure. For content endpoints, the existing exception style is fine as long as the ViewModel catches `CancellationException` separately and rethrows it.

```kotlin
catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    // real failure
}
```

**Gotcha:** catching `Exception` without rethrowing `CancellationException` breaks structured concurrency — a cancelled request looks like a real error and the loading flag may never settle correctly.

---

## 8. curl recipes

```bash
# Health (not used by the app, useful for setup)
curl http://192.168.31.207:8000/health

# Register
curl -X POST http://192.168.31.207:8000/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"name":"Test","email":"t@example.com","password":"secret123","confirmPassword":"secret123"}'

# Login and capture the token
TOKEN=$(curl -s -X POST http://192.168.31.207:8000/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"t@example.com","password":"secret123"}' \
  | python3 -c 'import sys,json; d=json.load(sys.stdin); print((d.get("data") or d).get("token",""))')

# Analyze
curl -X POST http://192.168.31.207:8000/analyze \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"code":"int add(int a,int b){return a+b;}","output_language":"english","source":"android"}'

# Validate
curl -X POST http://192.168.31.207:8000/validate-code \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"code":"int main(){return 0;}"}'

# Optimize
curl -X POST http://192.168.31.207:8000/optimize \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"code":"int f(int n){return n<2?1:n*f(n-1);}","source":"android","mode":"auto"}'

# History
curl "http://192.168.31.207:8000/analyze/history?limit=20&offset=0" \
  -H "Authorization: Bearer $TOKEN"
```

If `/analyze` returns `{"detail":"Not Found"}`, you are probably hitting a **different service** on the same port. Check the process, not the Android code.

---

## 9. Compatibility rules

The client must survive a server that is older than the app.

| Server version | Client behaviour |
|---|---|
| No `functions[]` in analyze | `deriveFunctionsFromCommentedCode(commented_code)` rebuilds it |
| No `needs_review` | `false` |
| No `review_reasons` | empty list |
| No optimization fields in history | defaults (`false`, `0.0`, `null`) |
| No `suggested_fix` | validation still shows message/line |
| Top-level token instead of `data` | `authData()` accepts either |
| Extra unknown JSON fields | ignored by Gson |

The reverse (new server, old app) is not controllable; the server should keep old fields present and add new ones as optional.

---

## 10. Security notes and fixes

The current client is a development build. Before production:

| Issue | Where | Fix |
|---|---|---|
| Token in plain `SharedPreferences` | `AuthStorage` | `EncryptedSharedPreferences` or DataStore + Keystore |
| Cleartext HTTP allowed | `AndroidManifest.xml` | HTTPS + network security config |
| Backups include auth prefs | `allowBackup="true"` | Exclude `auth_prefs`, or disable backup |
| Debug BODY logs print passwords/code | `RetrofitClient` | Keep `BODY` only for local debugging; never attach real accounts |
| 401 does not auto-logout | repositories | Clear auth and route to Login on 401 |
| `READ/WRITE_EXTERNAL_STORAGE` declared | manifest | Remove; the Storage Access Framework needs no permission |
| No certificate pinning | OkHttp | Optional for a local backend; required for a public one |

**Beginner note:** “cleartext” means unencrypted HTTP. Anyone on the same Wi-Fi can read the request, including the bearer token. That is acceptable for a lab server, not for real users.

---

## 11. Adding or changing an endpoint

Checklist:

1. Confirm the contract with `curl` **before** writing Kotlin.
2. Add request/response DTOs in `data/api`, nullable for every optional response field.
3. Add one `suspend fun` to `CodeApiService` returning `Response<T>`.
4. Add a repository function that:
   - switches to `Dispatchers.IO`;
   - checks `isSuccessful`;
   - turns non-2xx into a readable message;
   - maps `SocketTimeoutException` to a specific timeout message;
   - rethrows `CancellationException`.
5. Expose state from a ViewModel or repository call, not Retrofit directly from a composable. (Current exceptions: `TopUsersScreen` and `MultiFileScreen` call Retrofit directly.)
6. Add loading / empty / error / content UI.
7. Test with the backend **off** as well as on.
8. Update this chapter’s endpoint map.

---

## 12. Exercises

1. **Make `/auth/me` useful.** Call `getCurrentUser()` from Settings, show a loading row, and refresh the cached name/email on success.
2. **Handle 401 globally.** Add an OkHttp interceptor or repository check that clears auth and emits a “session expired” event. What should happen to the current screen?
3. **Cache more than one history page.** `HistoryStorage` currently stores page 0 only. Design a cache keyed by `(limit, offset)` and explain the eviction rule.
4. **Validate the optimization fields.** Write a unit test for the badge rule (`⚡ Nx`, `✓ Rewritten`, etc.) using `FunctionOptimizationItem`.
5. **Remove cleartext.** Add a `network_security_config.xml` that allows cleartext only for your LAN host, then set `usesCleartextTraffic="false"`.

---

[← Previous: Screen anatomy atlas](22-screen-anatomy-atlas.md) · [Index](../README.md) · [Next: Code style & patterns →](24-code-style-and-patterns.md)
