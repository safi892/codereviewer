# 07 — Settings, top users & privacy

Settings = profile + preference rows (mostly placeholders) + the Code Sharing
people lists + logout. TopUsers = leaderboard from the API. PrivacyPolicy = static
text screen.

## UI + files

| Piece | File | Role |
|-------|------|------|
| Settings | `ui/screens/settings/SettingsScreen.kt` | profile header, General, Editor Configuration, **Code Sharing**, About, Logout |
| Sharing lists (in Settings) | `ui/screens/settings/SharingPeopleLists.kt` | `SharingPeopleGroup`, `SharingPersonRow` — see [06-sharing.md](06-sharing.md) |
| Top users | `ui/screens/topusers/TopUsersScreen.kt` | ranked user list with sort parameter. Has a `Screen.TopUsers` route in `MainApp.kt` but **no live entry point** in the UI today |
| Privacy | `ui/screens/privacy/PrivacyPolicyScreen.kt` | static policy text, opened from Settings (`onOpenPrivacyPolicy`) |

Shared building blocks inside SettingsScreen: `SettingsSection` (surface + title),
`SettingsItem` (icon row + chevron), `SettingsToggleItem` (row + switch),
`SettingsProfileHeader`.

## Data

- **Settings profile:** `AuthStorage.getUserName()/getUserEmail()` (local, saved at
  login). No refetch on this screen.
- **Code Sharing section:** `ShareRepository().stats()` → `GET /shares/stats`,
  loaded in a `LaunchedEffect(Unit)`; loading/error/empty states are local state.
- **Preferences:** Appearance/C++ Preferences rows are placeholders (`onClick = {}`);
  Notifications is local `rememberSaveable` state only — nothing is persisted or
  sent anywhere today.
- **TopUsers:** ⚠ calls `RetrofitClient.api.getTopUsers(sortBy, limit = 20)`
  (`GET users/top`) **directly from the screen** (no repository). Works, but new
  code should follow the repository pattern.
- **Logout:** `AuthRepository.logout()` → `POST auth/logout` + clears `AuthStorage`,
  then `onLogout()` returns to Welcome (handled in `MainApp`).

## Update UI design

- Section container/title: `SettingsSection` in `SettingsScreen.kt` — shared by
  every section; per-section changes belong in the section’s own rows.
- Row look: `SettingsItem` / `SettingsToggleItem` literals (40dp icon chip, 16dp
  padding). Sharing rows have their own look in `SharingPeopleLists.kt`.
- Profile header: `SettingsProfileHeader` (avatar 60dp, name/email from storage).
- Logout button colours/disabled state: in `SettingsScreen` (errorContainer).
- TopUsers rows/rank styling: literals in `TopUsersScreen.kt`.

## Hide / unhide

| Piece | Hide | Unhide |
|-------|------|--------|
| Code Sharing section | add `AppConfig.SHOW_SHARING_IN_SETTINGS` + wrap the block (snippet in [../SHARING_UI.md §4](../SHARING_UI.md)); today: delete the block | flag true / git revert |
| One Settings section (General/Editor/About) | delete or `if (false)`-wrap its `SettingsSection { … }` call | restore |
| Notifications toggle | remove that `SettingsToggleItem` call (state is local, nothing else depends on it) | restore |
| Settings bottom-nav tab | remove the Settings triple in `AppBottomNavigation.kt` | add back |
| TopUsers screen | remove `Screen.TopUsers` branch in `MainApp.kt` | git revert |
| Privacy link | remove the Privacy Policy `SettingsItem` (screen stays routed but unreachable) | restore item |

## Show on another screen

- **A Settings-style section anywhere:** reuse `SettingsSection(title = "…") { … }`
  for the container, `SettingsItem(icon, title, subtitle, onClick)` for rows.
  Note they are `private` in `SettingsScreen.kt` — widen to `internal` and/or
  move to `SharingPeopleLists.kt`-style sibling file when reusing cross-package.
- **People+counts:** copy the `LaunchedEffect { repository.stats() … }` block and
  `SharingPeopleGroup(...)` calls from SettingsScreen (see 06).
- **A leaderboard/list from the API:** either copy TopUsers (direct API call —
  quick, existing pattern in that file only) or, preferably, add a repository
  function returning `Result<…>` and keep the screen state-only.
- **Static text screen:** copy PrivacyPolicyScreen’s shape (Scaffold + scrolling
  text) and route like `Screen.PrivacyPolicy`.
