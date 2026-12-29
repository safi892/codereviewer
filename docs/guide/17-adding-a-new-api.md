# 17 — Adding a new API

[← Previous: File-by-file code map](16-code-map.md) · [Index](../README.md) · [Next: Adding a new screen →](18-adding-a-new-screen.md)

This chapter walks through adding a brand-new backend endpoint to the Android app, end to end. We will build a real example: fetching the list of supported C++ standards for a dropdown.

The same ladder applies to **any** new endpoint:

```
1. Agree on the contract (curl)
2. Add DTOs (data/api)
3. Add the Retrofit method (CodeApiService)
4. Add a repository function (data/repository)
5. Expose state from a ViewModel
6. Render it in the UI (chapter 19)
7. Test with curl + logcat
```

> **Good news:** authentication is automatic. The OkHttp interceptor in `RetrofitClient` attaches `Authorization: Bearer <token>` to every request, so a new protected endpoint needs **no token code** in the repository or UI.

---

## 1. Step 0 — Agree on the contract first

Before writing Kotlin, prove the endpoint works with `curl`:

```bash
curl -i http://localhost:8000/meta/standards \
  -H "Authorization: Bearer <token>"
```

Assume the backend returns:

```json
{
  "standards": ["C++11", "C++14", "C++17", "C++20", "C++23"]
}
```

Rules for a good client contract:

- Use a **stable, explicit** JSON shape.
- Prefer camelCase or snake_case consistently; if it is snake_case, mirror it in the DTO with `@SerializedName`.
- Optional fields should be nullable or have defaults.
- Errors should return a JSON body like `{ "message": "..." }` or `{ "detail": "..." }` (the app already parses both).

---

## 2. Step 1 — Add the DTO

Create `data/api/MetaModels.kt`:

```kotlin
package com.secure.codereviewer.data.api

import com.google.gson.annotations.SerializedName

/**
 * Response of GET /meta/standards.
 * `standards` defaults to empty so a missing field cannot crash Gson.
 */
data class StandardsResponse(
    @SerializedName("standards")
    val standards: List<String> = emptyList()
)
```

**Why the default?** Gson bypasses Kotlin constructors in some cases and can assign `null` to a non-null property. A default value plus a defensive read (`?: emptyList()`) prevents a crash if the server changes shape.

If the field were optional, make it nullable instead:

```kotlin
@SerializedName("next_page")
val next_page: String? = null
```

---

## 3. Step 2 — Add the Retrofit method

Open `data/api/CodeApiService.kt` and add:

```kotlin
// --- Metadata Endpoints ---
@GET("meta/standards")
suspend fun getStandards(): Response<StandardsResponse>
```

### Retrofit annotation cheat sheet

| Annotation | Use | Example |
|---|---|---|
| `@GET("path")` | GET request | `getStandards()` |
| `@POST("path")` | POST request | `analyzeCode(@Body ...)` |
| `@PUT`, `@DELETE`, `@PATCH` | Other verbs | `@DELETE("shares/{id}")` |
| `@Path("id")` | Replace a path segment | `suspend fun delete(@Path("id") id: Int)` |
| `@Query("limit")` | Append `?limit=20` | `getHistory(@Query("limit") limit: Int)` |
| `@Body` | JSON body (Gson serialises it) | `analyzeCode(@Body request: AnalyzeRequest)` |
| `@Header("X-Foo")` | One-off header | Rarely needed; auth is automatic |
| `@Multipart` / `@Part` | File uploads | Not used in this app |

Always return `Response<T>` (not bare `T`) so you can inspect status codes and error bodies.

**Path gotcha:** base URL is `http://host:8000/` and paths are **relative** (`"meta/standards"`, not `"/meta/standards"`). A leading slash can reset the base path.

---

## 4. Step 3 — Add a repository function

Create `data/repository/MetaRepository.kt` (a dedicated repository keeps `CodeRepository` focused):

```kotlin
package com.secure.codereviewer.data.repository

import com.secure.codereviewer.data.api.RetrofitClient
import com.secure.codereviewer.data.api.apiErrorMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.SocketTimeoutException

class MetaRepository {

    /**
     * Loads the standards list. Throws on failure so the ViewModel can
     * turn it into an error state. Runs entirely on Dispatchers.IO.
     */
    suspend fun getStandards(): List<String> = withContext(Dispatchers.IO) {
        try {
            val response = RetrofitClient.api.getStandards()
            if (response.isSuccessful) {
                response.body()?.standards ?: emptyList()
            } else {
                throw Exception(response.apiErrorMessage("Failed to load standards"))
            }
        } catch (e: SocketTimeoutException) {
            throw Exception("Loading standards timed out. Please try again.", e)
        }
    }
}
```

### Shared error-message helper

`AuthRepository`, `ShareRepository`, and `QuizRepository` each parse error bodies with their own private `errorMessage` helper; `CodeRepository` only uses HTTP reason phrases. Extract the logic once in `data/api/ApiErrors.kt`:

```kotlin
package com.secure.codereviewer.data.api

import com.google.gson.Gson
import retrofit2.Response

private val errorGson = Gson()

/**
 * Reads the most useful message available from a failed response:
 * JSON `message` → JSON `detail` → HTTP reason phrase → fallback.
 *
 * Note: errorBody().string() can only be consumed once.
 */
fun <T> Response<T>.apiErrorMessage(fallback: String): String {
    val parsed = runCatching {
        errorBody()?.string()?.takeIf { it.isNotBlank() }?.let {
            errorGson.fromJson(it, ApiErrorResponse::class.java)
        }
    }.getOrNull()

    return parsed?.message
        ?: parsed?.detail
        ?: message().takeIf { it.isNotBlank() }
        ?: fallback
}
```

You can now update existing `CodeRepository` methods to use it as a small consistency improvement.

### Alternative: return `Result<T>`

If you prefer `AuthRepository`’s style:

```kotlin
suspend fun getStandards(): Result<List<String>> = withContext(Dispatchers.IO) {
    try {
        val response = RetrofitClient.api.getStandards()
        if (response.isSuccessful) {
            Result.success(response.body()?.standards ?: emptyList())
        } else {
            Result.failure(Exception(response.apiErrorMessage("Failed to load standards")))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}
```

Pick **one** style for your new feature. The rest of this chapter uses exceptions, matching `CodeRepository`.

---

## 5. Step 4 — Expose it from a ViewModel

Create `ui/screens/standards/StandardsViewModel.kt`:

```kotlin
package com.secure.codereviewer.ui.screens.standards

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.secure.codereviewer.data.repository.MetaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Everything the screen needs to draw, in one place. */
sealed interface StandardsUiState {
    data object Loading : StandardsUiState
    data class Success(val standards: List<String>) : StandardsUiState
    data class Error(val message: String) : StandardsUiState
}

class StandardsViewModel(
    private val repository: MetaRepository = MetaRepository()
) : ViewModel() {

    var state by mutableStateOf<StandardsUiState>(StandardsUiState.Loading)
        private set

    var selected by mutableStateOf<String?>(null)
        private set

    private var loadJob: Job? = null

    /** Safe to call from LaunchedEffect or a retry button: ignores duplicate loads. */
    fun load() {
        if (loadJob?.isActive == true) return
        state = StandardsUiState.Loading
        loadJob = viewModelScope.launch {
            try {
                state = StandardsUiState.Success(repository.getStandards())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state = StandardsUiState.Error(e.message ?: "Failed to load standards")
            }
        }
    }

    fun select(value: String) {
        selected = value
    }

    fun retry() = load()
}
```

### Why a sealed `UiState`?

It makes impossible states impossible:

- You cannot show rows **and** a spinner at the same time.
- `when` over the sealed interface is exhaustive: add a state and the compiler tells you where to handle it.
- The UI becomes a pure function of one value.

The existing app uses separate booleans (`isLoading`, `errorMessage`, `items`). Both styles work; sealed state scales better as a screen grows.

### Why constructor injection?

```kotlin
class StandardsViewModel(
    private val repository: MetaRepository = MetaRepository()
) : ViewModel()
```

The default keeps production code unchanged, while tests can pass a fake:

```kotlin
val vm = StandardsViewModel(FakeMetaRepository())
```

---

## 6. Step 5 — Add a POST endpoint (form submission)

GETs are only half the story. Here is a compact POST example: sending feedback.

### DTOs

```kotlin
data class FeedbackRequest(
    val message: String,
    val rating: Int
)

data class FeedbackResponse(
    val success: Boolean = false,
    val id: Int? = null
)
```

### Service

```kotlin
@POST("feedback")
suspend fun sendFeedback(@Body request: FeedbackRequest): Response<FeedbackResponse>
```

### Repository

```kotlin
suspend fun sendFeedback(message: String, rating: Int): Int =
    withContext(Dispatchers.IO) {
        try {
            val response = RetrofitClient.api.sendFeedback(
                FeedbackRequest(message = message, rating = rating)
            )
            val body = response.body()
            if (response.isSuccessful && body?.success == true) {
                body.id ?: return@withContext 0
            } else {
                throw Exception(response.apiErrorMessage("Could not send feedback"))
            }
        } catch (e: SocketTimeoutException) {
            throw Exception("Sending feedback timed out. Please try again.", e)
        }
    }
```

### ViewModel

```kotlin
class FeedbackViewModel(
    private val repository: MetaRepository = MetaRepository()
) : ViewModel() {

    var message by mutableStateOf("")
        private set
    var rating by mutableStateOf(3)
        private set
    var isSubmitting by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var submitted by mutableStateOf(false)
        private set

    val canSubmit: Boolean
        get() = message.isNotBlank() && !isSubmitting

    fun onMessageChange(value: String) { message = value }
    fun onRatingChange(value: Int) { rating = value }

    fun submit(onSuccess: () -> Unit) {
        if (!canSubmit) return
        isSubmitting = true
        errorMessage = null
        viewModelScope.launch {
            try {
                repository.sendFeedback(message, rating)
                submitted = true
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = e.message ?: "Could not send feedback"
            } finally {
                isSubmitting = false
            }
        }
    }
}
```

The UI for this is in [chapter 19 §6](19-ui-with-api-data.md#6-form--post-example).

---

## 7. Step 6 — Wire it into a screen

The ViewModel alone does nothing. A screen observes `state`, calls `load()` once, and renders each branch. The complete screen is in [chapter 18](18-adding-a-new-screen.md), and the dropdown UI in [chapter 19](19-ui-with-api-data.md).

Minimal wiring:

```kotlin
val vm: StandardsViewModel = viewModel()
LaunchedEffect(Unit) { vm.load() }

when (val s = vm.state) {
    StandardsUiState.Loading     -> LoadingState("Loading standards…")
    is StandardsUiState.Error    -> ErrorState(s.message, onRetry = vm::retry)
    is StandardsUiState.Success  -> StandardDropdown(
        options = s.standards,
        selected = vm.selected,
        onSelect = vm::select
    )
}
```

Notice what the screen does **not** do: it never calls Retrofit, never parses JSON, never decides what “loading” means. That all lives below it.

---

## 8. Step 7 — Test the new API

### 1. Backend first

```bash
curl -s http://localhost:8000/meta/standards | jq
```

### 2. App logs

With the app running in debug:

```bash
adb logcat | grep -iE "okhttp|standards"
```

Look for:

```
--> GET http://.../meta/standards
<-- 200 OK
```

If you see `-->` but no `<--`, the request is hanging (network/firewall). If you see a 401, the token is missing/expired.

### 3. Failure paths to test manually

| Test | How | Expected UI |
|---|---|---|
| Happy path | Backend running | List appears |
| Empty list | Backend returns `{"standards":[]}` | Empty state, not a blank dropdown |
| Server error | Backend returns 500 with `{"message":"boom"}` | Error state shows “boom” + Retry |
| Offline | Stop backend | Timeout/connection error + Retry |
| Slow | Add a delay server-side | Spinner, no frozen UI |
| Expired token | Clear server session | 401 message; ideally global logout |

### 4. Automated test (optional)

Add MockWebServer to `app/build.gradle.kts`:

```kotlin
testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
```

Then test the repository without a real backend:

```kotlin
@Test
fun `parses standards`() = runTest {
    val server = MockWebServer()
    server.enqueue(MockResponse().setBody("""{"standards":["C++17","C++20"]}"""))
    // Point Retrofit at server.url("/") in a test-specific client.
    // Assert the repository returns listOf("C++17", "C++20").
    server.shutdown()
}
```

This requires making the base URL injectable (currently `RetrofitClient` is a hard-coded singleton). That refactor is a good follow-up (see [chapter 14](14-known-issues-and-roadmap.md#4-architecture--maintainability)).

---

## 9. New-API checklist

- [ ] Contract verified with `curl` (success + error cases).
- [ ] DTO added with `@SerializedName`, defaults and nullable optionals.
- [ ] Retrofit method returns `Response<T>` and uses a relative path.
- [ ] Repository wraps the call in `withContext(Dispatchers.IO)`.
- [ ] Non-2xx responses throw a readable message via `apiErrorMessage`.
- [ ] `SocketTimeoutException` is mapped to a friendly message.
- [ ] ViewModel guards duplicate calls and cancels on new loads.
- [ ] `CancellationException` is rethrown.
- [ ] Loading, success, empty and error states are all rendered.
- [ ] Retry works and does not stack requests.
- [ ] No token code added manually (the interceptor handles it).
- [ ] No network call in a composable body.
- [ ] Endpoint tested on a real device/emulator, not just curl.

---

## 10. Where to put things (quick reference)

| New thing | Location |
|---|---|
| DTOs for a new domain | `data/api/MetaModels.kt` (or a feature-named file) |
| New endpoint methods | `data/api/CodeApiService.kt`, or a new service interface if the domain is separate |
| Repository | `data/repository/MetaRepository.kt` |
| Shared error parsing | `data/api/ApiErrors.kt` |
| Screen state | `ui/screens/<feature>/<Feature>ViewModel.kt` |
| Screen UI | `ui/screens/<feature>/<Feature>Screen.kt` |
| Reusable UI | `ui/components/` |
| Navigation entry | `ui/screens/MainApp.kt` |

---

[← Previous: File-by-file code map](16-code-map.md) · [Index](../README.md) · [Next: Adding a new screen →](18-adding-a-new-screen.md)
