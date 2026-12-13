# 01 — Auth & navigation

Splash → Welcome/Login/Signup → (logged in) Dashboard; logged out returns to Welcome.

## UI + files

| Piece | File | Key functions |
|-------|------|---------------|
| Routing state machine | `ui/screens/MainApp.kt` | `Screen` enum, `CodeReviewerApp`, `when (currentScreen)` |
| Splash | (inline in `MainApp.kt`) | 1.2s delay, then `AuthStorage.isLoggedIn()` decides Dashboard/Welcome |
| Welcome | `ui/screens/welcome/WelcomeScreen.kt` | `WelcomeScreen(onStart, onLoginClick)` |
| Login | `ui/screens/welcome/LoginScreen.kt` | `LoginScreen`, private `loginUser(...)` helper |
| Signup | `ui/screens/welcome/SignupScreen.kt` | `SignupScreen`, private `signupUser(...)` helper |
| Bottom bar | `ui/components/AppBottomNavigation.kt` | `AppBottomNavigation`: Dashboard / History / Editor / Settings triples |

## Data

- `AuthRepository` (`data/repository/AuthRepository.kt`): `register`, `login`,
  `getCurrentUser`, `logout` → `POST auth/register`, `POST auth/login`,
  `GET auth/me`, `POST auth/logout` (`data/api/CodeApiService.kt`, models in
  `AuthModels.kt`). Returns `Result<T>`; errors parsed from `{detail}`/`{message}`.
- `AuthStorage` (`data/local/AuthStorage.kt`, SharedPreferences): token + user
  id/name/email, `isLoggedIn()`, `getAuthHeader()`. `RetrofitClient`’s interceptor
  adds `Authorization: Bearer <token>` to every API call — screens never pass tokens.
- Nothing is cached beyond the token/user summary.

## Update UI design

- Colours/type: `ui/theme/Color.kt`, `Type.kt` (tokens are app-wide).
- Bottom bar look/selection colours: `AppBottomNavigation.kt`
  (`NavigationBarItemDefaults.colors`, `indicatorColor`).
- Login/Signup layouts, fields, buttons: the two screen files — literals are
  per-field, so edits there affect only that screen.
- Splash timing/logo: the `delay(1200)` and splash composable in `MainApp.kt`.

## Hide / unhide

- **Bottom-nav item:** remove its `Triple(...)` from the list in
  `AppBottomNavigation.kt` (screen still reachable another way, if at all).
  Unhide = add the triple back.
- **Whole screen:** delete its `when` branch in `MainApp.kt` and every callback
  that navigates to it; unhide = git revert. Keep the `Screen` enum value if other
  code references it, or remove it too (compiler will find references).
- **Splash:** set the delay to `0`, or skip the `Screen.Splash` initial state
  (`mutableStateOf(Screen.Welcome)`).

## Show on another screen

- New destination reachable from anywhere: add `Screen` value + `when` branch in
  `MainApp`, thread an `onOpenX: () -> Unit` callback through the source screen
  (pattern: `onOpenShared` on Dashboard), optionally a bottom-nav triple.
- Pass data in with a `remember` payload in `MainApp` (see `pendingDoc`) or let
  the new screen load via `LaunchedEffect` + repository.
