# Code sharing between users

This note is the complete implementation spec for "send this code to another person".
It covers both sides: the Android client (this repository) and the FastAPI backend
(`/Volumes/Data/saffi/fyp_backend`, a separate repository).

Read this before changing anything about sharing. Every file named here is where the
behaviour actually lives.

---

## 1. What the user can do

| Where | Action | What is sent |
|-------|--------|--------------|
| History row | share icon on the right of the row | that row's title, original code, explanation, annotated code |
| Documentation screen | share icon in the top bar | the file name, the code on screen, the explanation, the annotated code |
| Editor | **More → Share code** | the file name and the current editor text only (the editor has no analysis) |
| Dashboard → Shared with me | reads the inbox | — |
| Shared with me → tap an item | opens it **in the Documentation screen** | — |
| Shared with me → pencil icon | opens the code in the **Editor** to send updated code back | `POST /shares/{id}/return` with the edited code |

The recipient sees the sender's display name and a time stamp, never an email address.
Shared code is treated as untrusted plain text: it is only ever rendered as text, never
parsed, linked or executed.

---

## 2. The shape of the feature

```mermaid
sequenceDiagram
    participant S as Sender (Android)
    participant API as FastAPI /shares
    participant DB as SQLite code_shares
    participant R as Recipient (Android)

    S->>API: GET /shares/recipients?q=...
    API-->>S: [{id, name}, ...]          (no emails)
    S->>API: POST /shares {recipient_id, title, code, explanation, commented_code}
    API->>DB: INSERT a row (copy of everything)
    API-->>S: ShareItem
    R->>API: GET /shares/inbox
    API->>DB: SELECT rows where recipient = me and not deleted by me
    API-->>R: ShareItem[] (sender_name only)
    R->>API: POST /shares/{id}/read      (tap)
    R->>API: DELETE /shares/{id}         (trash icon)
```

A share is a **snapshot**. The row holds a copy of the code, the explanation and the
annotated code at the moment of sending. Editing the file afterwards changes nothing for
the recipient, and deleting the sender's history does not remove the share.

---

## 3. Database

Table is created and migrated in `app/core/database.py` (`initialize_database`).

```sql
CREATE TABLE IF NOT EXISTS code_shares (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    sender_id INTEGER NOT NULL,
    recipient_id INTEGER NOT NULL,
    title TEXT NOT NULL,
    language TEXT NOT NULL DEFAULT 'cpp',
    code TEXT NOT NULL,
    note TEXT,                  -- optional message, the app currently never sends one
    explanation TEXT,           -- sender's analysis, may be NULL (editor shares)
    commented_code TEXT,        -- sender's annotated code, may be NULL
    created_at TEXT NOT NULL,   -- ISO-8601 with UTC offset
    read_at TEXT,               -- set when the recipient opens it
    deleted_by_sender INTEGER NOT NULL DEFAULT 0,
    deleted_by_recipient INTEGER NOT NULL DEFAULT 0,
    FOREIGN KEY (sender_id) REFERENCES users (id) ON DELETE CASCADE,
    FOREIGN KEY (recipient_id) REFERENCES users (id) ON DELETE CASCADE
);
```

Indexes: `idx_code_shares_recipient (recipient_id, created_at)` and
`idx_code_shares_sender (sender_id, created_at)`.

Rules worth knowing:

- `explanation` and `commented_code` were added after the table already existed. The
  startup code checks `PRAGMA table_info(code_shares)` and runs `ALTER TABLE ... ADD COLUMN`
  for each missing one, so an old database keeps working (old rows just have `NULL`).
- The foreign keys are only enforced because `get_db_connection()` runs
  `PRAGMA foreign_keys = ON` on **every** connection. Without that line the `CASCADE`
  never fires and deleting a user leaves their shares behind.
- Deletion is soft per side: `deleted_by_sender` / `deleted_by_recipient`. The row is
  hard-deleted only when both flags are 1.

---

## 4. API contract

Router: `app/routers/share.py`, mounted with prefix `/shares` in `app/main.py`.
Every route requires `Authorization: Bearer <token>`; the handler calls
`require_user(authorization)` and works only with that user's id.

### `GET /shares/recipients`

The picker's directory. Names only — addresses are deliberately not returned.

| Query | Type | Default | Notes |
|-------|------|---------|-------|
| `q` | string | none | case-insensitive substring match on `name`, max 100 chars |

Response:

```json
{ "recipients": [ { "id": 1459, "name": "ubaid" } ] }
```

Ordering is `id DESC` (newest account first) and the service returns at most 50 rows.
Search is done in SQL, so typing finds users who are not on the first page.

### `POST /shares`

Request (`CreateShareRequest` in `app/schemas/share.py`):

```json
{
  "recipient_id": 1459,
  "title": "main.cpp",
  "language": "cpp",
  "code": "int main() { return 0; }",
  "note": null,
  "explanation": "Purpose: ...",
  "commented_code": "/** ... */ int main() { ... }"
}
```

| Field | Rule |
|-------|------|
| `recipient_id` | > 0, must exist |
| `title` | 1–200 chars |
| `language` | ≤ 20 chars, default `cpp` |
| `code` | 1–200,000 chars |
| `note` | ≤ 500 chars, optional |
| `explanation` | ≤ 20,000 chars, optional |
| `commented_code` | ≤ 400,000 chars, optional |

Returns `200` with the created `ShareItem`.

Errors:

| Status | When |
|--------|------|
| `400` | sharing with yourself |
| `401` | no/invalid token |
| `404` | `recipient_id` does not exist |
| `422` | a field violates its size limits |
| `429` | sender has sent ≥ `MAX_SHARES_PER_HOUR` in the last hour, or the recipient already has `MAX_UNREAD_PER_RECIPIENT` unread shares |

### `GET /shares/inbox`

| Query | Type | Default | Bounds |
|-------|------|---------|--------|
| `limit` | int | 20 | 1–100 |
| `offset` | int | 0 | ≥ 0 |

```json
{
  "items": [
    {
      "id": 26,
      "sender_id": 165,
      "sender_name": "safi",
      "recipient_id": 1459,
      "recipient_name": "ubaid",
      "title": "sum.cpp",
      "language": "cpp",
      "code": "...",
      "note": null,
      "explanation": "...",
      "commented_code": "...",
      "created_at": "2026-12-13T05:49:21+00:00",
      "read_at": null
    }
  ],
  "total": 1,
  "limit": 20,
  "offset": 0
}
```

`total` counts every row the recipient has not deleted, not just this page.

### `GET /shares/sent`

Same response shape, rows where the caller is the sender and `deleted_by_sender = 0`.
Items carry `recipient_name`, so the app's "Shared by me" screen can show who each
code went to (and whether that person has read it: `read_at`).

### `GET /shares/stats`

Distinct-user counts in both directions, computed by the API — the app only displays
them, it never derives counts from a list page:

```json
{
  "received_from_users": 3,
  "received_total": 7,
  "unread_received": 2,
  "sent_to_users": 2,
  "sent_total": 5,
  "received_from": [
    {"user_id": 165, "name": "Demo", "share_count": 3, "unread_count": 1, "read_count": 2}
  ],
  "sent_to": [
    {"user_id": 1141, "name": "safi", "share_count": 5, "unread_count": 0, "read_count": 5}
  ]
}
```

The per-user lists are ordered by share count (then most recent) and capped at 100
each; the Settings screen's "Code Sharing" section renders name + count from them.

Rows deleted on the caller's side do not count.

### `POST /shares/{id}/read`

Marks the row read and returns the updated `ShareItem`. The lookup requires
`recipient_id = caller`, so the **sender gets 404** on their own share. Calling it twice is
harmless: `read_at` is only written when it is `NULL`.

### `DELETE /shares/{id}`

Only a participant may delete; anyone else gets 404. The caller's own flag is set. If both
flags are then 1, the row is deleted outright. Returns:

```json
{ "message": "Share removed" }
```

---

## 5. Service rules

`app/services/share_service.py`.

- `create_share` looks the recipient up by id inside the same transaction that inserts,
  then checks, in order: recipient exists → not self → hourly cap → recipient unread cap →
  insert. The two caps are module constants so tests can monkeypatch them:
  `MAX_SHARES_PER_HOUR = 30`, `MAX_UNREAD_PER_RECIPIENT = 200`.
- The hourly window is `created_at >= now - 1 hour`, compared as ISO strings.
- The unread cap only counts rows the recipient has not already deleted.
- `list_recipients` excludes the caller and orders by id descending.
- `list_inbox` / `list_sent` return `(items, total)` using `_SELECT_ITEM`, which joins
  `users` for `sender_name` and never touches `email`.
- `_to_item` is the single row → `ShareItem` mapper; add new columns there and in
  `_SELECT_ITEM`, or they will silently come back empty.

---

## 6. Android implementation

All paths below are relative to `app/src/main/java/com/secure/codereviewer/`.

### 6.1 Data layer

| File | Responsibility |
|------|----------------|
| `data/api/ShareModels.kt` | `CreateShareRequest`, `ShareRecipient`, `ShareRecipientsResponse`, `ShareItem`, `ShareListResponse`, `ShareActionResponse`. Gson `@SerializedName` maps snake_case JSON. |
| `data/api/CodeApiService.kt` | Six Retrofit methods under "8. Code sharing": `shareCode`, `getShareRecipients(q)`, `getSharedWithMe`, `getSharedByMe`, `markShareRead`, `deleteShare`. |
| `data/repository/ShareRepository.kt` | Turns each call into `Result<T>`, parses `{detail}` / `{message}` from error bodies the same way `AuthRepository` does, and never caches. Nothing is stored offline: an inbox can change at any time. |

`RetrofitClient`'s auth interceptor adds the bearer token to every call, so share code never
passes a token around.

### 6.2 Sending

`ui/screens/share/ShareCodeDialog.kt`

Signature:

```kotlin
ShareCodeDialog(
    title: String,
    code: String,
    explanation: String? = null,
    commentedCode: String? = null,
    onDismiss: () -> Unit,
    onSent: (String) -> Unit
)
```

Behaviour:

- Loads `GET /shares/recipients` immediately; typing in the search field re-queries the
  server after a 250 ms pause (`LaunchedEffect(query)`), so the previous request is
  cancelled and stale responses cannot overwrite newer ones.
- Tapping a person sends straight away. The tapped row shows a small progress spinner and
  the list is disabled while sending. There is no message field, so `note` is always `null`.
- Backend errors are shown inside the dialog in a red surface; the dialog stays open so the
  user can pick someone else or retry.
- On success it calls `onSent(name)`; the caller closes the dialog and shows a toast.

`onSent` receives the display name, not an email.

### 6.3 Receiving

`ui/screens/share/SharedScreen.kt`

- Loads `GET /shares/inbox` (or `GET /shares/sent` when `sent = true`), plus
  `GET /shares/stats` for the header ("Received from N users · M shares" /
  "Sent to N users · M shares"); has a refresh action, and shows three states: loading,
  error with *Try again*, and an empty state.
- Each card shows the sender's initial, the title, "name · date", the optional note, and the
  first three lines of the code as plain monospace text inside a muted surface.
- An unread share has a small primary-coloured dot and a semibold title.
- The trash icon calls `DELETE /shares/{id}` and removes the row locally on success (no
  confirmation dialog).
- Tapping a card calls `POST /shares/{id}/read` as a best-effort side effect (inbox only —
  the sender opening their own sent item must not mark the recipient's copy read), marks the row
  read locally, then invokes `onOpen(item)`. It does **not** wait for the read receipt.
  In sent mode the card shows `recipient_name` and Read/Unread (`read_at`) instead of the
  unread dot.

### 6.4 Opening a share

`ui/screens/MainApp.kt`, `Screen.Shared` branch:

```kotlin
pendingDoc = DocumentationPayload.fromShare(
    senderName = item.senderName,
    note = item.note,
    code = item.code,
    fileName = item.title,
    createdAt = item.createdAt,
    explanation = item.explanation,
    commentedCode = item.commentedCode
)
docOriginScreen = Screen.Shared
currentScreen = Screen.Documentation
```

`DocumentationPayload.fromShare` (`ui/screens/documentation/DocumentationPayload.kt`):

- Explanation: the shared explanation when present; otherwise `"Shared by <name> · <date>"`
  plus the note. A share from the Editor has no analysis, so that fallback is what the user
  reads.
- Code shown as "Commented C++": the shared annotated code when present, otherwise the raw
  code.
- Function names are rebuilt from the Doxygen markers in that code
  (`deriveFunctionsFromCommentedCode`), which is what makes them tappable.

Back from Documentation returns to `Screen.Shared` (`docOriginScreen`). The "Open in Code
Editor" button on that screen is still available; opening the Documentation screen is the
default, and it is the recipient's explicit choice to edit after that.

### 6.5 Entry points

| File | Change |
|------|--------|
| `ui/screens/history/HistoryScreen.kt` | Holds `shareTarget: HistoryUiItem?`; passes `explanation` and `commentedCode` to the dialog; renders the dialog after the `Scaffold`. |
| `ui/components/SharedComponents.kt` | `AnalysisHistoryItem(..., onShare: (() -> Unit)? = null)` adds a share icon before the chevron. `null` hides it. |
| `ui/screens/documentation/DocumentationScreen.kt` | Share icon in the top bar → `ShareCodeDialog(title = fileName, code = activeCode, explanation = explanation, commentedCode = commentedCode)`. |
| `ui/screens/editor/EditorScreen.kt` | The top bar's **More** (`MoreVert`) dropdown holds "Share code" and "Save As" — seven labelled icons do not fit on a phone. Sharing syncs the editor text first and sends no analysis. |
| `ui/screens/dashboard/DashboardScreen.kt` | "Library" section with two quiet `DashboardLinkCard`s ("Favourites", "Shared with me"), each guarded by `AppConfig.SHOW_FAVORITES` / `AppConfig.SHOW_SHARES`. |
| `AppConfig.kt` | `SHOW_SHARES` turns the Dashboard entry on/off. It does not disable the API. |

---

## 7. Tests

Backend: `tests/test_share.py` (run from the backend repo):

```bash
cd /Volumes/Data/saffi/fyp_backend
.venv/bin/python -m pytest tests/test_share.py -q
```

| Test | Asserts |
|------|---------|
| `test_recipient_directory_returns_names_only` | directory excludes self, has no `email` key, requires auth |
| `test_recipient_search_finds_accounts_past_the_first_page` | `?q=` returns exactly the matching account; no match returns `[]` |
| `test_share_round_trip_and_per_side_delete` | inbox/sent counts, read is recipient-only, per-side delete, hard delete, `sender_email` never present, analysis travels with the share |
| `test_share_rejects_self_unknown_and_anonymous` | 400 self, 404 unknown, 401 anonymous |
| `test_share_rejects_oversized_code` | 422 over 200,000 chars |
| `test_share_hourly_limit` | second share in the hour → 429 |

`tests/conftest.py` points `DB_PATH` at a fresh temp directory **before** importing
`app.main`, so a test run never registers users in the real `app.db`. Keep that import
order if you edit the file.

Android: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`. There are no
sharing-specific unit tests; the screens were checked manually on an emulator.

---

## 8. Deliberate limits

- No push or polling: the inbox refreshes when opened or when the refresh button is pressed.
- One page only in the app (50 rows); the API supports `limit`/`offset` but the screen does
  not paginate.
- No revoke, no expiry, no block/mute. Abuse is bounded only by the two caps.
- Shares are snapshots; there is no link back to the sender's history row.
- `note` is supported by the API but the picker has no field for it.
- The sent list has an Android screen ("Shared by me", `SharedScreen(sent = true)`).
- Duplicate display names are shown as-is; the id is the only identity.
- Sharing from the Editor sends no analysis, so the recipient sees only the code plus
  "Shared by …".

---

## 8.5 Sending updated code back (in-place + history)

Both the recipient and the original sender can edit and update the **same share** in
place (no duplicate row is created):

- `POST /shares/{id}/return` (sender or recipient, else 404) updates `code_shares`
  in place (`code`, `note`, `explanation`, `commented_code`, `returned_at`) and
  preserves `id`, `sender_id`, `recipient_id`, `title`, and `read_at`.
- Each update is appended to `code_share_updates` and returned newest-first by
  `GET /shares/{id}/history`.
- Android shows a **pencil (Edit)** button on both **Shared with me** and
  **Shared by me** cards, a `"Returned · Updated by {name}"` badge, and a
  **History** icon button opening `ShareHistoryDialog`.
- See [SHARE_UPDATES_AND_HISTORY.md](SHARE_UPDATES_AND_HISTORY.md) for full details,
  customization options, and removal/rollback steps.

---

## 9. How to change things

| You want to… | Change |
|--------------|--------|
| adjust the caps | `MAX_SHARES_PER_HOUR`, `MAX_UNREAD_PER_RECIPIENT` in `share_service.py` |
| send more/less analysis | add a field to `CreateShareRequest` + `ShareItem`, the table (with an `ALTER TABLE` migration), `_SELECT_ITEM`, `_to_item`, the insert, `ShareModels.kt`, and the call sites that build the dialog |
| add a message field to the picker | add an `OutlinedTextField` and pass `note` through `ShareRepository.share(...)`; the API already accepts it |
| paginate the inbox | `SharedScreen` already calls `repository.inbox(limit, offset)`; keep a `total` and load more on scroll like `HistoryViewModel` |
| add a Sent screen | `Screen.Sent`, a `when` branch, `repository.sent()` — the API already returns it |
| change picker ordering | `ORDER BY id DESC` in `list_recipients` (e.g. back to name order) |
| allow multiple recipients | send `POST /shares` once per id from the dialog |
| stop the test suite polluting app.db | `tests/conftest.py` — it already sets `DB_PATH` before importing the app; do not move that import above the assignment |

---

## 10. File map

| Concern | Backend | Android |
|---------|---------|---------|
| Table & migration | `app/core/database.py` | — |
| Request/response models | `app/schemas/share.py` | `data/api/ShareModels.kt` |
| Rules & SQL | `app/services/share_service.py` | — |
| HTTP routes | `app/routers/share.py`, `app/main.py` | `data/api/CodeApiService.kt` |
| Client calls | — | `data/repository/ShareRepository.kt` |
| Picker UI | — | `ui/screens/share/ShareCodeDialog.kt` |
| Inbox UI | — | `ui/screens/share/SharedScreen.kt` |
| Read-only viewer | — | `ui/screens/documentation/DocumentationPayload.kt` (`fromShare`) |
| Navigation | — | `ui/screens/MainApp.kt` (`Screen.Shared`) |
| Entry points | — | History, Documentation, Editor, Dashboard (files in §6.5) |
| Tests | `tests/test_share.py`, `tests/conftest.py` | — |
