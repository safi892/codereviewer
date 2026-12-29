# 09 — History & offline cache

[← Previous: Authentication](08-authentication.md) · [Index](../README.md) · [Next: State, coroutines & performance →](10-state-and-concurrency.md)

The History tab lists past analyses. It combines **server pagination**, a **local JSON cache**, **client-side search**, and **infinite scroll**. It is the second-most-complex screen after the Editor and a good example of real-world list handling.

**Files:**

- `ui/screens/history/HistoryScreen.kt`
- `ui/screens/history/HistoryViewModel.kt`
- `data/local/HistoryStorage.kt`
- `data/repository/CodeRepository.kt` (`getHistory`, `getLocalHistory`)

---

## 1. Data shapes

The server returns `HistoryListResponse`:

```kotlin
data class HistoryListResponse(
    val items: List<HistoryEntry>,
    val total: Int,
    val limit: Int,
    val offset: Int
)
```

Each `HistoryEntry` has `id`, `input_code`, `commented_code`, `explanation`, `source`, `created_at`.

The UI wants something friendlier:

```kotlin
data class HistoryUiItem(
    val id: Int,
    val title: String,              // derived from the code
    val createdAtEpochMs: Long,     // parsed timestamp
    val source: String?,
    val inputCode: String,
    val commentedCode: String,
    val explanation: String
)
```

The mapping is done once per item on `Dispatchers.Default`:

```kotlin
private suspend fun List<HistoryEntry>.toUiItems(): List<HistoryUiItem> =
    withContext(Dispatchers.Default) { map(::toUiItem) }
```

### Title derivation

```kotlin
val firstLine = entry.input_code
    .lineSequence()
    .firstOrNull { it.isNotBlank() }
    ?.trim()
    ?.replace(WHITESPACE, " ")

title = when {
    firstLine.isNullOrBlank() -> "Analysis #${entry.id}"
    firstLine.length > 48      -> firstLine.take(48).trimEnd() + "..."
    else                       -> firstLine
}
```

The regex is a `private companion object` constant, so it is compiled once, not once per item.

### Time parsing

```kotlin
OffsetDateTime.parse(created_at).toInstant().toEpochMilli()
```

If parsing fails, it falls back to `System.currentTimeMillis()`, which makes the item display as “just now”. That is convenient but hides bad timestamps; a safer fallback would be `0` and a “unknown date” label.

`java.time` works on API 24 thanks to core-library desugaring (see [chapter 03](03-project-map-and-build.md#3-dependencies--what-each-one-is-for)).

---

## 2. ViewModel state

```kotlin
var items by mutableStateOf<List<HistoryUiItem>>(emptyList()); private set
var isLoading by mutableStateOf(false); private set
var errorMessage by mutableStateOf<String?>(null); private set
var hasMore by mutableStateOf(true); private set

private var offset = 0
private val limit = 20
private var fetchJob: Job? = null
```

Because the ViewModel is Activity-scoped, `items` survives leaving and returning to the tab. `loadInitial()` deliberately no-ops when `items` is already populated.

---

## 3. Loading sequence

```mermaid
sequenceDiagram
    participant S as HistoryScreen
    participant VM as HistoryViewModel
    participant R as CodeRepository
    participant C as HistoryStorage (cache)
    participant API as Backend

    S->>VM: loadInitial()
    VM->>C: getLocalHistory()
    C-->>VM: cached items (maybe null)
    VM->>VM: items = cached, hasMore = false
    VM->>R: getHistory(limit=20, offset=0)
    R->>API: GET /analyze/history
    alt success
        API-->>R: page 1
        R->>C: saveHistoryCache(page 1)   (offset == 0 only)
        R-->>VM: page 1
        VM->>VM: items = page 1, offset = n, hasMore = offset < total
    else failure
        API-->>R: error
        R-->>VM: throw
        VM->>VM: if items empty → read cache again / show error
    end
```

### `loadInitial()`

```kotlin
fun loadInitial() {
    if (items.isNotEmpty() || isLoading) return
    isLoading = true
    viewModelScope.launch {
        repository.getLocalHistory()?.let { cached ->
            items = cached.items.toUiItems()
            hasMore = false
        }
        fetch(reset = true)
    }
}
```

- Cache is shown **immediately**, so the tab feels instant.
- `hasMore = false` while showing cache prevents infinite-scroll from requesting page 2 based on stale data.
- Then the network refresh replaces the list.

### `fetch(reset)`

```kotlin
private fun fetch(reset: Boolean) {
    if (reset) fetchJob?.cancel()
    isLoading = true
    errorMessage = null
    if (reset) { offset = 0; hasMore = true }

    fetchJob = viewModelScope.launch {
        try {
            val response = repository.getHistory(limit, offset)
            val newItems = response.items.toUiItems()
            items = (if (reset) newItems else items + newItems)
                .distinctBy { it.id }        // server inserts can shift pages
            offset += response.items.size
            hasMore = response.items.isNotEmpty() && offset < response.total
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (items.isEmpty()) {
                val local = repository.getLocalHistory()
                if (local != null) {
                    items = local.items.toUiItems()
                    hasMore = false
                    errorMessage = "Showing cached history (offline)"
                } else {
                    errorMessage = e.message ?: "Failed to load history"
                }
            } else {
                errorMessage = e.message
            }
        } finally {
            isLoading = false
        }
    }
}
```

Key points:

- **Cancelling the previous job on refresh** prevents a slow stale response from overwriting a newer one.
- **`distinctBy { id }`** protects `LazyColumn` keys, which must be unique.
- **`offset` advances by the number of items received**, not the number of unique new items. That is correct for the server’s offset contract.
- **`hasMore`** stops when a page is empty or the running offset reaches `total`.
- Error handling is context-sensitive: with an empty list it tries the cache and shows an offline message; with a non-empty list it keeps the rows and sets `errorMessage`.

### A subtlety worth knowing

On the normal path, `loadInitial` has **already** filled `items` from cache before `fetch` runs. So if the network fails, `items` is not empty, and the `if (items.isEmpty())` offline branch is skipped. The user keeps seeing cached rows, but `errorMessage` is set and **the screen does not render an error row when rows exist**. In practice: you silently see stale cached history with no indication it is offline. The “Showing cached history (offline)” message is mostly reachable on `refresh()` when the list was empty.

This is a UX bug worth fixing — e.g. show a thin banner when `errorMessage != null` regardless of list content.

---

## 4. The offline cache

**File:** `data/local/HistoryStorage.kt`

### What is stored

```kotlin
private data class CachePayload(
    val items: List<HistoryEntry>,
    val total: Int,
    val timestamp: Long
)
```

Serialised with Gson into `cacheDir/history_cache.json`.

### Why `cacheDir` and not `SharedPreferences`

The old implementation stored 20 full analyses (code + commented code + explanation, often hundreds of KB) as a single JSON string inside `auth_prefs` — the same file as the login token. Consequences:

- every auth read on the main thread had to load the whole blob,
- every `apply()` rewrote the whole file,
- Android waits for pending `apply()` writes during `onPause`/`onStop`, causing jank,
- the JSON was parsed on the main thread.

Moving to a file fixed all four. This is documented in [../PERFORMANCE.md](../PERFORMANCE.md#6-history-cache-was-a-large-blob-in-the-auth-sharedpreferences-file).

### Atomic writes

```kotlin
val tmp = File(appContext.cacheDir, "$FILE_NAME.tmp")
tmp.writeText(json)
tmp.renameTo(cacheFile)
```

A crash mid-write leaves the old cache intact instead of a truncated JSON file.

### Threading

Both read and write are `suspend` functions wrapped in `withContext(Dispatchers.IO)`. Callers in the ViewModel are already in a coroutine, so nothing touches the main thread.

### Legacy migration

`removeLegacyCache()` checks `auth_prefs` for the old keys (`history_cache`, `history_total`, `history_timestamp`) and removes them once. On logout, `clearHistoryCache()` deletes the file and runs this cleanup.

### Limitations

- Only the **first page** (`offset == 0`) is cached.
- No TTL: `timestamp` is stored but never read.
- `cacheDir` can be cleared by Android at any time (that is the point of a cache).
- No per-user separation — the cache is cleared on logout, which covers the normal case.

---

## 5. The UI

### Search

```kotlin
val filteredItems by remember {
    derivedStateOf {
        val q = query.trim()
        if (q.isBlank()) viewModel.items
        else viewModel.items.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.inputCode.contains(q, ignoreCase = true)
        }
    }
}
```

- `derivedStateOf` avoids recomputing on unrelated recompositions.
- Search is **in-memory only** — it filters loaded pages. It does not query the server.
- Matching the full `inputCode` means a search can match code that is not visible in the row. That is a feature, but can be surprising.

### Infinite scroll

```kotlin
LaunchedEffect(listState) {
    snapshotFlow {
        val info = listState.layoutInfo
        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
        val nearEnd = info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 3
        nearEnd to info.totalItemsCount
    }
        .distinctUntilChanged()
        .filter { (nearEnd, _) -> nearEnd }
        .collect { viewModel.loadMore() }
}
```

- `snapshotFlow` converts Compose layout state into a Flow.
- `distinctUntilChanged()` prevents repeated calls while sitting at the bottom.
- The old code called `loadMore()` **inside item content**, i.e. during composition — a side effect that could fire on every recomposition. This is the correct pattern.

### List states

| Condition | Rendered |
|---|---|
| Loading + empty | centered spinner |
| Error + empty | “Unable to load history”, message, Retry button |
| Empty filter | “No reviews yet…” or “No matches found.” |
| Rows | `itemsIndexed` with `key = item.id`, `contentType` |
| Loading + non-empty | small spinner at the bottom |

### Row content

```kotlin
AnalysisHistoryItem(
    name = historyItem.title,
    date = "$sourceLabel · $relativeTime",
    status = "Verified",          // hard-coded
    statusColor = CppThemeSuccess,
    onClick = { onItemClick(historyItem) }
)
```

- `sourceLabel` capitalises `source` or falls back to “Android”.
- `formatRelativeTime` produces “just now”, “5m ago”, “3h ago”, “2d ago”.
- The green “Verified” badge is not real verification; it is decorative.

### Tapping a row

`HistoryScreen` calls `onItemClick(item)`. `MainApp` builds one `DocumentationPayload` with `DocumentationPayload.fromHistory(...)` and opens **Documentation**:

```kotlin
pendingDoc = DocumentationPayload.fromHistory(
    explanation = historyItem.explanation,
    commentedCode = historyItem.commentedCode,
    inputCode = historyItem.inputCode,
    optimizedCode = historyItem.optimizedCode,
    optimizationVerified = historyItem.optimizationVerified,
    speedup = historyItem.speedup,
    optimizationNote = historyItem.optimizationNote,
    fileName = historyItem.title
)
docOriginScreen = Screen.History
currentScreen = Screen.Documentation
```

So the Documentation back arrow returns to History. Optimized code and its metadata are used when present in the history entry. The function list is rebuilt from the saved commented code (`deriveFunctionsFromCommentedCode`), because the server does not store the `functions[]` array in history.

### Dead code

`HistoryScreen.kt` also defines a private `HistoryInspectionSheet` (tabs: Explanation / Commented Code / Raw Source, plus “Open in IDE Editor”) that is **never called**. It was likely the original detail UI before Documentation took over. Deleting it would remove ~250 lines.

---

## 6. What is missing (good exercises)

| Missing | How to add |
|---|---|
| Offline/refresh banner | Render a slim `Surface` when `errorMessage != null`, independent of row count |
| Delete a history item | New `DELETE /analyze/history/{id}` + remove from `items` and cache |
| Clear all history | Button in Settings calling a new endpoint + `HistoryStorage.clearHistoryCache()` |
| Server-side search | Add a `q` query parameter and reset pagination on change |
| Pull-to-refresh | Material 3 `PullToRefreshBox` around the `LazyColumn` |
| Real status | Add a field to `HistoryEntry` and display it |
| Cache TTL | Compare `timestamp` with `System.currentTimeMillis()` before showing cache |
| Per-user cache file | Include the user id in the filename |

---

## 7. Mental model

1. The **server** is the source of truth; it paginates 20 at a time.
2. The **ViewModel** owns the list, offsets and loading flags; it merges pages and de-duplicates by id.
3. The **cache** is a best-effort copy of page 1, used to show something instantly and survive offline launches.
4. The **screen** only filters, renders states, and triggers `loadMore` at the bottom.

If you keep those four jobs separate, list features stay manageable.

---

[← Previous: Authentication](08-authentication.md) · [Index](../README.md) · [Next: State, coroutines & performance →](10-state-and-concurrency.md)
