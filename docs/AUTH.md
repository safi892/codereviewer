# Auth and Database

## SQLite schema

```sql
CREATE TABLE users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL,
    email TEXT NOT NULL UNIQUE,
    password_salt TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    created_at TEXT NOT NULL,
    analyze_count INTEGER NOT NULL DEFAULT 0,
    optimize_count INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE sessions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    token TEXT NOT NULL UNIQUE,
    created_at TEXT NOT NULL,
    expires_at TEXT NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
```

## What is stored

- `users` stores account data
- `password_salt` and `password_hash` protect passwords
- `sessions` stores login tokens

## What Android stores today

Android stores no database copy on the device. `data/local/AuthStorage.kt` uses plain `SharedPreferences` (`auth_prefs`) with these keys:

| Key | Type | Value |
|---|---|---|
| `token` | String | Session token |
| `user_id` | Int | Server user id |
| `user_name` | String | Display name |
| `user_email` | String | Email |
| `is_logged_in` | Boolean | Fast startup flag; does not prove the token is valid |

`saveAuthData(token, user)` writes all keys with `apply()`. `getAuthHeader()` returns `"Bearer <token>"` or null. `logout()` clears the file.

On logout, `AuthRepository.logout()` tries `POST /auth/logout`, clears `AuthStorage`, and clears the history cache. Local favourites (SQLite) are separate and are not cleared.

> **Limitation:** `auth_prefs` is sandboxed by Android but not encrypted, and `allowBackup=true` can include it in cloud backup. For production, move the token to `EncryptedSharedPreferences` or DataStore with a Keystore key, and exclude auth prefs from backup.

Recommended local cache type for a safer version:

```kotlin
data class SessionCache(
    val token: String,
    val userId: Int,
    val name: String,
    val email: String
)
```
