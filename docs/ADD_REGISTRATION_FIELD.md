# Adding a new registration field (example: phone number)

This walks the full path a signup value travels, then lists every file to touch
on both sides for a `phone` field.

## 1. The path today

```
SignupScreen.kt            (Compose state + validateSignup)
  └─ AuthRepository.register(name, email, password, confirmPassword)
       └─ RegisterRequest          data/api/AuthModels.kt   (Gson → JSON)
            └─ POST /auth/register (CodeApiService.kt)
                 └─ RegisterRequest    fyp_backend/app/schemas/auth.py (Pydantic)
                      └─ register_user()  app/services/auth_service.py
                           └─ INSERT INTO users   app/core/database.py (schema)
                                └─ AuthResponse { token, user: AuthUser }
       └─ AuthStorage.saveAuthData(token, user)   data/local/AuthStorage.kt
  └─ onSignupSuccess()                                  → main app
```

Two contracts must match:

| Layer | Type | Field name on the wire |
|---|---|---|
| Android request | `RegisterRequest` in `AuthModels.kt` | `name`, `email`, `password`, `confirmPassword` |
| Backend request | `RegisterRequest` in `schemas/auth.py` | `name`, `email`, `password`, `confirm_password` **or** `confirmPassword` |

`confirmPassword` only works because Android annotates it and the backend accepts
both spellings via `AliasChoices`. A plain `phone` needs no alias on either side —
same name, no `@SerializedName`, no alias.

**The response matters too.** If you want the app to *show* the phone after
login/restart, it must come back in `AuthUser` and be stored in `AuthStorage`.

---

## 2. Backend changes (4 files + 1 test file)

### 2.1 `fyp_backend/app/core/database.py` — schema + migration

New installs get the column from `CREATE TABLE`. Existing databases do **not** —
`CREATE TABLE IF NOT EXISTS` is a no-op, so the app would crash with
"no such column: phone". Add the column to the `users` table and an idempotent
`ALTER TABLE` next to the existing `analysis_history` migrations:

```python
CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL,
    email TEXT NOT NULL UNIQUE,
    phone TEXT,
    password_salt TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    created_at TEXT NOT NULL
)
```

```python
# Idempotent migration for existing database instances
user_cols = {row["name"] for row in connection.execute("PRAGMA table_info(users)").fetchall()}
if "phone" not in user_cols:
    connection.execute("ALTER TABLE users ADD COLUMN phone TEXT")
```

`initialize_database()` runs on startup (`app/main.py`), so the migration applies
once at boot. No manual SQL needed.

### 2.2 `fyp_backend/app/schemas/auth.py` — request + response

```python
class RegisterRequest(BaseModel):
    ...
    phone: str = Field(..., min_length=1, description="User phone number")
```

Add it to the response model as optional so old rows/tests still serialize:

```python
class AuthUser(BaseModel):
    id: int
    name: str
    email: str
    phone: str | None = None
```

Pitfall: making `phone` required (no default) breaks **every** existing register
call that omits it — including `tests/conftest.py` — with a 422. Either update all
callers (see 2.6) or give it a default (`phone: str = ""`).

### 2.3 `fyp_backend/app/services/auth_service.py` — write and read it

`register_user()` — normalize, optionally check duplicates, insert, return:

```python
phone = payload.phone.strip()
if not phone:
    raise HTTPException(status_code=400, detail="Phone number is required")

cursor = connection.execute(
    """
    INSERT INTO users (name, email, phone, password_salt, password_hash, created_at)
    VALUES (?, ?, ?, ?, ?, ?)
    """,
    (name, email, phone, salt, password_hash, created_at),
)
...
user = AuthUser(id=user_id, name=name, email=email, phone=phone)
```

`_get_user_from_session()` — select and map it, or `/auth/me` loses the field:

```python
SELECT s.expires_at, u.id, u.name, u.email, u.phone
...
return AuthUser(id=int(session["id"]), name=session["name"],
                email=session["email"], phone=session["phone"])
```

`login_user()` — same two edits (SELECT column, pass to `AuthUser`).

If phone must be unique, mirror the email check:

```python
existing_phone = connection.execute(
    "SELECT id FROM users WHERE phone = ?", (phone,)
).fetchone()
if existing_phone is not None:
    raise HTTPException(status_code=409, detail="Phone number is already registered")
```

`fyp_backend/app/routers/auth.py` needs **no change** — it just forwards the
payload to `register_user()`.

### 2.4 `fyp_backend/tests/conftest.py` — keep the fixture valid

If `phone` is required, add it to the fixture that registers every test user:

```python
json={
    "name": "Tester",
    "email": email,
    "phone": "03001234567",
    "password": password,
    "confirm_password": password,
},
```

Run the backend tests:

```bash
cd /Volumes/Data/saffi/fyp_backend
pytest -q
```

---

## 3. Android changes (4 files, 1 optional)

### 3.1 `data/api/AuthModels.kt` — request + response

```kotlin
data class RegisterRequest(
    val name: String,
    val email: String,
    val phone: String,
    val password: String,
    @SerializedName("confirmPassword")
    val confirmPassword: String
)

data class AuthUser(
    val id: Int,
    val name: String,
    val email: String,
    val phone: String? = null,
    @SerializedName("created_at")
    val createdAt: String? = null
)
```

No `@SerializedName` on `phone`: the JSON key is simply `phone` on both sides.

### 3.2 `data/repository/AuthRepository.kt` — pass it through

```kotlin
suspend fun register(
    name: String,
    email: String,
    phone: String,
    password: String,
    confirmPassword: String
): Result<AuthData> = withContext(Dispatchers.IO) {
    ...
    val request = RegisterRequest(
        name = name,
        email = email,
        phone = phone,
        password = password,
        confirmPassword = confirmPassword
    )
```

If the app should remember the phone locally (`getCurrentUserInfo()` and
`SettingsScreen` read from storage), add it there too:

```kotlin
AuthUser(id = id, name = name, email = email, phone = AuthStorage.getUserPhone())
```

### 3.3 `ui/screens/welcome/SignupScreen.kt` — the form

Four edits, all in this file:

1. State:
```kotlin
var phone by remember { mutableStateOf("") }
```

2. A text field after Email (import `Icons.Default.Phone`):
```kotlin
OutlinedTextField(
    value = phone,
    onValueChange = { phone = it },
    label = { Text("Phone Number") },
    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = "Phone") },
    modifier = Modifier.fillMaxWidth(),
    singleLine = true,
    keyboardOptions = KeyboardOptions(
        keyboardType = KeyboardType.Phone,
        imeAction = ImeAction.Next
    ),
    shape = RoundedCornerShape(12.dp)
)
```

3. Validation — extend the private helper and both call sites:
```kotlin
private fun validateSignup(
    name: String,
    email: String,
    phone: String,
    password: String,
    confirmPassword: String
): String {
    return when {
        name.isEmpty() || email.isEmpty() || phone.isEmpty() ||
            password.isEmpty() || confirmPassword.isEmpty() -> "Please fill in all fields"
        ...
        phone.length < 7 -> "Please enter a valid phone number"
        ...
    }
}
```

4. `signupUser(...)` — add the parameter and forward it:
```kotlin
private suspend fun signupUser(
    name: String, email: String, phone: String,
    password: String, confirmPassword: String,
    authRepository: AuthRepository,
    onResult: (success: Boolean, error: String) -> Unit
) {
    val result = authRepository.register(name, email, phone, password, confirmPassword)
    ...
}
```

Do not forget **both** call sites of `validateSignup` / `signupUser`: the Button
`onClick` (line ~253) and the Confirm Password field's `KeyboardActions.onDone`
(line ~210). Miss one and "Sign Up" works but the keyboard "Done" path sends an
empty phone.

### 3.4 `data/local/AuthStorage.kt` — only if it must survive restart

`saveAuthData` already receives the whole `AuthUser`, so store it:

```kotlin
private const val KEY_USER_PHONE = "user_phone"

fun saveAuthData(token: String, user: com.secure.codereviewer.data.api.AuthUser) {
    prefs.edit().apply {
        ...
        putString(KEY_USER_PHONE, user.phone)
        apply()
    }
}

fun getUserPhone(): String? = prefs.getString(KEY_USER_PHONE, null)
```

Skip this if the phone is write-only (stored server-side, never displayed).

### 3.5 Optional: `ui/screens/settings/SettingsScreen.kt`

It shows `AuthStorage.getUserName()` / `getUserEmail()`. Add a row for
`getUserPhone()` only if the profile should display it.

### 3.6 What does NOT change

- `data/api/CodeApiService.kt` — `register(@Body RegisterRequest)` already sends
  whatever the model holds.
- `AuthResponse`, `AuthData` — they wrap `AuthUser`, so a new optional field flows
  through automatically.
- Anything about history/analyze — unrelated.

Build check:

```bash
cd /Volumes/Data/saffi/codeReviewer
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest
```

---

## 4. Quick checklist

| # | File | Change |
|---|---|---|
| 1 | backend `app/core/database.py` | add `phone` column + `ALTER TABLE` migration |
| 2 | backend `app/schemas/auth.py` | `RegisterRequest.phone`, `AuthUser.phone` |
| 3 | backend `app/services/auth_service.py` | insert in `register_user`, select in `_get_user_from_session` + `login_user` |
| 4 | backend `tests/conftest.py` | add `phone` to the register fixture |
| 5 | Android `data/api/AuthModels.kt` | `RegisterRequest.phone`, `AuthUser.phone` |
| 6 | Android `data/repository/AuthRepository.kt` | `register(phone = ...)`, optional `getCurrentUserInfo()` |
| 7 | Android `SignupScreen.kt` | state, field, `validateSignup`, `signupUser`, both call sites |
| 8 | Android `data/local/AuthStorage.kt` | optional: save/get `user_phone` |
| 9 | Android `SettingsScreen.kt` | optional: display it |

## 5. Order that avoids broken states

1. Backend schema + migration + service + conftest, run `pytest -q`.
2. Restart the backend and confirm the column exists:
   `sqlite3 app.db "PRAGMA table_info(users);"`
3. Android models + repository + screen, run the Gradle build.
4. Register a new account and confirm `/auth/me` returns `phone`.

## 6. Two things that bite

- **Required field on the backend = breaking change.** Every existing client and
  test that posts without `phone` gets a 422. Make it optional with a default, or
  update every caller in the same commit.
- **`CREATE TABLE IF NOT EXISTS` never alters an existing table.** Without the
  `PRAGMA table_info` + `ALTER TABLE` block, it works on a fresh machine and fails
  on the developer's existing `app.db` — the classic "works on my machine".
