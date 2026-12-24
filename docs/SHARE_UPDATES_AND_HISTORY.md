# Share Updates, Edit History, Optional Title & Non-Expiring Sessions

This document records the changes made to the code-sharing and session flows across both repositories:

- **Backend:** `/Volumes/Data/saffi/fyp_backend`
- **Android:** `/Volumes/Data/saffi/codeReviewer`

---

## 1. What Changed & Why

### A. In-Place Shared Code Updates + Edit History
Previously, when a recipient edited a shared snippet and sent it back, `POST /shares/{id}/return` inserted a **new row** in `code_shares` in the opposite direction (creating a duplicate item in the sender's inbox).

Now:
- **Both** the original sender and the recipient can edit and update the **same** share in place (same `id`, `sender_id`, `recipient_id`, `title`, and `read_at`).
- Every update is saved to a new `code_share_updates` table so both users can see **who** updated the code, **when**, any optional **note**, and a **code snapshot**.
- Both **Shared with me** and **Shared by me** cards display:
  - A **pencil (Edit)** button to open the code in the Editor and send an update.
  - A `"Returned · Updated by {name}"` badge once the share has been updated.
  - A **history** icon button (once updated) that opens `ShareHistoryDialog`.
- Tapping **New** or opening another file in the Editor clears the pending return target (`onClearReturnShare`) so another file is never accidentally sent back.

### B. Optional Custom Title When Sharing
- `ShareCodeDialog` now includes an optional **Title (optional)** input (pre-filled with the current filename/title, capped at 200 characters).
- Leaving it blank falls back to the original title.
- No backend change was required.

### C. Non-Expiring Multi-Device Sessions
- `SESSION_TTL_HOURS` defaults to `0` (`0 = never expire`) in `app/core/config.py`.
- Each login already inserts its own row into `sessions`, so users stay logged in across multiple devices until they explicitly tap **Logout** (or the server's SQLite DB is wiped/replaced).

---

## 2. Files Changed

### Backend (`/Volumes/Data/saffi/fyp_backend`)
| File | Role |
|------|------|
| `app/core/database.py` | Adds the `code_share_updates` table and `idx_code_share_updates_share` index. |
| `app/schemas/share.py` | Adds `ShareUpdateItem`, `ShareUpdateHistoryResponse`, and a blank-code validator on `ReturnShareRequest`. |
| `app/services/share_service.py` | Updates `_SELECT_ITEM` (`returned_by_name` from `code_share_updates`), changes `return_share` to update in place + log history for either participant, and adds `list_share_updates`. |
| `app/routers/share.py` | Adds `GET /shares/{share_id}/history` and updates `POST /shares/{share_id}/return` docstring. |
| `app/core/config.py` | Sets default `SESSION_TTL_HOURS = 0` (`never expire`). |
| `app/services/auth_service.py` | Stores far-future `expires_at` (`9999-12-31T23:59:59+00:00`) and skips expiry check when `SESSION_TTL_HOURS <= 0`. |
| `tests/test_share.py` | Verifies in-place updates by both sides, no duplicate inbox row, history ordering, blank-code `422`, stranger `404`, and post-delete blocking. |

### Android (`/Volumes/Data/saffi/codeReviewer`)
| File | Role |
|------|------|
| `data/api/ShareModels.kt` | Adds `ShareUpdateItem` and `ShareUpdateHistoryResponse`. |
| `data/api/CodeApiService.kt` | Adds `@GET("shares/{id}/history")`. |
| `data/repository/ShareRepository.kt` | Adds `history(shareId)`. |
| `ui/screens/share/ShareComponents.kt` | Shows Edit button on both inbox/sent cards, `"Returned · Updated by {name}"` label, History button, and `ShareHistoryDialog`. |
| `ui/screens/share/SharedScreen.kt` | Wires `onEditAndSendBack` for both directions and `onViewHistory` to open `ShareHistoryDialog`. |
| `ui/screens/share/ShareCodeDialog.kt` | Adds the optional **Title (optional)** input field. |
| `ui/screens/editor/EditorScreen.kt` | Adds `onClearReturnShare` called on **New** and file **Open**. |
| `ui/screens/MainApp.kt` | Tracks `pendingReturnOrigin` so updates target the other user and return to the originating list. |

---

## 3. Database & API Reference

### Table: `code_share_updates`
```sql
CREATE TABLE IF NOT EXISTS code_share_updates (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    share_id INTEGER NOT NULL,
    updated_by INTEGER NOT NULL,
    code TEXT NOT NULL,
    note TEXT,
    created_at TEXT NOT NULL,
    FOREIGN KEY (share_id) REFERENCES code_shares (id) ON DELETE CASCADE,
    FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE CASCADE
);
```

### Endpoints
- **`POST /shares/{share_id}/return`** (auth required, sender or recipient only)
  - Body: `{ code, note?, explanation?, commented_code? }` (blank `code` → `422`).
  - Updates `code_shares` in place, sets `returned_at`, and appends a row to `code_share_updates`.
  - Returns the updated `ShareItem` (same `id`).
  - Errors: `401` unauthenticated, `404` not a participant or deleted on caller's side, `422` blank code, `429` hourly update limit (`MAX_SHARES_PER_HOUR`).
- **`GET /shares/{share_id}/history`** (auth required, sender or recipient only)
  - Returns `{ share_id, updates: ShareUpdateItem[] }` ordered newest-first (`id DESC`).
  - Errors: `401` unauthenticated, `404` not a participant or deleted on caller's side.

---

## 4. How to Update / Customize

| Goal | Where to change |
|------|----------------|
| **Allow only the recipient to edit** (block sender) | In `share_service.py` → `return_share`, change the `WHERE` clause back to `WHERE s.id = ? AND s.recipient_id = ? AND s.deleted_by_recipient = 0`. In `SharedScreen.kt`, pass `onEditAndSendBack = if (sent) null else ({ onEditAndSendBack(item) })`. |
| **Change the update rate limit** | Edit `MAX_SHARES_PER_HOUR` in `share_service.py`. |
| **Change the badge text** | Edit `returnLabel` in `ShareComponents.kt` (`ShareCard`). |
| **Reset `read_at` on update** (show unread dot again for recipient) | In `share_service.py` → `return_share`, add `read_at = NULL` to the `UPDATE code_shares SET ...` statement. |
| **Allow restoring an old version from history** | In `ShareHistoryDialog` (`ShareComponents.kt`), add an `onRestore: (ShareUpdateItem) -> Unit` callback that opens `update.code` in `EditorScreen`. |
| **Remove or change the optional title length** | Edit `if (it.length <= 200)` in `ShareCodeDialog.kt` (must stay `<= 200` to match `CreateShareRequest.title` max length). |
| **Re-enable session expiration** | Set `SESSION_TTL_HOURS` env var (e.g. `720` for 30 days) or change the default back in `app/core/config.py`. |

---

## 5. How to Remove in the Future (Rollback)

### Remove Update History Only (keep in-place updates)
1. **Backend:**
   - Remove `GET /shares/{share_id}/history` from `app/routers/share.py`.
   - Remove `list_share_updates` from `app/services/share_service.py` and the `INSERT INTO code_share_updates` inside `return_share`.
   - Change `returned_by_name` in `_SELECT_ITEM` back to `CASE WHEN s.returned_at IS NOT NULL THEN r.name ELSE NULL END`.
   - Remove `ShareUpdateItem` / `ShareUpdateHistoryResponse` from `app/schemas/share.py`.
   - Optionally drop the table from SQLite:
     ```sql
     DROP TABLE IF EXISTS code_share_updates;
     ```
2. **Android:**
   - Remove the History `IconButton`, `onViewHistory`, and `ShareHistoryDialog` from `ShareComponents.kt`.
   - Remove `historyItem` state from `SharedScreen.kt`.
   - Remove `history()` from `ShareRepository.kt`, `getShareHistory` from `CodeApiService.kt`, and `ShareUpdateItem` / `ShareUpdateHistoryResponse` from `ShareModels.kt`.

### Remove Edit / Return Feature Completely
1. **Backend:**
   - Delete `POST /shares/{share_id}/return` and `GET /shares/{share_id}/history` from `app/routers/share.py`.
   - Delete `return_share` and `list_share_updates` from `app/services/share_service.py`.
   - Remove `ReturnShareRequest`, `ShareUpdateItem`, `ShareUpdateHistoryResponse` from `app/schemas/share.py`.
   - Remove the `code_share_updates` table creation from `app/core/database.py` (and optionally `DROP TABLE IF EXISTS code_share_updates;` on the DB file; `parent_share_id` and `returned_at` columns can safely stay unused in SQLite).
2. **Android:**
   - Remove `pendingReturnShare` and `pendingReturnOrigin` from `MainApp.kt`.
   - Remove `returnShareId`, `returnRecipientName`, `onReturnSent`, `onClearReturnShare`, and the `"Send back to ..."` `DropdownMenuItem` from `EditorScreen.kt`.
   - Remove Edit/History buttons, `returnLabel`, and `ShareHistoryDialog` from `ShareComponents.kt` and `SharedScreen.kt`.
   - Remove `returnShare()` / `history()` from `ShareRepository.kt`, `CodeApiService.kt`, and `ShareModels.kt`.

### Remove Optional Title Field
- In `ShareCodeDialog.kt`, remove `customTitle`, `resolvedTitle`, and the `"Title (optional)"` `OutlinedTextField`, and pass `title` directly.

### Or Revert via Git
If these changes were committed together, revert the commit(s):
```bash
git revert <commit-hash>
```

---

## 6. Verification Commands

- **Backend:**
  ```bash
  cd /Volumes/Data/saffi/fyp_backend
  pytest tests/test_share.py -v
  ```
- **Android:**
  ```bash
  cd /Volumes/Data/saffi/codeReviewer
  ./gradlew testDebugUnitTest
  ```
