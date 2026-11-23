# 08 — Authentication

[← Previous: Data & networking](07-data-and-networking.md) · [Index](../README.md) · [Next: History & offline cache →](09-history-and-offline-cache.md)

CppLens uses **token authentication**: the server checks email/password once and returns an opaque session token; every later request carries `Authorization: Bearer <token>`. The client stores the token and user details locally so the user stays logged in across launches.

---

## 1. The three files involved

| File | Role |
|---|---|
| `ui/screens/welcome/LoginScreen.kt`, `SignupScreen.kt` | Collect input, validate, show errors |
| `data/repository/AuthRepository.kt` | Call the API, interpret the response, save/clear the session |
| `data/local/AuthStorage.kt` | Read/write `SharedPreferences` |

Plus `RetrofitClient`’s auth interceptor, which attaches the token to every request, and `MainActivity`, which initialises the storage singleton.

---

## 2. Signup

```mermaid
sequenceDiagram
    participant U as User
    participant S as SignupScreen
    participant R as AuthRepository
    participant API as Backend
    participant P as AuthStorage

    U->>S: name, email, password ×2
    S->>S: validateSignup()
    alt invalid
        S-->>U: inline error
    else valid
        S->>S: isLoading = true
        S->>R: register(name, email, password, confirm)
        R->>API: POST /auth/register
        API-->>R: AuthResponse
        alt success
            R->>P: saveAuthData(token, user)
            R-->>S: Result.success(AuthData)
            S->>S: onSignupSuccess() → Dashboard
        else failure
            R-->>S: Result.failure(message)
            S-->>U: error box
        end
    end
```

### Client-side validation (`validateSignup`)

| Check | Error |
|---|---|
| all fields non-empty | “Please fill in all fields” |
| passwords match | “Passwords do not match” |
| length ≥ 6 | “Password must be at least 6 characters” |
| `Patterns.EMAIL_ADDRESS` matches | “Please enter a valid email address” |

This is convenience only. The server is the source of truth and its message is displayed verbatim.

### Request

```json
{
  "name": "Jane Doe",
  "email": "jane@example.com",
  "password": "secret1",
  "confirmPassword": "secret1"
}
```

Note the camelCase `confirmPassword` — it differs from the rest of the snake_case API and is mapped with `@SerializedName("confirmPassword")`.

---

## 3. Login

```
email + password → validation (non-empty) → POST /auth/login
                → success: save token/user → Dashboard
                → failure: show server message
```

The keyboard “Done” action on the password field triggers the same code path as the button. `isLoading` disables the button and shows a spinner to prevent double submission.

Login request:

```json
{ "email": "jane@example.com", "password": "secret1" }
```

The client sends the password in plaintext **inside the HTTP body**. With `http://` this is visible on the network. On a trusted LAN for development that is acceptable; for anything real, use HTTPS (see §7).

---

## 4. Response normalisation

`AuthResponse` accepts two backend shapes:

```kotlin
data class AuthResponse(
    val success: Boolean? = null,
    val message: String,
    val data: AuthData? = null,    // nested shape
    val token: String? = null,     // flat shape
    val user: AuthUser? = null     // flat shape
) {
    fun authData(): AuthData? =
        data ?: if (!token.isNullOrBlank() && user != null) AuthData(token, user) else null

    fun isSuccessfulAuth(): Boolean = success != false && authData() != null
}
```

`isSuccessfulAuth()` requires:

1. `success != false` (some endpoints omit the flag entirely → treated as success),
2. non-null token + user (from either shape).

`AuthUser`:

```kotlin
data class AuthUser(
    val id: Int,
    val name: String,
    val email: String,
    @SerializedName("created_at") val createdAt: String? = null
)
```

---

## 5. Local storage

**File:** `data/local/AuthStorage.kt`

`object AuthStorage` is initialised once in `MainActivity`:

```kotlin
fun init(context: Context) {
    prefs = context.getSharedPreferences("auth_prefs", Context.MODE_PRIVATE)
}
```

Keys stored in `auth_prefs`:

| Key | Type | Value |
|---|---|---|
| `token` | String | Session token |
| `user_id` | Int | Server user id |
| `user_name` | String | Display name |
| `user_email` | String | Email |
| `is_logged_in` | Boolean | Fast startup check |

API:

```kotlin
saveAuthData(token, user)   // writes all keys with apply()
getToken() / getAuthHeader() // "Bearer <token>" or null
getUserId() / getUserName() / getUserEmail()
isLoggedIn()
logout()                    // clear()
```

### Why `apply()`?

`apply()` writes asynchronously and returns immediately; `commit()` blocks until the disk write finishes. For auth data, `apply()` is the usual choice — but note that Android waits for pending `apply()` writes when the app is paused/stopped, so it must not be used for very large blobs. The history cache was moved out of this file for exactly that reason ([chapter 09](09-history-and-offline-cache.md)).

### `isLoggedIn()` is only a flag

It does not prove the token is still valid. If the session expires server-side, the app still opens the Dashboard; the first protected request (history, analyze) returns 401 and the user sees an error. There is no automatic logout/redirect.

---

## 6. The auth interceptor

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
        } else chain.proceed(chain.request())
    }
}
```

- Runs for **every** request, including `/auth/login` and `/auth/register` (where the header is ignored by the server).
- Reading `SharedPreferences` here is a synchronous disk read the first time, then an in-memory lookup — it runs on OkHttp’s background thread, so it does not block the UI.
- Logging redacts the header, so `Authorization` never appears in logcat.

---

## 7. Logout

```kotlin
suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
    try {
        if (AuthStorage.getAuthHeader() != null) RetrofitClient.api.logout()
        AuthStorage.logout()
        HistoryStorage.clearHistoryCache()
        Result.success(Unit)
    } catch (e: Exception) {
        AuthStorage.logout()                 // local logout always succeeds
        HistoryStorage.clearHistoryCache()
        Result.failure(e)
    }
}
```

Design choices:

- **Local logout is unconditional.** Even if the server is unreachable, the token and cache are wiped.
- The server call is best-effort; its failure is ignored by the settings screen (which navigates away regardless).
- The history cache is cleared so the next user does not see the previous user’s analyses.

`MainApp` then also calls `AuthStorage.logout()` again in `onLogout` — redundant but harmless — and switches to Welcome.

---

## 8. Security review (important)

Authentication works, but the storage is **development-grade**. In order of risk:

| Risk | Current state | Why it matters | Suggested fix |
|---|---|---|---|
| Token in plaintext prefs | `SharedPreferences` | Any process with root/backup access can read it | `EncryptedSharedPreferences` or encrypt with a Keystore key |
| Token included in cloud backup | `allowBackup=true`, no exclusion rules | Token can leak to Google backup | Exclude `auth_prefs` in `data_extraction_rules.xml` / `backup_rules.xml` |
| Cleartext HTTP | `usesCleartextTraffic=true`, `http://` URL | Password, token and source code can be sniffed | Use HTTPS in production; restrict cleartext to debug via a network security config |
| Password logged in debug | OkHttp `BODY` logging | Credentials in logcat | Log at `BASIC` or add a body-redacting interceptor |
| No token expiry handling | `isLoggedIn` boolean | Stale sessions look valid | Validate `/auth/me` at startup; on 401 clear and redirect |
| No refresh tokens | none | Long sessions die abruptly | Add refresh flow or re-login prompt |
| Weak client password rule (6 chars) | client-side only | Encourages weak passwords | Enforce server-side; consider zxcvbn-style checks |
| Docs mismatch | `docs/AUTH.md` recommends encrypted storage | Future maintainers may assume it is done | Update docs or implement it |

None of these are unusual for a prototype, but they should be resolved before any public release.

### A safer storage sketch

```kotlin
// Requires androidx.security:security-crypto (or a DataStore + Keystore wrapper)
val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
val securePrefs = EncryptedSharedPreferences.create(
    context, "auth_prefs_encrypted", masterKey,
    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
)
```

Because `androidx.security-crypto` is effectively unmaintained, many teams now encrypt a token with a Keystore-held AES key and store the ciphertext in DataStore. Either is a clear improvement.

### Startup validation sketch

```kotlin
// In the splash effect, instead of trusting the boolean:
if (AuthStorage.isLoggedIn()) {
    val valid = authRepository.getCurrentUser().isSuccess
    currentScreen = if (valid) Screen.Dashboard else Screen.Welcome.also { AuthStorage.logout() }
}
```

`getCurrentUser()` already exists in `AuthRepository`; it is simply not called.

---

## 9. What a beginner should take away

1. Login is a normal HTTP call; the only magic is storing the returned token.
2. An **interceptor** is the cleanest way to attach a token everywhere.
3. `Response<T>` lets you read server error messages instead of guessing.
4. `SharedPreferences` is fine for tiny values, but **not secure by itself**.
5. “Logged in” is a local flag until proven otherwise by the server.

---

[← Previous: Data & networking](07-data-and-networking.md) · [Index](../README.md) · [Next: History & offline cache →](09-history-and-offline-cache.md)
