# 02 — Dashboard

Home screen (`Screen.Dashboard`): greeting, Overview stat, Analyze/Editor actions,
Library links (Favourites, Shared with me, Shared by me, Coding Quizzes), Recent Session.

## UI + files

`ui/screens/dashboard/DashboardScreen.kt` —
`DashboardScreen(onNewAnalysis, onOpenEditor, onOpenFavorites, onOpenShared, onOpenSentShares, onOpenQuizzes = {})`.
Cards live in `ui/components/SharedComponents.kt`:
`WelcomeCard`, `StatCard`, `ActionCard`, `SectionTitle`,
`DashboardLinkCard`, `RecentActivityCard`.

Layout is a scrolling `Column`: Welcome → Overview → Actions → Library → Recent.

## Data

Almost none. Navigation callbacks only. Note: the Overview “Analyses” stat is a
hardcoded display value in `DashboardScreen` (`"1,284"`) — it is **not** fetched.
Recent Session opens the Editor (`onOpenEditor`); it does not load the last
analysis. If you want real numbers, add a repository call and feed `StatCard`
(that is the pattern used by Shared/Settings stats).

## Update UI design

- Card chrome (shape 16dp, outline border, 40dp icon chip, padding): literals in
  `DashboardLinkCard` / `StatCard` / `ActionCard` in `SharedComponents.kt`.
  ⚠ `DashboardLinkCard` is shared with Favourites and Coding Quizzes — change there = all change.
- Icons/titles/subtitles per card: arguments at the call sites in
  `DashboardScreen.kt` (`Icons.Default.Share`, “Shared with me”, …).
- Action card gradients: the `gradientColors = listOf(...)` arguments.
- Section headings/spacing: `SectionTitle` + `spacedBy` values in the screen file.

## Hide / unhide

| Piece | Hide | Unhide |
|-------|------|--------|
| Favourites card | `AppConfig.SHOW_FAVORITES = false` | back to `true` |
| Shared with me + Shared by me cards | `AppConfig.SHOW_SHARES = false` | back to `true` |
| Only “Shared by me” | wrap that `DashboardLinkCard` in its own `if (AppConfig.SHOW_SENT_SHARES)` (add the const, mirror `SHOW_SHARES`) | remove the `if` / set true |
| Library section (incl. Coding Quizzes card) | both flags false (section is `if (SHOW_FAVORITES \|\| SHOW_SHARES)`) | either flag true |
| Coding Quizzes card | delete/comment that `DashboardLinkCard` (no own flag) | restore |
| Overview/Actions/Recent blocks | wrap the block in `if (false)` or delete it (git revert to restore) | — |

All cases: rebuild + reinstall to see the change (flags are compile-time).

## Show on another screen

- Reuse `DashboardLinkCard(title, subtitle, icon, iconTint, iconBackground, onClick)`
  anywhere: it only needs a click callback. For a counts-bearing variant, copy the
  composable rather than adding a count parameter used by one call site.
- `StatCard(title, value, icon)` / `ActionCard(...)` are data-agnostic: pass any
  string/icon. Feed `value` from a repository call if it must be real (see the
  hardcoded-stat note above).
