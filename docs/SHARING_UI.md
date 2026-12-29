# Sharing UI — where it shows, how to restyle it, hide/unhide it

This note is only about **what the user sees**: the Dashboard entry cards, the two
sharing lists, the counts header, and the Settings “Code Sharing” lists. For the API,
database and rules see [SHARING.md](SHARING.md).

Everything below is display-only. All data comes from the backend
(`GET /shares/inbox`, `GET /shares/sent`, `GET /shares/stats` via
`ShareRepository`); Android never counts or groups anything itself and stores
nothing locally. A screen refreshes its data when it is opened (or on its refresh
button), so a share that arrives while a screen is open appears next visit.

---

## 1. Where sharing shows up (screens map)

| Screen | What is shown | Composable / file | Data |
|--------|---------------|-------------------|------|
| Dashboard → Library | “Shared with me” and “Shared by me” cards | `DashboardLinkCard` (`ui/components/SharedComponents.kt`), called from `DashboardScreen.kt` | none (navigation only) |
| Shared with me (`Screen.Shared`) | counts header + inbox list (sender, unread dot, edit + history actions) | `SharedScreen(sent = false)` (counts header/cards in `ui/screens/share/ShareComponents.kt`) | `GET /shares/inbox`, `GET /shares/stats`, `GET /shares/{id}/history` |
| Shared by me (`Screen.SentShares`) | counts header + sent list (recipient, Read/Unread, edit + history actions) | same `SharedScreen(sent = true)` | `GET /shares/sent`, `GET /shares/stats`, `GET /shares/{id}/history` |
| Settings → Code Sharing | “Users who shared code with me” and “Users I shared code with”, name + count per user | `SharingPeopleGroup` / `SharingPersonRow` (in `ui/screens/settings/SharingPeopleLists.kt`) | `GET /shares/stats` (`received_from[]`, `sent_to[]`) |
| Documentation (opened from a share) | the shared explanation + annotated code | `DocumentationScreen` via `DocumentationPayload.fromShare` | the tapped `ShareItem` |

Navigation wiring lives in `ui/screens/MainApp.kt`: the `Screen.Shared` /
`Screen.SentShares` branches share one `when` block, and tapping an item sets
`docOriginScreen` to whichever of the two you came from, so Back returns to the
list you opened. Card taps come from the Dashboard callbacks
`onOpenShared` / `onOpenSentShares`.

Sending entry points (where a share starts) are **not** part of this UI surface:
History row icons, the Documentation top-bar icon, and Editor → More → "Share code".
The dialog also carries an optional **Title** field — the caller's default title is used
when it is left blank. See SHARING.md §6.5. Hiding the display surfaces below does not
disable sending.

Return mode (both lists): the pencil action on a card opens the code in the **Editor**
pre-filled with that share's code. `MainApp` remembers the return target
(`pendingReturnShare` + `pendingReturnOrigin`); **More → Send back to {name}** posts the
edited code in place and returns to the originating list. `New`/`Open`/Back clear the
target so another file is never accidentally sent back.

---

## 2. How each piece renders

**Counts header** (`ShareStatsHeader` in `ShareComponents.kt`) — two lines, shown only
when the stats call succeeded (`stats?.let { … }`):
`Received from N users · M shares [· K unread]` and `Sent to N users · M shares`.
If `/shares/stats` fails, the header is simply absent and the list still loads.

**Share card** (`ShareCard` in `ShareComponents.kt`) — avatar initial of the *other*
person (sender in inbox, recipient in sent), file title (semibold + dot when
unread, inbox only), `name · date` line (plus `· Read/Unread` in sent mode), the
note if present, then the first 3 lines of code as plain monospace text. Trash icon
deletes your side. Tap → Documentation (inbox taps also mark read; sent taps never do).

Cards on both sides also carry:
- a `Returned · Updated by {name}` label on the meta line once the share has been
  updated (the backend derives it from `code_share_updates`; the share itself is mutated),
- a **pencil icon** that opens the code in the Editor to update it in place
  (`onEditAndSendBack` — both inbox and sent cards),
- a **history icon** once the share has updates, opening `ShareHistoryDialog`
  (`GET /shares/{id}/history`, newest first) showing who updated, when, and the note.

**Settings people lists** (`SharingPeopleGroup` / `SharingPersonRow` in `ui/screens/settings/SharingPeopleLists.kt`) — one
`SettingsSection` surface, two groups separated by a divider. Each row: initial
avatar, name, `N shares [· K unread | · K read | · Not read yet]`. Has its own
loading row, error row, and empty texts, independent of the Shared screens.

**Dashboard cards** — plain `DashboardLinkCard` rows (icon chip, title, subtitle,
chevron); they carry no counts. Counts live on the Shared screens and in Settings.

---

## 3. How to update the design

There are no per-widget style objects: sizes, colours and type are literals and
theme tokens at each call site. Change them in the one place listed per concern.

### Colours — `ui/theme/Color.kt`

| Token | Value | Used by |
|-------|-------|---------|
| `CppThemePrimary` | `0xFF2563EB` | avatars’ initials, unread dot, Settings section titles, share icons |
| `CppThemePrimarySubtle` | `0xFFEFF6FF` | avatar chip background, empty-state icon background |
| `CppThemeBackground` | `0xFFF8FAFC` | Shared screens’ scaffold background |
| `CppThemeTextPrimary` / `CppThemeTextTertiary` | slate 900 / 400 | titles and dates on share cards |
| `CppThemeDivider` | `0xFFE2E8F0` | card borders (other cards use `colorScheme.outline`) |

Changing a token restyles **every** screen that uses it — that is the fastest way
to re-brand sharing, and also the easiest way to accidentally change unrelated
screens. For a sharing-only colour, stop using the token at the sharing call sites
(e.g. pass a literal/`Color(0xFF…)`) instead of editing `Color.kt`.

Note the mixed sources: cards use `MaterialTheme.colorScheme.surface/outline`
(so they follow the app theme/dark mode), while some texts use the fixed
`CppTheme*` light tokens. If you add dark-mode support, fix the `CppTheme*` usages
in `SharedScreen.kt` first.

### Typography — `ui/theme/Type.kt` via `MaterialTheme.typography`

`titleSmall` (card titles, Dashboard card titles), `titleMedium` (empty state),
`bodyMedium` (stats header), `bodySmall` (dates, counts, code preview),
`labelLarge` (Settings section titles). Changing a style in `Type.kt` changes it
app-wide; change only sharing by editing the `style =` argument at the call site.

### Per-surface layout knobs

| You want to change… | Edit |
|---------------------|------|
| Dashboard card look (shape, border, icon chip 40dp/10dp, padding 16/14dp) | `DashboardLinkCard` in `SharedComponents.kt`. ⚠ Shared with Favourites and Coding Quizzes — edits affect those cards too; for sharing-only changes, wrap or copy the composable. |
| Dashboard icons/titles/subtitles | the two `DashboardLinkCard(...)` calls in `DashboardScreen.kt` (`Icons.Default.Share`, “Shared with me/by me”) |
| Share card shape/radius (16dp), padding (14dp), avatar (36dp circle), unread dot (7dp), code preview (3 lines, monospace 12.5sp-ish) | `ShareCard` in `ShareComponents.kt` — all literals there |
| Counts header card (surface, outline border, 16dp, padding 14dp, two-line text) | `ShareStatsHeader` in `ShareComponents.kt` |
| Settings row look (40dp avatar, `primary.copy(alpha = 0.1f)` chip, 16/8dp padding) | `SharingPersonRow` in `SharingPeopleLists.kt` |
| Settings section container (20dp surface, section title) | `SettingsSection` in `SettingsScreen.kt` — shared with General/Editor/About sections |
| Text wording (“2 shares · 2 read”, “Not read yet”, empty texts) | the string building in `SharingPersonRow` (in `SharingPeopleLists.kt`), `ShareStatsHeader`, `EmptyShares`, and the `emptyText =` arguments in `SettingsScreen` |
| Spacing between cards | `verticalArrangement = Arrangement.spacedBy(10.dp)` + `contentPadding` in the `LazyColumn` in `SharedScreen` |

After any design change: `./gradlew :app:installDebug`, then check on the emulator
**all four surfaces** (Dashboard Library, both Shared lists, Settings) — a token
change rarely affects only the one you were looking at.

---

## 4. How to hide / unhide each piece

`AppConfig` (`app/src/main/java/com/secure/codereviewer/AppConfig.kt`) holds
build-time `const` switches: change the value and rebuild. There is no runtime or
server toggle.

### Dashboard cards — built-in switch

```kotlin
// AppConfig.kt
const val SHOW_SHARES = true   // false = hide BOTH "Shared with me" and "Shared by me"
```

`SHOW_SHARES = false` hides both cards (the Library section itself stays if
`SHOW_FAVORITES = true`). The screens become unreachable from the UI, but the
routes and API calls still exist. Unhide by setting it back to `true` and rebuilding.

To hide only **one** of the two cards, split the gate in `DashboardScreen.kt`:
wrap the “Shared by me” `DashboardLinkCard` in its own `if`, e.g. a new
`SHOW_SENT_SHARES` const in `AppConfig`, following the `SHOW_SHARES` pattern.

### Settings → Code Sharing section — no switch yet (add one like this)

Today the section always shows. To gate it the same way as the Dashboard:

```kotlin
// 1. AppConfig.kt
/** Show the "Code Sharing" people/counts section in Settings. */
const val SHOW_SHARING_IN_SETTINGS = true

// 2. SettingsScreen.kt — wrap the whole SettingsSection("Code Sharing") { … } block:
if (AppConfig.SHOW_SHARING_IN_SETTINGS) {
    SettingsSection(title = "Code Sharing") { … }
}
```

Set it to `false` + rebuild to hide; `true` + rebuild to unhide. The stats call
(`LaunchedEffect` in `SettingsScreen`) still runs while hidden — harmless, or skip
it by returning early when the flag is off if you care about the request.

To hide only **one group** inside the section (e.g. keep “Users I shared code
with”, drop “Users who shared code with me”), delete that `SharingPeopleGroup(…)`
call **and** the `HorizontalDivider` next to it. Unhide by putting them back —
both calls sit directly under the `SettingsSection(title = "Code Sharing")` line.

### Edit / history actions on the cards

Rendered inside `ShareCard` (`ShareComponents.kt`): the pencil button and the history
button. Remove those two `IconButton`s to hide the edit/history flow; they live next to
the trash icon in `ShareCard` and are gated on `onEditAndSendBack != null` /
`item.returnedAt != null`.

### Counts header on the Shared screens

Rendered by one line — `stats?.let { ShareStatsHeader(it) }` at the top of
`SharedScreen`’s body. Delete/comment that line to hide it on **both** lists;
restore by adding it back. (Per-line alternative: edit `ShareStatsHeader` itself
to return early, but deleting the call is clearer.)

### Whole screens (stronger than hiding entries)

Entries are only entry points. For a complete removal: delete the
`Screen.Shared` / `Screen.SentShares` branches in `MainApp.kt`, the
`onOpenShared`/`onOpenSentShares` Dashboard callbacks, and the two
`DashboardLinkCard` calls. `SharedScreen.kt` then becomes dead code and can be
deleted. Undoing that is a git revert of the same files. The backend endpoints
are unaffected and keep working for other clients.

### What hiding does **not** do

- It does not stop anyone sending or receiving code (other entry points and the
  API remain).
- It does not delete data: counts/lists are computed live from `code_shares`.
- `SHOW_SHARES = false` is compile-time: existing installs keep showing the
  cards until they update.

---

## 5. File map (UI only)

| Concern | File |
|---------|------|
| Switches | `AppConfig.kt` (`SHOW_SHARES`, `SHOW_FAVORITES`) |
| Dashboard cards | `ui/screens/dashboard/DashboardScreen.kt`, card itself in `ui/components/SharedComponents.kt` |
| Shared lists | `ui/screens/share/SharedScreen.kt` (data/screen) |
| Counts header, share card, empty state | `ui/screens/share/ShareComponents.kt` |
| Settings people lists | `ui/screens/settings/SharingPeopleLists.kt` (`SharingPeopleGroup`, `SharingPersonRow`); host `SettingsSection("Code Sharing")` in `SettingsScreen.kt` |
| Return mode (both lists) | `ui/screens/MainApp.kt` (`pendingReturnShare`, `pendingReturnOrigin`) + `ui/screens/editor/EditorScreen.kt` (`More → Send back to {name}`) |
| Update history dialog | `ui/screens/share/ShareComponents.kt` (`ShareHistoryDialog`) + `data/repository/ShareRepository.kt` (`history()`) |
| Navigation | `ui/screens/MainApp.kt` (`Screen.Shared`, `Screen.SentShares`) |
| Colours / type | `ui/theme/Color.kt`, `ui/theme/Type.kt` |
| Models + API + repository | `data/api/ShareModels.kt`, `data/api/CodeApiService.kt`, `data/repository/ShareRepository.kt` |
| Title field in send dialog | `ui/screens/share/ShareCodeDialog.kt` (optional **Title (optional)** input; blank falls back to the caller's default) |
