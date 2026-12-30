# Adding a new registration field (example: phone number)

This walks the full path a signup value travels, then lists every file to touch
on both sides for a `phone` field. **Phone is not implemented yet** — this is the
recipe.

> **How to read the code blocks below**
> - Every code block is **clean and copy-paste ready**: no line-number prefixes
>   and no `+` / `~` markers inside the code.
> - Changed/new lines are marked with normal language comments:
>   `# <-- ADD` / `# <-- CHANGE` (Python/SQL) or `// <-- ADD` / `// <-- CHANGE`
>   (Kotlin). These are valid comments, so the copied code still compiles/runs.
> - Line numbers are given in the headings/prose and in the checklist (§5); they
>   refer to the files **before** your edits. Line numbers drift once you add
>   lines — use them to find the spot, not as a permanent reference.

---

## 0. Current state (what fields exist now)

The app has more fields than when this guide was first written. Today:

| Layer | File / symbol | Fields today |
|---|---|---|
| SQLite `users` | `app/core/database.py` lines 30–43 | `id, name, email, password_salt, password_hash, created_at, analyze_count, optimize_count` |
| Backend request | `RegisterRequest` in `app/schemas/auth.py` lines 4–15 | `name, email, password, confirm_password` (alias `confirmPassword`) |
| Backend response user | `AuthUser` in `app/schemas/auth.py` lines 23–26 | `id, name, email` |
| Android request | `RegisterRequest` in `data/api/AuthModels.kt` lines 6–12 | `name, email, password, confirmPassword` |
| Android response user | `AuthUser` in `data/api/AuthModels.kt` lines 49–55 | `id, name, email, created_at` (createdAt) |
| Android stored session | `AuthStorage` keys lines 8–12 | `token, user_id, user_name, user_email, is_logged_in` |

Notes:
- `analyze_count` / `optimize_count` were added to `users` with the same
  `PRAGMA table_info` + `ALTER TABLE` pattern you will use for `phone` (lines
  99–109). Copy that pattern.
- Android `AuthUser.createdAt` is optional and **the backend `AuthUser` does not
  send `created_at` today** — so it stays `null`. That is existing behaviour, not
  something to fix while adding `phone`, but it shows why the response model must
  be updated too if the app should display a new field.
- `phone` does not exist anywhere yet. Old users will get `NULL` for it
  automatically (see §4).

---

## 1. The path today

```
SignupScreen.kt               lines 318–339 validateSignup, 341–356 signupUser
  └─ AuthRepository.register  lines 14–39
       └─ RegisterRequest     data/api/AuthModels.kt lines 6–12 (Gson → JSON)
            └─ POST /auth/register  CodeApiService.kt lines 17–20
                 └─ RegisterRequest   fyp_backend/app/schemas/auth.py lines 4–15
                      └─ register_user()  app/services/auth_service.py lines 106–140
                           └─ INSERT INTO users   app/core/database.py lines 32–43
                                └─ AuthResponse { message, token, user: AuthUser }
       └─ AuthStorage.saveAuthData(token, user)   data/local/AuthStorage.kt lines 20–29
  └─ onSignupSuccess()                                 → main app
```

The backend response is currently:

```json
{
  "message": "Registration successful",
  "token": "<session-token>",
  "user": { "id": 1, "name": "Tester", "email": "tester@example.com" }
}
```

Android's `AuthResponse.authData()` (lines 31–37) builds `AuthData(token, user)`
from that `token` + `user` pair.

Two contracts must match:

| Layer | Type | Field name on the wire |
|---|---|---|
| Android request | `RegisterRequest` in `AuthModels.kt` | `name`, `email`, `password`, `confirmPassword` |
| Backend request | `RegisterRequest` in `schemas/auth.py` | `name`, `email`, `password`, `confirm_password` **or** `confirmPassword` |

`confirmPassword` only works because Android annotates it and the backend accepts
both spellings via `AliasChoices`. A plain `phone` needs no alias on either side —
same name, no `@SerializedName`, no alias.

**The response matters too.** If you want the app to *show* the phone after
login/restart, it must come back in `AuthUser` (backend + Android) and be stored
in `AuthStorage`.

---

## 2. Backend changes (4 files + 4 test files)

### 2.1 `fyp_backend/app/core/database.py` — schema + migration

`initialize_database()` starts at line 27. The current `users` table block is
lines 30–43:

```python
            connection.execute(
                """
                CREATE TABLE IF NOT EXISTS users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    email TEXT NOT NULL UNIQUE,
                    password_salt TEXT NOT NULL,
                    password_hash TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    analyze_count INTEGER NOT NULL DEFAULT 0,
                    optimize_count INTEGER NOT NULL DEFAULT 0
                )
                """
            )
```

Change it to (line 40 needs a comma; new line adds nullable `phone`):

```python
            connection.execute(
                """
                CREATE TABLE IF NOT EXISTS users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    email TEXT NOT NULL UNIQUE,
                    password_salt TEXT NOT NULL,
                    password_hash TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    analyze_count INTEGER NOT NULL DEFAULT 0,
                    optimize_count INTEGER NOT NULL DEFAULT 0,
                    phone TEXT                              -- <-- ADD: nullable, old rows get NULL
                )
                """
            )
```

Existing databases do **not** get the column from `CREATE TABLE IF NOT EXISTS` —
it is a no-op, so the app would crash with `no such column: phone`. The existing
migration block is lines 99–109:

```python
            user_cols = {
                row["name"] for row in connection.execute("PRAGMA table_info(users)").fetchall()
            }
            if "analyze_count" not in user_cols:
                connection.execute(
                    "ALTER TABLE users ADD COLUMN analyze_count INTEGER NOT NULL DEFAULT 0"
                )
            if "optimize_count" not in user_cols:
                connection.execute(
                    "ALTER TABLE users ADD COLUMN optimize_count INTEGER NOT NULL DEFAULT 0"
                )
```

Add the `phone` migration right after line 109:

```python
            if "phone" not in user_cols:                        # <-- ADD
                connection.execute("ALTER TABLE users ADD COLUMN phone TEXT")
```

`initialize_database()` runs on startup via `app/main.py` lines 56–65:

```python
@app.on_event("startup")
def startup_event() -> None:
    """Create the database schema on process start.

    Problem solved: ensures tables exist before the first request. Why at
    startup (not lazily per-request): avoids repeated existence checks.

    :return: None.
    """
    initialize_database()
```

So the migration applies once at boot. No manual SQL needed. Old rows get
`phone = NULL`.

<details>
<summary>Complete current <code>initialize_database()</code> (lines 27–302) — reference</summary>

```python
def initialize_database() -> None:
    with _DB_LOCK:
        with get_db_connection() as connection:
            connection.execute(
                """
                CREATE TABLE IF NOT EXISTS users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    email TEXT NOT NULL UNIQUE,
                    password_salt TEXT NOT NULL,
                    password_hash TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    analyze_count INTEGER NOT NULL DEFAULT 0,
                    optimize_count INTEGER NOT NULL DEFAULT 0
                )
                """
            )
            connection.execute(
                """
                 CREATE TABLE IF NOT EXISTS sessions (
                     id INTEGER PRIMARY KEY AUTOINCREMENT,
                     user_id INTEGER NOT NULL,
                     token TEXT NOT NULL UNIQUE,
                     created_at TEXT NOT NULL,
                     expires_at TEXT NOT NULL,
                     FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
                 )
                 """
            )
            connection.execute(
                """
                 CREATE TABLE IF NOT EXISTS analysis_history (
                     id INTEGER PRIMARY KEY AUTOINCREMENT,
                     user_id INTEGER NOT NULL,
                     input_code TEXT NOT NULL,
                     commented_code TEXT NOT NULL,
                     explanation TEXT NOT NULL,
                     source TEXT,
                     created_at TEXT NOT NULL,
                     optimized_code TEXT,
                     optimization_verified INTEGER,
                     speedup REAL,
                     optimization_note TEXT,
                     FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
                 )
                 """
            )
            # Idempotent migration for existing database instances
            cols_cursor = connection.execute("PRAGMA table_info(analysis_history)").fetchall()
            existing_cols = {row["name"] for row in cols_cursor}
            if "optimized_code" not in existing_cols:
                connection.execute("ALTER TABLE analysis_history ADD COLUMN optimized_code TEXT")
            if "optimization_verified" not in existing_cols:
                connection.execute(
                    "ALTER TABLE analysis_history ADD COLUMN optimization_verified INTEGER"
                )
            if "speedup" not in existing_cols:
                connection.execute("ALTER TABLE analysis_history ADD COLUMN speedup REAL")
            if "optimization_note" not in existing_cols:
                connection.execute("ALTER TABLE analysis_history ADD COLUMN optimization_note TEXT")
            connection.execute(
                """
                 CREATE INDEX IF NOT EXISTS idx_analysis_history_user_id
                 ON analysis_history (user_id)
                 """
            )
            connection.execute(
                """
                 CREATE INDEX IF NOT EXISTS idx_analysis_history_created_at
                 ON analysis_history (created_at)
                 """
            )
            user_cols = {
                row["name"] for row in connection.execute("PRAGMA table_info(users)").fetchall()
            }
            if "analyze_count" not in user_cols:
                connection.execute(
                    "ALTER TABLE users ADD COLUMN analyze_count INTEGER NOT NULL DEFAULT 0"
                )
            if "optimize_count" not in user_cols:
                connection.execute(
                    "ALTER TABLE users ADD COLUMN optimize_count INTEGER NOT NULL DEFAULT 0"
                )
            connection.execute(
                """
                 CREATE TABLE IF NOT EXISTS code_shares (
                     id INTEGER PRIMARY KEY AUTOINCREMENT,
                     sender_id INTEGER NOT NULL,
                     recipient_id INTEGER NOT NULL,
                     title TEXT NOT NULL,
                     language TEXT NOT NULL DEFAULT 'cpp',
                     code TEXT NOT NULL,
                     note TEXT,
                     explanation TEXT,
                     commented_code TEXT,
                     created_at TEXT NOT NULL,
                     read_at TEXT,
                     deleted_by_sender INTEGER NOT NULL DEFAULT 0,
                     deleted_by_recipient INTEGER NOT NULL DEFAULT 0,
                     parent_share_id INTEGER REFERENCES code_shares (id) ON DELETE SET NULL,
                     returned_at TEXT,
                     FOREIGN KEY (sender_id) REFERENCES users (id) ON DELETE CASCADE,
                     FOREIGN KEY (recipient_id) REFERENCES users (id) ON DELETE CASCADE
                 )
                 """
            )
            # Idempotent migration: shares created before these columns existed
            # simply have no saved analysis, and the reader falls back to code.
            share_cols = {
                row["name"]
                for row in connection.execute("PRAGMA table_info(code_shares)").fetchall()
            }
            if "explanation" not in share_cols:
                connection.execute("ALTER TABLE code_shares ADD COLUMN explanation TEXT")
            if "commented_code" not in share_cols:
                connection.execute("ALTER TABLE code_shares ADD COLUMN commented_code TEXT")
            if "parent_share_id" not in share_cols:
                connection.execute("ALTER TABLE code_shares ADD COLUMN parent_share_id INTEGER")
            if "returned_at" not in share_cols:
                connection.execute("ALTER TABLE code_shares ADD COLUMN returned_at TEXT")
            connection.execute(
                """
                 CREATE INDEX IF NOT EXISTS idx_code_shares_recipient
                 ON code_shares (recipient_id, created_at)
                 """
            )
            connection.execute(
                """
                 CREATE INDEX IF NOT EXISTS idx_code_shares_parent
                 ON code_shares (parent_share_id)
                 """
            )
            connection.execute(
                """
                 CREATE INDEX IF NOT EXISTS idx_code_shares_sender
                 ON code_shares (sender_id, created_at)
                 """
            )
            connection.execute(
                """
                 CREATE TABLE IF NOT EXISTS code_share_updates (
                     id INTEGER PRIMARY KEY AUTOINCREMENT,
                     share_id INTEGER NOT NULL,
                     updated_by INTEGER NOT NULL,
                     code TEXT NOT NULL,
                     note TEXT,
                     created_at TEXT NOT NULL,
                     FOREIGN KEY (share_id) REFERENCES code_shares (id) ON DELETE CASCADE,
                     FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE CASCADE
                 )
                 """
            )
            connection.execute(
                """
                 CREATE INDEX IF NOT EXISTS idx_code_share_updates_share
                 ON code_share_updates (share_id, id DESC)
                 """
            )
            connection.execute(
                """
                 CREATE TABLE IF NOT EXISTS response_cache (
                     id INTEGER PRIMARY KEY AUTOINCREMENT,
                     endpoint TEXT NOT NULL,
                     code_hash TEXT NOT NULL,
                     response_json TEXT NOT NULL,
                     created_at TEXT NOT NULL,
                     UNIQUE (endpoint, code_hash)
                 )
                 """
            )
            connection.execute(
                """
                 CREATE TABLE IF NOT EXISTS quizzes (
                     id INTEGER PRIMARY KEY AUTOINCREMENT,
                     teacher_id INTEGER NOT NULL,
                     title TEXT NOT NULL,
                     description TEXT NOT NULL,
                     required_rules_json TEXT NOT NULL DEFAULT '[]',
                     allow_resubmit INTEGER NOT NULL DEFAULT 1,
                     created_at TEXT NOT NULL,
                     FOREIGN KEY (teacher_id) REFERENCES users (id) ON DELETE CASCADE
                 )
                 """
            )
            connection.execute(
                """
                 CREATE TABLE IF NOT EXISTS quiz_assignments (
                     quiz_id INTEGER NOT NULL,
                     student_id INTEGER NOT NULL,
                     assigned_at TEXT NOT NULL,
                     PRIMARY KEY (quiz_id, student_id),
                     FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE CASCADE,
                     FOREIGN KEY (student_id) REFERENCES users (id) ON DELETE CASCADE
                 )
                 """
            )
            connection.execute(
                """
                 CREATE TABLE IF NOT EXISTS quiz_submissions (
                     id INTEGER PRIMARY KEY AUTOINCREMENT,
                     quiz_id INTEGER NOT NULL,
                     student_id INTEGER NOT NULL,
                     file_name TEXT NOT NULL DEFAULT 'solution.cpp',
                     code TEXT NOT NULL,
                     compiles INTEGER NOT NULL,
                     compile_error TEXT,
                     rules_passed_json TEXT NOT NULL DEFAULT '[]',
                     rules_failed_json TEXT NOT NULL DEFAULT '[]',
                     rule_details_json TEXT NOT NULL DEFAULT '{}',
                     is_passing INTEGER NOT NULL,
                     attempt_count INTEGER NOT NULL DEFAULT 1,
                     submitted_at TEXT NOT NULL,
                     UNIQUE (quiz_id, student_id),
                     FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE CASCADE,
                     FOREIGN KEY (student_id) REFERENCES users (id) ON DELETE CASCADE
                 )
                 """
            )
            connection.execute(
                """
                 CREATE INDEX IF NOT EXISTS idx_quiz_assignments_student
                 ON quiz_assignments (student_id)
                 """
            )
            connection.execute(
                """
                 CREATE INDEX IF NOT EXISTS idx_quiz_submissions_quiz
                 ON quiz_submissions (quiz_id)
                 """
            )
            connection.execute(
                """
                 CREATE TABLE IF NOT EXISTS quiz_submission_history (
                     id INTEGER PRIMARY KEY AUTOINCREMENT,
                     quiz_id INTEGER NOT NULL,
                     student_id INTEGER NOT NULL,
                     attempt_number INTEGER NOT NULL,
                     file_name TEXT NOT NULL DEFAULT 'solution.cpp',
                     code TEXT NOT NULL,
                     compiles INTEGER NOT NULL,
                     compile_error TEXT,
                     rules_passed_json TEXT NOT NULL DEFAULT '[]',
                     rules_failed_json TEXT NOT NULL DEFAULT '[]',
                     is_passing INTEGER NOT NULL,
                     submitted_at TEXT NOT NULL,
                     FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE CASCADE,
                     FOREIGN KEY (student_id) REFERENCES users (id) ON DELETE CASCADE
                 )
                 """
            )
            connection.execute(
                """
                 CREATE INDEX IF NOT EXISTS idx_quiz_sub_history_lookup
                 ON quiz_submission_history (quiz_id, student_id, attempt_number DESC)
                 """
            )
            # Backfill existing latest submissions so they remain visible after future resubmits.
            connection.execute(
                """
                 INSERT INTO quiz_submission_history
                     (quiz_id, student_id, attempt_number, file_name, code, compiles, compile_error,
                      rules_passed_json, rules_failed_json, is_passing, submitted_at)
                 SELECT qs.quiz_id, qs.student_id, qs.attempt_count, qs.file_name, qs.code,
                        qs.compiles, qs.compile_error, qs.rules_passed_json, qs.rules_failed_json,
                        qs.is_passing, qs.submitted_at
                 FROM quiz_submissions qs
                 WHERE NOT EXISTS (
                     SELECT 1 FROM quiz_submission_history h
                     WHERE h.quiz_id = qs.quiz_id
                       AND h.student_id = qs.student_id
                       AND h.attempt_number = qs.attempt_count
                 )
                 """
            )
            connection.commit()

```

</details>

### 2.2 `fyp_backend/app/schemas/auth.py` — request + response

Complete current file (lines 1–40):

```python
from pydantic import AliasChoices, BaseModel, ConfigDict, Field


class RegisterRequest(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    name: str = Field(..., min_length=1, description="User name")
    email: str = Field(..., min_length=1, description="User email")
    password: str = Field(..., min_length=6, description="User password")
    confirm_password: str = Field(
        ...,
        min_length=6,
        description="Password confirmation",
        validation_alias=AliasChoices("confirm_password", "confirmPassword"),
    )


class LoginRequest(BaseModel):
    email: str = Field(..., min_length=1, description="User email")
    password: str = Field(..., min_length=1, description="User password")


class AuthUser(BaseModel):
    id: int
    name: str
    email: str


class AuthResponse(BaseModel):
    message: str
    token: str
    user: AuthUser


class TokenResponse(BaseModel):
    message: str


class SessionUserResponse(BaseModel):
    user: AuthUser
```

Changes (complete modified classes):

```python
class RegisterRequest(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    name: str = Field(..., min_length=1, description="User name")
    email: str = Field(..., min_length=1, description="User email")
    password: str = Field(..., min_length=6, description="User password")
    confirm_password: str = Field(
        ...,
        min_length=6,
        description="Password confirmation",
        validation_alias=AliasChoices("confirm_password", "confirmPassword"),
    )
    phone: str = Field(..., min_length=1, description="User phone number")  # <-- ADD (required)


class LoginRequest(BaseModel):
    email: str = Field(..., min_length=1, description="User email")
    password: str = Field(..., min_length=1, description="User password")


class AuthUser(BaseModel):
    id: int
    name: str
    email: str
    phone: str | None = None                     # <-- ADD optional: old rows serialize as null
```

Pitfall: making `phone` required (no default) breaks **every** existing register
call that omits it. That includes JSON callers (`tests/conftest.py`,
`tests/test_share.py`, `tests/test_quiz.py` → 422) and direct Python model
construction (`tests/test_analyze_history_optimization.py` lines 49–54 →
`ValidationError`). Either update all callers (see §2.4–2.5) or make it optional:
`phone: str | None = None` (and `phone: str = ""` if you prefer an empty string).
`AuthUser.phone` must be optional so old rows/tests still serialize.

### 2.3 `fyp_backend/app/services/auth_service.py` — write and read it

Complete current `_get_user_from_session()` (lines 71–96) with changes:

```python
def _get_user_from_session(token: str) -> AuthUser:
    with get_db_lock():
        with get_db_connection() as connection:
            session = connection.execute(
                """
                SELECT s.expires_at, u.id, u.name, u.email, u.phone   -- <-- CHANGE: add u.phone
                FROM sessions s
                JOIN users u ON u.id = s.user_id
                WHERE s.token = ?
                """,
                (token,),
            ).fetchone()

            if session is None:
                raise HTTPException(status_code=401, detail="Invalid session")

            if SESSION_TTL_HOURS > 0:
                expires_at = datetime.fromisoformat(session["expires_at"])
                if expires_at.tzinfo is None:
                    expires_at = expires_at.replace(tzinfo=UTC)
                if expires_at <= _utc_now():
                    connection.execute("DELETE FROM sessions WHERE token = ?", (token,))
                    connection.commit()
                    raise HTTPException(status_code=401, detail="Session expired")

            return AuthUser(id=int(session["id"]), name=session["name"], email=session["email"], phone=session["phone"])   # <-- CHANGE
```

Complete current `register_user()` (lines 106–140) with changes:

```python
def register_user(payload: RegisterRequest) -> AuthResponse:
    name = payload.name.strip()
    email = _normalize_email(payload.email)
    phone = (payload.phone or "").strip()          # <-- ADD: normalize (or payload.phone.strip() if required)

    if payload.password != payload.confirm_password:
        raise HTTPException(status_code=400, detail="Password and confirm password do not match")

    if not name:
        raise HTTPException(status_code=400, detail="Name is required")
    if not phone:                                     # <-- ADD only if required
        raise HTTPException(status_code=400, detail="Phone number is required")

    salt, password_hash = _create_password_record(payload.password)
    created_at = _utc_now().isoformat()

    with get_db_lock():
        with get_db_connection() as connection:
            existing_user = connection.execute(
                "SELECT id FROM users WHERE email = ?",
                (email,),
            ).fetchone()
            if existing_user is not None:
                raise HTTPException(status_code=409, detail="Email is already registered")
            existing_phone = connection.execute(      # <-- ADD only if phone must be unique
                "SELECT id FROM users WHERE phone = ?", (phone,)
            ).fetchone()
            if existing_phone is not None:
                raise HTTPException(status_code=409, detail="Phone number is already registered")

            cursor = connection.execute(
                """
                INSERT INTO users (name, email, phone, password_salt, password_hash, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                (name, email, phone, salt, password_hash, created_at),
            )
            user_id = int(cursor.lastrowid) if cursor.lastrowid is not None else 0
            token = _create_session(connection, user_id)
            connection.commit()

    user = AuthUser(id=user_id, name=name, email=email, phone=phone)   # <-- CHANGE
    return AuthResponse(message="Registration successful", token=token, user=user)
```

Complete current `login_user()` (lines 143–167) with changes:

```python
def login_user(payload: LoginRequest) -> AuthResponse:
    email = _normalize_email(payload.email)

    with get_db_lock():
        with get_db_connection() as connection:
            user = connection.execute(
                """
                SELECT id, name, email, phone, password_salt, password_hash
                FROM users
                WHERE email = ?
                """,
                (email,),
            ).fetchone()

            if user is None:
                raise HTTPException(status_code=401, detail="Invalid email or password")

            if not _verify_password(payload.password, user["password_salt"], user["password_hash"]):
                raise HTTPException(status_code=401, detail="Invalid email or password")

            token = _create_session(connection, int(user["id"]))
            connection.commit()

    auth_user = AuthUser(id=int(user["id"]), name=user["name"], email=user["email"], phone=user["phone"])
    return AuthResponse(message="Login successful", token=token, user=auth_user)
```

`require_user()` (lines 176–178) also uses `_get_user_from_session()`, so it gets
`phone` automatically. `fyp_backend/app/routers/auth.py` needs **no change** — it
just forwards the payload to `register_user()`:

```python
@router.post("/register", response_model=AuthResponse)
def register(payload: RegisterRequest) -> AuthResponse:
    return register_user(payload)
```

### 2.4 `fyp_backend/tests/conftest.py` — keep the fixture valid

Complete current `auth_headers` fixture (lines 41–61):

```python
@pytest.fixture
def auth_headers(client: TestClient) -> dict[str, str]:
    """Register a fresh user and return ``Authorization`` headers for requests.

    :param client: the test client fixture.
    :return: a dict with the ``Authorization: Bearer <token>`` header.
    """
    email = f"test_{uuid.uuid4().hex[:10]}@example.com"
    password = "password123"
    response = client.post(
        "/auth/register",
        json={
            "name": "Tester",
            "email": email,
            "phone": "03001234567",              # <-- ADD only if RegisterRequest.phone is required
            "password": password,
            "confirm_password": password,
        },
    )
    assert response.status_code == 200, response.text
    token = response.json()["token"]
    return {"Authorization": f"Bearer {token}"}
```

### 2.5 Other backend tests that register users

Only needed if `RegisterRequest.phone` is required (or unique). Use a unique
phone per call so tests do not collide with each other.

`tests/test_share.py` — `_register()` (lines 17–30), add after line 23:

```python
def _register(client: TestClient, name: str = "Tester") -> tuple[dict[str, str], int]:
    email = f"share_{uuid.uuid4().hex[:10]}@example.com"
    response = client.post(
        "/auth/register",
        json={
            "name": name,
            "email": email,
            "phone": f"03{uuid.uuid4().hex[:10]}",   # <-- ADD only if required
            "password": "password123",
            "confirm_password": "password123",
        },
    )
    assert response.status_code == 200, response.text
    body = response.json()
    return {"Authorization": f"Bearer {body['token']}"}, int(body["user"]["id"])
```

`tests/test_quiz.py` — `_register()` (lines 24–37), add after line 30:

```python
def _register(client: TestClient, name: str) -> tuple[dict[str, str], int]:
    email = f"{name.lower()}@example.com"
    resp = client.post(
        "/auth/register",
        json={
            "name": name,
            "email": email,
            "phone": f"03{uuid.uuid4().hex[:10]}",   # <-- ADD only if required
            "password": "password123",
            "confirm_password": "password123",
        },
    )
    assert resp.status_code == 200, resp.text
    data = resp.json()
    return {"Authorization": f"Bearer {data['token']}"}, int(data["user"]["id"])
```

`tests/test_analyze_history_optimization.py` — complete `auth_client` fixture
(lines 42–58); it builds `RegisterRequest` directly (not JSON), so add `phone`
inside the constructor (after line 51):

```python
@pytest.fixture
def auth_client() -> tuple[TestClient, dict[str, str], int]:
    """Provide a TestClient with an authenticated user and auth headers."""
    initialize_database()
    client = TestClient(app)

    unique_email = f"test_hist_{auth_service._utc_now().timestamp()}@example.com"
    payload = RegisterRequest(
        name="History User",
        email=unique_email,
        phone="03001234567",            # <-- ADD only if RegisterRequest.phone is required
        password="Password123!",
        confirm_password="Password123!",
    )
    auth_resp = auth_service.register_user(payload)
    headers = {"Authorization": f"Bearer {auth_resp.token}"}

    return client, headers, auth_resp.user.id
```

`tests/test_share.py` and `tests/test_quiz.py` also use fixed emails per helper
call; if `phone` is unique, the random suffix above keeps each call distinct.

Run the backend tests (backend venv):

```bash
cd /Volumes/Data/saffi/fyp_backend
.venv/bin/python -m pytest -q
```

---

## 3. Android changes (4 files, 2 optional)

### 3.1 `data/api/AuthModels.kt` — request + response

Current `RegisterRequest` (lines 6–12):

```kotlin
data class RegisterRequest(
    val name: String,
    val email: String,
    val password: String,
    @SerializedName("confirmPassword")
    val confirmPassword: String
)
```

Current `AuthUser` (lines 49–55):

```kotlin
data class AuthUser(
    val id: Int,
    val name: String,
    val email: String,
    @SerializedName("created_at")
    val createdAt: String? = null
)
```

With `phone` added — complete `RegisterRequest` (replace the current class):

```kotlin
data class RegisterRequest(
    val name: String,
    val email: String,
    val phone: String,                     // <-- ADD: JSON key is "phone" on both sides
    val password: String,
    @SerializedName("confirmPassword")
    val confirmPassword: String
)
```

With `phone` added — complete `AuthUser` (replace the current class):

```kotlin
data class AuthUser(
    val id: Int,
    val name: String,
    val email: String,
    val phone: String? = null,             // <-- ADD: nullable so old users deserialize null
    @SerializedName("created_at")
    val createdAt: String? = null
)
```

No `@SerializedName` on `phone`: the JSON key is simply `phone` on both sides.
`AuthResponse` (lines 24–42) and `AuthData` (lines 44–47) need no change — they
wrap `AuthUser`.

### 3.2 `data/repository/AuthRepository.kt` — pass it through

Complete current `register()` (lines 14–39) with changes:

```kotlin
    suspend fun register(
        name: String,
        email: String,
        phone: String,                       // <-- ADD
        password: String,
        confirmPassword: String
    ): Result<AuthData> = withContext(Dispatchers.IO) {
        try {
            val request = RegisterRequest(
                name = name,
                email = email,
                phone = phone,              // <-- ADD
                password = password,
                confirmPassword = confirmPassword
            )
            val response = RetrofitClient.api.register(request)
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

If the app should remember the phone locally (`getCurrentUserInfo()` and
`SettingsScreen` read from storage), update the complete current
`getCurrentUserInfo()` (lines 94–103):

```kotlin
    fun getCurrentUserInfo(): AuthUser? {
        val id = AuthStorage.getUserId()
        val name = AuthStorage.getUserName()
        val email = AuthStorage.getUserEmail()
        val phone = AuthStorage.getUserPhone()   // <-- ADD (optional)
        return if (id > 0 && name != null && email != null) {
            AuthUser(id = id, name = name, email = email, phone = phone)
        } else {
            null
        }
    }
```

### 3.3 `ui/screens/welcome/SignupScreen.kt` — the form

Four edits, all in this file. Line numbers are current file lines.

**a) Imports (lines 11–17)** — add Phone icon:

```kotlin
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone        // <-- ADD
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
```

**b) State (lines 40–47)** — add `phone`:

```kotlin
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }            // <-- ADD
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
```

**c) Text field after Email Field** — the Email field ends at line 152 and its
`Spacer` is line 154 (before `// Password Field` at line 156). Insert this
complete block after line 154:

```kotlin
            // Phone Field  // <-- ADD
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Phone Number") },
                leadingIcon = {
                    Icon(Icons.Default.Phone, contentDescription = "Phone")
                },
                modifier = Modifier
                    .fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))
```

**d) Both call sites** — do **not** miss either one. Confirm Password field's
`KeyboardActions.onDone` (current lines 209–228) with changes:

```kotlin
                keyboardActions = KeyboardActions(
                    onDone = {
                        val cleanName = name.trim()
                        val cleanEmail = email.trim()
                        val cleanPhone = phone.trim()                     // <-- ADD
                        errorMessage = validateSignup(cleanName, cleanEmail, cleanPhone, password, confirmPassword)
                        if (errorMessage.isEmpty() && !isLoading) {
                            isLoading = true
                            coroutineScope.launch {
                                signupUser(cleanName, cleanEmail, cleanPhone, password, confirmPassword, authRepository) { success, error ->
                                    if (success) {
                                        onSignupSuccess()
                                    } else {
                                        errorMessage = error
                                    }
                                    isLoading = false
                                }
                            }
                        }
                    }
                ),
```

Signup button (current lines 252–293) with changes:

```kotlin
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanEmail = email.trim()
                    val cleanPhone = phone.trim()                    // <-- ADD
                    errorMessage = validateSignup(cleanName, cleanEmail, cleanPhone, password, confirmPassword)
                    if (errorMessage.isEmpty()) {
                        isLoading = true
                        coroutineScope.launch {
                            signupUser(cleanName, cleanEmail, cleanPhone, password, confirmPassword, authRepository) { success, error ->
                                if (success) {
                                    onSignupSuccess()
                                } else {
                                    errorMessage = error
                                }
                                isLoading = false
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                shape = RoundedCornerShape(12.dp),
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        "Sign Up",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
```

**e) Complete helper functions** — `validateSignup()` (lines 318–339) with
changes:

```kotlin
private fun validateSignup(
    name: String,
    email: String,
    phone: String,                                          // <-- ADD
    password: String,
    confirmPassword: String
): String {
    return when {
        name.isEmpty() || email.isEmpty() || phone.isEmpty() || password.isEmpty() || confirmPassword.isEmpty() -> {
            "Please fill in all fields"
        }
        phone.length < 7 -> {                               // <-- ADD
            "Please enter a valid phone number"
        }
        password != confirmPassword -> {
            "Passwords do not match"
        }
        password.length < 6 -> {
            "Password must be at least 6 characters"
        }
        !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
            "Please enter a valid email address"
        }
        else -> ""
    }
}
```

Complete `signupUser()` (lines 341–356) with changes:

```kotlin
private suspend fun signupUser(
    name: String,
    email: String,
    phone: String,                                        // <-- ADD
    password: String,
    confirmPassword: String,
    authRepository: AuthRepository,
    onResult: (success: Boolean, error: String) -> Unit
) {
    val result = authRepository.register(name, email, phone, password, confirmPassword)
    result.onSuccess {
        onResult(true, "")
    }
    result.onFailure { error ->
        onResult(false, error.message ?: "Registration failed. Please try again.")
    }
}
```

<details>
<summary>Complete current <code>SignupScreen.kt</code> (lines 1–356) — reference</summary>

```kotlin
package com.secure.codereviewer.ui.screens.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.secure.codereviewer.data.repository.AuthRepository
import kotlinx.coroutines.launch

@Composable
fun SignupScreen(
    onSignupSuccess: () -> Unit,
    onLoginClick: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    
    val coroutineScope = rememberCoroutineScope()
    val authRepository = remember { AuthRepository() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Logo Section
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                Color.Transparent
                            )
                        ),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.size(70.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    shape = CircleShape
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Code,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = "Create Account",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Join us for advanced code analysis",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Name Field
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Full Name") },
                leadingIcon = {
                    Icon(Icons.Default.Person, contentDescription = "Name")
                },
                modifier = Modifier
                    .fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Email Field
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                leadingIcon = {
                    Icon(Icons.Default.Email, contentDescription = "Email")
                },
                modifier = Modifier
                    .fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Password Field
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                leadingIcon = {
                    Icon(Icons.Default.Lock, contentDescription = "Password")
                },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Confirm Password Field
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                label = { Text("Confirm Password") },
                leadingIcon = {
                    Icon(Icons.Default.Lock, contentDescription = "Confirm Password")
                },
                trailingIcon = {
                    IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                        Icon(
                            if (showConfirmPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        val cleanName = name.trim()
                        val cleanEmail = email.trim()
                        errorMessage = validateSignup(cleanName, cleanEmail, password, confirmPassword)
                        if (errorMessage.isEmpty() && !isLoading) {
                            isLoading = true
                            coroutineScope.launch {
                                signupUser(cleanName, cleanEmail, password, confirmPassword, authRepository) { success, error ->
                                    if (success) {
                                        onSignupSuccess()
                                    } else {
                                        errorMessage = error
                                    }
                                    isLoading = false
                                }
                            }
                        }
                    }
                ),
                shape = RoundedCornerShape(12.dp)
            )

            // Error Message
            if (errorMessage.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Signup Button
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanEmail = email.trim()
                    errorMessage = validateSignup(cleanName, cleanEmail, password, confirmPassword)
                    if (errorMessage.isEmpty()) {
                        isLoading = true
                        coroutineScope.launch {
                            signupUser(cleanName, cleanEmail, password, confirmPassword, authRepository) { success, error ->
                                if (success) {
                                    onSignupSuccess()
                                } else {
                                    errorMessage = error
                                }
                                isLoading = false
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                shape = RoundedCornerShape(12.dp),
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        "Sign Up",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Login Link
            Row(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Already have an account? ",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onLoginClick) {
                    Text(
                        text = "Login",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private fun validateSignup(
    name: String,
    email: String,
    password: String,
    confirmPassword: String
): String {
    return when {
        name.isEmpty() || email.isEmpty() || password.isEmpty() || confirmPassword.isEmpty() -> {
            "Please fill in all fields"
        }
        password != confirmPassword -> {
            "Passwords do not match"
        }
        password.length < 6 -> {
            "Password must be at least 6 characters"
        }
        !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
            "Please enter a valid email address"
        }
        else -> ""
    }
}

private suspend fun signupUser(
    name: String,
    email: String,
    password: String,
    confirmPassword: String,
    authRepository: AuthRepository,
    onResult: (success: Boolean, error: String) -> Unit
) {
    val result = authRepository.register(name, email, password, confirmPassword)
    result.onSuccess {
        onResult(true, "")
    }
    result.onFailure { error ->
        onResult(false, error.message ?: "Registration failed. Please try again.")
    }
}
```

</details>

### 3.4 `data/local/AuthStorage.kt` — only if it must survive restart

Complete modified `AuthStorage` class (current lines 6–62, additions marked):

```kotlin
object AuthStorage {
    private const val PREF_NAME = "auth_prefs"
    private const val KEY_TOKEN = "token"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_USER_NAME = "user_name"
    private const val KEY_USER_EMAIL = "user_email"
    private const val KEY_USER_PHONE = "user_phone"          // <-- ADD
    private const val KEY_IS_LOGGED_IN = "is_logged_in"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    fun saveAuthData(token: String, user: com.secure.codereviewer.data.api.AuthUser) {
        prefs.edit().apply {
            putString(KEY_TOKEN, token)
            putInt(KEY_USER_ID, user.id)
            putString(KEY_USER_NAME, user.name)
            putString(KEY_USER_EMAIL, user.email)
            putString(KEY_USER_PHONE, user.phone)            // <-- ADD
            putBoolean(KEY_IS_LOGGED_IN, true)
            apply()
        }
    }

    fun getToken(): String? {
        return prefs.getString(KEY_TOKEN, null)
    }

    fun getUserId(): Int {
        return prefs.getInt(KEY_USER_ID, -1)
    }

    fun getUserName(): String? {
        return prefs.getString(KEY_USER_NAME, null)
    }

    fun getUserEmail(): String? {
        return prefs.getString(KEY_USER_EMAIL, null)
    }

    fun getUserPhone(): String? {                          // <-- ADD
        return prefs.getString(KEY_USER_PHONE, null)
    }

    fun isLoggedIn(): Boolean {
        return prefs.getBoolean(KEY_IS_LOGGED_IN, false)
    }

    fun logout() {
        prefs.edit().apply {
            clear()
            apply()
        }
    }

    fun getAuthHeader(): String? {
        val token = getToken()
        return if (token != null) "Bearer $token" else null
    }
}
```

Skip this if the phone is write-only (stored server-side, never displayed).
`logout()` calls `clear()`, so it removes the phone too — no extra edit.

### 3.5 Optional: `ui/screens/settings/SettingsScreen.kt`

Complete current `SettingsProfileHeader()` (lines 190–234) with changes:

```kotlin
@Composable
private fun SettingsProfileHeader() {
    val userName = AuthStorage.getUserName() ?: "User"
    val userEmail = AuthStorage.getUserEmail() ?: "user@example.com"
    val userPhone = AuthStorage.getUserPhone() ?: "Not set"   // <-- ADD

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(60.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                shape = CircleShape
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    userName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    userEmail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(                                         // <-- ADD
                    userPhone,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
```

No new imports needed — it reuses `Text`.

### 3.6 What does NOT change

- `data/api/CodeApiService.kt` lines 17–20 — `register(@Body RegisterRequest)`
  already sends whatever the model holds.
- `AuthResponse`, `AuthData` — they wrap `AuthUser`, so a new optional field flows
  through automatically.
- Anything about history/analyze/shares/quizzes — unrelated.

Build check:

```bash
cd /Volumes/Data/saffi/codeReviewer
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest
```

---

## 4. Old users without a phone number

- **Database:** the migration adds a nullable column; every existing row gets
  `phone = NULL`. Do not backfill fake numbers.
- **Login / `/auth/me`:** works. `AuthUser.phone: str | None = None` serializes
  old users as `"phone": null`; Android `AuthUser.phone: String? = null` handles
  null. Old users are **not** blocked.
- **Registration:** old *accounts* are unaffected. Old *clients/tests* that post
  without `phone` get 422 only if you make `phone` required — update them or use a
  default.
- **Uniqueness:** SQLite `UNIQUE` allows multiple `NULL`s, so old users do not
  collide on a duplicate-phone check. A NULL phone check must not treat NULL as a
  duplicate (`WHERE phone = ?` with a non-empty normalized phone is fine).
- **Display:** `AuthStorage.getUserPhone()` returns null for old users; Settings
  shows `"Not set"` (or hide the row). An old user who later wants to add a phone
  needs a separate profile-update endpoint — not part of this guide.

---

## 5. Quick checklist (current line numbers)

| # | File | Current lines | Change |
|---|---|---|---|
| 1 | backend `app/core/database.py` | 30–43, 99–109 | add `phone TEXT` + `ALTER TABLE` migration |
| 2 | backend `app/schemas/auth.py` | 4–15, 23–26 | `RegisterRequest.phone`, `AuthUser.phone` |
| 3 | backend `app/services/auth_service.py` | 71–96, 106–140, 143–167 | insert in `register_user`; select in `_get_user_from_session` + `login_user` |
| 4 | backend tests: `tests/conftest.py` 41–61; `tests/test_share.py` 17–30; `tests/test_quiz.py` 24–37; `tests/test_analyze_history_optimization.py` 42–58 | see §2.4–2.5 | add `phone` to every register call only if required |
| 5 | Android `data/api/AuthModels.kt` | 6–12, 49–55 | `RegisterRequest.phone`, `AuthUser.phone` |
| 6 | Android `data/repository/AuthRepository.kt` | 14–39, 94–103 | `register(phone = ...)`, optional `getCurrentUserInfo()` |
| 7 | Android `SignupScreen.kt` | imports 11–17; state 40–47; field after 154; call sites 209–228 & 252–293; helpers 318–339 & 341–356 | state, field, `validateSignup`, `signupUser`, both call sites |
| 8 | Android `data/local/AuthStorage.kt` | 6–62 | optional: `user_phone`, `getUserPhone()` |
| 9 | Android `SettingsScreen.kt` | 190–234 | optional: display phone |

## 6. Order that avoids broken states

1. Backend schema + migration + service + conftest, run
   `.venv/bin/python -m pytest -q`.
2. Restart the backend and confirm the column exists:
   `sqlite3 app.db "PRAGMA table_info(users);"`
3. Android models + repository + screen, run the Gradle build.
4. Register a new account and confirm `/auth/me` returns `phone`.
5. Log in with an old account and confirm it still works with `"phone": null`.

## 7. Two things that bite

- **Required field on the backend = breaking change.** Every existing client and
  test that omits `phone` breaks: JSON callers get 422, and direct
  `RegisterRequest(...)` construction in `tests/test_analyze_history_optimization.py`
  raises `ValidationError`. Make it optional with a default, or update every
  caller in the same commit (see §2.4–2.5).
- **`CREATE TABLE IF NOT EXISTS` never alters an existing table.** Without the
  `PRAGMA table_info` + `ALTER TABLE` block, it works on a fresh machine and fails
  on the developer's existing `app.db` — the classic "works on my machine".
