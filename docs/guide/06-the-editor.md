# 06 — The editor explained

[← Previous: Screens tour](05-screens-tour.md) · [Index](../README.md) · [Next: Data & networking →](07-data-and-networking.md)

The Editor is where the app earns its keep: a real code editor, live syntax checking, AI analysis, loop optimization and file I/O. This is the most complex part of the codebase, so it gets the longest chapter.

**Files:**

- `ui/screens/editor/EditorScreen.kt` (~1,080 lines) — the UI.
- `ui/screens/editor/EditorViewModel.kt` (~320 lines) — state and orchestration.
- `util/EditorSetup.kt` (~120 lines) — Sora/TextMate initialisation.

---

## 1. Why Sora?

Android has no built-in code editor. **Sora Editor** (`io.github.Rosemoe.sora-editor`) is a mature open-source editor View with:

- syntax highlighting via **TextMate** grammars,
- line numbers, word wrap, text-size control,
- an internal background analyzer thread,
- `release()` to stop that thread.

It is a classic `View`, not a Compose component, so it is embedded with `AndroidView` ([primer §6](02-android-compose-primer.md#6-androidview-embedding-a-classic-view)).

---

## 2. The view stack

```
EditorScreen (Composable)
└── Scaffold
    ├── TopAppBar
    │     title: filename + Saved/Unsaved dot
    │     actions: New · Open · Save · Multi · Star · More
    │              More menu: Share code · Save As · Send back (return mode)
    ├── Column
    │     ├── SyntaxValidationBar        (animated visibility)
    │     ├── Box(weight 1f)
    │     │     └── AndroidView → Sora CodeEditor
    │     └── Surface (bottom bar)
    │           Row: [Optimize] [Analyze Code]
    └── ModalBottomSheet (conditionally, see §9)
```

---

## 3. EditorSetup: making the first frame fast

The C++ TextMate grammar is a ~550 KB JSON file. Parsing it inside `AndroidView.factory` on the main thread froze the UI. `EditorSetup` splits the work into three phases:

| Function | Runs on | Does |
|---|---|---|
| `preload(context)` | `Dispatchers.IO` | Registers the asset resolver, loads `languages.json`, parses the C++ grammar **only if not already registered**, loads and applies the theme. Guarded by a `Mutex` + `@Volatile` flag so it happens once. |
| `createLanguage(context)` | `Dispatchers.Default` | Calls `preload` (no-op if done), then creates the per-editor `TextMateLanguage`. |
| `applyBaseSettings(editor)` | Main | Cheap: word wrap, pinned line numbers, 14sp text. |
| `applyTo(editor, language)` | Main | Builds the `TextMateColorScheme` and calls `setEditorLanguage`. |

`MainActivity` calls `preload` at startup. `EditorScreen` then does:

```kotlin
LaunchedEffect(editorRef) {
    val editor = editorRef ?: return@LaunchedEffect
    val language = EditorSetup.createLanguage(context)   // off main
    EditorSetup.applyTo(editor, language)                // main
}
```

**Why the double registration check?** `grammarRegistry.loadGrammars("textmate/languages.json")` may already have registered `source.cpp`. Only if `findGrammar("source.cpp")` returns null does the code parse the grammar manually. The old version always parsed twice.

**Flow and Sora are mutually exclusive.** TextMate uses Flow for tokenisation, so Sora’s incremental analyzer is disabled when a TextMate language is set. That is expected.

---

## 4. `EditorViewModel` state at a glance

| Group | Property | Meaning |
|---|---|---|
| Content | `currentContent` | Latest text snapshot |
| | `currentFileName` | Display name, default `main.cpp` |
| | `currentUri` | SAF Uri if the file is backed by disk |
| | `externalContentVersion` | Counter bumped when the VM replaces the text |
| Optimization | `isOptimizationEnabled` | Flag: also optimize during Analyze (no visible switch; defaults to false) |
| | `isOptimizing`, `optimizationResult`, `defects` | In-flight flag + last result + supplementary defect checks |
| Validation | `isValidating`, `isSyntaxValid`, `validationMessage`, `validationErrorLine`, `currentSuggestedFix` | Server syntax feedback |
| Analysis | `isAnalyzing`, `analysisError`, `selectedOutputLanguage`, `lastExplanation`, `lastCommentedCode`, `lastAnalysisResponse`, `needsReview` | AI result |
| Sheet | `selectedResultTab`, `showResultsSheet` | Bottom-sheet UI state |
| Internal | `validationInput` | `MutableStateFlow<String>` feeding the debounce pipeline |

The VM uses Compose `mutableStateOf` directly, so the UI observes it without adapters.

---

## 5. Text synchronisation

Naively, you might do this on every keystroke:

```kotlin
editor.subscribeEvent(ContentChangeEvent::class.java) { _, _ ->
    viewModel.currentContent = editor.text.toString()   // copies the whole document
}
```

For a 2,000-line file that is a large string allocation **per character**, plus a full recomposition. The app avoids it with a three-way design.

### Direction 1 — typing: editor → ViewModel (debounced)

```kotlin
val editorChanges = remember {
    MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
}

// in AndroidView.factory
subscribeEvent(ContentChangeEvent::class.java) { _, _ -> editorChanges.tryEmit(Unit) }

LaunchedEffect(editorChanges) {
    editorChanges
        .debounce(250)
        .collect {
            editorRef?.takeIf { !it.isReleased }?.let { editor ->
                editorViewModel.onEditorTextChanged(editor.text.toString())
            }
        }
}
```

- The event handler does the cheapest possible thing: emit a signal.
- After the user pauses for 250 ms, **one** full-text copy happens.
- `DROP_OLDEST` + capacity 1 means a burst of keystrokes cannot queue up work.
- The event handler runs on the main thread; `debounce` runs on the `LaunchedEffect` coroutine (Main), and `toString()` of an editor document is fast enough after a pause.

### Direction 2 — programmatic change: ViewModel → editor

When the VM replaces the text (open file, auto-fix, new file, code passed from another screen), it bumps `externalContentVersion`:

```kotlin
private fun setContentFromViewModel(text: String) {
    currentContent = text
    externalContentVersion++
    validationInput.value = text
}
```

The screen reacts:

```kotlin
LaunchedEffect(editorViewModel.externalContentVersion, editorRef) {
    val editor = editorRef ?: return@LaunchedEffect
    if (editorViewModel.externalContentVersion == 0) return@LaunchedEffect
    editor.setText(editorViewModel.currentContent)
}
```

Typing does **not** bump the version, so text never bounces back into the editor while the user types (which would move the cursor and fight the user).

### Direction 3 — actions: explicit flush

Debounce means the ViewModel can be up to 250 ms stale. Before any action that needs the exact text, the screen flushes:

```kotlin
editorViewModel.syncFromEditor(editorRef?.text?.toString())
```

`syncFromEditor` only updates if the text actually differs. This is called before Analyze, Optimize, Save, Save As, Star, Share, and Send back.

### The trade-off

If the user types and leaves the screen within 250 ms, the final keystrokes are lost (the VM snapshot is stale, and the view is recreated from the VM next time). Pressing Analyze/Save first avoids this. A more robust design would flush in a `DisposableEffect { onDispose { ... } }` or use Sora’s undo manager.

---

## 6. Live syntax validation

### The pipeline (in the VM constructor)

```kotlin
init {
    viewModelScope.launch {
        validationInput
            .debounce(500)                 // wait for a pause
            .distinctUntilChanged()        // ignore identical text
            .collectLatest { validate(it) }// cancel in-flight work on new text
    }
}
```

`validationInput` is fed by:

- `onEditorTextChanged` (typing, already debounced 250 ms),
- `setContentFromViewModel` (opened/fixed text, immediate).

So the sequence after a pause is: 250 ms → VM text updated → 500 ms → `/validate-code`.

### What `validate()` does

```kotlin
if (text.isBlank()) { /* reset state */ return }

isValidating = true
try {
    val response = repository.validateCode(text)
    isSyntaxValid     = response.valid
    validationMessage = response.message
    validationErrorLine = response.line
    currentSuggestedFix = response.suggested_fix
} catch (e: CancellationException) {
    throw e                       // never swallow cancellation
} catch (_: Exception) {
    validationMessage = null      // network failure: stay quiet
    currentSuggestedFix = null
} finally {
    isValidating = false
}
```

`collectLatest` cancels the previous `validate` call when new text arrives, and the rethrown `CancellationException` lets that cancellation propagate correctly.

### The bar

`SyntaxValidationBar` is an `AnimatedVisibility` block that appears when validating, when a message exists, or when a fix is available. States:

| State | Colour | Content |
|---|---|---|
| Validating | muted | spinner + “Validating C++ syntax...” |
| Valid | green | check icon + server message (fallback “Syntax OK”) |
| Invalid | red | error icon + message |
| Fix available | any | adds an **Auto-Fix** button |

**Auto-Fix** calls `applySuggestedFix()`:

```kotlin
val fix = currentSuggestedFix ?: return
currentSuggestedFix = null
validationMessage = "Auto-fix applied"
isSyntaxValid = true
setContentFromViewModel(fix.code)   // replaces the entire document
```

The server sends both a complete corrected `code` and a list of `edits`; the app uses only `code`. `validationErrorLine` is stored but **not highlighted** in the editor — a good future improvement.

**Gotcha:** on network failure the bar simply hides (`validationMessage = null`), so a dead backend is indistinguishable from “no issues”. Only the Analyze action surfaces connectivity errors loudly.

---

## 7. Analyze

### Entry point

Ways to arrive at the Editor with content: from Code Input (pasted or loaded), Favourites, Shared/SentShares (edit and send back), or Documentation (Open in Code Editor). `MainApp` sets `pendingEditorContent` and `pendingEditorFileName` and bumps `pendingEditorContentKey`; `EditorScreen` calls `openContent(...)`.

Pressing **Analyze Code**:

```kotlin
editorViewModel.syncFromEditor(editorRef?.text?.toString())
editorViewModel.analyzeCurrentCode { result, opt ->
    if (onOpenDocumentation != null) {
        onOpenDocumentation(
            DocumentationPayload.fromAnalysis(
                result,
                opt,
                editorViewModel.currentFileName,
                editorViewModel.defects
            )
        )
    } else {
        editorViewModel.showResultsSheet = true
    }
}
```

### Inside the ViewModel

```kotlin
fun analyzeCurrentCode(onAnalysisComplete: (AnalyzeResponse, OptimizeResponse?) -> Unit = { _, _ -> }) {
    if (isAnalyzing || currentContent.isBlank()) return
    isAnalyzing = true
    analysisError = null
    // ... clear old results ...

    val code = currentContent                 // snapshot: later typing cannot change the request
    val runOptimization = isOptimizationEnabled

    viewModelScope.launch {
        try {
            val (result, opt, found) = coroutineScope {
                val checked = async {
                    try { repository.getDefects(code) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { null }      // supplementary, never fatal
                }
                val optimization = if (runOptimization) {
                    isOptimizing = true
                    async {
                        try { repository.optimizeCode(code) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { null }      // optimization is optional
                        finally { isOptimizing = false }
                    }
                } else null

                val analysis = repository.analyzeCode(code = code, outputLanguage = selectedOutputLanguage)
                Triple(analysis, optimization?.await(), checked.await())
            }

            lastExplanation  = result.explanation
            lastCommentedCode = result.commented_code
            lastAnalysisResponse = result
            needsReview      = result.needs_review == true
            optimizationResult = opt
            defects = found
            selectedResultTab = 0
            onAnalysisComplete(result, opt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            analysisError = e.message ?: "Failed to analyze code"
        } finally {
            isOptimizing = false
            isAnalyzing = false
        }
    }
}
```

Key design points:

1. **Snapshot** `code` before launching. Typing during the 30–300 second call cannot change what is sent.
2. **`/analyze`, `/optimize` (when enabled), and `/defects` run concurrently** with `async`. Total wait ≈ the slower call instead of the sum.
3. **Structured concurrency**: if `/analyze` throws, `coroutineScope` cancels the `async` optimization and defect checks automatically.
4. **Supplementary failures are tolerated**: `/optimize` and `/defects` return `null`; the analysis result is still shown.
5. **One loading flag per action** disables both buttons (`isAnalyzing || isOptimizing`).
6. `analysisError` triggers a `Toast` in the screen via `LaunchedEffect(analysisError)`.
7. **Output language** comes from `selectedOutputLanguage` (English by default; the Roman Urdu picker is behind `enableRomanUrdu = false`).

### Sequence

```mermaid
sequenceDiagram
    participant U as User
    participant S as EditorScreen
    participant VM as EditorViewModel
    participant R as CodeRepository
    participant API as Backend

    U->>S: tap "Analyze Code"
    S->>VM: syncFromEditor(text)
    S->>VM: analyzeCurrentCode(callback)
    VM->>VM: isAnalyzing = true
    par concurrent
        VM->>R: analyzeCode(code)
        R->>API: POST /analyze
    and optimization enabled
        VM->>R: optimizeCode(code)
        R->>API: POST /optimize
    and always
        VM->>R: getDefects(code)
        R->>API: POST /defects
    end
    API-->>R: AnalyzeResponse / OptimizeResponse / DefectsResponse
    R-->>VM: results
    VM->>VM: store state, isAnalyzing = false
    VM-->>S: callback(result, opt)
    S->>S: onOpenDocumentation(DocumentationPayload.fromAnalysis(...))
```

### Optimization-only path

The **Optimize** button calls `optimizeCurrentCode`:

- guarded by `isOptimizing` and blank content,
- calls `/optimize` and the supplementary `/defects` checks concurrently,
- stores `optimizationResult` and `defects`,
- copies the optimized code into `lastCommentedCode` and `opt.explanation` into `lastExplanation` so the sheet has something to show,
- then calls `onOpenDocumentation(DocumentationPayload.fromOptimization(opt, currentFileName, defects))`.

`fromOptimization` puts the annotated rewrite (or `opt.code`) into both `commentedCode` and `optimizedCode`, so Documentation’s “Commented/Optimized” toggle is hidden (it only appears when both exist **and differ**).

---

## 8. The optimization toggle

There is no separate Switch composable in the visible bottom bar in the current file — the toggle is represented by `isOptimizationEnabled` in the VM but the UI exposes two buttons instead. In practice:

- **Optimize** = one-shot optimization only.
- **Analyze Code** = analysis, plus optimization if `isOptimizationEnabled` is true (the flag defaults to false and is not currently wired to a visible control in `EditorScreen`).

**Gotcha:** `isOptimizationEnabled` is effectively always `false` from the UI, so “Analyze Code” never runs `/optimize` in the current build. The Optimize button is the working path. This looks like a half-finished UI change — see [chapter 14](14-known-issues-and-roadmap.md).

---

## 9. Results: sheet vs Documentation

```kotlin
if (editorViewModel.showResultsSheet) {
    ModalBottomSheet(...) { ResultsInspectionSheet(...) }
}
```

`ResultsInspectionSheet` is a good-looking tabbed sheet (Explanation / Commented Code / Optimized Code) with copy buttons and a “fullscreen” hand-off.

However, `showResultsSheet` is only set to `true` when `onOpenDocumentation == null`. `MainApp` **always** passes `onOpenDocumentation`, so in the assembled app the sheet is never shown; results go straight to the Documentation screen. The sheet remains as a fallback/legacy path and as dead UI for now.

The sheet’s header uses `viewModel.needsReview` to show “Human review suggested” vs “Analysis verified”. `FunctionsTab` also renders a review banner from `payload.needsReview` / `reviewReasons`, but that tab is currently hidden.

---

## 10. File operations (SAF)

The editor never touches raw file paths. It uses the **Storage Access Framework**:

| Action | Contract | Notes |
|---|---|---|
| Open | `OpenDocument` with `text/plain`, `text/x-c++src` | Top-bar **Open**; result Uri passed to `loadFile` |
| Save As | `CreateDocument("text/x-c++src")` | **More → Save As**; prompts for a new file |
| Save | — | Top-bar **Save**, enabled only when `currentUri != null`; writes to the existing `currentUri` |
| Star | — | Saves a copy to local favourites (`FavoritesDbHelper`), not a file |
| Share | — | `ShareCodeDialog` from **More → Share code**, not a file |

### Load

```kotlin
fun loadFile(uri: Uri, resolver: ContentResolver) {
    viewModelScope.launch {
        val content = withContext(Dispatchers.IO) {
            runCatching {
                resolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
            }.onFailure { Log.e(TAG, "Failed to read $uri", it) }.getOrNull()
        } ?: return@launch

        currentUri = uri
        currentFileName = uri.lastPathSegment?.substringAfterLast('/') ?: "main.cpp"
        setContentFromViewModel(content)
    }
}
```

- All I/O on `Dispatchers.IO` (a cloud-backed provider can take seconds).
- The VM takes a `ContentResolver`, not an Activity, so it cannot leak the Activity on rotation.
- On failure it returns silently after logging. The user sees nothing — a UX gap.

### Save

```kotlin
resolver.openOutputStream(uri, "wt")?.use { it.write(snapshot.toByteArray()) }
```

- Mode `"wt"` means **write + truncate**. Without truncation, saving shorter content over a longer file would leave trailing bytes from the old version.
- `snapshot = currentContent` is taken before launching, after the screen’s explicit flush.
- On success, `currentUri`/`currentFileName` update and the top-bar dot turns green (“Saved”).

### Saved vs Unsaved indicator

There is no dirty-tracking. The dot simply means:

- **Saved** — `currentUri != null` (the document was opened or saved to disk).
- **Unsaved** — `currentUri == null` (a new/pasted document).

Editing a saved file does **not** flip it back to “Unsaved”.

### New file

`newFile()` clears the URI, name (`main.cpp`), all result/validation state and sets content to `""`. Because the editor’s `factory` uses `currentContent.ifEmpty { DEFAULT_SNIPPET }`, the editor will show the default “Hello World” snippet again after recreation — even though the VM content is empty.

**Gotcha:** on a fresh open with no pending content, `DEFAULT_SNIPPET` is inserted **and** `syncFromEditor(initial)` sets it as the VM content. So the Analyze button is enabled before the user types anything.

---

## 11. Error handling summary

| Failure | Behaviour |
|---|---|
| `/validate-code` fails | Bar hides silently |
| `/analyze` fails | `analysisError` → Toast; buttons re-enabled |
| `/optimize` fails during Analyze | Ignored; analysis still shown |
| `/optimize` (standalone) fails | `analysisError` → Toast |
| `loadFile` fails | Logged only |
| `saveToUri` fails | `onResult(false)`; caller currently ignores it (`onFileSaved` is `{ _ -> }`) |
| Timeout | Repository converts `SocketTimeoutException` into a readable message ("Analysis timed out…") |

---

## 12. Beginner pitfalls this design already avoids

| Pitfall | How it is avoided |
|---|---|
| Parsing 550 KB grammar on main | `preload` on IO at startup |
| Copying the document per keystroke | Signal + 250 ms debounce |
| Full recomposition per keystroke | Text lives in the editor View; VM updates after pause |
| Feedback loop between VM and editor | `externalContentVersion` only changes on programmatic edits |
| Firing a validation request per keystroke | 500 ms debounce + `collectLatest` |
| Sequential slow calls | `async` concurrency |
| Leaking the editor thread | `onRelease { editor.release() }` |
| Holding an Activity in the VM | `ContentResolver` passed per call |
| Swallowing cancellation | `CancellationException` rethrown everywhere |
| Truncation bug on save | `"wt"` mode |

---

## 13. Where to start reading the code

1. `EditorScreen` signature and `LaunchedEffect`s (top of file).
2. The `AndroidView.factory` (how Sora is created).
3. The bottom action bar (Analyze/Optimize wiring).
4. `EditorViewModel` top-to-bottom: state → validation pipeline → file I/O → analyze → optimize.
5. `util/EditorSetup.kt` last (it is infrastructure).

---

[← Previous: Screens tour](05-screens-tour.md) · [Index](../README.md) · [Next: Data & networking →](07-data-and-networking.md)
