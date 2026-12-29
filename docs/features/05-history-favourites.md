# 05 — History & favourites

History = server-side analysis history (with a local cache). Favourites = on-device
SQLite only. They are different features that happen to sit next to each other.

## UI + files

| Piece | File | Role |
|-------|------|------|
| History screen | `ui/screens/history/HistoryScreen.kt` | search, list, share icon per row, `shareTarget` dialog state |
| History state | `ui/screens/history/HistoryViewModel.kt` | `loadInitial/refresh/loadMore/fetch`, `HistoryUiItem` mapping |
| History row | `AnalysisHistoryItem` in `ui/components/SharedComponents.kt` | title, meta, bug/warning/debt chips, optional share icon + chevron |
| Favourites screen | `ui/screens/favorites/FavoritesScreen.kt` | list from local DB, open-in-editor |
| Favourites store | `data/local/FavoritesDbHelper.kt` | SQLite: `insert/getAll/delete/isFavorite` |

## Data

- **History:** `GET analyze/history` (limit/offset) via `CodeRepository.getHistory`,
  through `HistoryViewModel`. `HistoryStorage` (`data/local/HistoryStorage.kt`)
  caches the last fetched page locally for instant/offline display; the server
  remains the source of truth. Function arrays are re-derived from saved commented
  code when opening a row (see 04).
- **Favourites:** 100% local SQLite (`FavoritesDbHelper`, table created in
  `onCreate`). No API, no account sync: favourites belong to the device profile
  that created them. Star/save buttons in the Editor write here. Logout does
  **not** clear favourites (`AuthRepository.logout` clears auth and history cache).

## Update UI design

- Row look: `AnalysisHistoryItem` in `SharedComponents.kt` — ⚠ shared component;
  changing it changes History **and** any other list using it. Per-screen knobs
  are its parameters (title, chips, `onShare` nullable → omit the icon by passing
  null, `onClick`).
- Search field, empty/loading states, list spacing: literals in `HistoryScreen.kt`.
- Favourites list rows/buttons: `FavoritesScreen.kt` (own layout, not the history row).

## Hide / unhide

| Piece | Hide | Unhide |
|-------|------|--------|
| Favourites Dashboard card | `AppConfig.SHOW_FAVORITES = false` | `true` |
| Favourites screen entry | level 1–3 per README (card → Editor star button → `when` branch) | restore in reverse |
| History bottom-nav tab | remove the History triple in `AppBottomNavigation.kt` | add it back |
| History row share icon | pass `onShare = null` where the row is built in `HistoryScreen.kt` | pass the lambda again |
| History screen | remove `Screen.History` branch in `MainApp` + nav triple + Dashboard/Editor entry points | git revert |

Note: hiding Favourites’ card does not stop the Editor star from saving — the
flag only controls the Dashboard entry (documented in `AppConfig`).

## Show on another screen

- History rows elsewhere: reuse `AnalysisHistoryItem(...)` — it is parameterised
  (title/subtitle/chips/clicks) and has no data fetching of its own. Feed it from
  a repository/ViewModel in the new screen.
- Paginated list pattern: copy `HistoryViewModel.fetch(reset)` + `loadMore()`
  (limit/offset, total-aware) for any new server list.
- Favourites anywhere: call `FavoritesDbHelper` (`isFavorite` for a star state,
  `getAll()` for a list). It is context-based — obtain with the app context, do
  not create a second helper instance pattern; follow `FavoritesScreen` usage.
