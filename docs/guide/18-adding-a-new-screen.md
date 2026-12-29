# 18 — Adding a new screen

[← Previous: Adding a new API](17-adding-a-new-api.md) · [Index](../README.md) · [Next: UI with API data →](19-ui-with-api-data.md)

CppLens does not use a navigation library. A screen is:

1. a `@Composable` function,
2. an entry in the `Screen` enum,
3. a branch in the `when` block in `MainApp.kt`,
4. optional shared state in `MainApp.kt` if it receives/sends data.

This chapter adds a complete **C++ Standards** screen, opened from Settings, that loads data from the API built in [chapter 17](17-adding-a-new-api.md) and shows a dropdown.

---

## 1. Decide what kind of screen it is

| Kind | Examples | Bottom bar? | Back arrow? |
|---|---|---|---|
| **Root tab** | Dashboard, History, Editor, Settings | Yes | No |
| **Auth flow** | Welcome, Login, Signup | No | Yes (or link) |
| **Pushed/detail** | Code Input, Documentation, Privacy, Standards | No | Yes |

For this example, Standards is a **pushed detail** reached from Settings.

---

## 2. Step 1 — Add the enum entry

`ui/screens/MainApp.kt`:

```kotlin
enum class Screen {
    Splash, Welcome, Login, Signup,
    Dashboard, History, CodeInput, Editor,
    Favorites, Shared, SentShares,
    Quizzes, CreateQuiz, QuizSubmit, QuizReport,
    MultiFile, TopUsers,
    Documentation, Settings, PrivacyPolicy,
    Standards                       // ← new
}
```

**Gotcha:** the `when (currentScreen)` in `CodeReviewerApp` is used as a **statement**, not an expression. Kotlin does **not** force it to be exhaustive, so if you forget to add a branch, the app compiles and simply renders **nothing** for that screen. Always test the new destination right after adding it.

---

## 3. Step 2 — Create the screen file

`ui/screens/standards/StandardsScreen.kt`:

```kotlin
package com.secure.codereviewer.ui.screens.standards

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.secure.codereviewer.ui.components.EmptyState
import com.secure.codereviewer.ui.components.ErrorState
import com.secure.codereviewer.ui.components.LoadingState
import com.secure.codereviewer.ui.components.StandardDropdown
import com.secure.codereviewer.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandardsScreen(
    onBack: () -> Unit,
    onUseStandard: (String) -> Unit = {}
) {
    val viewModel: StandardsViewModel = viewModel()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Load once when the screen enters composition.
    LaunchedEffect(Unit) { viewModel.load() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "C++ Standard",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Choose the language level",
                            style = MaterialTheme.typography.labelSmall,
                            color = CppThemeTextSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CppThemeSurface,
                    titleContentColor = CppThemeTextPrimary
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = CppThemeBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (val state = viewModel.state) {
                is StandardsUiState.Loading -> LoadingState("Loading standards…")

                is StandardsUiState.Error -> ErrorState(
                    message = state.message,
                    onRetry = viewModel::retry
                )

                is StandardsUiState.Success -> {
                    if (state.standards.isEmpty()) {
                        EmptyState("No standards available yet.")
                    } else {
                        StandardDropdown(
                            options = state.standards,
                            selected = viewModel.selected,
                            onSelect = viewModel::select
                        )

                        // Show the current choice in a calm summary card.
                        viewModel.selected?.let { chosen ->
                            Surface(
                                color = CppThemePrimarySubtle,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Selected: $chosen",
                                    modifier = Modifier.padding(16.dp),
                                    color = CppThemePrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        Button(
                            onClick = {
                                val chosen = viewModel.selected ?: return@Button
                                onUseStandard(chosen)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Using $chosen")
                                }
                            },
                            enabled = viewModel.selected != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text("Use this standard", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
```

### What this screen demonstrates

| Pattern | Where |
|---|---|
| Top bar with back | `TopAppBar(navigationIcon = ...)` |
| One-shot load | `LaunchedEffect(Unit) { viewModel.load() }` |
| Exhaustive state rendering | `when (val state = viewModel.state)` |
| Loading / error / empty | dedicated reusable components |
| Async dropdown | `StandardDropdown` (chapter 19) |
| Snackbar | `SnackbarHostState` + `rememberCoroutineScope` |
| Bottom action | `Spacer(weight)` + full-width `Button` |

**Do not** call `viewModel.load()` directly in the composable body. That would fire on every recomposition.

---

## 4. Step 3 — Add the `when` branch

In `CodeReviewerApp`:

```kotlin
Screen.Standards -> StandardsScreen(
    onBack = { currentScreen = Screen.Settings },
    onUseStandard = { standard ->
        pendingStandard = standard
        currentScreen = Screen.Settings
    }
)
```

Add the shared state near the other `remember` variables:

```kotlin
var pendingStandard by remember { mutableStateOf<String?>(null) }
```

Now the chosen value survives the trip back to Settings. To actually use it in the Editor, you must:

1. Pass it down to the Editor screen (add a parameter to `EditorScreen`), or
2. Store it in `EditorViewModel` when the Editor opens.

Example: pass it as a parameter.

```kotlin
Screen.Editor -> EditorScreen(
    ...,
    initialStandard = pendingStandard,
    ...
)
```

and in `EditorScreen`:

```kotlin
LaunchedEffect(initialStandard) {
    if (initialStandard != null) {
        // send it with the next analyze request, or display it in the top bar
    }
}
```

**Data-passing rule:** Compose data flows **down** via parameters and **up** via callbacks. `MainApp` is the owner because it is the only composable that stays alive across screens.

### Three ways a new screen gets data

| Need | Pattern |
|---|---|
| No data | Just add the branch |
| Screen **produces** a result | `onResult: (T) -> Unit` callback + `pending*` in `MainApp` |
| Screen **needs** an input | Add a parameter to the screen and store the input in `MainApp` |
| Screen shows a whole analysis/share | Pass one immutable `DocumentationPayload` through `pendingDoc`, plus `docOriginScreen` for Back |

---

## 5. Step 4 — Optional: make it a bottom-bar tab

Only root destinations belong in the bottom bar. If Standards should be a tab:

1. Add it to `showBottomBar`:

   ```kotlin
   val showBottomBar = currentScreen in listOf(
       Screen.Dashboard, Screen.History, Screen.Editor,
       Screen.Settings, Screen.Standards
   )
   ```

2. Add a `NavigationBarItem` in `ui/components/AppBottomNavigation.kt`:

   ```kotlin
   Triple(Screen.Standards, "Standards", Icons.Default.Rule)
   ```

3. Pick an icon that exists in `material-icons-extended` (e.g. `Rule`, `Tune`, `SettingsSuggest`).

Material guidelines recommend **3–5** bottom-bar destinations. Five is the maximum comfortable number; beyond that, use a navigation drawer.

---

## 6. Step 5 — Handle system back

As noted in [chapter 14](14-known-issues-and-roadmap.md), the app currently has **no** `BackHandler`, so the system back button exits from any screen. When you add a screen, add its parent mapping. In `CodeReviewerApp`:

```kotlin
import androidx.activity.compose.BackHandler

BackHandler(
    enabled = currentScreen !in listOf(Screen.Splash, Screen.Welcome, Screen.Dashboard)
) {
    currentScreen = when (currentScreen) {
        Screen.Login          -> Screen.Welcome
        Screen.Signup         -> Screen.Login
        Screen.CodeInput      -> Screen.Dashboard
        Screen.Editor         -> Screen.Dashboard
        Screen.Favorites      -> Screen.Dashboard
        Screen.Shared,
        Screen.SentShares     -> Screen.Dashboard
        Screen.Quizzes        -> Screen.Dashboard
        Screen.CreateQuiz     -> Screen.Quizzes
        Screen.QuizSubmit     -> Screen.Quizzes
        Screen.QuizReport     -> Screen.Quizzes
        Screen.MultiFile      -> Screen.Dashboard
        Screen.TopUsers       -> Screen.Dashboard
        Screen.Documentation  -> docOriginScreen
        Screen.PrivacyPolicy  -> Screen.Settings
        Screen.Standards      -> Screen.Settings
        Screen.History,
        Screen.Settings       -> Screen.Dashboard
        else                  -> currentScreen
    }
}
```

`enabled = false` lets Android handle back normally (exit the app from a root screen). This single block fixes navigation for the whole app — a high-value improvement.

---

## 7. Step 6 — Add tests and previews

### Preview

Previews let you see the screen in Android Studio without an emulator. There are currently none in the project; add one per new component:

```kotlin
@Preview(showBackground = true, backgroundColor = 0xFFF8FAFC)
@Composable
private fun StandardsScreenPreview() {
    CodeReviewerTheme {
        // Preview the stateless part, with fake data.
        StandardDropdown(
            options = listOf("C++11", "C++14", "C++17", "C++20", "C++23"),
            selected = "C++20",
            onSelect = {}
        )
    }
}
```

For screens with a ViewModel, previewing the whole screen is awkward because `viewModel()` needs an owner. The clean solution is to split the screen:

```kotlin
@Composable
fun StandardsScreen(...) {                 // stateful wrapper
    val vm: StandardsViewModel = viewModel()
    LaunchedEffect(Unit) { vm.load() }
    StandardsContent(
        state = vm.state,
        selected = vm.selected,
        onSelect = vm::select,
        onRetry = vm::retry,
        onBack = onBack,
        onUseStandard = onUseStandard
    )
}

@Composable
fun StandardsContent(...) { /* stateless, previewable, testable */ }
```

**This “stateful wrapper + stateless content” split is the single most useful Compose habit.** It enables previews, unit tests with `createComposeRule`, and reuse.

### UI test

```kotlin
@get:Rule
val rule = createComposeRule()

@Test
fun dropdown_shows_options() {
    rule.setContent {
        CodeReviewerTheme {
            StandardDropdown(
                options = listOf("C++17", "C++20"),
                selected = null,
                onSelect = {}
            )
        }
    }
    rule.onNodeWithText("C++ standard").performClick()
    rule.onNodeWithText("C++20").assertIsDisplayed()
}
```

(The project already has `androidx.compose.ui.test.junit4` in `androidTestImplementation`.)

---

## 8. Common mistakes when adding screens

| Mistake | Result | Fix |
|---|---|---|
| Added enum but no `when` branch | Blank screen, no crash | Add the branch; test immediately |
| Forgot `showBottomBar` | No bottom navigation | Add to the list if it is a root tab |
| Called `viewModel.load()` in the body | Request on every recomposition | Use `LaunchedEffect(Unit)` |
| Used `remember` for a selection | Selection lost on rotation | Keep it in the ViewModel or use `rememberSaveable` |
| Didn’t add a back arrow | User is trapped | `navigationIcon` or `BackHandler` |
| Passed data by capturing local state | Other screen can’t see it | Hoist to `MainApp` |
| New ViewModel assumed to be screen-scoped | State persists for the whole session | Remember: no Nav library → Activity scope |
| Hard-coded strings | No localization | Use `stringResource(R.string...)` |
| Forgot `contentDescription` | TalkBack cannot describe the icon | Add it |
| Screen has no loading/error state | Blank UI on failure | Model all four states |

---

## 9. If you outgrow manual navigation

The hand-written router currently handles 20 destinations. When you need deep links, typed arguments, per-screen ViewModel scoping or a real back stack, migrate to **Navigation-Compose**:

```kotlin
// gradle/libs.versions.toml
navigation-compose = { group = "androidx.navigation", name = "navigation-compose", version = "2.8.0" }

// MainApp.kt
val navController = rememberNavController()
NavHost(navController, startDestination = "dashboard") {
    composable("dashboard") { DashboardScreen(
        onNewAnalysis = { navController.navigate("code_input") }
    ) }
    composable("standards") { StandardsScreen(
        onBack = { navController.popBackStack() }
    ) }
    composable("editor?file={file}") { entry ->
        val file = entry.arguments?.getString("file")
        EditorScreen(...)
    }
}
```

Benefits you get for free:

- system back works,
- arguments are typed and survive recreation,
- ViewModels are scoped to the destination and cleared when popped,
- deep links.

Cost: a learning curve and a dependency. For this project it is the right next architectural step, but **not required** to add a screen today.

---

## 10. Screen checklist

- [ ] `Screen` enum entry added.
- [ ] File under `ui/screens/<feature>/`.
- [ ] `@Composable` screen with a `Scaffold` and a top bar.
- [ ] Back arrow wired to a parent screen.
- [ ] `BackHandler` mapping added (if not already global).
- [ ] `when` branch added and tested.
- [ ] `showBottomBar` updated if it is a root tab.
- [ ] Bottom-nav item added if it is a root tab.
- [ ] ViewModel owns durable state (not `remember`).
- [ ] Load triggered from `LaunchedEffect`, not the composable body.
- [ ] Loading / empty / error / success all rendered.
- [ ] Data passing uses parameters down + callbacks up.
- [ ] Strings in `strings.xml`.
- [ ] Icons have `contentDescription`.
- [ ] Preview exists for the stateless content.
- [ ] Works on rotation (or the limitation is documented).

---

[← Previous: Adding a new API](17-adding-a-new-api.md) · [Index](../README.md) · [Next: UI with API data →](19-ui-with-api-data.md)
