# 19 — New UI with API data

[← Previous: Adding a new screen](18-adding-a-new-screen.md) · [Index](../README.md) · [Next: Function-level breakdown research →](20-function-level-breakdown-research.md)

This chapter is the UI half of the previous two: how to turn API data into polished, robust Compose UI. The running example is an **async dropdown** (options loaded from the server), then the same patterns applied to forms, dialogs, snackbars and lists.

Everything here works with the dependencies already in the project. No new library is required.

---

## 1. The mental model

```
        ┌──────────────────────────────┐
        │  ViewModel                   │
        │  state: Loading/Success/Error│
        │  selected: String?           │
        │  load() / select() / retry() │
        └──────────────┬───────────────┘
                       │ state (read-only)
                       ▼
        ┌──────────────────────────────┐
        │  Screen (stateful wrapper)   │
        │  viewModel() + LaunchedEffect│
        └──────────────┬───────────────┘
                       │ plain values + callbacks
                       ▼
        ┌──────────────────────────────┐
        │  Content (stateless)         │
        │  dropdown / states / cards   │
        └──────────────────────────────┘
```

Three rules make this work:

1. **One owner per piece of state.** Selection lives in the ViewModel. Expansion (`expanded`) lives in the dropdown, because nobody else cares.
2. **Data down, events up.** The dropdown receives `options`, `selected`, `onSelect`; it never calls the network or the ViewModel.
3. **Render every state.** Loading, empty, error and success are all first-class UI.

---

## 2. Reusable state views

Create `ui/components/StateViews.kt`:

```kotlin
package com.secure.codereviewer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.secure.codereviewer.ui.theme.*

@Composable
fun LoadingState(
    message: String = "Loading…",
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(strokeWidth = 2.dp, color = CppThemePrimary)
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = CppThemeTextSecondary
            )
        }
    }
}

@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CloudOff,
            contentDescription = null,
            tint = CppThemeError,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = "Something went wrong",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = CppThemeTextPrimary
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = CppThemeTextSecondary,
            textAlign = TextAlign.Center
        )
        OutlinedButton(onClick = onRetry, shape = MaterialTheme.shapes.small) {
            Text("Retry")
        }
    }
}

@Composable
fun EmptyState(
    message: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Inbox,
            contentDescription = null,
            tint = CppThemeTextTertiary,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = CppThemeTextSecondary,
            textAlign = TextAlign.Center
        )
    }
}
```

These are intentionally generic. Every new API-backed screen should reuse them instead of inventing its own spinner.

---

## 3. The async dropdown

Create `ui/components/StandardDropdown.kt`:

```kotlin
package com.secure.codereviewer.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier

/**
 * Read-only Material 3 exposed dropdown.
 * The options come from the caller; this component performs no I/O.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandardDropdown(
    options: List<String>,
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "C++ standard",
    placeholder: String = "Select a standard",
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selected ?: "",
            onValueChange = {},                 // read-only: selection happens in the menu
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                // Material3 1.3+ (Compose BOM 2024.09.00):
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = enabled)
                // Older Material3: .menuAnchor()
                .fillMaxWidth()
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
```

### Version note

`MenuAnchorType` exists in **Material 3 1.3.0+**, which is what Compose BOM `2024.09.00` resolves to. If you upgrade or downgrade the BOM:

- **Older:** use `Modifier.menuAnchor()` with no arguments.
- **Newer:** `MenuAnchorType.PrimaryNotEditable` is the correct type for a read-only field.

The compiler will tell you which one it expects.

### Why `readOnly = true`?

It tells accessibility services the field is a picker, not a search box, and prevents the keyboard from appearing on tap. The menu handles selection.

### Why keep `expanded` local?

It is ephemeral: closing the screen discards it. Putting it in the ViewModel would add noise. `remember` is the right scope. If you needed it to survive rotation (you almost never do), use `rememberSaveable`.

---

## 4. A generic dropdown with API values and human labels

APIs often want machine values (`"roman_urdu"`) while the UI shows human labels (`"Roman Urdu"`). Model that explicitly:

```kotlin
data class DropdownOption<T>(
    val value: T,
    val label: String
)
```

```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> OptionDropdown(
    options: List<DropdownOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.value == selected }?.label ?: ""

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        onSelect(option.value)
                        expanded = false
                    }
                )
            }
        }
    }
}
```

Usage for the output language the API already supports:

```kotlin
val languages = remember {
    listOf(
        DropdownOption("english", "English"),
        DropdownOption("roman_urdu", "Roman Urdu")
    )
}
var outputLanguage by rememberSaveable { mutableStateOf("english") }

OptionDropdown(
    options = languages,
    selected = outputLanguage,
    onSelect = { outputLanguage = it },
    label = "Explanation language"
)
```

Then pass `outputLanguage` into the analyze request. The backend and `EditorViewModel.selectedOutputLanguage` already accept `roman_urdu`; the picker exists in `EditorScreen` but is hidden behind `enableRomanUrdu = false`, so it is not visible in the current build.

**Never** display the raw API value to users, and never send the human label to the API.

---

## 5. Searchable dropdown (many options)

For long lists (hundreds of files/standards), make the text field editable and filter locally:

```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchableDropdown(
    options: List<String>,
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Search"
) {
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    // Recompute only when the source list or the query changes.
    val filtered = remember(options, query) {
        if (query.isBlank()) options
        else options.filter { it.contains(query, ignoreCase = true) }
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = if (expanded) query else (selected ?: ""),
            onValueChange = {
                query = it
                expanded = true
            },
            singleLine = true,
            label = { Text(label) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryEditable)
                .fillMaxWidth()
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                query = ""
            }
        ) {
            if (filtered.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No matches") },
                    onClick = {},
                    enabled = false
                )
            } else {
                filtered.take(50).forEach { option ->   // cap rendering work
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onSelect(option)
                            expanded = false
                            query = ""
                        }
                    )
                }
            }
        }
    }
}
```

Key details:

- `PrimaryEditable` (not `PrimaryNotEditable`) because the anchor accepts typing.
- Reset `query` on dismiss so the next open starts fresh.
- Cap the rendered items (`take(50)`) — `ExposedDropdownMenu` is a column, not a lazy list, so thousands of rows will jank.
- Local filtering is instant. If the list is server-side, debounce a request instead (see [chapter 06 §6](06-the-editor.md#6-live-syntax-validation) for the exact debounce pattern).

---

## 6. Form + POST example

The UI for the `FeedbackViewModel` from [chapter 17 §6](17-adding-a-new-api.md#6-step-5--add-a-post-endpoint-form-submission):

```kotlin
import kotlin.math.roundToInt

@Composable
fun FeedbackScreen(
    viewModel: FeedbackViewModel = viewModel(),
    onBack: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Feedback") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = viewModel.message,
                onValueChange = viewModel::onMessageChange,
                label = { Text("Message") },
                placeholder = { Text("What could be better?") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                enabled = !viewModel.isSubmitting,
                isError = viewModel.errorMessage != null,
                supportingText = viewModel.errorMessage?.let { msg ->
                    { Text(msg) }
                }
            )

            Text(
                text = "Rating: ${viewModel.rating} / 5",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )

            Slider(
                value = viewModel.rating.toFloat(),
                onValueChange = { viewModel.onRatingChange(it.roundToInt()) },
                valueRange = 1f..5f,
                steps = 3,
                enabled = !viewModel.isSubmitting
            )

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = {
                    viewModel.submit {
                        scope.launch {
                            snackbarHostState.showSnackbar("Thanks for the feedback!")
                        }
                    }
                },
                enabled = viewModel.canSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                if (viewModel.isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Send feedback", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
```

Form rules demonstrated:

| Rule | Implementation |
|---|---|
| Disable while submitting | `enabled = !isSubmitting` |
| Disable until valid | `enabled = canSubmit` |
| Show server errors inline | `supportingText` + `isError` |
| Confirm success | Snackbar |
| Don’t lose typed text on failure | Text lives in the ViewModel |
| Prevent double submit | `if (!canSubmit) return` in the VM |

---

## 7. Confirmation dialog

Use `AlertDialog` for destructive or irreversible actions:

```kotlin
var showConfirm by remember { mutableStateOf(false) }

if (showConfirm) {
    AlertDialog(
        onDismissRequest = { showConfirm = false },
        icon = { Icon(Icons.Default.Delete, contentDescription = null) },
        title = { Text("Delete this analysis?") },
        text = { Text("It will be removed from your history. This cannot be undone.") },
        confirmButton = {
            TextButton(
                onClick = {
                    showConfirm = false
                    onDelete()
                }
            ) {
                Text("Delete", color = CppThemeError)
            }
        },
        dismissButton = {
            TextButton(onClick = { showConfirm = false }) {
                Text("Cancel")
            }
        }
    )
}
```

Guidelines:

- The confirm button names the action (**“Delete”**, not “OK”).
- Destructive actions use the error colour.
- The dialog state is local and ephemeral → `remember`.
- The **action itself** (network call) lives in the ViewModel, not the dialog.

---

## 8. Snackbar vs Toast

The existing app uses `Toast` (copy actions, edit errors). Toasts are fire-and-forget and cannot be undone. Prefer `Snackbar` when:

- the action can be undone (delete → **Undo**),
- you want a visible, themed message,
- accessibility matters (snackbars are announced better).

Pattern:

```kotlin
val snackbarHostState = remember { SnackbarHostState() }
val scope = rememberCoroutineScope()

Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { ... }

// On an event:
scope.launch {
    snackbarHostState.showSnackbar(
        message = "Analysis deleted",
        actionLabel = "Undo",
        duration = SnackbarDuration.Short
    ).let { result ->
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete()
    }
}
```

Important: `showSnackbar` is a `suspend` function and must be called from a coroutine, **not** from the composable body.

---

## 9. Lists fed by an API

The History screen is the reference implementation ([chapter 09](09-history-and-offline-cache.md)). The essential skeleton:

```kotlin
LazyColumn(state = listState) {
    when {
        isLoading && items.isEmpty() -> item { LoadingState() }
        error != null && items.isEmpty() -> item {
            ErrorState(error!!, onRetry = viewModel::refresh)
        }
        items.isEmpty() -> item { EmptyState("Nothing here yet") }
        else -> itemsIndexed(items, key = { _, it -> it.id }) { _, item ->
            RowItem(item, onClick = { ... })
        }
    }
}
```

Rules:

- stable `key` for every item,
- never call `loadMore()` inside item content; use `snapshotFlow` ([chapter 09 §5](09-history-and-offline-cache.md#infinite-scroll)),
- render loading/error/empty as list **items**, so they scroll with content,
- `contentType` when rows differ.

---

## 10. State survival: rotation and process death

| State | Put it in | Survives rotation? | Survives process death? |
|---|---|---|---|
| Loaded options / selection used by logic | ViewModel | ✅ | ❌ (unless `SavedStateHandle`) |
| Dialog open/closed | `remember` | ❌ | ❌ |
| Dropdown expanded | `remember` | ❌ | ❌ |
| Text field in a form | ViewModel | ✅ | ❌ |
| Simple screen preference | `rememberSaveable` | ✅ | ✅ |

If a selection must survive process death, use `SavedStateHandle`:

```kotlin
class StandardsViewModel(
    private val repository: MetaRepository = MetaRepository(),
    private val savedState: SavedStateHandle
) : ViewModel() {
    var selected by mutableStateOf(savedState.get<String>("selected"))
        private set

    fun select(value: String) {
        selected = value
        savedState["selected"] = value
    }
}
```

With `viewModel()`, the default factory supplies `SavedStateHandle` automatically when the ViewModel constructor requests it.

---

## 11. Accessibility

| Requirement | How |
|---|---|
| The picker has a name | `label = { Text("C++ standard") }` |
| The current value is announced | `OutlinedTextField(value = selected ?: "", readOnly = true)` |
| Icons are described | `contentDescription = "Back"` etc.; `null` for decorative |
| Errors are announced | `isError = true` + `supportingText` |
| Touch targets ≥ 48dp | Material buttons/fields already comply; custom clickable rows must set `defaultMinSize` |
| No colour-only meaning | Pair red/green with an icon + text (as `SyntaxValidationBar` does) |
| Large font support | Test with **Settings → Display → Font size: Largest**; avoid fixed-height rows around text |

Test once with **TalkBack** enabled (`Settings → Accessibility`). A dropdown that cannot be operated without sight is a bug, not a polish item.

---

## 12. Edge cases to design for

| Case | Expected behaviour |
|---|---|
| Options list is empty | Show `EmptyState`, disable the confirm button |
| One option | Still show the dropdown; optionally auto-select it |
| Very long option labels | `maxLines = 1`, `overflow = Ellipsis` inside the row |
| Duplicate options | De-duplicate in the ViewModel (`distinct()`) and use the value as key |
| Server returns an unknown value | Don’t crash: show it as “Unknown (value)” or ignore it |
| Network fails after a selection | Keep the selection; show a retry affordance for the list only |
| User rotates mid-request | ViewModel survives; `LaunchedEffect(Unit)` re-runs on the new composition — guard duplicate loads |
| User taps confirm twice | Disable during submit + VM guard |
| Screen leaves during request | ViewModel keeps running (Activity-scoped); UI state is still valid when you return |
| Backend returns 401 | Show “Session expired”; ideally log out globally |

---

## 13. Do / Don’t

| Do | Don’t |
|---|---|
| Put API data in a ViewModel | Call Retrofit from a composable |
| Render a sealed `UiState` | Guess state from three booleans |
| Pass values down, callbacks up | Let a child mutate parent state |
| Keep ephemeral UI state (`expanded`) local | Put every flag in the ViewModel |
| Reuse `LoadingState` / `ErrorState` / `EmptyState` | Invent a new spinner per screen |
| Use `remember(options, query)` for filtering | Filter a large list on every recomposition |
| Reset search on dismiss | Leave stale query text |
| Cap long dropdowns (`take(50)`) | Render 5,000 `DropdownMenuItem`s |
| Use stable list keys | Use list index as key |
| Handle empty + error explicitly | Show a blank screen |
| Test rotation and large fonts | Assume the default device is representative |

---

## 14. Full checklist for a new API-driven UI

- [ ] Options/values come from the ViewModel, not the composable.
- [ ] Selection is stored in the ViewModel (or `rememberSaveable` if purely visual).
- [ ] Dropdown is stateless except for `expanded`/`query`.
- [ ] Labels are human-readable; API values are hidden.
- [ ] Loading, empty, error and success states all render.
- [ ] Retry is available on error and does not stack requests.
- [ ] Long lists are filtered and capped.
- [ ] Icons have `contentDescription`.
- [ ] Field has a visible label; errors use `isError` + `supportingText`.
- [ ] Submit button is disabled while invalid or in flight.
- [ ] Success is confirmed (snackbar/toast).
- [ ] Failure is shown inline, not swallowed.
- [ ] Rotation does not lose the selection or typed text.
- [ ] Large font size does not clip labels.
- [ ] A `@Preview` exists for the stateless component.
- [ ] No new dependency was needed; Material 3 covers all of this.

---

[← Previous: Adding a new screen](18-adding-a-new-screen.md) · [Index](../README.md) · [Next: Function-level breakdown research →](20-function-level-breakdown-research.md)
