# 06 — Code sharing

Send a copy of code (+ the sender’s explanation/annotated code) to another user;
the recipient opens it in Documentation. Deep dives: [../SHARING.md](../SHARING.md)
(API, DB, rules) and [../SHARING_UI.md](../SHARING_UI.md) (design, hide/unhide UI).

## UI + files

| Piece | File | Role |
|-------|------|------|
| Send dialog | `ui/screens/share/ShareCodeDialog.kt` | searchable people picker (server search, debounced), tap-to-send, sending/error states |
| Lists screen | `ui/screens/share/SharedScreen.kt` | one screen, two modes (`sent=false` inbox / `sent=true` sent); loads list + stats, refresh |
| List pieces | `ui/screens/share/ShareComponents.kt` | `ShareStatsHeader` (counts), `ShareCard`, `EmptyShares` — display only |
| Settings lists | `ui/screens/settings/SharingPeopleLists.kt` | `SharingPeopleGroup`, `SharingPersonRow` (name + count per user) |
| Entry points | History row icon, Documentation top-bar, Editor → More → Share | open the dialog with the right payload |
| Navigation | `Screen.Shared` / `Screen.SentShares` in `MainApp.kt` | both use `SharedScreen`; `docOriginScreen` remembers which |

## Data (all from the API; Android only displays)

- `ShareRepository` (`data/repository/ShareRepository.kt`, no local cache):
  `share()` → `POST shares`; `recipients(q)` → `GET shares/recipients`;
  `inbox()` → `GET shares/inbox`; `sent()` → `GET shares/sent`;
  `stats()` → `GET shares/stats`; `markRead()` / `delete()`.
- `GET /shares/stats` returns totals **and** per-user lists
  (`received_from[]`/`sent_to[]`: user, share_count, unread/read counts), computed
  server-side (`_people_counts` in `share_service.py`). The app never derives
  counts from a list page.
- Models: `ShareModels.kt` (`ShareItem` incl. sender/recipient id+name, `ShareStats`).
  Emails are never sent; shared code is rendered as plain text only.
- Sent items never call markRead (recipient-only, sender gets 404); sent cards show
  the recipient’s Read/Unread from `read_at`.

## Update UI design

Full table in [../SHARING_UI.md §3](../SHARING_UI.md). Shortcuts:

- Colours: tokens in `ui/theme/Color.kt` (app-wide) — for sharing-only colour,
  change the literal at the sharing call site instead.
- Cards/header/rows: `ShareComponents.kt` (lists) and `SharingPeopleLists.kt`
  (Settings) — shapes/padding/avatar sizes are literals in those functions.
- Dashboard cards: `DashboardLinkCard` call arguments in `DashboardScreen.kt`;
  the card chrome itself is in `SharedComponents.kt` (shared with Favourites!).

## Hide / unhide

| Piece | Hide | Unhide |
|-------|------|--------|
| Dashboard share cards | `AppConfig.SHOW_SHARES = false` (both cards) | `true` |
| Only “Shared by me” card | own `if (AppConfig.SHOW_SENT_SHARES)` around that card | remove `if` / set true |
| Settings Code Sharing section | add `SHOW_SHARING_IN_SETTINGS` flag + wrap the `SettingsSection("Code Sharing")` block (snippet in SHARING_UI.md §4) | set true |
| One Settings group | delete that `SharingPeopleGroup(...)` call + adjacent divider | restore from git |
| Stats header (both lists) | remove the `stats?.let { ShareStatsHeader(it) }` line | add it back |
| One sending entry point | remove that icon/menu item (History row `onShare`, Doc top-bar icon, Editor dropdown item) | restore item |
| Whole feature UI | remove `Screen.Shared/SentShares` branches + callbacks + entries | git revert |

Hiding UI never deletes shares and never stops the API.

## Show on another screen

- **The lists:** call `SharedScreen(sent = …)` from a new `MainApp` branch — it
  loads its own data. For just the pieces, reuse `ShareCard` / `ShareStatsHeader`
  from `ShareComponents.kt` (move scope: they are `internal`, same package needed
  or widen to public).
- **People+counts:** reuse `SharingPeopleGroup(title, people, …)` with
  `stats.receivedFrom` / `stats.sentTo`, fetching via `ShareRepository().stats()`
  in a `LaunchedEffect` (exact pattern in `SettingsScreen.kt`).
- **Sending from a new screen:** show `ShareCodeDialog(title, code, explanation,
  commentedCode, onDismiss, onSent)` — pass `null` analysis for code-only shares.
- **Opening a share:** build via `DocumentationPayload.fromShare(...)` and set
  `docOriginScreen` to your screen so Back returns correctly.
