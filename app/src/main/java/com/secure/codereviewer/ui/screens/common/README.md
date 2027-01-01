# Shared Compose UI

These files are optional building blocks for screens. They are intentionally isolated under `ui/screens/common`; existing screens and networking are not changed.

## Included

- `cards/CommonCards.kt`: `CommonCard`, `MetricCard`, and `ActionCard`.
- `inputs/CommonSearchField.kt`: controlled search input with clear and keyboard actions.
- `inputs/CommonDropdown.kt`: controlled, typed dropdown with an empty-options state.
- `buttons/CommonButtons.kt`: primary loading action and secondary outlined action.
- `feedback/ApiUiState.kt`: loading, empty, error, and request-state presentation.

## Typical use

```kotlin
var query by remember { mutableStateOf("") }
CommonSearchField(query = query, onQueryChange = { query = it })

CommonDropdown(
    options = filters,
    selectedOption = selectedFilter,
    onOptionSelected = { selectedFilter = it },
    optionLabel = { it.displayName },
    label = "Filter"
)

ApiUiStateContent(state = screenState, onRetry = viewModel::reload) { items ->
    if (items.isEmpty()) {
        EmptyState(title = "Nothing here yet", message = "Try a different search.")
    } else {
        // Render the screen-specific content here.
    }
}
```

`ApiUiState` only describes presentation state. Retrofit calls, response parsing, error mapping, and dispatchers should stay in the data/repository layer. A screen or ViewModel can map those results to `Loading`, `Success(value)`, or `Failure(message)`.

## Screen and interaction building blocks

- `screens/CommonScreenScaffold.kt`: app bar, optional back action, action slot, bottom bar, floating action button, and scaffold insets.
- `lists/CommonListRow.kt`: reusable icon/title/subtitle row with optional click and trailing content.
- `dialogs/CommonConfirmDialog.kt`: confirm/cancel dialog with destructive-action styling.
- `inputs/CommonTextFields.kt`: general text field and show/hide password field.
- `filters/CommonFilterChips.kt`: horizontally scrolling single-choice filters.
- `controls/CommonSwitchRow.kt`: caller-controlled setting switch row.
- `controls/CommonStatusBadge.kt`: neutral/success/warning/error badge matching the app palette.

### Screen scaffold example

```kotlin
CommonScreenScaffold(
    title = "Saved analyses",
    onNavigateBack = onBack,
    actions = {
        IconButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
        }
    }
) { innerPadding ->
    LazyColumn(contentPadding = innerPadding) {
        // Screen-specific rows and content.
    }
}
```

These are primitives rather than finished feature screens. Keep screen-specific navigation, form validation, persistence, and API calls in the screen/ViewModel/repository that owns them.
